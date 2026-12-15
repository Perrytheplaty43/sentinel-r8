package com.sentinelr8.engine.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiScanPacerTest {

    @Test
    fun scansFastUntilRefusedThenBacksOffAndProbesForRecovery() {
        val p = WifiScanPacer()
        assertEquals(3_000L, p.onScanRequested(accepted = true, nowMs = 0))
        assertFalse(p.throttled)

        assertEquals(30_000L, p.onScanRequested(accepted = false, nowMs = 3_000))
        assertTrue(p.throttled)
        assertEquals(30_000L, p.onScanRequested(accepted = true, nowMs = 33_000))

        // After 10 minutes a quick follow-up scan checks whether throttling was turned off.
        assertEquals(3_000L, p.onScanRequested(accepted = true, nowMs = 603_000))
        assertEquals(3_000L, p.onScanRequested(accepted = true, nowMs = 606_000))
        assertFalse("Back-to-back scans accepted: throttling is off", p.throttled)
    }

    @Test
    fun failedProbeStaysThrottled() {
        val p = WifiScanPacer()
        p.onScanRequested(accepted = false, nowMs = 0)
        p.onScanRequested(accepted = true, nowMs = 600_000)
        assertEquals(30_000L, p.onScanRequested(accepted = false, nowMs = 603_000))
        assertTrue(p.throttled)
    }

    @Test
    fun scanResultAgeUsesMicrosecondsSinceBoot() {
        assertEquals(2_000L, WifiThreatScanner.scanResultAgeMs(nowElapsedUs = 10_000_000L, resultTimestampUs = 8_000_000L))
        assertTrue(
            WifiThreatScanner.scanResultAgeMs(100_000_000L, 1_000_000L) > WifiThreatScanner.MAX_SCAN_RESULT_AGE_MS
        )
    }
}
