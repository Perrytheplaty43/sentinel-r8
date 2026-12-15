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
}
