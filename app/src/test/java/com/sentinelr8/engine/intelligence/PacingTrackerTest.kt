package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.SignalSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PacingTrackerTest {

    /** Feeds one BLE sample every [stepMs] for [durationMs] at [mph]. */
    private fun PacingTracker.drive(fromMs: Long, durationMs: Long, mph: Float, stepMs: Long = 2_000L, gps: Boolean = true): Long {
        var t = fromMs
        while (t <= fromMs + durationMs) {
            onSample(t, mph, gps)
            t += stepMs
        }
        return t - stepMs
    }

    @Test
    fun aUnitHeardForTwoMinutesAtSixtyIsPacing() {
        val p = PacingTracker(SignalSource.BLE)
        assertNull(p.pacingForMs(0L))
        val end = p.drive(0L, 120_000L, 60f)
        assertEquals(120_000L, p.pacingForMs(end))
    }

    @Test
    fun notBeforeNinetySecondsOrThreeQuartersOfAMile() {
        val p = PacingTracker(SignalSource.BLE)
        assertNull("60 s at 70 mph is far enough but too short", p.pacingForMs(p.drive(0L, 60_000L, 70f)))
        val q = PacingTracker(SignalSource.BLE)
        // 3 minutes at 10 mph is only ~800 m: a parked unit at a slow crawl past it is not pacing.
        assertNull(q.pacingForMs(q.drive(0L, 180_000L, 10f)))
    }

    @Test
    fun withoutGpsTheDistanceDoesNotCount() {
        val p = PacingTracker(SignalSource.BLE)
        assertNull(p.pacingForMs(p.drive(0L, 180_000L, 60f, gps = false)))
    }

    @Test
    fun aLongGapStartsOverAndSilenceEndsIt() {
        val p = PacingTracker(SignalSource.BLE)
        val end = p.drive(0L, 120_000L, 60f)
        assertNull("Not heard for 30 s", p.pacingForMs(end + 30_000L))
        p.onSample(end + 30_000L, 60f, true)
        assertNull("New run after the gap", p.pacingForMs(end + 30_000L))
    }

    @Test
    fun wifiToleratesThrottledScans() {
        val p = PacingTracker(SignalSource.WIFI)
        val end = p.drive(0L, 150_000L, 55f, stepMs = 30_000L)
        assertNotNull(p.pacingForMs(end))
        p.reset()
        assertNull(p.pacingForMs(end))
    }
}
