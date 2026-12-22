package com.sentinelr8.engine.auto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleTimerTest {
    private val min = 60_000L

    @Test
    fun endsAForgottenSessionEvenWithoutGps() {
        val t = IdleTimer()
        for (m in 0L..29L) assertFalse(t.onTick(0f, gpsFresh = false, minutes = 30, nowMs = m * min))
        assertTrue(t.onTick(0f, gpsFresh = false, minutes = 30, nowMs = 30 * min))
    }

    @Test
    fun drivingRestartsTheClockAndZeroMeansNever() {
        val t = IdleTimer()
        t.onTick(0f, true, 30, 0)
        assertFalse(t.onTick(40f, true, 30, 29 * min))
        assertFalse(t.onTick(0f, true, 30, 58 * min))
        assertTrue(t.onTick(0f, true, 30, 59 * min))
        val never = IdleTimer()
        never.onTick(0f, true, 0, 0)
        assertFalse(never.onTick(0f, true, 0, 1_000 * min))
    }
}
