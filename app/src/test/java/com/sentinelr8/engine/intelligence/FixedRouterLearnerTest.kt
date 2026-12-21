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
            row("00:30:44:00:00:93", 10.0, 30 * hour).copy(ruleId = "cradlepoint_router", confidence = ConfidenceLevel.MEDIUM)
        )
        assertEquals(1, FixedRouterLearner.learn(genericMedium).size)
    }

    private val day = 24 * hour

    @Test
    fun aCruiserParkedThroughOneShiftIsNotFixed() {
        // Heard at 7 PM and again at 9 PM the same evening: one shift at one spot, not a mounted router.
        val shift = listOf(row("00:30:44:00:01:01", 10.0, 0L), row("00:30:44:00:01:01", 10.0, 2 * hour))
        assertTrue(FixedRouterLearner.learn(shift).isEmpty())
        // Three separate occasions do count.
        assertEquals(1, FixedRouterLearner.learn(shift + row("00:30:44:00:01:01", 10.0, 4 * hour)).size)
    }

    @Test
    fun aRouterEverHeardFarAwayIsNeverFixedAnywhere() {
        val favouriteSpot = listOf(row("00:30:44:00:02:01", 10.0, 0L), row("00:30:44:00:02:01", 10.0, 2 * day))
        assertEquals(1, FixedRouterLearner.learn(favouriteSpot).size)
        val alsoDriving = favouriteSpot + row("00:30:44:00:02:01", 10.0 + 3_000 * dLat, 5 * day)
        assertTrue(FixedRouterLearner.learn(alsoDriving).isEmpty())
    }

    @Test
    fun aRouterOnceLoggedNextToAPatrolBodyCamIsNeverFixed() {
        val spot = listOf(row("00:30:44:00:03:01", 10.0, 0L), row("00:30:44:00:03:01", 10.0, 2 * day))
        val axon = SightingRecord(
            macOrId = "00:25:DF:00:00:01", label = "Axon", vendor = "Axon", category = ThreatCategory.MOBILE_PATROL_BLE,
            confidence = ConfidenceLevel.HIGH, source = SignalSource.BLE, peakRssi = -60,
            latitude = 10.0 + 100 * dLat, longitude = 20.0, speedMph = 30f, timestampMs = 2 * day + 30_000L
        )
        assertTrue(FixedRouterLearner.learn(spot + axon).isEmpty())
    }

    @Test
    fun aRouterMissingOnMostVisitsComesAndGoes() {
        val router = listOf(row("00:30:44:00:04:01", 10.0, 0L), row("00:30:44:00:04:01", 10.0, 2 * day))
        // Four other visits to the same spot (another device logged there) without it.
        val visits = (3..6).map { row("AA:00:00:00:00:0$it", 10.0, it * day).copy(category = ThreatCategory.FIXED_ALPR) }
        assertTrue("Heard on 2 of 6 visits", FixedRouterLearner.learn(router + visits).isEmpty())
        val fewVisits = visits.take(1)
        assertEquals("Heard on 2 of 3 visits", 1, FixedRouterLearner.learn(router + fewVisits).size)
    }

    @Test
    fun aRouterTheDriverMarkedPoliceIsNeverFixed() {
        val spot = listOf(row("00:30:44:00:05:01", 10.0, 0L), row("00:30:44:00:05:01", 10.0, 2 * day))
        assertEquals(1, FixedRouterLearner.learn(spot).size)
        val marked = spot + row("00:30:44:00:05:01", 10.0, 3 * day).copy(userLabel = com.sentinelr8.domain.model.UserLabel.POLICE.name)
        assertTrue(FixedRouterLearner.learn(marked).isEmpty())
    }
}
