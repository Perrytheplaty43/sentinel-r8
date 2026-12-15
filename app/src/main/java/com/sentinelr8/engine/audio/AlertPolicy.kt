package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.ThreatCategory

/**
 * Encounter-based alert policy (pure Kotlin, unit tested).
 *
 *  - A threat is announced once per encounter.
 *  - It is announced again only on escalation: +2 bars over the last announcement, a change to
 *    APPROACHING, or a confidence increase; never more often than [minRepeatMs].
 *  - An encounter ends after the threat has been absent for [encounterGapMs].
 *  - Geiger beeps run while the signal is escalating or approaching and stop once it has been
 *    steady for [steadyBeepCutoffMs], so a camera at a red light does not beep forever.
 */
class AlertPolicy(
    private val encounterGapMs: Long = 60_000L,
    private val minRepeatMs: Long = 10_000L,
    private val steadyBeepCutoffMs: Long = 30_000L,
    private val passingTransitionMinMs: Long = 4_000L,
    private val maxTracked: Int = 256
) {
    private class Encounter(
        var lastSeenMs: Long,
        var announcedAtMs: Long = 0L,
        var announcedBars: Int = 0,
        var announcedTrend: ApproachTrend = ApproachTrend.STEADY,
        var announcedConfidence: ConfidenceLevel = ConfidenceLevel.LOW,
        var announcedDirection: RelativeDirection = RelativeDirection.UNKNOWN,
        var passingTransitionAnnounced: Boolean = false,
        var announced: Boolean = false,
        var maxBars: Int = 0,
        var lastEscalationMs: Long
    )

    private val encounters = LinkedHashMap<String, Encounter>()

    /** Updates encounter state; returns true if the threat should be (re-)announced now. */
    @Synchronized
    fun shouldAnnounce(threat: DetectedThreat, nowMs: Long): Boolean {
        val e = touch(threat, nowMs)
        if (!e.announced) return true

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

        if (nowMs - e.announcedAtMs < minRepeatMs) return false
        val escalatedBars = threat.signalBars >= e.announcedBars + 2
        val becameApproaching = threat.trend == ApproachTrend.APPROACHING &&
            e.announcedTrend != ApproachTrend.APPROACHING
        val confidenceUp = rank(threat.confidence) > rank(e.announcedConfidence)
        return escalatedBars || becameApproaching || confidenceUp
    }

    @Synchronized
    fun markAnnounced(threat: DetectedThreat, nowMs: Long) {
        val e = touch(threat, nowMs)
        val wasAhead = e.announced && (
            e.announcedDirection == RelativeDirection.AHEAD ||
                e.announcedDirection == RelativeDirection.AHEAD_LEFT ||
                e.announcedDirection == RelativeDirection.AHEAD_RIGHT
            )
        if (wasAhead && threat.direction.relative == RelativeDirection.BESIDE) {
            e.passingTransitionAnnounced = true
        }
        e.announced = true
        e.announcedAtMs = nowMs
        e.announcedBars = threat.signalBars
        e.announcedTrend = threat.trend
        e.announcedConfidence = threat.confidence
        e.announcedDirection = threat.direction.relative
        e.lastEscalationMs = nowMs
    }

    @Synchronized
    fun beepsAllowed(threat: DetectedThreat, nowMs: Long): Boolean {
        if (threat.direction.relative == RelativeDirection.BEHIND) return false
        val e = touch(threat, nowMs)
        if (threat.trend == ApproachTrend.APPROACHING) return true
        return nowMs - e.lastEscalationMs <= steadyBeepCutoffMs
    }

    @Synchronized
    fun clear() = encounters.clear()

    private fun touch(threat: DetectedThreat, nowMs: Long): Encounter {
        val existing = encounters[threat.id]
        val e = if (existing == null || nowMs - existing.lastSeenMs > encounterGapMs) {
            Encounter(lastSeenMs = nowMs, maxBars = threat.signalBars, lastEscalationMs = nowMs).also {
                encounters.remove(threat.id)
                encounters[threat.id] = it
            }
        } else {
            existing
        }
        e.lastSeenMs = nowMs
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
