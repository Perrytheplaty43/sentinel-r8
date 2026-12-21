package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFixMergerTest {

    private fun gps(t: Long, lat: Double = 37.0, speedMps: Float? = 20f, bearing: Float? = 90f, acc: Float = 5f) =
        RawFix("gps", lat, -122.0, speedMps, bearing, acc, elapsedMs = t, wallMs = 1_000_000L + t)

    private fun network(t: Long) =
        RawFix("network", 37.01, -122.01, null, null, 40f, elapsedMs = t, wallMs = 1_000_000L + t)

    @Test
    fun networkFixIsIgnoredWhileGpsIsFresh() {
        val m = LocationFixMerger()
        assertNotNull(m.accept(gps(1_000)))
        assertNull("Coarse fix must not overwrite a 2 s old GPS fix", m.accept(network(3_000)))
        assertNotNull("GPS lost for >5 s: network fix is better than nothing", m.accept(network(7_000)))
    }

    @Test
    fun speedIsHeldBrieflyWhenAFixHasNoSpeedThenDropsToZero() {
        val m = LocationFixMerger()
        val first = m.accept(gps(1_000, speedMps = 26.8f))!!
        assertEquals(60f, first.speedMph, 0.5f)
        val noSpeed = m.accept(gps(2_000, speedMps = null, acc = 40f))!!
        assertEquals("Held instead of a bogus 0 that would trigger Quiet Ride", 60f, noSpeed.speedMph, 0.5f)
        val later = m.accept(gps(13_000, speedMps = null, acc = 40f))!!
        assertEquals(0f, later.speedMph, 0.01f)
    }

    @Test
    fun speedIsDerivedFromDisplacementForAccurateFixes() {
        val m = LocationFixMerger()
        m.accept(gps(1_000, lat = 37.0, speedMps = null))
        // 0.0001 deg latitude ~= 11.1 m in 1 s ~= 24.9 mph
        val derived = m.accept(gps(2_000, lat = 37.0001, speedMps = null))!!
        assertEquals(24.9f, derived.speedMph, 1f)
    }

    @Test
    fun headingIsOnlyValidWhileMoving() {
        val m = LocationFixMerger()
        val moving = m.accept(gps(1_000, speedMps = 10f, bearing = 270f))!!
        assertTrue(moving.headingValid)
        assertEquals(270f, moving.bearingDegrees, 0.01f)
        val stopped = m.accept(gps(2_000, speedMps = 0.5f, bearing = 12f))!!
        assertFalse("Bearing noise at a standstill is not a heading", stopped.headingValid)
        assertEquals("Last good bearing kept for display", 270f, stopped.bearingDegrees, 0.01f)
    }

    private fun fix(
        provider: String,
        receivedMs: Long,
        fixMs: Long? = receivedMs,
        lat: Double = 37.0,
        speedMps: Float? = 20f,
        acc: Float = 5f
    ) = RawFix(provider, lat, -122.0, speedMps, if (speedMps != null) 90f else null, acc,
        elapsedMs = receivedMs, wallMs = 1_000_000L + receivedMs, fixElapsedMs = fixMs)

    @Test
    fun aLateNetworkFixComputedBeforeTheLastGpsFixIsDropped() {
        val m = LocationFixMerger()
        assertNotNull(m.accept(fix("gps", 10_000)))
        // Arrives 6 s after the last GPS fix (outside the preference window) but was computed
        // before it: it would move the car back in time.
        assertNull(m.accept(fix("network", 16_000, fixMs = 9_000, speedMps = null, acc = 30f)))
        assertNotNull(m.accept(fix("network", 16_500, fixMs = 16_400, speedMps = null, acc = 30f)))
    }

    @Test
    fun aRepeatedOrOlderFixFromTheSameProviderIsDropped() {
        val m = LocationFixMerger()
        assertNotNull(m.accept(fix("gps", 5_000, fixMs = 4_800)))
        assertNull("Same fix delivered twice", m.accept(fix("gps", 5_100, fixMs = 4_800)))
        assertNull("Older fix delivered late", m.accept(fix("gps", 5_200, fixMs = 4_000)))
        assertNotNull(m.accept(fix("gps", 6_000, fixMs = 5_800)))
    }

    @Test
    fun theUpdateCarriesWhenTheFixWasTakenNotWhenItArrived() {
        val m = LocationFixMerger()
        val u = m.accept(fix("gps", 5_000, fixMs = 4_200))!!
        assertEquals(1_000_000L + 4_200, u.timestampMs)
        // A fix time in the future is a broken clock: the receive time is used instead.
        val v = m.accept(fix("gps", 6_000, fixMs = 60_000))!!
        assertEquals(1_000_000L + 6_000, v.timestampMs)
    }

    @Test
    fun aCachedFixOlderThanThePositionGraceIsDropped() {
        val m = LocationFixMerger()
        assertNull(m.accept(fix("network", 600_000, fixMs = 600_000 - GpsFreshness.POSITION_GRACE_MS - 1, speedMps = null)))
        assertNotNull(m.accept(fix("network", 600_000, fixMs = 590_000, speedMps = null)))
    }

    @Test
    fun aLiveFixOlderThanTheSeededLastKnownPositionIsDropped() {
        val m = LocationFixMerger()
        m.noteSeed(50_000)
        assertNull(m.accept(fix("network", 52_000, fixMs = 49_000, speedMps = null)))
        assertNotNull(m.accept(fix("gps", 52_000, fixMs = 51_500)))
    }

    @Test
    fun parkedWifiFixesWanderingInsideTheirAccuracyAreNotSpeed() {
        val m = LocationFixMerger()
        val dLat = 1.0 / 111_195.0
        m.accept(fix("network", 1_000, lat = 37.0, speedMps = null, acc = 20f))
        val jitter = m.accept(fix("network", 3_000, lat = 37.0 + 15 * dLat, speedMps = null, acc = 20f))!!
        assertEquals("15 m of jitter in 2 s is not 17 mph", 0f, jitter.speedMph, 0.01f)
        // Real travel well beyond the error still yields a speed.
        val moving = m.accept(fix("network", 5_000, lat = 37.0 + 75 * dLat, speedMps = null, acc = 20f))!!
        assertEquals(67f, moving.speedMph, 2f)
    }
}
