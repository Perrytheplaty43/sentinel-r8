package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LocationHistoryTest {
    // Synthetic track: due north from (10.0, 20.0) at ~30 m/s, one fix per second.
    private val dLat = 30.0 / 111_195.0

    private fun history(seconds: Int = 60) = LocationHistory().apply {
        for (i in 0..seconds) record(LocationHistory.Fix(1_000_000L + i * 1_000L, 10.0 + i * dLat, 20.0, 67f, 0f, true))
    }

    @Test
    fun anOldWifiResultIsPlacedWhereTheCarWasNotWhereItIsNow() {
        // Field regression: a 40 s old scan result got the current fix, ~1.2 km off at 67 mph.
        val h = history()
        val at = h.positionAt(1_020_500L)!!
        val expected = 10.0 + 20.5 * dLat
        assertEquals(expected, at.lat, 1e-9)
        val errM = GeoMath.distanceMeters(at.lat, at.lng, expected, 20.0)
        assertEquals(0.0, errM, 0.5)
    }

    @Test
    fun outsideTheHistoryThereIsNoAnswer() {
        val h = history()
        assertNull("Before the oldest fix", h.positionAt(900_000L))
        assertNull("Far past the newest fix", h.positionAt(1_070_000L))
        assertNotNull("Just past the newest fix", h.positionAt(1_061_500L))
    }

    @Test
    fun gpsGapsAreNotInterpolatedAcross() {
        val h = LocationHistory(maxGapMs = 10_000L)
        val a = LocationHistory.Fix(0L, 10.0, 20.0, 30f, 0f, true)
        h.record(a)
        h.record(LocationHistory.Fix(30_000L, 10.01, 20.0, 30f, 0f, true))
        assertNull(h.positionAt(15_000L))
        assertSame(a, h.positionAt(0L))
    }

    @Test
    fun oldFixesAreDroppedAndOutOfOrderFixesIgnored() {
        val h = LocationHistory(retentionMs = 10_000L)
        for (i in 0..30) h.record(LocationHistory.Fix(i * 1_000L, 10.0, 20.0, 0f, 0f, false))
        h.record(LocationHistory.Fix(5_000L, 11.0, 20.0, 0f, 0f, false))
        assertNull(h.positionAt(5_000L))
        assertEquals(10.0, h.positionAt(25_000L)!!.lat, 1e-12)
    }
}
