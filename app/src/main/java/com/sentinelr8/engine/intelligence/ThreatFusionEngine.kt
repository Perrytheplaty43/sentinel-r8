package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.SignatureMatcher
import com.sentinelr8.engine.location.GeoMath
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class FusionSnapshot(
    val activeThreats: List<DetectedThreat>,
    val topThreat: DetectedThreat?,
    val quietRideActive: Boolean
)

/**
 * Pure Kotlin threat fusion, EWMA smoothing, approach-trend, confidence-boost,
 * GPS lockout, and Quiet Ride engine.
 */
class ThreatFusionEngine(
    private val ewmaAlpha: Double = DEFAULT_EWMA_ALPHA,
    private val staleTimeoutMs: Long = DEFAULT_STALE_TIMEOUT_MS,
    private val coOccurrenceWindowMs: Long = DEFAULT_CO_OCCURRENCE_WINDOW_MS,
    private val trendDeltaDbm: Double = DEFAULT_TREND_DELTA_DBM
) {
    private data class TrackedEntry(
        val id: String,
        val macOrId: String,
        val rule: SignatureRule,
        val source: com.sentinelr8.domain.model.SignalSource,
        var rawRssi: Int,
        var smoothedRssi: Double,
        val samples: ArrayDeque<Pair<Long, Int>>,
        val firstSeenMs: Long,
        var lastSeenMs: Long,
        var latitude: Double?,
        var longitude: Double?
    )

    private data class SimulatedEntry(
        val threat: DetectedThreat,
        val expiresAtMs: Long
    )

    private val tracked = LinkedHashMap<String, TrackedEntry>()
    private val simulated = LinkedHashMap<String, SimulatedEntry>()
    private val mutedUntilMs = HashMap<String, Long>()

    @Synchronized
    fun processObservation(
        observation: RawSignalObservation,
        settings: SentinelSettings,
        rules: List<SignatureRule>,
        lockouts: List<LockoutEntry>,
        currentLat: Double?,
        currentLng: Double?,
        speedMph: Float,
        wazeAlerts: List<DetectedThreat> = emptyList(),
        nowMs: Long = observation.timestampMs
    ): FusionSnapshot {
        if (observation.rssi >= settings.minRssiThreshold) {
            val matchedRule = SignatureMatcher.match(observation, rules)
            if (matchedRule != null) {
                val normalizedMac = observation.macOrId.uppercase(Locale.US)
                val key = "${observation.source.name}:$normalizedMac"
                val existing = tracked[key]
                if (existing == null) {
                    val samples = ArrayDeque<Pair<Long, Int>>()
                    samples.addLast(nowMs to observation.rssi)
                    tracked[key] = TrackedEntry(
                        id = key,
                        macOrId = normalizedMac,
                        rule = matchedRule,
                        source = observation.source,
                        rawRssi = observation.rssi,
                        smoothedRssi = observation.rssi.toDouble(),
                        samples = samples,
                        firstSeenMs = nowMs,
                        lastSeenMs = nowMs,
                        latitude = currentLat,
                        longitude = currentLng
                    )
                } else {
                    existing.rawRssi = observation.rssi
                    existing.smoothedRssi =
                        ewmaAlpha * observation.rssi + (1.0 - ewmaAlpha) * existing.smoothedRssi
                    existing.lastSeenMs = nowMs
                    if (currentLat != null && currentLng != null) {
                        existing.latitude = currentLat
                        existing.longitude = currentLng
                    }
                    existing.samples.addLast(nowMs to observation.rssi)
                    while (existing.samples.size > MAX_TREND_SAMPLES) {
                        existing.samples.removeFirst()
                    }
                }
            }
        }

        return evaluate(
            settings = settings,
            lockouts = lockouts,
            currentLat = currentLat,
            currentLng = currentLng,
            speedMph = speedMph,
            wazeAlerts = wazeAlerts,
            nowMs = nowMs
        )
    }

    @Synchronized
    fun evaluate(
        settings: SentinelSettings,
        lockouts: List<LockoutEntry>,
        currentLat: Double?,
        currentLng: Double?,
        speedMph: Float,
        wazeAlerts: List<DetectedThreat> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ): FusionSnapshot {
        // Expire stale RF entries (> 12s without packets)
        val iterator = tracked.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next().value
            if (nowMs - entry.lastSeenMs > staleTimeoutMs) {
                iterator.remove()
            }
        }

        // Expire simulated test threats
        val simIter = simulated.entries.iterator()
        while (simIter.hasNext()) {
            if (nowMs >= simIter.next().value.expiresAtMs) {
                simIter.remove()
            }
        }

        // Expire temporary mutes
        val muteIter = mutedUntilMs.entries.iterator()
        while (muteIter.hasNext()) {
            if (nowMs >= muteIter.next().value) {
                muteIter.remove()
            }
        }

        // Determine active HIGH-confidence MOBILE_PATROL_BLE & FIXED_ALPR signals for multi-signal boost
        val activePatrolBleTimes = tracked.values
            .filter {
                it.rule.category == ThreatCategory.MOBILE_PATROL_BLE &&
                    it.rule.baseConfidence == ConfidenceLevel.HIGH
            }
            .map { it.lastSeenMs }

        val activeAlprEntries = tracked.values
            .filter { it.rule.category == ThreatCategory.FIXED_ALPR }

        val rfThreats = tracked.values.map { entry ->
            val boostedConfidence = when {
                entry.rule.category == ThreatCategory.MOBILE_PATROL_ROUTER &&
                    entry.rule.baseConfidence != ConfidenceLevel.HIGH &&
                    activePatrolBleTimes.any { bleTime ->
                        abs(entry.lastSeenMs - bleTime) <= coOccurrenceWindowMs
                    } -> ConfidenceLevel.HIGH

                entry.rule.category == ThreatCategory.FIXED_ALPR &&
                    entry.rule.baseConfidence == ConfidenceLevel.MEDIUM &&
                    activeAlprEntries.any { other ->
                        other.id != entry.id &&
                            abs(entry.lastSeenMs - other.lastSeenMs) <= coOccurrenceWindowMs
                    } -> ConfidenceLevel.HIGH

                else -> entry.rule.baseConfidence
            }

            val lockedOut = isThreatLockedOut(
                macOrId = entry.macOrId,
                lockouts = lockouts,
                currentLat = currentLat,
                currentLng = currentLng
            )
            val muted = isTemporarilyMuted(entry.macOrId, nowMs)

            DetectedThreat(
                id = entry.id,
                macOrId = entry.macOrId,
                displayName = entry.rule.label,
                vendor = entry.rule.vendor,
                category = entry.rule.category,
                confidence = boostedConfidence,
                source = entry.source,
                rawRssi = entry.rawRssi,
                smoothedRssi = entry.smoothedRssi,
                signalBars = rssiToSignalBars(entry.smoothedRssi),
                trend = computeTrend(entry.samples),
                firstSeenMs = entry.firstSeenMs,
                lastSeenMs = entry.lastSeenMs,
                latitude = entry.latitude,
                longitude = entry.longitude,
                distanceMeters = null,
                bearingDegrees = null,
                isLockedOut = lockedOut,
                isMuted = muted,
                subtype = null
            )
        }

        val simThreats = simulated.values.map { sim ->
            val t = sim.threat
            t.copy(
                isLockedOut = isThreatLockedOut(t.macOrId, lockouts, currentLat, currentLng),
                isMuted = isTemporarilyMuted(t.macOrId, nowMs)
            )
        }

        val combinedRf = (rfThreats + simThreats).sortedWith(THREAT_PRIORITY_COMPARATOR)
        val normalizedWaze = wazeAlerts.map { alert ->
            alert.copy(
                isLockedOut = isThreatLockedOut(alert.macOrId, lockouts, currentLat, currentLng),
                isMuted = isTemporarilyMuted(alert.macOrId, nowMs)
            )
        }

        val allCandidates = (combinedRf + normalizedWaze)
            .filter { !it.isLockedOut && !it.isMuted }
            .sortedWith(THREAT_PRIORITY_COMPARATOR)

        val quietRideActive = settings.quietRideEnabled && speedMph < settings.quietRideMph

        return FusionSnapshot(
            activeThreats = combinedRf,
            topThreat = allCandidates.firstOrNull(),
            quietRideActive = quietRideActive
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
        simulated.clear()
        mutedUntilMs.clear()
    }

    private fun isTemporarilyMuted(macOrId: String, nowMs: Long): Boolean {
        val until = mutedUntilMs[macOrId.uppercase(Locale.US)] ?: return false
        return nowMs < until
    }

    private fun isThreatLockedOut(
        macOrId: String,
        lockouts: List<LockoutEntry>,
        currentLat: Double?,
        currentLng: Double?
    ): Boolean {
        if (lockouts.isEmpty()) return false
        val target = macOrId.uppercase(Locale.US)
        return lockouts.any { entry ->
            if (!entry.macOrId.equals(target, ignoreCase = true)) {
                false
            } else if (currentLat == null || currentLng == null) {
                true
            } else {
                val dist = GeoMath.distanceMeters(
                    currentLat,
                    currentLng,
                    entry.latitude,
                    entry.longitude
                )
                dist <= entry.radiusMeters
            }
        }
    }

    private fun computeTrend(samples: ArrayDeque<Pair<Long, Int>>): ApproachTrend {
        if (samples.size < 2) return ApproachTrend.STEADY

        val values = samples.map { it.second }
        val mid = values.size / 2
        val priorAvg = values.subList(0, mid).average()
        val recentAvg = values.subList(mid, values.size).average()
        val delta = recentAvg - priorAvg

        return when {
            delta > trendDeltaDbm -> ApproachTrend.APPROACHING
            delta < -trendDeltaDbm -> ApproachTrend.RECEDING
            else -> ApproachTrend.STEADY
        }
    }

    companion object {
        const val DEFAULT_EWMA_ALPHA = 0.35
        const val DEFAULT_STALE_TIMEOUT_MS = 12_000L
        const val DEFAULT_CO_OCCURRENCE_WINDOW_MS = 10_000L
        const val DEFAULT_TREND_DELTA_DBM = 3.0
        const val DEFAULT_TEMP_MUTE_MS = 300_000L
        private const val MAX_TREND_SAMPLES = 10

        private const val MIN_RSSI_BAR_DBM = -98.0
        private const val MAX_RSSI_BAR_DBM = -40.0

        fun rssiToSignalBars(smoothedRssi: Double): Int {
            val clamped = smoothedRssi.coerceIn(MIN_RSSI_BAR_DBM, MAX_RSSI_BAR_DBM)
            val normalized = (clamped - MIN_RSSI_BAR_DBM) / (MAX_RSSI_BAR_DBM - MIN_RSSI_BAR_DBM)
            return (1 + (normalized * 7.0).roundToInt()).coerceIn(1, 8)
        }

        private fun confidenceRank(level: ConfidenceLevel): Int = when (level) {
            ConfidenceLevel.HIGH -> 3
            ConfidenceLevel.MEDIUM -> 2
            ConfidenceLevel.LOW -> 1
        }

        val THREAT_PRIORITY_COMPARATOR = Comparator<DetectedThreat> { a, b ->
            val confDiff = confidenceRank(b.confidence) - confidenceRank(a.confidence)
            if (confDiff != 0) return@Comparator confDiff
            val barDiff = b.signalBars - a.signalBars
            if (barDiff != 0) return@Comparator barDiff
            b.smoothedRssi.compareTo(a.smoothedRssi)
        }
    }
}
