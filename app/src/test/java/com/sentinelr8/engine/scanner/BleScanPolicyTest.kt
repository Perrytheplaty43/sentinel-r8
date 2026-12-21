package com.sentinelr8.engine.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class BleScanPolicyTest {

    @Test
    fun startLimiterAllowsFourStartsPer30SecondsAndNamesTheWait() {
        val limiter = ScanStartLimiter()
        for (t in listOf(0L, 1_000L, 2_000L, 3_000L)) {
            assertEquals(0L, limiter.deferralMs(t))
            limiter.record(t)
        }
        // The 5th start inside the window waits until the oldest leaves it (plus a margin).
        val wait = limiter.deferralMs(10_000L)
        assertEquals(30_000L - 10_000L + 250L, wait)
        assertEquals(0L, limiter.deferralMs(10_000L + wait))
    }

    @Test
    fun aSilentSessionIsRestartedOnlyWhereTrafficIsExpected() {
        val quietFor = BleThreatScanner.STALL_RESTART_MS
        // Screen on, unfiltered: a car always hears something.
        assertTrue(BleThreatScanner.isStalled(quietFor, 0L, screenOn = true, filtered = false, sdkInt = 34))
        assertFalse(BleThreatScanner.isStalled(quietFor - 1, 0L, screenOn = true, filtered = false, sdkInt = 34))
        // Screen off without filters: Android pauses the scan, silence is expected.
        assertFalse(BleThreatScanner.isStalled(quietFor, 0L, screenOn = false, filtered = false, sdkInt = 34))
        // Screen-off catch-all filters (13+) pass nearly everything; older rule filters may stay quiet.
        assertTrue(BleThreatScanner.isStalled(quietFor, 0L, screenOn = false, filtered = true, sdkInt = 33))
        assertFalse(BleThreatScanner.isStalled(quietFor, 0L, screenOn = false, filtered = true, sdkInt = 32))
    }

    @Test
    fun only16BitSigUuidsAreCoveredByTheCatchAllFilters() {
        assertTrue(BleThreatScanner.isBase16BitUuid(UUID.fromString("0000FE6B-0000-1000-8000-00805F9B34FB")))
        assertFalse(BleThreatScanner.isBase16BitUuid(UUID.fromString("12345678-0000-1000-8000-00805F9B34FB")))
        assertFalse(BleThreatScanner.isBase16BitUuid(UUID.fromString("E8CCBB38-9532-46A8-9FE5-1814DF172E6F")))
    }
}
