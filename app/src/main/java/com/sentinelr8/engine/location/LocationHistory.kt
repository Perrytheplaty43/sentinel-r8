package com.sentinelr8.engine.location

/**
 * The last [retentionMs] of location fixes, for placing an RF observation where the car was when
 * the packet was received rather than where it is now (pure Kotlin, unit tested).
 *
 * Wi-Fi scan results can be up to 45 s old on arrival. Stamping the current fix on them put the
 * peak of a pass hundreds of metres down the road at highway speed (Dec 16-17 field data), which
 * then fed the map, lockouts and the known-site index.
 */
class LocationHistory(
    private val retentionMs: Long = 90_000L,
    /** Two fixes further apart than this are not interpolated between (a GPS gap). */
    private val maxGapMs: Long = 10_000L,
    /** An observation this much newer than the newest fix still gets the newest fix. */
    private val maxExtrapolateMs: Long = 3_000L
) {
    data class Fix(
        val tsMs: Long,
        val lat: Double,
        val lng: Double,
        val speedMph: Float,
        val headingDeg: Float,
        val headingValid: Boolean
    )

    private val fixes = ArrayDeque<Fix>()

    @Synchronized
    fun record(fix: Fix) {
        if (fixes.isNotEmpty() && fix.tsMs <= fixes.last().tsMs) return
        fixes.addLast(fix)
        while (fixes.size > 1 && fix.tsMs - fixes.first().tsMs > retentionMs) fixes.removeFirst()
        // Hard bound whatever the fix rate (a provider pushing many fixes a second).
        while (fixes.size > MAX_FIXES) fixes.removeFirst()
    }

    @Synchronized
    fun clear() = fixes.clear()

    /** Where the car was at [tsMs], or null when the history does not cover that moment. */
    @Synchronized
    fun positionAt(tsMs: Long): Fix? {
        if (fixes.isEmpty()) return null
        val newest = fixes.last()
        if (tsMs >= newest.tsMs) return if (tsMs - newest.tsMs <= maxExtrapolateMs) newest else null
        if (tsMs < fixes.first().tsMs) return null
        // Fixes arrive about once a second: a backwards scan is short.
        var i = fixes.size - 1
        while (i > 0 && fixes[i - 1].tsMs > tsMs) i--
        val a = fixes[i - 1]
        val b = fixes[i]
        if (tsMs == a.tsMs) return a
        if (b.tsMs - a.tsMs > maxGapMs) return null
        val f = (tsMs - a.tsMs).toDouble() / (b.tsMs - a.tsMs).toDouble()
        return Fix(
            tsMs = tsMs,
            lat = a.lat + (b.lat - a.lat) * f,
            lng = a.lng + (b.lng - a.lng) * f,
            speedMph = (a.speedMph + (b.speedMph - a.speedMph) * f).toFloat(),
            headingDeg = if (f < 0.5) a.headingDeg else b.headingDeg,
            headingValid = a.headingValid && b.headingValid
        )
    }

    private companion object {
        /** 90 s at 10 Hz, with room to spare. */
        const val MAX_FIXES = 1_000
    }
}
