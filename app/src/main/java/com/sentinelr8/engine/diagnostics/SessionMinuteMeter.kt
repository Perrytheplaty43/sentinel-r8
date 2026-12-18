package com.sentinelr8.engine.diagnostics

/**
 * Turns cumulative counters into per-minute deltas for the session log (pure Kotlin, unit tested).
 *
 * Field review of the Dec 16-17 drives could not answer whether SABRE, ADS-B, the road lookup or
 * screen-off BLE were working at a given moment: the drive log was off and logcat was lost. One
 * compact row per minute answers that without the drive log.
 */
class SessionMinuteMeter(private val periodMs: Long = 60_000L) {

    data class Totals(
        val blePackets: Long = 0,
        val wifiScans: Long = 0,
        val geocodeOk: Int = 0,
        val geocodeFailed: Int = 0
    )

    data class Minute(val startMs: Long, val delta: Totals)

    private var startMs: Long? = null
    private var startTotals = Totals()

    /** Returns the finished minute once [periodMs] has passed since the last one, else null. */
    @Synchronized
    fun tick(nowMs: Long, totals: Totals): Minute? {
        val start = startMs
        if (start == null || nowMs < start) {
            startMs = nowMs
            startTotals = totals
            return null
        }
        if (nowMs - start < periodMs) return null
        val delta = Totals(
            blePackets = diff(totals.blePackets, startTotals.blePackets),
            wifiScans = diff(totals.wifiScans, startTotals.wifiScans),
            geocodeOk = diff(totals.geocodeOk.toLong(), startTotals.geocodeOk.toLong()).toInt(),
            geocodeFailed = diff(totals.geocodeFailed.toLong(), startTotals.geocodeFailed.toLong()).toInt()
        )
        startMs = nowMs
        startTotals = totals
        return Minute(start, delta)
    }

    @Synchronized
    fun reset() {
        startMs = null
        startTotals = Totals()
    }

    /** A counter that went backwards was restarted: everything it counts now is new. */
    private fun diff(now: Long, then: Long): Long = if (now >= then) now - then else now
}
