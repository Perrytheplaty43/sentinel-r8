package com.sentinelr8.data

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class LockoutSuggesterTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400_000L

    private fun sighting(mac: String, t: Long, lat: Double = 37.0, speed: Float = 0f) = SightingRecord(
        macOrId = mac, label = "Cradlepoint", vendor = "Cradlepoint", category = ThreatCategory.MOBILE_PATROL_ROUTER,
        confidence = ConfidenceLevel.MEDIUM, source = SignalSource.WIFI, peakRssi = -60,
        latitude = lat, longitude = -122.0, speedMph = speed, timestampMs = t
    )

    @Test
    fun suggestsDevicesSeenStoppedAtTheSameSpotOnThreeDays() {
        val home = (0 until 3).map { sighting("00:30:44:00:00:01", it * day + 3_600_000L, lat = 37.0 + it * 0.0002) }
        val passing = (0 until 5).map { sighting("00:30:44:00:00:02", it * day, speed = 60f) }
        val twoDays = (0 until 2).map { sighting("00:30:44:00:00:03", it * day) }
        val s = LockoutSuggester.suggest(home + passing + twoDays, emptyList(), radiusMeters = 150.0, timeZone = utc)
        assertEquals(listOf("00:30:44:00:00:01"), s.map { it.macOrId })
        assertEquals(3, s.single().distinctDays)
    }

    @Test
    fun onlyBleAndWifiRadiosAreSuggested() {
        val crowd = (0 until 4).map { sighting("CROWD:1", it * day).copy(source = SignalSource.CROWD) }
        val aircraft = (0 until 4).map { sighting("A1B2C3", it * day).copy(source = SignalSource.ADSB) }
        val ble = (0 until 4).map { sighting("00:25:DF:00:00:01", it * day).copy(source = SignalSource.BLE) }
        val s = LockoutSuggester.suggest(crowd + aircraft + ble, emptyList(), 150.0, timeZone = utc)
        assertEquals(listOf("00:25:DF:00:00:01"), s.map { it.macOrId })
        assertEquals(4, s.single().sightingCount)
    }

    @Test
    fun separateSpotsOfOneDeviceAreSeparateClustersWithTheirOwnCentroids() {
        val home = (0 until 3).map { sighting("00:30:44:00:00:01", it * day, lat = 37.0) }
        val work = (0 until 3).map { sighting("00:30:44:00:00:01", it * day + 7_200_000L, lat = 37.1) }
        val s = LockoutSuggester.suggest(home + work, emptyList(), 150.0, timeZone = utc)
        val lats = s.map { it.latitude }.sorted()
        assertEquals(2, lats.size)
        assertEquals(37.0, lats[0], 1e-9)
        assertEquals(37.1, lats[1], 1e-9)
        assertTrue(s.all { it.sightingCount == 3 && it.distinctDays == 3 })
    }

    @Test
    fun skipsWhatIsAlreadyLockedOut() {
        val home = (0 until 4).map { sighting("00:30:44:00:00:01", it * day) }
        val lock = LockoutEntry(macOrId = "00:30:44:00:00:01", label = "x", latitude = 37.0, longitude = -122.0, radiusMeters = 150.0)
        assertTrue(LockoutSuggester.suggest(home, listOf(lock), 150.0, timeZone = utc).isEmpty())
    }
}
