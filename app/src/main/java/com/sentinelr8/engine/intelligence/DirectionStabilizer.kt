package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.RelativeDirection

/**
 * Per-track temporal hysteresis for kinematic RF direction estimates (pure Kotlin, unit tested).
 *
 * [RfDirectionEstimator] is memoryless and runs every fusion evaluation (1-5 Hz). Under 4-6 dB
 * fading a single evaluation can cross a significance threshold by chance; showing that on the HUD
 * (or speaking it) is the "flicker" users perceive. Rules:
 *  - Same class as shown: refresh it (bearing/confidence follow the latest estimate).
 *  - A different class must persist for [confirmMs] across evaluations before it REPLACES a shown
 *    one. Exceptions, adopted immediately: a fast-closing (oncoming) estimate, and a strong
 *    (confidence >= [IMMEDIATE_FROM_BLANK_CONFIDENCE]) estimate when nothing is shown - at 25 m/s a
 *    one-tick confirmation costs 25 m of warning distance.
 *  - UNKNOWN keeps the last confirmed class for a short hold after its last supporting estimate:
 *    ~[HOLD_DISTANCE_M] of travel at the current speed, clamped to [MIN_HOLD_MS]..[holdMs] (a fixed
 *    3 s hold is 75 m at highway speed, i.e. "AHEAD" well after passing the camera).
 *  - A pending challenger of a DIFFERENT class blanks the display (NONE) until it confirms or
 *    disappears: showing nothing for a second beats showing a contradicted arrow.
 */
class DirectionStabilizer(
    private val confirmMs: Long = DEFAULT_CONFIRM_MS,
    private val holdMs: Long = DEFAULT_HOLD_MS
) {
    private var shown: DirectionEstimate = DirectionEstimate.NONE
    private var lastSupportMs: Long = Long.MIN_VALUE
    private var candidate: RelativeDirection = RelativeDirection.UNKNOWN
    private var candidateSinceMs: Long = 0L

    fun update(estimate: DirectionEstimate, nowMs: Long, speedMps: Float = 0f): DirectionEstimate {
        val rel = estimate.relative
        if (rel == RelativeDirection.UNKNOWN) {
            candidate = RelativeDirection.UNKNOWN
            return heldOrNone(nowMs, speedMps)
        }

        if (rel == shown.relative) {
            adopt(estimate, nowMs)
            return shown
        }

        val blank = shown.relative == RelativeDirection.UNKNOWN
        if (estimate.isFastClosing || (blank && estimate.confidence >= IMMEDIATE_FROM_BLANK_CONFIDENCE)) {
            adopt(estimate, nowMs)
            return shown
        }

        if (rel != candidate) {
            candidate = rel
            candidateSinceMs = nowMs
        }
        if (nowMs - candidateSinceMs >= confirmMs) {
            adopt(estimate, nowMs)
            return shown
        }
        // Contradicted: stop asserting the old class, but keep it as the baseline (lastSupportMs is
        // untouched) so a one-off challenger followed by renewed support restores it.
        return DirectionEstimate.NONE
    }

    fun reset() {
        shown = DirectionEstimate.NONE
        lastSupportMs = Long.MIN_VALUE
        candidate = RelativeDirection.UNKNOWN
        candidateSinceMs = 0L
    }

    private fun adopt(estimate: DirectionEstimate, nowMs: Long) {
        shown = estimate
        lastSupportMs = nowMs
        candidate = RelativeDirection.UNKNOWN
    }

    private fun heldOrNone(nowMs: Long, speedMps: Float): DirectionEstimate {
        val hold = if (speedMps > 0.5f) {
            (HOLD_DISTANCE_M / speedMps * 1000.0).toLong().coerceIn(MIN_HOLD_MS, holdMs)
        } else {
            holdMs
        }
        if (shown.relative != RelativeDirection.UNKNOWN && nowMs - lastSupportMs <= hold) {
            return shown
        }
        shown = DirectionEstimate.NONE
        return shown
    }

    companion object {
        const val DEFAULT_CONFIRM_MS = 900L
        const val DEFAULT_HOLD_MS = 3_000L
        const val MIN_HOLD_MS = 1_000L
        const val HOLD_DISTANCE_M = 40.0
        const val IMMEDIATE_FROM_BLANK_CONFIDENCE = 0.6f
    }
}
