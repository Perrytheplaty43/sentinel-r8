package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixedRouterLearnerTest {
    // Synthetic positions and MACs.
    private val dLat = 1.0 / 111_195.0
    private val hour = 3_600_000L

    private fun row(mac: String, lat: Double, ts: Long, category: ThreatCategory = ThreatCategory.MOBILE_PATROL_ROUTER) =
        SightingRecord(
            macOrId = mac, label = "Mobile Router", vendor = "Cradlepoint", category = category,
            confidence = ConfidenceLevel.MEDIUM, source = SignalSource.WIFI, peakRssi = -70,
            latitude = lat, longitude = 20.0, speedMph = 0f, timestampMs = ts
        )

    @Test
    fun aRouterLoggedManyTimesInOneEveningAndAgainLaterIsFixed() {
        // Field regression: 18 rows in one evening at one spot, plus a return visit days later.
        val evening = (0 until 18).map { row("00:30:44:00:00:31", 10.0 + (it % 3) * 20 * dLat, it * 60_000L) }
        val later = row("00:30:44:00:00:31", 10.0, 50 * hour)
        val spots = FixedRouterLearner.learn(evening + later)
        assertEquals(1, spots.size)
        assertEquals(2, spots.single().occasions)
        assertTrue(FixedRouterLearner.isNearLearnedSpot(spots, "00:30:44:00:00:31", 10.0 + 100 * dLat, 20.0))
        assertTrue("Sibling radio of the same unit", FixedRouterLearner.isNearLearnedSpot(spots, "00:30:44:00:00:32", 10.0, 20.0))
        assertFalse("Elsewhere it still alerts", FixedRouterLearner.isNearLearnedSpot(spots, "00:30:44:00:00:31", 10.05, 20.0))
    }

    @Test
    fun oneEveningAloneOrDifferentPlacesIsNotFixed() {
        val oneEvening = (0 until 18).map { row("00:30:44:00:00:41", 10.0, it * 60_000L) }
        assertTrue(FixedRouterLearner.learn(oneEvening).isEmpty())
        // A patrol car seen on two days but at places 2 km apart.
        val moving = listOf(row("00:30:44:00:00:51", 10.0, 0L), row("00:30:44:00:00:51", 10.0 + 2_000 * dLat, 30 * hour))
        assertTrue(FixedRouterLearner.learn(moving).isEmpty())
        val alpr = listOf(row("B4:1E:52:00:00:01", 10.0, 0L, ThreatCategory.FIXED_ALPR), row("B4:1E:52:00:00:01", 10.0, 30 * hour, ThreatCategory.FIXED_ALPR))
        assertTrue("Only routers are learned here", FixedRouterLearner.learn(alpr).isEmpty())
    }

    @Test
    fun neverLearnsExplicitPoliceOrHighConfidenceRoutersAsFixed() {
        val explicitPolice = listOf(
            row("02:00:00:00:00:91", 10.0, 0L).copy(ruleId = "patrol_fleet_wifi_ssid", confidence = ConfidenceLevel.HIGH),
            row("02:00:00:00:00:91", 10.0, 4 * hour).copy(ruleId = "patrol_fleet_wifi_ssid", confidence = ConfidenceLevel.HIGH)
        )
        assertTrue(FixedRouterLearner.learn(explicitPolice).isEmpty())

        val genericHigh = listOf(
            row("00:30:44:00:00:92", 10.0, 0L).copy(ruleId = "cradlepoint_router", confidence = ConfidenceLevel.HIGH),
            row("00:30:44:00:00:92", 10.0, 4 * hour).copy(ruleId = "cradlepoint_router", confidence = ConfidenceLevel.HIGH)
        )
        assertTrue(FixedRouterLearner.learn(genericHigh).isEmpty())

        val genericMedium = listOf(
            row("00:30:44:00:00:93", 10.0, 0L).copy(ruleId = "cradlepoint_router", confidence = ConfidenceLevel.MEDIUM),
            row("00:30:44:00:00:93", 10.0, 4 * hour).copy(ruleId = "cradlepoint_router", confidence = ConfidenceLevel.MEDIUM)
        )
        assertEquals(1, FixedRouterLearner.learn(genericMedium).size)
    }
}
