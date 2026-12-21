package com.sentinelr8.engine.intelligence

import com.sentinelr8.engine.r8.R8Encounter
import com.sentinelr8.engine.trip.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class R8HotspotIndexTest {
    private val dLat = 1.0 / 111_195.0
    private val day = 86_400_000L
    private fun ka(t: Long, heading: Float = 0f, band: String = "KA", ghz: Double? = 34.7, m: Double = 0.0) =
        R8Encounter(t, t + 5_000, band, ghz, 4, 10.0 + m * dLat, 20.0, heading, 50f, false)

    @Test
    fun threeDrivesTheSameWayMakeAHotspotThatWarnsAhead() {
        val spots = R8HotspotIndex.learn(listOf(ka(0), ka(day, m = 60.0), ka(2 * day, m = -40.0)))
        assertEquals(1, spots.size)
        val h = spots.single()
        assertEquals(3, h.occasions)
        assertTrue(h.warns)
        assertNotNull(R8HotspotIndex.ahead(spots, 10.0 - 500 * dLat, 20.0, 0.0))
        assertNull("Driving the other way", R8HotspotIndex.ahead(spots, 10.0 + 500 * dLat, 20.0, 180.0))
        assertNull("No heading", R8HotspotIndex.ahead(spots, 10.0 - 500 * dLat, 20.0, null))
    }

    @Test
    fun oppositeDirectionsOrOneDriveDoNotCount() {
        assertTrue(R8HotspotIndex.learn(listOf(ka(0), ka(day, heading = 180f), ka(2 * day))).isEmpty())
        assertTrue(R8HotspotIndex.learn(listOf(ka(0), ka(60_000), ka(120_000))).isEmpty())
    }

    @Test
    fun aKSameFrequencyEveryTimeIsADoorOpenerAndNeverWarns() {
        val spots = R8HotspotIndex.learn((0..3).map { ka(it * day, band = "K", ghz = 24.150 + it * 0.002) })
        val h = spots.single()
        assertTrue(h.sameFrequency)
        assertFalse(h.warns)
        assertNull(R8HotspotIndex.ahead(spots, 10.0 - 300 * dLat, 20.0, 0.0))
    }

    @Test
    fun passesCountSeparateDrivesTheSameWay() {
        val h = R8HotspotIndex.learn(listOf(ka(0), ka(day), ka(2 * day))).single()
        val pts = (0..4).flatMap { d -> (0..5).map { TrackPoint(d * day + it * 2_000L, 10.0 + it * 20 * dLat, 20.0, 40f, 0f) } } +
            TrackPoint(9 * day, 10.0, 20.0, 40f, 180f)
        assertEquals(5, R8HotspotIndex.passes(h, pts))
    }
}
