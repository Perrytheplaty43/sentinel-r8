package com.sentinelr8.engine.trip

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripRecorderTest {
    private val dLat = 1.0 / 111_195.0
    private fun p(t: Long, m: Double) = TrackPoint(t * 1000, 10.0 + m * dLat, 20.0, 30f, 0f)

    @Test
    fun keepsAPointEvery50mAndNothingWhileParked() {
        val r = TripRecorder()
        assertNotNull(r.offer(p(0, 0.0)))
        assertNull("20 m in 1 s", r.offer(p(1, 20.0)))
        assertNotNull("55 m", r.offer(p(2, 55.0)))
        // Parked for 5 minutes with GPS jitter of a few meters: nothing.
        (3L..300L).forEach { assertNull(r.offer(p(it, 55.0 + (it % 3)))) }
        assertEquals(2, r.pointCount)
        assertEquals(55.0, r.distanceMeters, 1.0)
    }

    @Test
    fun aGpsJumpIsNotCountedAsDistance() {
        val r = TripRecorder()
        r.offer(p(0, 0.0))
        r.offer(p(1, 5_000.0))
        assertTrue(r.distanceMeters < 1.0)
        r.offer(p(4, 5_100.0))
        assertEquals(100.0, r.distanceMeters, 1.0)
    }

    @Test
    fun summaryCountsUnitsNotRows() {
        fun s(mac: String, cat: ThreatCategory, t: Long) = SightingRecord(
            macOrId = mac, label = "x", vendor = "v", category = cat, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.BLE, peakRssi = -60, latitude = 1.0, longitude = 2.0, speedMph = 30f, timestampMs = t
        )
        val rows = listOf(
            s("00:25:DF:00:00:01", ThreatCategory.MOBILE_PATROL_BLE, 10), s("00:25:DF:00:00:01", ThreatCategory.MOBILE_PATROL_BLE, 20),
            s("00:30:44:00:00:31", ThreatCategory.MOBILE_PATROL_ROUTER, 30), s("B4:1E:52:00:00:01", ThreatCategory.FIXED_ALPR, 40),
            s("00:25:DF:00:00:09", ThreatCategory.MOBILE_PATROL_BLE, 99_999_999)
        )
        val sum = TripSummaries.build(0, 38 * 60_000L, 24 * 1609.344, rows, listOf("KA" to true, "K" to false, "K" to false), 4, 0)
        assertEquals(2, sum.patrolUnits)
        assertEquals(1, sum.alprCameras)
        assertEquals("38 min, 24 mi • 2 patrol units, 1 ALPR camera • R8: 2 K, 1 Ka (1 with patrol) • 4 police reports", sum.text())
    }
}
