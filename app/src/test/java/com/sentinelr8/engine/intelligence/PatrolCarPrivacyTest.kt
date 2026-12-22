package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.audio.SentinelAudioEngine
import com.sentinelr8.ui.hud.ThreatDetailText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PatrolCarPrivacyTest {
    private fun threat(id: String, category: ThreatCategory, source: SignalSource = SignalSource.WIFI) = DetectedThreat(
        id = id, macOrId = "00:30:44:12:34:56", displayName = "Unit", vendor = "v", category = category,
        confidence = ConfidenceLevel.HIGH, source = source, rawRssi = -60, smoothedRssi = -60.0, signalBars = 5, trend = ApproachTrend.STEADY,
        firstSeenMs = 0L, lastSeenMs = 1_000L, distanceMeters = 137.0,
        distanceEstimate = DistanceEstimate(137.0, 120.0, 150.0, true, DirectionSource.EXACT_GPS)
    )

    private val router = threat("r", ThreatCategory.MOBILE_PATROL_ROUTER)
    private val ble = threat("b", ThreatCategory.MOBILE_PATROL_BLE, SignalSource.BLE)
    private val camera = threat("c", ThreatCategory.FIXED_ALPR)
    private val plane = threat("a", ThreatCategory.POLICE_AIRCRAFT, SignalSource.ADSB)
    private val sample = threat("TEST:CRADLEPOINT", ThreatCategory.MOBILE_PATROL_ROUTER)
    private val snapshot = FusionSnapshot(listOf(router, ble, camera, plane, sample), topThreat = router, quietRideActive = false)

    @Test
    fun distanceStaysWhileDriving() {
        assertSame(snapshot, PatrolCarPrivacy.withoutRangeWhenSlow(snapshot, speedMph = 10f, gpsFresh = true))
    }

    @Test
    fun slowOrUnknownSpeedHidesOnlyPatrolCarDistance() {
        for ((speed, fresh) in listOf(0f to true, 9.9f to true, 65f to false)) {
            val s = PatrolCarPrivacy.withoutRangeWhenSlow(snapshot, speed, fresh)
            val byId = s.activeThreats.associateBy { it.id }
            for (t in listOf(byId.getValue("r"), byId.getValue("b"), s.topThreat!!, s.topAudibleThreat!!)) {
                assertNull(t.distanceMeters)
                assertNull(t.distanceEstimate)
                assertTrue(t.rangeHidden)
            }
            assertEquals(camera, byId["c"])
            assertEquals(plane, byId["a"])
            assertEquals("Samples show everything", sample, byId["TEST:CRADLEPOINT"])
        }
    }

    @Test
    fun hiddenRangeIsNeitherShownNorSpoken() {
        val slow = PatrolCarPrivacy.withoutRangeWhenSlow(snapshot, 0f, true).topThreat!!
        val rows = ThreatDetailText.rows(slow, SentinelHudState(), 1_000L).toMap()
        assertEquals("Shown above 10 mph", rows["Distance"])
        assertFalse("Signal" in rows)
        assertFalse(rows.values.any { "dBm" in it })
        val said = SentinelAudioEngine.buildSpokenCallout(slow) + AlertInsights.describe(slow, true, 1_000L)
        assertFalse(said, Regex("(?i)feet|mile|meter").containsMatchIn(said))
    }

    @Test
    fun screenShowsOnlyTheMakersHalfOfAPatrolCarAddress() {
        val mac = "00:30:44:12:34:56"
        assertEquals("00:30:44:…", PatrolCarPrivacy.screenId(mac, ThreatCategory.MOBILE_PATROL_ROUTER, full = false))
        assertEquals("00:30:44:…", PatrolCarPrivacy.screenId(mac, ThreatCategory.MOBILE_PATROL_BLE, full = false))
        assertEquals(mac, PatrolCarPrivacy.screenId(mac, ThreatCategory.FIXED_ALPR, full = false))
        assertEquals(mac, PatrolCarPrivacy.screenId(mac, ThreatCategory.MOBILE_PATROL_ROUTER, full = true))
        assertEquals("00:30:44:…", PatrolCarPrivacy.screenId(mac, full = false))
        assertEquals("Not an address", "ADSB:A3323A", PatrolCarPrivacy.screenId("ADSB:A3323A", full = false))
    }
}
