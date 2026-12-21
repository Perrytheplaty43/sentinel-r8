package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.readiness.StatusSpeech
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatrolSpotLearnerTest {
    private val dLat = 1.0 / 111_195.0
    private val day = 86_400_000L
    private val utc = TimeZone.getTimeZone("UTC")

    private fun axon(mac: String, lat: Double, ts: Long, mph: Float = 40f) = SightingRecord(
        macOrId = mac, label = "Axon", vendor = "Axon", category = ThreatCategory.MOBILE_PATROL_BLE,
        confidence = ConfidenceLevel.HIGH, source = SignalSource.BLE, peakRssi = -60,
        latitude = lat, longitude = 20.0, speedMph = mph, timestampMs = ts
    )

    @Test
    fun policeByTheRoadOnTwoDaysIsAPatrolSpot() {
        val rows = listOf(axon("00:25:DF:00:00:01", 10.0, 10 * 3_600_000L), axon("00:25:DF:00:00:02", 10.0 + 80 * dLat, day + 3_600_000L))
        val spots = PatrolSpotLearner.learn(rows, emptyList(), utc)
        assertEquals(1, spots.size)
        assertEquals(2, spots.single().days)
    }

    @Test
    fun oneDayOrWhileParkedIsNot() {
        assertTrue(PatrolSpotLearner.learn(listOf(axon("a", 10.0, 0L), axon("b", 10.0, 3_600_000L)), emptyList(), utc).isEmpty())
        assertTrue(PatrolSpotLearner.learn(listOf(axon("a", 10.0, 0L, 0f), axon("b", 10.0, day, 0f)), emptyList(), utc).isEmpty())
    }

    @Test
    fun onlySpotsInFrontAreAhead() {
        val spot = PatrolSpot(10.0 + 500 * dLat, 20.0, 3, 0L)
        assertNotNull("500 m due north, heading north", PatrolSpotLearner.ahead(listOf(spot), 10.0, 20.0, 0.0))
        assertNull("Heading south", PatrolSpotLearner.ahead(listOf(spot), 10.0, 20.0, 180.0))
        assertNull("No heading and 500 m away", PatrolSpotLearner.ahead(listOf(spot), 10.0, 20.0, null))
        assertNull("Too far", PatrolSpotLearner.ahead(listOf(spot.copy(latitude = 10.0 + 2_000 * dLat)), 10.0, 20.0, 0.0))
    }

    @Test
    fun saidOncePerSpot() {
        val a = OnceAnnouncer(PatrolSpotPhrase.REARM_MS, expiryMs = 20_000L)
        val spot = PatrolSpot(10.0, 20.0, 2, 0L)
        var said = 0
        val speak: (String) -> StatusSpeech = { said++; StatusSpeech.SPOKEN }
        a.onKey(spot, PatrolSpotPhrase.PHRASE, 0L); a.tick(0L, speak)
        a.onKey(spot, PatrolSpotPhrase.PHRASE, 60_000L); a.tick(60_000L, speak)
        assertEquals(1, said)
        a.onKey(spot, PatrolSpotPhrase.PHRASE, PatrolSpotPhrase.REARM_MS + 1L); a.tick(PatrolSpotPhrase.REARM_MS + 1L, speak)
        assertEquals(2, said)
        // Busy for longer than the expiry: dropped, not said late.
        val b = OnceAnnouncer(60_000L, expiryMs = 20_000L)
        b.onKey("x", "late", 0L)
        b.tick(1_000L) { StatusSpeech.BUSY }
        b.tick(30_000L) { said++; StatusSpeech.SPOKEN }
        assertEquals(2, said)
    }
}
