package com.sentinelr8.engine.location

/**
 * How old the last GPS fix may be before the things derived from it stop being trusted (pure
 * Kotlin, unit tested).
 *
 * When fixes stop (tunnel, parking garage, urban canyon) the last speed, heading and position stay
 * in the HUD state. Without an age check they were used as if live: crowd and aircraft distances
 * froze while still looking exact, and ahead / behind verdicts rested on a heading minutes old.
 */
object GpsFreshness {
    /** A fix this recent is live: heading, speed and "passing" logic may use it. */
    const val FRESH_MS = 10_000L

    /** Past this the position itself is not used: lockouts fail open and projections stop. */
    const val POSITION_GRACE_MS = 120_000L

    fun ageMs(fixTimestampMs: Long?, nowMs: Long): Long? =
        fixTimestampMs?.let { (nowMs - it).coerceAtLeast(0L) }

    fun isFresh(fixTimestampMs: Long?, nowMs: Long): Boolean =
        ageMs(fixTimestampMs, nowMs)?.let { it <= FRESH_MS } ?: false

    /** There was a fix, and it is no longer fresh: the HUD says so. False before the first fix. */
    fun isStale(fixTimestampMs: Long?, nowMs: Long): Boolean =
        ageMs(fixTimestampMs, nowMs)?.let { it > FRESH_MS } ?: false

    /** The last position may still be used for distances (within the grace period). */
    fun isPositionUsable(fixTimestampMs: Long?, nowMs: Long): Boolean =
        ageMs(fixTimestampMs, nowMs)?.let { it <= POSITION_GRACE_MS } ?: false

    /** A heading is only as good as the fix it came with. */
    fun isHeadingUsable(headingValid: Boolean, fixTimestampMs: Long?, nowMs: Long): Boolean =
        headingValid && isFresh(fixTimestampMs, nowMs)
}
