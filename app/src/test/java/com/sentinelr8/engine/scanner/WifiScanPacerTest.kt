package com.sentinelr8.engine.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    /** Wi-Fi switched off refuses every scan too, but no developer setting fixes that. */
    @Test
    fun wifiSwitchedOffIsNotThrottling() {
        val p = WifiScanPacer()
        assertEquals(WifiScanPacer.SCANNING_OFF_RECHECK_MS, p.onScanningOff())
        assertFalse(p.throttled)
        p.onScanRequested(accepted = false, nowMs = 0L)
        assertTrue(p.throttled)
        p.onScanningOff()
        assertFalse(p.throttled)
        assertEquals("fast again once Wi-Fi is back", 3_000L, p.onScanRequested(accepted = true, nowMs = 10_000L))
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
    fun hiddenSsidFormsAreNull() {
        assertNull(WifiThreatScanner.cleanSsid(null))
        assertNull(WifiThreatScanner.cleanSsid(""))
        assertNull(WifiThreatScanner.cleanSsid("   "))
        assertNull("Zeroed SSID bytes are a hidden network", WifiThreatScanner.cleanSsid("\u0000\u0000\u0000\u0000"))
        assertNull(WifiThreatScanner.cleanSsid("<unknown ssid>"))
        assertEquals("IBR900-a1b", WifiThreatScanner.cleanSsid("IBR900-a1b"))
        assertEquals(" Unit 4 ", WifiThreatScanner.cleanSsid(" Unit 4 "))
    }

    @Test
    fun scanResultAgeUsesMicrosecondsSinceBoot() {
        assertEquals(2_000L, WifiThreatScanner.scanResultAgeMs(nowElapsedUs = 10_000_000L, resultTimestampUs = 8_000_000L))
        assertTrue(
            WifiThreatScanner.scanResultAgeMs(100_000_000L, 1_000_000L) > WifiThreatScanner.MAX_SCAN_RESULT_AGE_MS
        )
    }
}
