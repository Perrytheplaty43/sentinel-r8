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
    fun idleForFollowsTheSameClock() {
        val t = IdleTimer()
        assertFalse(t.idleFor(5, 0))
        t.onTick(0f, true, 30, 0)
        assertFalse(t.idleFor(5, 4 * min))
        assertTrue(t.idleFor(5, 5 * min))
        assertFalse("0 = never", t.idleFor(0, 60 * min))
        t.onTick(40f, true, 30, 6 * min)
        assertFalse(t.idleFor(5, 7 * min))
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
