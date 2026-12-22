package com.sentinelr8.engine.intelligence

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.readiness.StatusSpeech
import com.sentinelr8.ui.hud.ThreatDetailText
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertInsightsTest {

    private fun t(
        id: String,
        ruleId: String,
        name: String? = null,
        category: ThreatCategory = ThreatCategory.MOBILE_PATROL_BLE,
        source: SignalSource = SignalSource.BLE,
        firstSeen: Long = 0L,
        lastSeen: Long = 30_000L
    ) = DetectedThreat(
        id = id, macOrId = id, displayName = "Unit $id", vendor = "v", category = category,
        confidence = ConfidenceLevel.HIGH, source = source, rawRssi = -60, smoothedRssi = -60.0,
        signalBars = 5, trend = ApproachTrend.APPROACHING, firstSeenMs = firstSeen, lastSeenMs = lastSeen,
        ruleId = ruleId, observedName = name
    )

    private val router1 = t("r1", "cradlepoint_router", category = ThreatCategory.MOBILE_PATROL_ROUTER, source = SignalSource.WIFI)
    private val router2 = t("r2", "sierra_airlink_router", category = ThreatCategory.MOBILE_PATROL_ROUTER, source = SignalSource.WIFI)
    private val bodyCam = t("b1", "axon_signal_ble", name = "AB3-X1Y2Z3")
    private val bodyCam2 = t("b2", "axon_signal_ble", name = "Axon Body 4")
    private val lightbar = t("l1", "radar_lightbar_ble")

    @Test
    fun equipmentKindsFromRuleAndName() {
        assertEquals(EquipmentKind.VEHICLE, AlertInsights.kindOf(router1))
        assertEquals(EquipmentKind.VEHICLE, AlertInsights.kindOf(lightbar))
        assertEquals(EquipmentKind.WORN, AlertInsights.kindOf(bodyCam, tracksCarried = true))
        assertEquals(EquipmentKind.VEHICLE, AlertInsights.kindOf(t("v", "axon_signal_ble", name = "Signal Vehicle")))
        assertEquals(EquipmentKind.UNKNOWN, AlertInsights.kindOf(t("u", "axon_signal_ble", name = null)))
        assertEquals(EquipmentKind.WORN, AlertInsights.kindOf(t("w", "utility_bodyworn_ble"), tracksCarried = true))
    }

    @Test
    fun nothingIsCalledWornWhereOnlyInCarEquipmentIsTracked() {
        assertEquals(EquipmentKind.VEHICLE, AlertInsights.kindOf(t("w", "utility_bodyworn_ble"), tracksCarried = false))
        assertEquals(EquipmentKind.UNKNOWN, AlertInsights.kindOf(bodyCam, tracksCarried = false))
        assertEquals(EquipmentKind.UNKNOWN, AlertInsights.kindOf(bodyCam2, tracksCarried = false))
        assertEquals(EquipmentKind.VEHICLE, AlertInsights.kindOf(t("v", "axon_signal_ble", name = "Fleet 3"), tracksCarried = false))
    }

    @Test
    fun twoCarsOrOneCarWithTwoOfficersIsAScene() {
        assertEquals(SceneInfo(2, 0), AlertInsights.scene(listOf(router1, router2)))
        // A router and a light bar are probably the same car.
        assertNull(AlertInsights.scene(listOf(router1, lightbar)))
        assertEquals(
            if (Edition.TRACKS_CARRIED_DEVICES) SceneInfo(1, 2) else null,
            AlertInsights.scene(listOf(router1, bodyCam, bodyCam2))
        )
        // Passed, locked-out or pacing units do not count.
        assertNull(AlertInsights.scene(listOf(router1, router2.copy(passed = true))))
        assertNull(AlertInsights.scene(listOf(router1, router2.copy(isLockedOut = true))))
    }

    @Test
    fun onFootOnlyWithNoCarEquipmentAround() {
        assertEquals(if (Edition.TRACKS_CARRIED_DEVICES) setOf("b1") else emptySet<String>(), AlertInsights.onFootIds(listOf(bodyCam)))
        assertTrue(AlertInsights.onFootIds(listOf(bodyCam, lightbar)).isEmpty())
        assertTrue("Heard only 5 s", AlertInsights.onFootIds(listOf(bodyCam.copy(lastSeenMs = 5_000L))).isEmpty())
    }

    @Test
    fun encountersAreSplitByHalfHourGaps() {
        val day = 86_400_000L
        val rows = listOf(
            Triple(0L, 47.0, -122.0), Triple(60_000L, 47.0, -122.0),
            Triple(day, 47.1, -122.1), Triple(3 * day, null, null)
        )
        val seen = AlertInsights.summarize(rows)!!
        assertEquals(3, seen.encounters)
        assertEquals(3 * day, seen.lastMs)
        assertEquals(47.1, seen.lastLat!!, 0.0)
        assertNull(AlertInsights.summarize(emptyList()))
        val utc = TimeZone.getTimeZone("UTC")
        assertEquals("SEEN 3× • LAST DEC 16", AlertInsights.seenBadge(SeenBefore(3, Instant.parse("2026-12-16T18:00:00Z").toEpochMilli(), null, null), utc))
    }

    @Test
    fun whatIsItReadsEverythingInOrder() {
        val threat = bodyCam.copy(
            spokenLabel = "Axon body camera",
            distanceEstimate = DistanceEstimate(137.0, 120.0, 150.0, true, DirectionSource.EXACT_GPS),
            direction = DirectionEstimate(relative = RelativeDirection.AHEAD)
        )
        val phrase = AlertInsights.describe(
            threat, isScanning = true, nowMs = 95_000L,
            seen = SeenBefore(2, Instant.parse("2026-12-16T18:00:00Z").toEpochMilli(), 47.0, -122.0),
            onFoot = true, currentLat = 47.0, currentLng = -122.0, timeZone = TimeZone.getTimeZone("UTC")
        )
        assertEquals(
            "Axon body camera. High confidence. Getting closer. About 450 feet ahead. Possibly an officer on foot. " +
                "First heard 1 minute ago. Seen 2 times before, last on December 16, right around here.",
            phrase
        )
        assertEquals("No alerts. All clear.", AlertInsights.describe(null, true, 0L))
        assertEquals("${Edition.SHORT_NAME} is not scanning.", AlertInsights.describe(threat, false, 0L))
    }

    @Test
    fun sceneIsSaidOnceUntilItHasBeenGoneAMinute() {
        val a = SceneAnnouncer()
        val said = mutableListOf<String>()
        val speak: (String) -> StatusSpeech = { said += it; StatusSpeech.SPOKEN }
        a.onScene(SceneInfo(2, 0), 0L); a.tick(speak)
        a.onScene(SceneInfo(3, 0), 5_000L); a.tick(speak)
        a.onScene(null, 10_000L); a.onScene(SceneInfo(2, 0), 30_000L); a.tick(speak)
        assertEquals(listOf("Police scene ahead, 2 units."), said)
        a.onScene(null, 40_000L); a.onScene(null, 100_001L); a.onScene(SceneInfo(1, 2), 101_000L); a.tick(speak)
        assertEquals("Police scene ahead, officers out of the car.", said.last())
    }

    @Test
    fun detailSheetRows() {
        val state = SentinelHudState(isScanning = true, settings = SentinelSettings(seenBeforeEnabled = true), onFootIds = setOf("b1"))
        val rows = ThreatDetailText.rows(
            bodyCam.copy(matchEvidence = "name AB3-…", distanceEstimate = DistanceEstimate(150.0, 60.0, 400.0, false, DirectionSource.KINEMATIC_RF)),
            state, 95_000L, TimeZone.getTimeZone("UTC")
        ).toMap()
        assertEquals("name AB3-…", rows["Why"])
        assertEquals("200 ft – 0.2 mi", rows["Distance"])
        assertEquals(
            if (Edition.TRACKS_CARRIED_DEVICES) "An officer (no car equipment heard: maybe on foot)" else null,
            rows["Fitted to"]
        )
        assertEquals("12:00 AM (1 min ago)", rows["First heard"])
        assertEquals("Not in the log", rows["Seen before"])
    }
}
