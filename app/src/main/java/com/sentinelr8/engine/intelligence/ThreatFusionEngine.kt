package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.MatchEvidence
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.SignatureMatcher
import com.sentinelr8.engine.cameras.CameraMap
import com.sentinelr8.engine.location.GeoMath
import com.sentinelr8.engine.r8.R8LockoutKey
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

data class FusionSnapshot(
    val activeThreats: List<DetectedThreat>,
    val topThreat: DetectedThreat?,
    val quietRideActive: Boolean,
    /**
     * The threat Sentinel's own audio follows: the best candidate that is not a Uniden R8 alert.
     * The R8 beeps for itself, so while it alerts (often for minutes on a K-band false) the phone
     * keeps announcing the next threat down instead of going silent. Equals [topThreat] otherwise.
     */
    val topAudibleThreat: DetectedThreat? = topThreat,
    /** ADS-B police aircraft with the user's temporary mute applied (kept apart from [activeThreats], like crowd reports). */
    val aircraftAlerts: List<DetectedThreat> = emptyList(),
    /** Crowd reports with lockouts and the user's temporary mute applied: what the HUD shows. */
    val crowdAlerts: List<DetectedThreat> = emptyList()
)

/** What a single observation did to the tracked set (used to decide whether to refresh the HUD now). */
enum class ObservationOutcome {
    IGNORED,
    UPDATED,
    NEW_THREAT,
    /** A track that had gone quiet was heard again within its grace period: same encounter. */
    REACQUIRED,
    /**
     * An existing track just became alertable (BLE confirmed by its second packet, or upgraded from
     * HUD-only): refresh now, not on the next tick, or a fast oncoming car loses ~50 m of warning.
     */
    BECAME_ALERTABLE
}

/**
 * Pure Kotlin threat fusion: time-based EWMA smoothing, regression-slope approach trend with
 * hysteresis, per-source/speed-scaled stale expiry, one-level corroboration boosts, GPS lockouts
 * and Quiet Ride.
 */
class ThreatFusionEngine(
    private val ewmaTauMs: Double = DEFAULT_EWMA_TAU_MS,
    private val coOccurrenceWindowMs: Long = DEFAULT_CO_OCCURRENCE_WINDOW_MS,
    private val trendEnterDb: Double = DEFAULT_TREND_ENTER_DB,
    private val trendExitDb: Double = DEFAULT_TREND_EXIT_DB,
    private val edgeHysteresisDb: Int = DEFAULT_EDGE_HYSTERESIS_DB,
    /** Matches that must not become a track (see [CarriedDevices]); null = every match does. */
    private val areaOnly: ((RawSignalObservation, com.sentinelr8.domain.signatures.MatchResult) -> Boolean)? = null,
    /** Receives the matches [areaOnly] held back: the time of the packet and the match confidence. */
    private val onAreaSignal: (timestampMs: Long, confidence: ConfidenceLevel) -> Unit = { _, _ -> }
) {
    private class TrackedEntry(
        val id: String,
        val macOrId: String,
        var rule: SignatureRule,
        var confidence: ConfidenceLevel,
        var evidence: MatchEvidence,
        var evidenceLabel: String,
        val source: SignalSource,
        var rawRssi: Int,
        var smoothedRssi: Double,
        val samples: ArrayDeque<Pair<Long, Int>>,
        val rfSamples: ArrayDeque<RfSample>,
        val firstSeenMs: Long,
        var lastSeenMs: Long,
        var latitude: Double?,
        var longitude: Double?,
        var peakRssi: Int,
        var peakLatitude: Double?,
        var peakLongitude: Double?,
        var observedName: String?,
        var trend: ApproachTrend = ApproachTrend.STEADY,
        var lastSampleTs: Long,
        var lastSampleRssi: Int,
        var lastTxPowerDbm: Int? = null,
        var frequencyMhz: Int? = null,
        val directionStabilizer: DirectionStabilizer = DirectionStabilizer(),
        var hudOnly: Boolean = false,
        /** Our speed at the track's last sample: drives its expiry (see [staleTimeoutMs]). */
        var lastSpeedMph: Float = 0f,
        var peakSpeedMph: Float = 0f,
        /** BLE: false until a second packet (or one >= [WEAK_BLE_CONFIRM_DBM]) confirms it. */
        var confirmed: Boolean = true,
        /** Radios of this device (Wi-Fi BSSID family), keyed by MAC; [macOrId] is the primary. */
        val members: LinkedHashMap<String, Member> = LinkedHashMap(),
        var lockedOut: Boolean = false,
        /**
         * Peak RSSI of a detected pass, latched until the signal climbs back toward it. Without the
         * latch, stopping at a light just after a pass (speed < 8 mph), a GPS blip, or the peak
         * sliding out of the sample window cleared PASSED, and the beeps it had stopped came back.
         */
        var passedPeakRssi: Int? = null,
        /** Last-sample time when the current pass latched (cleared with the latch). */
        var passedAtMs: Long? = null,
        /**
         * Samples before this time no longer count for pass detection: set when a passed unit is
         * seen closing in again, so the old close-pass peak (still inside the sample window) does
         * not re-latch PASSED on the next evaluation.
         */
        var passBaselineMs: Long = Long.MIN_VALUE,
        /** Still heard over more ground than any roadside radio reaches: travelling with us. */
        val pacing: PacingTracker = PacingTracker(source),
        /** Strongest RSSI per [HISTORY_BUCKET_MS] over the last [HISTORY_WINDOW_MS] (detail sheet graph). */
        val history: ArrayDeque<Pair<Long, Int>> = ArrayDeque()
    )

    private fun TrackedEntry.recordHistory(ts: Long, rssi: Int) {
        val bucket = ts - ts.mod(HISTORY_BUCKET_MS)
        val last = history.lastOrNull()
        when {
            last == null || bucket > last.first -> history.addLast(bucket to rssi)
            bucket == last.first && rssi > last.second -> history[history.size - 1] = bucket to rssi
        }
        while (history.isNotEmpty() && history.first().first < ts - HISTORY_WINDOW_MS) history.removeFirst()
    }

    private class Member(var lastTs: Long, var lastRssi: Int, var offsetDb: Double?)

    private fun TrackedEntry.memberMacs(): Collection<String> =
        if (members.isEmpty()) listOf(macOrId) else members.keys

    /**
     * Timeout at our speed when the track was last heard, not our speed now: pulling away from a
     * light no longer mass-expires every BLE track heard while stopped.
     */
    private fun entryStaleTimeoutMs(entry: TrackedEntry): Long =
        staleTimeoutMs(entry.source, entry.lastSpeedMph, entry.rule.category)

    private data class SimulatedEntry(
        val threat: DetectedThreat,
        val expiresAtMs: Long
    )

    private val tracked = LinkedHashMap<String, TrackedEntry>()
    /** Tracks past their stale timeout, kept for [DORMANT_GRACE_MS] so a re-acquisition resumes them. */
    private val dormant = LinkedHashMap<String, TrackedEntry>()
    private val simulated = LinkedHashMap<String, SimulatedEntry>()
    private val mutedUntilMs = HashMap<String, Long>()
    /**
     * Mutes that last for as long as the thing is around (police aircraft): key to the last time
     * it was in range. A plane circles for an hour, so a 5-minute mute came back twelve times.
     */
    private val mutedWhileAround = HashMap<String, Long>()
    private val rttSamples = HashMap<String, RttVelocitySample>()

    /** All member BSSIDs of currently active, non-locked-out Wi-Fi tracks (for dual-band RTT ranging). */
    @Synchronized
    fun activeWifiTrackMemberMacs(): Set<String> {
        val out = LinkedHashSet<String>()
        for (entry in tracked.values) {
            if (entry.source == SignalSource.WIFI && !entry.lockedOut) {
                out.addAll(entry.memberMacs())
            }
        }
        return out
    }

    /** Drops a track (and its dormant copy) at once, e.g. after the user marked it "not police". */
    @Synchronized
    fun forgetTrack(threatId: String) {
        tracked.values.removeAll { it.id == threatId }
        dormant.values.removeAll { it.id == threatId }
    }

    @Synchronized
    fun ingestRttVelocity(bssid: String, sample: RttVelocitySample) {
        rttSamples[bssid.uppercase(Locale.US)] = sample
    }

    /**
     * Hot-path entry point: matches and tracks one observation without building a snapshot.
     */
    @Synchronized
    fun ingest(
        observation: RawSignalObservation,
        settings: SentinelSettings,
        rules: List<SignatureRule>,
        currentLat: Double?,
        currentLng: Double?,
        speedMph: Float = 0f,
        headingDegrees: Float = 0f,
        headingValid: Boolean = false,
        /**
         * True when [currentLat]/[currentLng] come from a fix recent enough to stamp onto RF samples
         * for 2D geometry (a few seconds). A stale fix would make the car look parked to the curve
         * solver, so stale positions/headings are recorded as unknown on the RF sample only.
         */
        rfPositionFresh: Boolean = true,
        /**
         * Wall-clock "now" for the age guard: a NEW track is not created from an observation that
         * would already be past its expiry (e.g. a 40 s old cached Wi-Fi result for a moving router,
         * which would otherwise flash onto the HUD and vanish on the next tick). Null disables it.
         */
        nowMs: Long? = null
    ): ObservationOutcome {
        val normalizedMac = observation.macOrId.uppercase(Locale.US)
        val key = trackKey(observation.source, normalizedMac)
        var existing = tracked[key]
        // A track that went quiet recently is revived rather than re-created, so one pass behind a
        // bus or patrol car stays one encounter (one alert, one log row).
        val dormantEntry = if (existing == null) dormant[key] else null
        val ts = observation.timestampMs

        // Edge hysteresis: new signals need the threshold, existing ones may dip a few dB below it.
        val threshold = if (existing == null && dormantEntry == null) {
            settings.minRssiThreshold
        } else {
            settings.minRssiThreshold - edgeHysteresisDb
        }
        if (observation.rssi < threshold) return ObservationOutcome.IGNORED

        // Per radio: drop exact duplicates (the same cached Wi-Fi result re-delivered) and samples
        // older than that radio's last one. Radios of one AP report with their own timestamps.
        // Checked before matching (cheap) and before a dormant track is revived, so a stale
        // duplicate cannot pull it back.
        val member = (existing ?: dormantEntry)?.members?.get(normalizedMac)
        if (member != null) {
            if (ts == member.lastTs && observation.rssi == member.lastRssi) return ObservationOutcome.IGNORED
            if (ts < member.lastTs) return ObservationOutcome.IGNORED
        }

        val match = SignatureMatcher.matchDetailed(observation, rules, settings.civilianSsids) ?: return ObservationOutcome.IGNORED
        if (existing == null && nowMs != null &&
            nowMs - ts > staleTimeoutMs(observation.source, speedMph, match.rule.category)
        ) {
            return ObservationOutcome.IGNORED
        }
        if (areaOnly?.invoke(observation, match) == true) {
            onAreaSignal(ts, match.effectiveConfidence)
            return ObservationOutcome.IGNORED
        }
        val name = observation.nameOrSsid?.trim()?.takeIf { it.isNotEmpty() }

        var revived = false
        if (existing == null && dormantEntry != null) {
            dormant.remove(key)
            tracked[key] = dormantEntry
            existing = dormantEntry
            revived = true
            // The direction shown before the silence says nothing about where it is now: without a
            // reset, a revived track needed a full confirmation period to show a different class.
            dormantEntry.directionStabilizer.reset()
        }

        if (existing == null) {
            val samples = ArrayDeque<Pair<Long, Int>>()
            samples.addLast(ts to observation.rssi)
            val rfDeque = ArrayDeque<RfSample>()
            rfDeque.addLast(rfSample(observation, observation.rssi, currentLat, currentLng, speedMph, headingDegrees, headingValid, rfPositionFresh))
            val entry = TrackedEntry(
                id = "${observation.source.name}:$normalizedMac",
                macOrId = normalizedMac,
                rule = match.rule,
                confidence = match.effectiveConfidence,
                evidence = match.evidence,
                evidenceLabel = match.evidenceLabel,
                source = observation.source,
                rawRssi = observation.rssi,
                smoothedRssi = observation.rssi.toDouble(),
                samples = samples,
                rfSamples = rfDeque,
                firstSeenMs = ts,
                lastSeenMs = ts,
                latitude = currentLat,
                longitude = currentLng,
                peakRssi = observation.rssi,
                peakLatitude = currentLat,
                peakLongitude = currentLng,
                observedName = name,
                lastSampleTs = ts,
                lastSampleRssi = observation.rssi,
                lastTxPowerDbm = observation.txPowerDbm,
                frequencyMhz = observation.frequencyMhz,
                hudOnly = match.hudOnly,
                lastSpeedMph = speedMph,
                peakSpeedMph = speedMph,
                confirmed = isSelfConfirming(observation)
            )
            entry.members[normalizedMac] = Member(lastTs = ts, lastRssi = observation.rssi, offsetDb = 0.0)
            entry.pacing.onSample(ts, speedMph, rfPositionFresh)
            entry.recordHistory(ts, observation.rssi)
            tracked[key] = entry
            return ObservationOutcome.NEW_THREAT
        }

        val m = member ?: Member(lastTs = ts, lastRssi = observation.rssi, offsetDb = null)
            .also { existing.members[normalizedMac] = it }
        updateMemberOffsets(existing, normalizedMac, m, ts, observation.rssi)
        m.lastTs = ts
        m.lastRssi = observation.rssi

        // Always: liveness, peak, name, evidence.
        if (ts > existing.lastSeenMs) existing.lastSeenMs = ts
        existing.lastSpeedMph = speedMph
        val wasConfirmed = existing.confirmed
        val wasHudOnly = existing.hudOnly
        if (!existing.confirmed && existing.source == SignalSource.BLE &&
            (isSelfConfirming(observation) || ts - existing.lastSampleTs in 0..BLE_CONFIRM_WINDOW_MS)
        ) {
            existing.confirmed = true
        }
        if (observation.txPowerDbm != null) existing.lastTxPowerDbm = observation.txPowerDbm
        if (observation.frequencyMhz != null && normalizedMac == existing.macOrId) existing.frequencyMhz = observation.frequencyMhz
        if (currentLat != null && currentLng != null) {
            existing.latitude = currentLat
            existing.longitude = currentLng
        }
        if (observation.rssi > existing.peakRssi) {
            existing.peakRssi = observation.rssi
            existing.peakLatitude = currentLat ?: existing.peakLatitude
            existing.peakLongitude = currentLng ?: existing.peakLongitude
            existing.peakSpeedMph = speedMph
        }
        if (name != null && (normalizedMac == existing.macOrId || existing.observedName == null)) existing.observedName = name

        // Keep the strongest evidence seen during the encounter. At equal strength only the primary
        // radio refreshes it: a hidden-SSID radio and a fleet-named sibling of one router match the
        // same OUI with different verdicts (alerting vs HUD-only), and letting whichever radio was
        // scanned last win flipped the track in and out of the alerting set every scan.
        // The alerting verdict only ever moves toward alerting within an encounter, matching the
        // matcher's own priority (an alerting match beats a HUD-only one): a patrol name on one radio
        // must not be silenced by a stronger fleet-OUI hit on its sibling, and the result must not
        // depend on which radio happened to be heard first.
        val strongerEvidence = match.evidence.strength > existing.evidence.strength
        val primaryRefresh = match.evidence.strength == existing.evidence.strength && normalizedMac == existing.macOrId
        val upgradeToAlerting = existing.hudOnly && !match.hudOnly
        val downgradeToHudOnly = !existing.hudOnly && match.hudOnly
        if (!downgradeToHudOnly && (upgradeToAlerting || strongerEvidence || primaryRefresh)) {
            existing.rule = match.rule
            existing.confidence = match.effectiveConfidence
            existing.evidence = match.evidence
            existing.evidenceLabel = match.evidenceLabel
            existing.hudOnly = match.hudOnly
        }

        // A sibling radio joins the RSSI series only once its level offset to the primary radio is
        // known (from near-simultaneous samples); until then it only keeps the track alive. Mixing
        // a 5 GHz radio 8 dB below the 2.4 GHz one raw would look like a sawtooth to the estimators.
        val becameAlertable = (!wasConfirmed && existing.confirmed) || (wasHudOnly && !existing.hudOnly)
        val updatedOutcome = when {
            revived -> ObservationOutcome.REACQUIRED
            becameAlertable -> ObservationOutcome.BECAME_ALERTABLE
            else -> ObservationOutcome.UPDATED
        }
        val offset = m.offsetDb ?: return updatedOutcome
        val rssi = (observation.rssi + offset).roundToInt()
        if (ts < existing.lastSampleTs) {
            return updatedOutcome
        }

        val dtMs = (ts - existing.lastSampleTs).toDouble()
        val alpha = (1.0 - exp(-dtMs / ewmaTauMs)).coerceIn(MIN_EWMA_ALPHA, 1.0)
        existing.rawRssi = rssi
        existing.smoothedRssi = alpha * rssi + (1.0 - alpha) * existing.smoothedRssi
        existing.lastSampleTs = ts
        existing.lastSampleRssi = rssi
        val rfSample = rfSample(observation, rssi, currentLat, currentLng, speedMph, headingDegrees, headingValid, rfPositionFresh)

        existing.samples.addLast(ts to rssi)
        val horizon = ts - maxTrendWindowMs(existing.source)
        while (existing.samples.size > 1 &&
            (existing.samples.first().first < horizon || existing.samples.size > MAX_TREND_SAMPLES)
        ) {
            existing.samples.removeFirst()
        }

        existing.rfSamples.addLast(rfSample)
        existing.pacing.onSample(ts, speedMph, rfPositionFresh)
        existing.recordHistory(ts, rssi)
        val rfHorizon = ts - maxRfSampleWindowMs(existing.source)
        while (existing.rfSamples.size > 1 &&
            (existing.rfSamples.first().tsMs < rfHorizon || existing.rfSamples.size > MAX_TREND_SAMPLES)
        ) {
            existing.rfSamples.removeFirst()
        }
        return updatedOutcome
    }

    private fun rfSample(
        observation: RawSignalObservation,
        rssi: Int,
        currentLat: Double?,
        currentLng: Double?,
        speedMph: Float,
        headingDegrees: Float,
        headingValid: Boolean,
        rfPositionFresh: Boolean
    ) = RfSample(
        tsMs = observation.timestampMs,
        rssi = rssi,
        lat = currentLat.takeIf { rfPositionFresh },
        lng = currentLng.takeIf { rfPositionFresh },
        speedMps = speedMph * MPH_TO_MPS,
        headingDeg = headingDegrees,
        headingValid = headingValid && rfPositionFresh,
        frequencyMhz = observation.frequencyMhz,
        txPowerDbm = observation.txPowerDbm
    )

    /**
     * Learns each sibling radio's level offset to the primary radio from samples taken within
     * [MEMBER_PAIR_WINDOW_MS] of each other (EWMA), so all radios feed one consistent RSSI series.
     */
    private fun updateMemberOffsets(entry: TrackedEntry, mac: String, m: Member, ts: Long, rssi: Int) {
        val primary = entry.members[entry.macOrId] ?: return
        if (mac == entry.macOrId) {
            for ((otherMac, other) in entry.members) {
                if (otherMac == mac || abs(ts - other.lastTs) > MEMBER_PAIR_WINDOW_MS) continue
                other.offsetDb = blend(other.offsetDb, (rssi - other.lastRssi).toDouble())
            }
        } else if (abs(ts - primary.lastTs) <= MEMBER_PAIR_WINDOW_MS) {
            m.offsetDb = blend(m.offsetDb, (primary.lastRssi - rssi).toDouble())
        }
    }

    private fun blend(old: Double?, sample: Double): Double =
        if (old == null) sample else (1.0 - MEMBER_OFFSET_ALPHA) * old + MEMBER_OFFSET_ALPHA * sample

    /** A BLE packet strong enough to alert on its own; weaker ones need a second packet. */
    private fun isSelfConfirming(observation: RawSignalObservation): Boolean =
        observation.source != SignalSource.BLE || observation.rssi >= WEAK_BLE_CONFIRM_DBM

    /** Wi-Fi radios of one access point share a track; everything else is tracked per address. */
    private fun trackKey(source: SignalSource, mac: String): String {
        val family = if (source == SignalSource.WIFI) BssidFamily.familyKey(mac) else null
        return "${source.name}:${family ?: mac}"
    }

    @Synchronized
    fun processObservation(
        observation: RawSignalObservation,
        settings: SentinelSettings,
        rules: List<SignatureRule>,
        lockouts: List<LockoutEntry>,
        currentLat: Double?,
        currentLng: Double?,
        speedMph: Float,
        crowdAlerts: List<DetectedThreat> = emptyList(),
        nowMs: Long = observation.timestampMs,
        gpsFresh: Boolean = true,
        headingDegrees: Float = 0f,
        headingValid: Boolean = false,
        knownSites: List<KnownSite> = emptyList(),
        r8Alerts: List<DetectedThreat> = emptyList(),
        aircraftAlerts: List<DetectedThreat> = emptyList()
    ): FusionSnapshot {
        ingest(
            observation = observation,
            settings = settings,
            rules = rules,
            currentLat = currentLat,
            currentLng = currentLng,
            speedMph = speedMph,
            headingDegrees = headingDegrees,
            headingValid = headingValid
        )
        return evaluate(
            settings = settings,
            lockouts = lockouts,
            currentLat = currentLat,
            currentLng = currentLng,
            speedMph = speedMph,
            crowdAlerts = crowdAlerts,
            nowMs = nowMs,
            gpsFresh = gpsFresh,
            headingDegrees = headingDegrees,
            headingValid = headingValid,
            knownSites = knownSites,
            r8Alerts = r8Alerts,
            aircraftAlerts = aircraftAlerts
        )
    }

    /**
     * @param gpsFresh false when the last GPS fix is too old to trust speed; Quiet Ride then fails
     * open so alerts still play.
     */
    @Synchronized
    fun evaluate(
        settings: SentinelSettings,
        lockouts: List<LockoutEntry>,
        currentLat: Double?,
        currentLng: Double?,
        speedMph: Float,
        crowdAlerts: List<DetectedThreat> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
        gpsFresh: Boolean = true,
        headingDegrees: Float = 0f,
        headingValid: Boolean = false,
        knownSites: List<KnownSite> = emptyList(),
        r8Alerts: List<DetectedThreat> = emptyList(),
        /** ADS-B police aircraft (never locked out: they move, so a GPS lockout means nothing). */
        aircraftAlerts: List<DetectedThreat> = emptyList(),
        /** Routers learned as mounted at a spot ([FixedRouterLearner]): silent near that spot. */
        fixedRouters: List<FixedRouterSpot> = emptyList(),
        /**
         * Recent valid heading kept across a short stop. Used only to place known sites ahead or
         * behind when the live heading is not valid (below walking speed at a red light), so sites
         * ahead do not vanish and get re-announced when the car pulls away. RF direction never uses it.
         */
        retainedHeadingDegrees: Float? = null
    ): FusionSnapshot {
        val iterator = tracked.entries.iterator()
        while (iterator.hasNext()) {
            val (key, entry) = iterator.next()
            if (nowMs - entry.lastSeenMs > entryStaleTimeoutMs(entry)) {
                iterator.remove()
                dormant[key] = entry
            }
        }
        val dormantIter = dormant.values.iterator()
        while (dormantIter.hasNext()) {
            val entry = dormantIter.next()
            if (nowMs - entry.lastSeenMs > entryStaleTimeoutMs(entry) + DORMANT_GRACE_MS) dormantIter.remove()
        }
        while (dormant.size > MAX_DORMANT) dormant.remove(dormant.keys.first())

        val simIter = simulated.entries.iterator()
        while (simIter.hasNext()) {
            if (nowMs >= simIter.next().value.expiresAtMs) simIter.remove()
        }

        val muteIter = mutedUntilMs.entries.iterator()
        while (muteIter.hasNext()) {
            if (nowMs >= muteIter.next().value) muteIter.remove()
        }
        if (mutedWhileAround.isNotEmpty()) {
            for (alert in aircraftAlerts) {
                val key = alert.macOrId.uppercase(Locale.US)
                if (key in mutedWhileAround) mutedWhileAround[key] = nowMs
            }
            val aroundIter = mutedWhileAround.entries.iterator()
            while (aroundIter.hasNext()) {
                val lastAroundMs = aroundIter.next().value
                // A clock step back must not keep a mute alive for hours.
                if (nowMs - lastAroundMs > MUTE_GONE_AFTER_MS || lastAroundMs - nowMs > MUTE_GONE_AFTER_MS) aroundIter.remove()
            }
        }

        val rttIter = rttSamples.entries.iterator()
        while (rttIter.hasNext()) {
            if (nowMs - rttIter.next().value.timestampMs > RTT_RETENTION_MS) rttIter.remove()
        }

        val entries = tracked.values.toList()
        val highPatrolBle = entries.filter {
            it.rule.category == ThreatCategory.MOBILE_PATROL_BLE && it.confidence == ConfidenceLevel.HIGH
        }
        val alprEntries = entries.filter { it.rule.category == ThreatCategory.FIXED_ALPR }
        // A MAC can have several sites (KnownSiteIndex keeps distinct clusters), and a Wi-Fi site may
        // have been learned on a sibling radio of the track's primary BSSID: match on all of them.
        val knownSitesByMac = knownSites.groupBy { it.macOrId.uppercase(Locale.US) }
        val knownSitesByFamily: Map<String, List<KnownSite>> = if (knownSites.isEmpty()) emptyMap() else knownSites
            .mapNotNull { site -> BssidFamily.familyKey(site.macOrId)?.let { it to site } }
            .groupBy({ it.first }, { it.second })
        val coFusedSiteMacs = HashSet<String>()
        val coFusedSiteFamilies = HashSet<String>()
        val lockoutFamilies: List<String?> =
            if (lockouts.isEmpty()) emptyList() else lockouts.map { BssidFamily.familyKey(it.macOrId) }

        val rfThreats = entries.map { entry ->
            val routerCorroborated = entry.rule.category == ThreatCategory.MOBILE_PATROL_ROUTER &&
                highPatrolBle.any { ble ->
                    ble.macOrId != entry.macOrId &&
                        abs(entry.lastSeenMs - ble.lastSeenMs) <= coOccurrenceWindowMs
                }
            val isEmergency = entry.rule.label == SignatureMatcher.EMERGENCY_ROUTER_LABEL
            val likelyFixed = entry.source == SignalSource.WIFI &&
                entry.rule.category == ThreatCategory.MOBILE_PATROL_ROUTER &&
                !routerCorroborated &&
                entry.confidence != ConfidenceLevel.HIGH &&
                (entry.rule.id !in com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRuleIds ||
                    com.sentinelr8.domain.signatures.CivilianSsidFilter.isGenericRouterRule(entry.rule.id)) &&
                FixedRouterLearner.isNearLearnedSpot(fixedRouters, entry.macOrId, currentLat, currentLng)
            val boosted = when {
                routerCorroborated && entry.confidence != ConfidenceLevel.HIGH -> upgrade(entry.confidence)

                // Corroboration must come from a different rule AND a different radio address,
                // so one dual-radio unit or a row of identical cameras cannot boost itself.
                entry.rule.category == ThreatCategory.FIXED_ALPR &&
                    entry.confidence != ConfidenceLevel.HIGH &&
                    alprEntries.any { other ->
                        other.id != entry.id &&
                            other.rule.id != entry.rule.id &&
                            other.macOrId != entry.macOrId &&
                            abs(entry.lastSeenMs - other.lastSeenMs) <= coOccurrenceWindowMs
                    } -> upgrade(entry.confidence)

                else -> entry.confidence
            }

            entry.trend = computeTrend(entry, speedMph)

            // Co-fuse live RF track with the nearest KnownSite of the same device within 250 m.
            val entryFamily = if (entry.source == SignalSource.WIFI) BssidFamily.familyKey(entry.macOrId) else null
            var matchedSite: KnownSite? = null
            var coFusedDistance: Double? = null
            if (knownSites.isNotEmpty() && currentLat != null && currentLng != null) {
                val siteCandidates = entryFamily?.let { knownSitesByFamily[it] }
                    ?: entry.memberMacs().flatMap { knownSitesByMac[it].orEmpty() }
                for (site in siteCandidates) {
                    val d = GeoMath.distanceMeters(currentLat, currentLng, site.latitude, site.longitude)
                    if (d <= KNOWN_SITE_COFUSION_RADIUS_M && (coFusedDistance == null || d < coFusedDistance)) {
                        matchedSite = site
                        coFusedDistance = d
                    }
                }
            }

            val directionEst: DirectionEstimate
            val distanceEst: DistanceEstimate
            val outLat: Double?
            val outLng: Double?
            val outDistM: Double?
            val outBearingDeg: Double?

            if (matchedSite != null && coFusedDistance != null && currentLat != null && currentLng != null) {
                // Suppress the site's own LOCAL_MAP projection (it may be keyed by a sibling radio).
                coFusedSiteMacs += matchedSite.macOrId.uppercase(Locale.US)
                entryFamily?.let { coFusedSiteFamilies += it }
                val compassBearing = GeoMath.bearingDegrees(
                    currentLat, currentLng, matchedSite.latitude, matchedSite.longitude
                )
                val relBearing = if (headingValid) {
                    KnownSiteIndex.computeRelativeBearing(compassBearing, headingDegrees.toDouble())
                } else {
                    null
                }
                directionEst = DirectionEstimate(
                    relative = KnownSiteIndex.relativeDirectionFromBearing(relBearing),
                    source = DirectionSource.EXACT_GPS,
                    relativeBearingDeg = relBearing,
                    compassBearingDeg = compassBearing,
                    angularUncertaintyDeg = KnownSiteIndex.positionalUncertaintyDeg(coFusedDistance),
                    confidence = if (headingValid) 0.95f else 0.70f,
                    isFastClosing = false
                )
                distanceEst = DistanceEstimate(
                    meters = coFusedDistance,
                    minMeters = (coFusedDistance - KnownSiteIndex.SITE_POSITION_ERROR_M).coerceAtLeast(0.0),
                    maxMeters = coFusedDistance + KnownSiteIndex.SITE_POSITION_ERROR_M,
                    isExact = true,
                    source = DirectionSource.EXACT_GPS
                )
                outLat = matchedSite.latitude
                outLng = matchedSite.longitude
                outDistM = coFusedDistance
                outBearingDeg = compassBearing
            } else {
                // Wi-Fi results can arrive out of order (cached scan ages); the estimators need time order.
                val rfList = entry.rfSamples.sortedBy { it.tsMs }
                // RTT is keyed by Wi-Fi BSSID; never let a BLE track borrow a same-MAC RTT sample.
                val rttSample = if (entry.source == SignalSource.WIFI) entry.memberMacs().mapNotNull { rttSamples[it] }.maxByOrNull { it.timestampMs } else null
                val rawDirection = RfDirectionEstimator.estimateDirection(
                    samples = rfList,
                    category = entry.rule.category,
                    source = entry.source,
                    speedMph = speedMph,
                    gpsFresh = gpsFresh,
                    nowMs = nowMs,
                    rttSample = rttSample
                )
                directionEst = entry.directionStabilizer.update(rawDirection, nowMs, speedMph * MPH_TO_MPS)
                val fit = RfDirectionEstimator.fitWeightedQuadratic(
                    rfList,
                    RfDirectionEstimator.directionWindowSec(entry.source, speedMph * MPH_TO_MPS)
                )
                distanceEst = RfDirectionEstimator.estimateDistance(
                    smoothedRssi = entry.smoothedRssi,
                    category = entry.rule.category,
                    source = entry.source,
                    txPowerDbm = entry.lastTxPowerDbm,
                    frequencyMhz = entry.frequencyMhz,
                    speedMph = speedMph,
                    gpsFresh = gpsFresh,
                    fit = fit,
                    rttSample = rttSample,
                    nowMs = nowMs
                )
                outLat = entry.latitude
                outLng = entry.longitude
                outDistM = distanceEst.meters
                outBearingDeg = directionEst.compassBearingDeg
            }

            val lockedOut = if (entryFamily != null) {
                isWifiFamilyLockedOut(entryFamily, lockouts, lockoutFamilies, currentLat, currentLng)
            } else {
                entry.memberMacs().any { isThreatLockedOut(it, lockouts, currentLat, currentLng) }
            }
            entry.lockedOut = lockedOut
            val passed = updatePassed(entry, speedMph, gpsFresh)
            if (passed) entry.pacing.reset()
            val pacingForMs = if (settings.pacingAlertsEnabled && !passed && isPacingCategory(entry.rule.category)) {
                entry.pacing.pacingForMs(nowMs)
            } else {
                null
            }
            DetectedThreat(
                id = entry.id,
                macOrId = entry.macOrId,
                displayName = entry.rule.label,
                vendor = entry.rule.vendor,
                category = entry.rule.category,
                confidence = boosted,
                source = entry.source,
                rawRssi = entry.rawRssi,
                smoothedRssi = entry.smoothedRssi,
                signalBars = rssiToSignalBars(entry.smoothedRssi),
                trend = entry.trend,
                firstSeenMs = entry.firstSeenMs,
                lastSeenMs = entry.lastSeenMs,
                latitude = outLat,
                longitude = outLng,
                distanceMeters = outDistM,
                bearingDegrees = outBearingDeg,
                isLockedOut = lockedOut,
                isMuted = isTemporarilyMuted(entry.macOrId, nowMs),
                subtype = null,
                peakRssi = entry.peakRssi,
                peakLatitude = entry.peakLatitude,
                peakLongitude = entry.peakLongitude,
                observedName = entry.observedName,
                ruleId = entry.rule.id,
                matchEvidence = entry.evidenceLabel,
                spokenLabel = entry.rule.spokenLabel,
                direction = directionEst,
                distanceEstimate = distanceEst,
                silentForMs = (nowMs - entry.lastSeenMs).coerceAtLeast(0L),
                passed = passed,
                pacingForMs = pacingForMs,
                signalHistory = entry.history.toList(),
                // A fleet-named router next to an Axon / patrol BLE unit is probably the patrol car.
                // A weak single BLE packet stays on the HUD until a second one confirms it.
                hudOnly = (entry.hudOnly && !routerCorroborated && !(isEmergency && settings.voiceEmergencyRouters)) ||
                    !entry.confirmed || likelyFixed,
                likelyFixed = likelyFixed,
                emergencyServices = isEmergency,
                peakSpeedMph = entry.peakSpeedMph,
                radioCount = entry.members.size
            )
        }

        val localMapThreats = if (currentLat != null && currentLng != null && knownSites.isNotEmpty()) {
            val siteHeadingValid = headingValid || (retainedHeadingDegrees != null && !retainedHeadingDegrees.isNaN())
            KnownSiteIndex.projectNearby(
                sites = knownSites,
                lat = currentLat,
                lon = currentLng,
                headingDeg = if (headingValid) headingDegrees else (retainedHeadingDegrees ?: headingDegrees),
                headingValid = siteHeadingValid,
                nowMs = nowMs
            ).filter { site ->
                site.macOrId.uppercase(Locale.US) !in coFusedSiteMacs &&
                    (coFusedSiteFamilies.isEmpty() || BssidFamily.familyKey(site.macOrId)?.let { it in coFusedSiteFamilies } != true)
            }
                .map { siteThreat ->
                    siteThreat.copy(
                        isLockedOut = isThreatLockedOut(siteThreat.macOrId, lockouts, currentLat, currentLng),
                        isMuted = isTemporarilyMuted(siteThreat.macOrId, nowMs)
                    )
                }
                .let { CameraMap.nearestOnly(it) }
        } else {
            emptyList()
        }

        val normalizedR8 = r8Alerts.map { alert ->
            alert.copy(
                isLockedOut = isR8AlertLockedOut(alert, lockouts, currentLat, currentLng),
                // Band plus frequency: muting one Ka alert leaves another Ka frequency live.
                isMuted = isR8TemporarilyMuted(alert, nowMs)
            )
        }

        val simThreats = simulated.values.map { sim ->
            val t = sim.threat
            t.copy(
                isLockedOut = isThreatLockedOut(t.macOrId, lockouts, currentLat, currentLng),
                isMuted = isTemporarilyMuted(muteKey(t), nowMs)
            )
        }

        val combinedActive = (rfThreats + localMapThreats + normalizedR8 + simThreats)
            .let { all ->
                if (!settings.r8CorroborationEnabled) return@let all
                val confirmed = EnforcementCorroboration.corroboratedIds(all)
                if (confirmed.isEmpty()) all else all.map { if (it.id in confirmed) it.copy(enforcementCorroborated = true) else it }
            }
            .sortedWith(THREAT_PRIORITY_COMPARATOR)
        // Off-route crowd reports arrive already muted by CrowdAlertProjector: keep that mute (the
        // HUD and map still show them, from the crowd list) and add the user's temporary mute.
        val normalizedCrowd = crowdAlerts.map { alert ->
            val offRoute = alert.routeRelevance == RouteRelevance.OFF_ROUTE_MUTED
            alert.copy(
                isLockedOut = isThreatLockedOut(alert.macOrId, lockouts, currentLat, currentLng),
                isMuted = offRoute || alert.isMuted || isTemporarilyMuted(alert.macOrId, nowMs)
            )
        }

        val normalizedAircraft = aircraftAlerts.map { alert ->
            alert.copy(isLockedOut = false, isMuted = alert.isMuted || isTemporarilyMuted(alert.macOrId, nowMs))
        }

        val allCandidates = (combinedActive + normalizedCrowd + normalizedAircraft)
            .filter {
                !it.isLockedOut && !it.isMuted && !it.hudOnly && it.routeRelevance != RouteRelevance.OFF_ROUTE_MUTED &&
                    // Setup > Voice "Sound for": a silenced type stays in the lists only.
                    it.category !in settings.silencedCategories
            }
            .sortedWith(THREAT_PRIORITY_COMPARATOR)
        // Shown, never sounded: a plane unless its sound is switched on, and a camera from the
        // public map unless its sound is. They look as any alert does, and take the top place on
        // the screen only while nothing that sounds is there to take it.
        val sounding = allCandidates.filter {
            !(it.category == ThreatCategory.POLICE_AIRCRAFT && !settings.aircraftSoundEnabled) &&
                !(CameraMap.isMapCamera(it) && !settings.cameraMapSoundEnabled)
        }

        val quietRideActive = settings.quietRideEnabled && gpsFresh && speedMph < settings.quietRideMph

        return FusionSnapshot(
            activeThreats = combinedActive,
            topThreat = sounding.firstOrNull() ?: allCandidates.firstOrNull(),
            quietRideActive = quietRideActive,
            topAudibleThreat = sounding.firstOrNull { it.source != SignalSource.UNIDEN_R8 },
            aircraftAlerts = normalizedAircraft,
            crowdAlerts = normalizedCrowd
        )
    }

    @Synchronized
    fun muteThreatTemporarily(
        macOrId: String,
        durationMs: Long = DEFAULT_TEMP_MUTE_MS,
        nowMs: Long = System.currentTimeMillis()
    ) {
        mutedUntilMs[macOrId.uppercase(Locale.US)] = nowMs + durationMs
    }

    /**
     * Mutes [macOrId] until it has been out of range for [MUTE_GONE_AFTER_MS], however long it
     * stays. For police aircraft, which the timed mute cannot cover.
     */
    @Synchronized
    fun muteWhileAround(macOrId: String, nowMs: Long = System.currentTimeMillis()) {
        mutedWhileAround[macOrId.uppercase(Locale.US)] = nowMs
    }

    @Synchronized
    fun unmuteThreat(macOrId: String) {
        mutedUntilMs.remove(macOrId.uppercase(Locale.US))
        mutedWhileAround.remove(macOrId.uppercase(Locale.US))
    }

    @Synchronized
    fun isMuted(macOrId: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        isTemporarilyMuted(macOrId, nowMs)

    @Synchronized
    fun injectSimulatedThreats(
        threats: List<DetectedThreat>,
        durationMs: Long = 8_000L,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val expiresAt = nowMs + durationMs
        for (t in threats) {
            simulated[t.id] = SimulatedEntry(t, expiresAt)
        }
    }

    @Synchronized
    fun clear() {
        tracked.clear()
        dormant.clear()
        simulated.clear()
        mutedUntilMs.clear()
        mutedWhileAround.clear()
        rttSamples.clear()
    }

    /**
     * An R8 alert's mute holds within the R8 frequency tolerance: the same K source reads 24.154,
     * 24.157, 24.159 GHz frame to frame, and an exact-key match let a tapped mute lapse in a second.
     */
    private fun isR8TemporarilyMuted(alert: DetectedThreat, nowMs: Long): Boolean {
        if (isTemporarilyMuted(muteKey(alert), nowMs)) return true
        val freq = alert.r8FrequencyGhz ?: return false
        return mutedUntilMs.any { (key, until) ->
            nowMs < until && key.contains('@') && R8LockoutKey.matches(key, alert.macOrId, freq)
        }
    }

    private fun isTemporarilyMuted(macOrId: String, nowMs: Long): Boolean {
        val key = macOrId.uppercase(Locale.US)
        if (key in mutedWhileAround) return true
        val until = mutedUntilMs[key] ?: return false
        return nowMs < until
    }

    /**
     * A lockout applies only when we know where we are. Without a usable position (the caller
     * passes null once GPS has been stale beyond its grace period) lockouts fail open so alerts play.
     */
    private fun isThreatLockedOut(
        macOrId: String,
        lockouts: List<LockoutEntry>,
        currentLat: Double?,
        currentLng: Double?
    ): Boolean {
        if (lockouts.isEmpty() || currentLat == null || currentLng == null) return false
        return lockouts.any { entry ->
            entry.macOrId.equals(macOrId, ignoreCase = true) &&
                GeoMath.distanceMeters(currentLat, currentLng, entry.latitude, entry.longitude) <= entry.radiusMeters
        }
    }

    /** R8 alerts: band-wide legacy lockouts (`R8:K`) or band plus frequency (`R8:K@24.150`). */
    private fun isR8AlertLockedOut(
        alert: DetectedThreat,
        lockouts: List<LockoutEntry>,
        currentLat: Double?,
        currentLng: Double?
    ): Boolean {
        if (lockouts.isEmpty() || currentLat == null || currentLng == null) return false
        return lockouts.any { entry ->
            R8LockoutKey.matches(entry.macOrId, alert.macOrId, alert.r8FrequencyGhz) &&
                GeoMath.distanceMeters(currentLat, currentLng, entry.latitude, entry.longitude) <= entry.radiusMeters
        }
    }

    /**
     * [isPassed] decides a pass while we are moving; once decided it holds (same encounter, also
     * across a dormant gap) until the unit comes back: a sample within the pass drop of that peak,
     * or a clear new approach (a unit that passed, turned and now follows must get its beeps back
     * before it is within a few dB of the close-pass peak).
     */
    private fun updatePassed(entry: TrackedEntry, speedMph: Float, gpsFresh: Boolean): Boolean {
        val latchedAt = entry.passedAtMs
        if (entry.passedPeakRssi != null && latchedAt != null) {
            // Only a trend computed entirely from samples after the pass counts: right after a pass
            // the (30 s Wi-Fi) trend window still spans the approach and may read APPROACHING.
            val trendWindowStart = entry.lastSeenMs - trendWindowMs(entry.source, speedMph)
            val approachingAgain = entry.trend == ApproachTrend.APPROACHING && gpsFresh &&
                speedMph >= PASS_MIN_SPEED_MPH && trendWindowStart >= latchedAt
            if (approachingAgain) {
                clearPass(entry)
                entry.passBaselineMs = trendWindowStart
                return false
            }
        }
        val samples = if (entry.passBaselineMs == Long.MIN_VALUE) entry.rfSamples
        else entry.rfSamples.filter { it.tsMs >= entry.passBaselineMs }
        if (samples.isNotEmpty() && isPassed(samples, entry.source, speedMph, gpsFresh)) {
            if (entry.passedPeakRssi == null) entry.passedAtMs = entry.lastSampleTs
            entry.passedPeakRssi = samples.maxOf { it.rssi }
            return true
        }
        val peak = entry.passedPeakRssi ?: return false
        if (entry.lastSampleRssi > peak - passDropDb(entry.source)) {
            clearPass(entry)
            return false
        }
        return true
    }

    /** Things that drive: patrol radios and custom rules (fixed ALPR cameras never pace). */
    private fun isPacingCategory(category: ThreatCategory): Boolean =
        category == ThreatCategory.MOBILE_PATROL_BLE ||
            category == ThreatCategory.MOBILE_PATROL_ROUTER ||
            category == ThreatCategory.CUSTOM

    private fun clearPass(entry: TrackedEntry) {
        entry.passedPeakRssi = null
        entry.passedAtMs = null
    }

    /**
     * Wi-Fi radios of one access point are one device ([BssidFamily]): a lockout saved on one radio
     * covers its siblings, also on a later drive where the other radio is heard first.
     */
    private fun isWifiFamilyLockedOut(
        family: String,
        lockouts: List<LockoutEntry>,
        lockoutFamilies: List<String?>,
        currentLat: Double?,
        currentLng: Double?
    ): Boolean {
        if (lockouts.isEmpty() || currentLat == null || currentLng == null) return false
        for (i in lockouts.indices) {
            if (lockoutFamilies[i] != family) continue
            val entry = lockouts[i]
            if (GeoMath.distanceMeters(currentLat, currentLng, entry.latitude, entry.longitude) <= entry.radiusMeters) return true
        }
        return false
    }

    private fun computeTrend(entry: TrackedEntry, speedMph: Float): ApproachTrend {
        val window = trendWindowMs(entry.source, speedMph)
        val from = entry.lastSeenMs - window
        val pts = entry.samples.filter { it.first >= from }
        val minSamples = if (entry.source == SignalSource.BLE) 4 else 3
        // Wi-Fi arrives every ~3.5 s (p90 6.5 s on a Pixel 10a). A 20 s minimum span meant a passing
        // router was always STEADY at highway speed; 8 s still needs ~3 scans of evidence.
        val minSpanMs = if (entry.source == SignalSource.BLE) 1_000L else WIFI_TREND_MIN_SPAN_MS
        if (pts.size < minSamples) return entry.trend.decayToSteadyIfStale(pts.size)
        // The radios of one router report from the same scan, so for Wi-Fi count scans, not samples:
        // two scans of a dual-band router are four samples but only a two-point line.
        if (entry.source == SignalSource.WIFI && tailSamplesForBursts(pts.map { it.first }, minSamples) < 0) {
            return entry.trend
        }
        val span = pts.last().first - pts.first().first
        if (span < minSpanMs) return entry.trend

        val change = regressionSlopePerMs(pts) * span
        return when (entry.trend) {
            ApproachTrend.APPROACHING -> when {
                change < -trendEnterDb -> ApproachTrend.RECEDING
                change < trendExitDb -> ApproachTrend.STEADY
                else -> ApproachTrend.APPROACHING
            }
            ApproachTrend.RECEDING -> when {
                change > trendEnterDb -> ApproachTrend.APPROACHING
                change > -trendExitDb -> ApproachTrend.STEADY
                else -> ApproachTrend.RECEDING
            }
            ApproachTrend.STEADY -> when {
                change > trendEnterDb -> ApproachTrend.APPROACHING
                change < -trendEnterDb -> ApproachTrend.RECEDING
                else -> ApproachTrend.STEADY
            }
        }
    }

    private fun ApproachTrend.decayToSteadyIfStale(sampleCount: Int): ApproachTrend =
        if (sampleCount <= 1) ApproachTrend.STEADY else this

    companion object {
        /** Detail-sheet signal graph: one point per 2 s over the last 3 minutes. */
        const val HISTORY_BUCKET_MS = 2_000L
        const val HISTORY_WINDOW_MS = 180_000L
        const val DEFAULT_EWMA_TAU_MS = 1_500.0
        const val DEFAULT_CO_OCCURRENCE_WINDOW_MS = 10_000L
        const val DEFAULT_TREND_ENTER_DB = 4.0
        const val DEFAULT_TREND_EXIT_DB = 2.0
        const val DEFAULT_EDGE_HYSTERESIS_DB = 5
        const val DEFAULT_TEMP_MUTE_MS = 300_000L
        /** A mute made with [muteWhileAround] ends once the aircraft has been out of range this long. */
        const val MUTE_GONE_AFTER_MS = 20 * 60_000L
        const val WIFI_STALE_TIMEOUT_MS = 60_000L
        /**
         * Moving patrol routers expire faster: field data showed a router held frozen on the HUD for
         * 60 s after its last scan, long after it was gone. Fixed Wi-Fi (ALPR) keeps 60 s.
         */
        const val WIFI_MOBILE_ROUTER_STALE_TIMEOUT_MS = 25_000L
        const val WIFI_TREND_MIN_SPAN_MS = 8_000L
        /** Wi-Fi results closer together than this are one scan (all radios of a router report at once). */
        private const val WIFI_SCAN_GAP_MS = 1_000L
        private const val PASS_MIN_SPEED_MPH = 8f
        private const val PASS_MIN_PEAK_DBM = -85
        private const val PASS_MIN_AFTER_PEAK_MS = 2_000L
        private const val PASS_DROP_DB_WIFI = 8
        private const val PASS_DROP_DB_BLE = 10
        const val KNOWN_SITE_COFUSION_RADIUS_M = 250.0
        /** Police aircraft within 3 miles, or circling, are ranked up. */
        const val AIRCRAFT_CLOSE_M = 4_828.0
        /**
         * Ceiling for aircraft scores: below every live HIGH RF hit (min 31) and the Uniden R8
         * (min 33), so an aircraft never hides a patrol car next to you.
         */
        const val AIRCRAFT_MAX_SCORE = 30.0
        private const val RTT_RETENTION_MS = 10_000L
        /** A quiet track is kept this long past its stale timeout so a re-acquisition resumes it. */
        const val DORMANT_GRACE_MS = 90_000L
        private const val MAX_DORMANT = 256
        /** Radios of one AP sampled within this window are compared to learn their level offset. */
        private const val MEMBER_PAIR_WINDOW_MS = 5_000L
        private const val MEMBER_OFFSET_ALPHA = 0.3
        /** BLE packets below this need a second packet within [BLE_CONFIRM_WINDOW_MS] to alert. */
        const val WEAK_BLE_CONFIRM_DBM = -90
        const val BLE_CONFIRM_WINDOW_MS = 5_000L
        private const val MPH_TO_MPS = 0.44704f
        private const val MIN_EWMA_ALPHA = 0.05
        private const val MAX_TREND_SAMPLES = 400

        private const val MIN_RSSI_BAR_DBM = -98.0
        private const val MAX_RSSI_BAR_DBM = -40.0

        /**
         * BLE expiry shrinks at highway speed (you pass things fast) and grows when crawling.
         * Wi-Fi patrol routers use [WIFI_MOBILE_ROUTER_STALE_TIMEOUT_MS] while we are moving.
         */
        fun staleTimeoutMs(source: SignalSource, speedMph: Float, category: ThreatCategory? = null): Long = when (source) {
            SignalSource.WIFI ->
                if (category != null && category != ThreatCategory.FIXED_ALPR && speedMph >= PASS_MIN_SPEED_MPH) {
                    WIFI_MOBILE_ROUTER_STALE_TIMEOUT_MS
                } else {
                    WIFI_STALE_TIMEOUT_MS
                }
            else -> when {
                speedMph >= 50f -> 8_000L
                speedMph < 15f -> 20_000L
                else -> 12_000L
            }
        }

        fun trendWindowMs(source: SignalSource, speedMph: Float): Long = when (source) {
            // At speed a 2-minute regression mixes the approach and the departure into "steady".
            SignalSource.WIFI -> if (speedMph >= 15f) 30_000L else 120_000L
            else -> when {
                speedMph >= 45f -> 3_000L
                speedMph >= 15f -> 4_000L
                else -> 5_000L
            }
        }

        private fun maxTrendWindowMs(source: SignalSource): Long =
            if (source == SignalSource.WIFI) 120_000L else 5_000L

        private fun maxRfSampleWindowMs(source: SignalSource): Long =
            if (source == SignalSource.WIFI) 120_000L else 20_000L

        /**
         * Peak-then-drop pass detector (pure). True when, while we are moving, the strongest sample in
         * the track's window is a meaningful peak, at least 2 s and 2 (Wi-Fi) / 3 (BLE) samples old,
         * and every recent sample is 8 dB (Wi-Fi) / 10 dB (BLE) or more below it. Needs no
         * direction estimate, so it works for sparse Wi-Fi where the kinematic classes abstain.
         */
        fun isPassed(
            samples: Collection<RfSample>,
            source: SignalSource,
            speedMph: Float,
            gpsFresh: Boolean
        ): Boolean {
            if (!gpsFresh || speedMph < PASS_MIN_SPEED_MPH || samples.size < 3) return false
            val sorted = samples.sortedBy { it.tsMs }
            var peakIdx = 0
            for (i in sorted.indices) if (sorted[i].rssi >= sorted[peakIdx].rssi) peakIdx = i
            val peak = sorted[peakIdx]
            if (peak.rssi < PASS_MIN_PEAK_DBM) return false
            val after = sorted.subList(peakIdx + 1, sorted.size)
            val minAfter = if (source == SignalSource.WIFI) 2 else 3
            if (after.size < minAfter) return false
            if (sorted.last().tsMs - peak.tsMs < PASS_MIN_AFTER_PEAK_MS) return false
            val drop = passDropDb(source)
            val recent = if (source == SignalSource.WIFI) {
                // Two SCANS below the peak: the sibling radios of one router report in the same
                // scan, so two samples can be one scan, and one faded scan is not a pass.
                val n = tailSamplesForBursts(after.map { it.tsMs }, minAfter)
                if (n < 0) return false
                after.subList(after.size - n, after.size)
            } else {
                after.takeLast(minAfter)
            }
            return recent.all { it.rssi <= peak.rssi - drop }
        }

        private fun passDropDb(source: SignalSource): Int =
            if (source == SignalSource.WIFI) PASS_DROP_DB_WIFI else PASS_DROP_DB_BLE

        /**
         * How many trailing entries of the time-ordered [timestamps] make up the last [bursts]
         * receive bursts (a new burst starts after a gap of [WIFI_SCAN_GAP_MS] or more), or -1 when
         * there are fewer bursts than that. One Wi-Fi scan reports every radio of a router at once.
         */
        internal fun tailSamplesForBursts(timestamps: List<Long>, bursts: Int): Int {
            if (bursts <= 0) return 0
            var count = 0
            var i = timestamps.size - 1
            while (i >= 0) {
                if (i == timestamps.size - 1 || timestamps[i + 1] - timestamps[i] >= WIFI_SCAN_GAP_MS) {
                    if (count == bursts) break
                    count++
                }
                i--
            }
            return if (count < bursts) -1 else timestamps.size - 1 - i
        }

        /** Least-squares slope of RSSI vs time, in dB per millisecond. */
        fun regressionSlopePerMs(points: List<Pair<Long, Int>>): Double {
            if (points.size < 2) return 0.0
            val t0 = points.first().first
            val meanX = points.sumOf { (it.first - t0).toDouble() } / points.size
            val meanY = points.sumOf { it.second.toDouble() } / points.size
            var cov = 0.0
            var varX = 0.0
            for ((t, r) in points) {
                val dx = (t - t0) - meanX
                cov += dx * (r - meanY)
                varX += dx * dx
            }
            return if (varX <= 0.0) 0.0 else cov / varX
        }

        fun rssiToSignalBars(smoothedRssi: Double): Int {
            // roundToInt() throws on NaN, and this runs on every evaluation.
            if (smoothedRssi.isNaN()) return 1
            val clamped = smoothedRssi.coerceIn(MIN_RSSI_BAR_DBM, MAX_RSSI_BAR_DBM)
            val normalized = (clamped - MIN_RSSI_BAR_DBM) / (MAX_RSSI_BAR_DBM - MIN_RSSI_BAR_DBM)
            return (1 + (normalized * 7.0).roundToInt()).coerceIn(1, 8)
        }

        private fun upgrade(level: ConfidenceLevel): ConfidenceLevel = when (level) {
            ConfidenceLevel.LOW -> ConfidenceLevel.MEDIUM
            ConfidenceLevel.MEDIUM -> ConfidenceLevel.HIGH
            ConfidenceLevel.HIGH -> ConfidenceLevel.HIGH
        }

        private fun confidenceRank(level: ConfidenceLevel): Int = when (level) {
            ConfidenceLevel.HIGH -> 3
            ConfidenceLevel.MEDIUM -> 2
            ConfidenceLevel.LOW -> 1
        }

        /**
         * Priority score: confidence tier dominates among RF threats; crowd (SABRE) reports are
         * penalised so a strong nearby RF hit outranks a distant crowd report, and reports
         * behind the car are penalised further. Police aircraft sit between: below live HIGH
         * RF / R8, above distant crowd reports and LOW RF; circling or within 3 miles ranks them up.
         */
        fun priorityScore(t: DetectedThreat): Double {
            var score = confidenceRank(t.confidence) * 10.0 + t.signalBars
            when (t.source) {
                SignalSource.UNIDEN_R8 -> {
                    score = max(score, 30.0 + t.signalBars) + 2.0
                }
                SignalSource.LOCAL_MAP -> {
                    score -= 5.0
                    if (t.trend == ApproachTrend.RECEDING) score -= 10.0
                }
                SignalSource.CROWD -> {
                    score -= 15.0
                    if (t.trend == ApproachTrend.RECEDING) score -= 10.0
                }
                SignalSource.ADSB -> {
                    score -= 5.0
                    val close = (t.distanceMeters ?: Double.MAX_VALUE) <= AIRCRAFT_CLOSE_M
                    if (t.isOrbiting || close) score += 3.0
                    if (t.trend == ApproachTrend.RECEDING && !t.isOrbiting) score -= 3.0
                    score = score.coerceAtMost(AIRCRAFT_MAX_SCORE)
                }
                else -> Unit
            }
            return score
        }

        val THREAT_PRIORITY_COMPARATOR = Comparator<DetectedThreat> { a, b ->
            val scoreDiff = priorityScore(b).compareTo(priorityScore(a))
            if (scoreDiff != 0) return@Comparator scoreDiff
            b.smoothedRssi.compareTo(a.smoothedRssi)
        }

        /**
         * Key for Sentinel's own temporary mute. A radio is muted by its id; a Uniden R8 alert by
         * band plus frequency (`R8:KA@34.700`), so one muted alert does not hide the whole band.
         */
        fun muteKey(t: DetectedThreat): String =
            if (t.source == SignalSource.UNIDEN_R8) {
                R8LockoutKey.forAlert(t.macOrId, t.r8FrequencyGhz)
            } else {
                t.macOrId
            }

        /** HUD ordering: same priority, but locked-out / muted entries sink to the bottom. */
        val HUD_DISPLAY_COMPARATOR: Comparator<DetectedThreat> =
            compareBy<DetectedThreat> { it.isLockedOut || it.isMuted }.then(THREAT_PRIORITY_COMPARATOR)
    }
}
