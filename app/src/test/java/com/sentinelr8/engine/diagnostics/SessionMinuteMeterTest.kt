package com.sentinelr8.engine.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionMinuteMeterTest {
    @Test
    fun emitsOneDeltaRowPerMinute() {
        val m = SessionMinuteMeter()
        assertNull(m.tick(0L, SessionMinuteMeter.Totals(100, 10, 1, 0)))
        assertNull(m.tick(30_000L, SessionMinuteMeter.Totals(400, 14, 2, 0)))
        val row = m.tick(60_000L, SessionMinuteMeter.Totals(1_100, 22, 4, 1))!!
        assertEquals(0L, row.startMs)
        assertEquals(SessionMinuteMeter.Totals(1_000, 12, 3, 1), row.delta)
        assertNull(m.tick(61_000L, SessionMinuteMeter.Totals(1_200, 22, 4, 1)))
    }

    @Test
    fun aRestartedCounterCountsFromZero() {
        val m = SessionMinuteMeter()
        m.tick(0L, SessionMinuteMeter.Totals(5_000, 50, 0, 0))
        val row = m.tick(60_000L, SessionMinuteMeter.Totals(300, 3, 0, 0))!!
        assertEquals(300L, row.delta.blePackets)
        assertEquals(3L, row.delta.wifiScans)
    }
}
