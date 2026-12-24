package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory

/**
 * Encounter-based alert policy (pure Kotlin, unit tested).
 *
 *  - A threat is announced once per encounter.
 *  - It is announced again only on escalation: +2 bars over the strongest announcement so far, a
 *    change to APPROACHING, or confidence above any announced so far; never more often than
 *    [minRepeatMs]. Measuring against the peak (not the last callout) keeps a signal whose bars and
 *    trend flicker from being re-announced every [minRepeatMs] for as long as it is around.
 *  - An encounter ends after the threat has been absent for [encounterGapMs].
 *  - Geiger beeps run while the signal is escalating or approaching and stop once it has been
 *    steady for [steadyBeepCutoffMs], so a camera at a red light does not beep forever.
 *  - "Passing": announced once per encounter when a MEDIUM+ patrol track either moves AHEAD ->
 *    BESIDE (HIGH only, needs a direction) or shows an RSSI peak-then-drop ([DetectedThreat.passed]),
 *    which works for sparse Wi-Fi routers that never get a direction.
 *  - "Signal lost": [takeLost] reports an announced (voiced, not chirp-only) RF patrol track once it has been silent for
 *    [wifiLostSilenceMs] (Wi-Fi) / [bleLostSilenceMs] (BLE). A track that drops off the list and
 *    comes back sooner continues the same encounter, silently: in the field, sparse Wi-Fi scans made
 *    one bus "lost" and re-announced four times in two minutes. After "lost", a re-acquisition
 *    starts a new encounter and is announced again.
 *  - Police aircraft (ADS-B, keyed by ICAO hex): at most one callout per [aircraftCooldownMs],
 *    then only on escalation; early only when it starts circling or first comes inside 3 miles.
 *    No Geiger beeps beyond [AIRCRAFT_BEEP_MAX_M].
 *  - A faint, steady router that only gets a chirp ([voiceAllowed] false) gets no Geiger train either.
 *  - Times are wall-clock; if the clock steps back (network / GPS time correction) the stored
 *    times are shifted with it so cooldowns and the steady-beep cutoff do not stall for the jump.
 */
class AlertPolicy(
    private val encounterGapMs: Long = 60_000L,
    private val minRepeatMs: Long = 10_000L,
    private val steadyBeepCutoffMs: Long = 30_000L,
    private val passingTransitionMinMs: Long = 4_000L,
    private val maxTracked: Int = 256,
    private val aircraftCooldownMs: Long = 60_000L,
    private val wifiLostSilenceMs: Long = 45_000L,
    private val bleLostSilenceMs: Long = 15_000L
) {
    private class Encounter(
        var lastSeenMs: Long,
        var lastOnRouteMs: Long = 0L,
        var onsetStreak: Int = 0,
        var announcedAtMs: Long = 0L,
        var announcedBars: Int = 0,
        var announcedTrend: ApproachTrend = ApproachTrend.STEADY,
        var announcedConfidence: ConfidenceLevel = ConfidenceLevel.LOW,
        var announcedDirection: RelativeDirection = RelativeDirection.UNKNOWN,
        var passingTransitionAnnounced: Boolean = false,
        var announced: Boolean = false,
        var maxBars: Int = 0,
        var lastEscalationMs: Long,
        var lastThreat: DetectedThreat? = null,
        var lostAnnounced: Boolean = false,
        var announcedOrbiting: Boolean = false,
        var announcedDistanceM: Double? = null,
        /** At least one announcement was spoken rather than only chirped. */
        var voiced: Boolean = false
    )

    private val encounters = LinkedHashMap<String, Encounter>()
    private var lastNowMs = Long.MIN_VALUE

    /** Updates encounter state; returns true if the threat should be (re-)announced now. */
    @Synchronized
    fun shouldAnnounce(threat: DetectedThreat, nowMs: Long): Boolean {
        followClock(nowMs)
        if (isRouteSuppressed(threat)) {
            // Keep existing encounters alive while suppressed so repeated blips >60 s apart do not
            // restart a brand-new encounter, and clear any unconfirmed onset streak.
            encounters[threat.id]?.let { e ->
                e.lastSeenMs = nowMs
                e.onsetStreak = 0
            }
            return false
        }
        val prevOnRouteMs = encounters[threat.id]?.lastOnRouteMs ?: 0L
        val e = touch(threat, nowMs)
        e.lastOnRouteMs = nowMs
        if (!e.announced) {
            if (threat.category == ThreatCategory.CROWD_POLICE && !isCrowdFastPath(threat)) {
                e.onsetStreak = if (e.onsetStreak > 0 && nowMs - prevOnRouteMs <= CROWD_ONSET_MAX_GAP_MS) {
                    e.onsetStreak + 1
                } else {
                    1
                }
                return e.onsetStreak >= CROWD_ONSET_TICKS_REQUIRED
            }
            return true
        }
        if (threat.category == ThreatCategory.POLICE_AIRCRAFT) return shouldReannounceAircraft(threat, e, nowMs)

        if (isPatrolCategory(threat.category) &&
            rank(threat.confidence) >= rank(ConfidenceLevel.MEDIUM) &&
            threat.passed &&
            !e.passingTransitionAnnounced &&
            nowMs - e.announcedAtMs >= passingTransitionMinMs
        ) {
            return true
        }

        val isHighPatrol = threat.confidence == ConfidenceLevel.HIGH &&
            (threat.category == ThreatCategory.MOBILE_PATROL_BLE ||
                threat.category == ThreatCategory.MOBILE_PATROL_ROUTER)
        val wasAhead = e.announcedDirection == RelativeDirection.AHEAD ||
            e.announcedDirection == RelativeDirection.AHEAD_LEFT ||
            e.announcedDirection == RelativeDirection.AHEAD_RIGHT
        if (isHighPatrol &&
            !e.passingTransitionAnnounced &&
            wasAhead &&
            threat.direction.relative == RelativeDirection.BESIDE &&
            nowMs - e.announcedAtMs >= passingTransitionMinMs
        ) {
            return true
        }

        // Chirped but never spoken (it was faint): speak as soon as it qualifies, not after the
        // 10 s repeat gap. Field (Dec 21, Auburn): a Cradlepoint R980 chirped at -88, reached -83
        // 7 s later and could only be spoken ~11 s in, as the car was already alongside.
        if (!e.voiced && voiceAllowed(threat) && nowMs - e.announcedAtMs >= UNVOICED_UPGRADE_MIN_MS) return true
        if (nowMs - e.announcedAtMs < minRepeatMs) return false
        val escalatedBars = threat.signalBars >= e.announcedBars + 2
        val becameApproaching = threat.trend == ApproachTrend.APPROACHING &&
            e.announcedTrend != ApproachTrend.APPROACHING
        val confidenceUp = rank(threat.confidence) > rank(e.announcedConfidence)
        return escalatedBars || becameApproaching || confidenceUp
    }

    @Synchronized
    fun markAnnounced(threat: DetectedThreat, nowMs: Long) {
        followClock(nowMs)
        val e = touch(threat, nowMs)
        val wasAhead = e.announced && (
            e.announcedDirection == RelativeDirection.AHEAD ||
                e.announcedDirection == RelativeDirection.AHEAD_LEFT ||
                e.announcedDirection == RelativeDirection.AHEAD_RIGHT
            )
        if ((wasAhead && threat.direction.relative == RelativeDirection.BESIDE) || threat.passed) {
            e.passingTransitionAnnounced = true
        }
        e.lastThreat = threat
        // Peak values: a re-announcement made while the signal had dipped must not lower the bar
        // for the next one, or flickering bars / trend re-announce the same unit every 10 s.
        e.announcedBars = if (e.announced) maxOf(e.announcedBars, threat.signalBars) else threat.signalBars
        e.announcedConfidence = if (e.announced && rank(e.announcedConfidence) > rank(threat.confidence)) {
            e.announcedConfidence
        } else {
            threat.confidence
        }
        if (voiceAllowed(threat)) e.voiced = true
        e.announced = true
        e.announcedAtMs = nowMs
        e.announcedTrend = threat.trend
        e.announcedDirection = threat.direction.relative
        e.announcedOrbiting = threat.isOrbiting
        e.announcedDistanceM = threat.distanceMeters
        e.lastEscalationMs = nowMs
    }

    private fun shouldReannounceAircraft(threat: DetectedThreat, e: Encounter, nowMs: Long): Boolean {
        val sinceLast = nowMs - e.announcedAtMs
        val dist = threat.distanceMeters
        val becameOrbiting = threat.isOrbiting && !e.announcedOrbiting
        val cameInside3Mi = dist != null && dist <= AIRCRAFT_CLOSE_M &&
            (e.announcedDistanceM ?: Double.MAX_VALUE) > AIRCRAFT_CLOSE_M
        if (becameOrbiting || cameInside3Mi) return sinceLast >= minRepeatMs
        if (sinceLast < aircraftCooldownMs) return false
        val confidenceUp = rank(threat.confidence) > rank(e.announcedConfidence)
        val muchCloser = dist != null && e.announcedDistanceM != null &&
            e.announcedDistanceM!! - dist >= AIRCRAFT_REANNOUNCE_CLOSER_M
        return confidenceUp || muchCloser
    }

    @Synchronized
    fun beepsAllowed(threat: DetectedThreat, nowMs: Long): Boolean {
        if (isRouteSuppressed(threat)) return false
        if (threat.direction.relative == RelativeDirection.BEHIND || threat.passed) return false
        // A faint, steady router gets one soft chirp, not a Geiger train after it.
        if (!voiceAllowed(threat)) return false
        followClock(nowMs)
        // A distant aircraft gets one chime and a callout, never a Geiger train.
        if (threat.category == ThreatCategory.POLICE_AIRCRAFT &&
            (threat.distanceMeters ?: Double.MAX_VALUE) > AIRCRAFT_BEEP_MAX_M
        ) return false
        // A crowd report is a fixed pin: one chime and callout, then beeps only on the final
        // approach. Before, an APPROACHING report beeped for the whole drive in from 3 mi.
        if (threat.category == ThreatCategory.CROWD_POLICE &&
            (threat.trend != ApproachTrend.APPROACHING ||
                (threat.distanceMeters ?: Double.MAX_VALUE) > CROWD_BEEP_MAX_M)
        ) return false
        val e = touch(threat, nowMs)
        if (threat.category == ThreatCategory.CROWD_POLICE &&
            !e.announced &&
            !isCrowdFastPath(threat) &&
            e.onsetStreak < CROWD_ONSET_TICKS_REQUIRED
        ) {
            return false
        }
        if (threat.trend == ApproachTrend.APPROACHING) return true
        return nowMs - e.lastEscalationMs <= steadyBeepCutoffMs
    }

    /**
     * Announced live-RF patrol tracks (BLE / Wi-Fi) that are no longer in [activeIds] and have now
     * been silent long enough (radio silence = time off the list + how long it was already silent
     * when last listed). Each is returned once; the caller plays one "signal lost" cue.
     */
    @Synchronized
    fun takeLost(activeIds: Set<String>, nowMs: Long): List<DetectedThreat> {
        followClock(nowMs)
        val out = mutableListOf<DetectedThreat>()
        for ((id, e) in encounters) {
            if (id in activeIds) {
                // Still listed (maybe not the top threat, so shouldAnnounce never touched it).
                if (!e.lostAnnounced) e.lastSeenMs = nowMs
                continue
            }
            if (!e.announced || e.lostAnnounced) continue
            val t = e.lastThreat ?: continue
            if (t.source != SignalSource.BLE && t.source != SignalSource.WIFI) continue
            if (!isPatrolCategory(t.category) && t.category != ThreatCategory.CUSTOM) continue
            val offListMs = nowMs - e.lastSeenMs
            if (offListMs > encounterGapMs) {
                e.lostAnnounced = true // long gone: the encounter ended quietly
                continue
            }
            val silenceMs = offListMs + t.silentForMs
            val needMs = if (t.source == SignalSource.WIFI) wifiLostSilenceMs else bleLostSilenceMs
            if (silenceMs < needMs) continue
            e.lostAnnounced = true
            // A faint router that only ever chirped was never spoken: no spoken "signal lost" for it.
            if (e.voiced) out += t
        }
        return out
    }

    /**
     * Ends [threatId]'s encounter without a "signal lost" cue: the driver muted it, locked it out
     * or marked it "not police". If it alerts again later it is a new encounter.
     */
    @Synchronized
    fun forget(threatId: String) {
        encounters.remove(threatId)
    }

    @Synchronized
    fun clear() {
        encounters.clear()
        lastNowMs = Long.MIN_VALUE
    }

    companion object {
        /** 3 miles: inside this a police aircraft may re-announce early and Geiger beeps are allowed. */
        const val AIRCRAFT_CLOSE_M = 4_828.0
        const val AIRCRAFT_BEEP_MAX_M = 4_800.0
        /** After the cooldown, an aircraft is re-announced if it came a mile closer (or confidence rose). */
        const val AIRCRAFT_REANNOUNCE_CLOSER_M = 1_609.0
        /** An aircraft that returns within this long continues the same encounter. */
        const val AIRCRAFT_ENCOUNTER_GAP_MS = 15 * 60_000L

        /** A wall-clock step back larger than this is treated as a clock correction. */
        const val CLOCK_STEP_BACK_TOLERANCE_MS = 5_000L

        /** A MEDIUM router-only Wi-Fi hit is voiced only at or above this level (or approaching). */
        const val ROUTER_VOICE_MIN_RSSI = -85.0

        /**
         * Whether the announcement is spoken, or only gets a soft chirp. A MEDIUM router seen only
         * by Wi-Fi is faint and steady most of the time (parked fleet vans, buses two lanes over):
         * it speaks at [ROUTER_VOICE_MIN_RSSI] or stronger, or when approaching.
         */
        fun voiceAllowed(threat: DetectedThreat): Boolean {
            if (threat.category != ThreatCategory.MOBILE_PATROL_ROUTER ||
                threat.confidence != ConfidenceLevel.MEDIUM ||
                threat.source != SignalSource.WIFI
            ) return true
            return threat.smoothedRssi >= ROUTER_VOICE_MIN_RSSI || threat.trend == ApproachTrend.APPROACHING ||
                isVehicleRouterFactoryName(threat.observedName)
        }

        /**
         * Factory SSID of a Cradlepoint vehicle router ("R980-9f5", "IBR900-bfd"): built for patrol
         * cars and ambulances, so it is spoken on first contact even when faint (an oncoming car is
         * only in range for seconds). Branch/office models are not listed.
         */
        private val VEHICLE_ROUTER_NAME =
            Regex("^(R5\\d\\d|R9\\d\\d|R19\\d\\d|IBR9\\d\\d|IBR11[05]0|IBR1700)[A-Z]?[-_][0-9A-Fa-f]{3,4}$")

        fun isVehicleRouterFactoryName(name: String?): Boolean =
            name != null && VEHICLE_ROUTER_NAME.matches(name.trim())

        /** A chirped-only track is spoken this soon after its chirp once it qualifies. */
        const val UNVOICED_UPGRADE_MIN_MS = 1_500L

        /** Interrupts current speech: only a HIGH-confidence patrol unit. */
        fun isPriorityCallout(threat: DetectedThreat): Boolean =
            threat.confidence == ConfidenceLevel.HIGH &&
                (threat.category == ThreatCategory.MOBILE_PATROL_BLE ||
                    threat.category == ThreatCategory.MOBILE_PATROL_ROUTER)

        /** Consecutive 1 s ON_ROUTE ticks required before voicing a non-fast-path crowd report. */
        const val CROWD_ONSET_TICKS_REQUIRED = 3
        /** Crowd reports beep (Geiger) only on the final approach, inside this distance. */
        const val CROWD_BEEP_MAX_M = 800.0
        /** A crowd report stays one encounter until unseen this long (it never moves). */
        const val CROWD_ENCOUNTER_GAP_MS = 15 * 60_000L
        /** Max gap between consecutive ON_ROUTE ticks before the onset streak resets. */
        const val CROWD_ONSET_MAX_GAP_MS = 2_500L

        /** High-confidence crowd reports directly ahead skip onset debounce for instant callout. */
        fun isCrowdFastPath(threat: DetectedThreat): Boolean =
            threat.routeRelevance == RouteRelevance.ON_ROUTE &&
                threat.direction.relative == RelativeDirection.AHEAD &&
                threat.confidence == ConfidenceLevel.HIGH

        /** Crowd reports off the car's road / direction never speak or beep (shown dimmed only). */
        fun isRouteSuppressed(threat: DetectedThreat): Boolean =
            threat.routeRelevance == RouteRelevance.OFF_ROUTE_MUTED
    }

    /**
     * Shifts every stored time when the wall clock steps back by more than a few seconds, so a
     * cooldown is not stretched (and a steady-beep cutoff not postponed) by the size of the jump.
     * Small steps back are normal: callers on different threads sample the clock at different times.
     */
    private fun followClock(nowMs: Long) {
        val last = lastNowMs
        lastNowMs = nowMs
        if (last == Long.MIN_VALUE || nowMs >= last - CLOCK_STEP_BACK_TOLERANCE_MS) return
        val shift = nowMs - last
        for (e in encounters.values) {
            e.lastSeenMs += shift
            if (e.lastOnRouteMs != 0L) e.lastOnRouteMs += shift
            if (e.announced) e.announcedAtMs += shift
            e.lastEscalationMs += shift
        }
    }

    private fun isPatrolCategory(category: ThreatCategory): Boolean =
        category == ThreatCategory.MOBILE_PATROL_BLE || category == ThreatCategory.MOBILE_PATROL_ROUTER

    private fun touch(threat: DetectedThreat, nowMs: Long): Encounter {
        val existing = encounters[threat.id]
        // A crowd report does not move: once announced it stays one encounter for a long while,
        // so parking near it (or leaving it off-route for a minute) never re-voices it as new.
        // A police aircraft drops off the feed, or over the edge of the search radius, for a minute
        // at a time. Field (Dec 23): two planes came back after 62 s, 77 s and 623 s and were each
        // announced as new.
        val gapMs = when (threat.category) {
            ThreatCategory.CROWD_POLICE -> maxOf(encounterGapMs, CROWD_ENCOUNTER_GAP_MS)
            ThreatCategory.POLICE_AIRCRAFT -> maxOf(encounterGapMs, AIRCRAFT_ENCOUNTER_GAP_MS)
            else -> encounterGapMs
        }
        // After "signal lost" a re-acquired track is a new encounter and is announced again.
        val e = if (existing == null || existing.lostAnnounced || nowMs - existing.lastSeenMs > gapMs) {
            Encounter(lastSeenMs = nowMs, maxBars = threat.signalBars, lastEscalationMs = nowMs).also {
                encounters.remove(threat.id)
                encounters[threat.id] = it
            }
        } else {
            existing
        }
        e.lastSeenMs = nowMs
        if (e.announced) e.lastThreat = threat
        if (threat.signalBars > e.maxBars) {
            e.maxBars = threat.signalBars
            e.lastEscalationMs = nowMs
        }
        if (threat.trend == ApproachTrend.APPROACHING) e.lastEscalationMs = nowMs
        prune(nowMs)
        return e
    }

    private fun prune(nowMs: Long) {
        if (encounters.size <= maxTracked) return
        val it = encounters.entries.iterator()
        while (it.hasNext() && encounters.size > maxTracked / 2) {
            if (nowMs - it.next().value.lastSeenMs > encounterGapMs) it.remove()
        }
        while (encounters.size > maxTracked) {
            encounters.remove(encounters.keys.first())
        }
    }

    private fun rank(level: ConfidenceLevel): Int = when (level) {
        ConfidenceLevel.HIGH -> 3
        ConfidenceLevel.MEDIUM -> 2
        ConfidenceLevel.LOW -> 1
    }
}
