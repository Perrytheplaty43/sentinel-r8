package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.SignalSource

/**
 * Pacing detection (optional): a patrol radio that stays in earshot while the car covers more ground
 * than any roadside radio could reach is travelling with the car, ahead or behind.
 *
 * BLE and Wi-Fi reach a few hundred metres at most, so a run of samples with no long gap that spans
 * [MIN_DISTANCE_M] of our own (GPS-fresh) travel and [MIN_DURATION_MS] of time cannot be a parked
 * unit or a fixed router: those fade within seconds at road speed. Signal strength does not matter;
 * a unit slowly gaining from behind is pacing too. Pure Kotlin, unit tested.
 */
class PacingTracker(private val source: SignalSource) {
    private var runStartMs: Long? = null
    private var lastTs: Long? = null
    private var travelledM = 0.0

    /** One sample of this radio, with our speed and whether GPS backs it. */
    fun onSample(tsMs: Long, speedMph: Float, gpsFresh: Boolean) {
        val last = lastTs
        when {
            last == null || tsMs - last > maxGapMs(source) -> {
                runStartMs = tsMs
                travelledM = 0.0
            }
            tsMs > last -> if (gpsFresh && speedMph.isFinite() && speedMph > 0f) {
                travelledM += speedMph * MPH_TO_MPS * (tsMs - last) / 1_000.0
            }
        }
        if (last == null || tsMs > last) lastTs = tsMs
    }

    /** How long it has been pacing, or null: not (yet) pacing, or not heard recently. */
    fun pacingForMs(nowMs: Long): Long? {
        val start = runStartMs ?: return null
        val last = lastTs ?: return null
        if (nowMs - last > maxGapMs(source)) return null
        if (travelledM < MIN_DISTANCE_M || last - start < MIN_DURATION_MS) return null
        return (nowMs - start).coerceAtLeast(0L)
    }

    /** A detected pass ends it: what passed is no longer with us. */
    fun reset() {
        runStartMs = null
        lastTs = null
        travelledM = 0.0
    }

    companion object {
        /** 0.75 mi: far beyond BLE / Wi-Fi reach from the roadside. */
        const val MIN_DISTANCE_M = 1_200.0
        const val MIN_DURATION_MS = 90_000L
        private const val MPH_TO_MPS = 0.44704

        /** Wi-Fi scans may be throttled to one every 30 s; BLE advertises several times a second. */
        fun maxGapMs(source: SignalSource): Long = if (source == SignalSource.WIFI) 70_000L else 20_000L
    }
}
