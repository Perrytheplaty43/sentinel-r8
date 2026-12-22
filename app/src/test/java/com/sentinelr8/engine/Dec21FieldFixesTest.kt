package com.sentinelr8.engine

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.audio.AlertPolicy
import com.sentinelr8.engine.auto.StationaryTracker
import com.sentinelr8.engine.crowd.CrowdAlertProjector
import com.sentinelr8.engine.crowd.RawCrowdAlert
import com.sentinelr8.engine.diagnostics.DriveLogFormat
import com.sentinelr8.engine.diagnostics.R8TelemetryLogGate
import com.sentinelr8.engine.location.RoadQueryPolicy
import com.sentinelr8.engine.r8.R8TelemetryDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regressions from the 2026-12-21 drive (parked crowd beeping, late Auburn callout, R8 telemetry). */
class Dec21FieldFixesTest {

    // ---- Crowd: no heading, no road (parked in a lot) ----

    private fun relevance(distM: Double, road: String? = null, street: String? = "I-405 N Exp Toll Ln") =
        CrowdAlertProjector.routeRelevance(
            distMeters = distM,
            relativeBearing = null,
            vehicleHeadingDegrees = 0f,
            headingValid = false,
            alertHeadingDegrees = null,
            currentRoadName = road,
            alertStreet = street,
            speedMph = 0f,
            lastHeadingDegrees = null,
            compassBearing = 45.0
        )

    @Test
    fun noHeadingNoRoadMutesFarReportsButKeepsCloseOnes() {
        assertEquals("1.6 mi I-405 report while parked", RouteRelevance.OFF_ROUTE_MUTED, relevance(2_600.0))
        assertEquals(RouteRelevance.OFF_ROUTE_MUTED, relevance(2_045.0, street = "NE 132nd St"))
        assertEquals("right next to the car stays live", RouteRelevance.ON_ROUTE, relevance(300.0))
    }

    @Test
    fun noHeadingSameRoadStaysLiveWithinAMile() {
        assertEquals(RouteRelevance.ON_ROUTE, relevance(1_200.0, road = "I-405", street = "I-405 N"))
        assertEquals(RouteRelevance.OFF_ROUTE_MUTED, relevance(2_500.0, road = "I-405", street = "I-405 N"))
    }

    @Test
    fun parkedQuietMakesFarReportsHudOnlyAndKeepsNearOnesAudible() {
        val lat = 47.7330
        val lng = -122.1746
        val raw = listOf(
            RawCrowdAlert("waze:far", lat + 0.0234, lng, "POLICE_HIDING", "Far St", 1L),
            RawCrowdAlert("waze:near", lat + 0.0018, lng, "POLICE_HIDING", "Near St", 1L)
        )
        val out = CrowdAlertProjector.project(
            raw, lat, lng, 0f, false, 3.0, 10_000L,
            sameRoadOnly = false,
            parkedQuietRadiusM = CrowdAlertProjector.PARKED_QUIET_RADIUS_M
        )
        assertTrue(out.first { it.id.endsWith("far") }.hudOnly)
        assertFalse(out.first { it.id.endsWith("near") }.hudOnly)
        val driving = CrowdAlertProjector.project(raw, lat, lng, 0f, false, 3.0, 10_000L, sameRoadOnly = false)
        assertTrue(driving.none { it.hudOnly })
    }

    // ---- Stationary tracker ----

    @Test
    fun stationaryNeedsAMinuteAndEndsWhenDrivingOff() {
        val t = StationaryTracker()
        val lat = 47.0
        val lng = -122.0
        assertFalse(t.onFix(0f, false, lat, lng, true, 0L))
        assertFalse("a red light is not parked", t.onFix(0.5f, false, lat, lng, true, 45_000L))
        assertTrue(t.onFix(0.5f, false, lat, lng, true, 61_000L))
        assertTrue("one jittery fix does not end it", t.onFix(6f, true, lat, lng, true, 62_000L))
        assertTrue(t.onFix(1f, false, lat, lng, true, 63_000L))
        t.onFix(8f, true, lat, lng, true, 64_000L)
        t.onFix(9f, true, lat, lng, true, 65_000L)
        assertFalse("three moving fixes end it", t.onFix(10f, true, lat, lng, true, 66_000L))
    }

    @Test
    fun stationaryEndsWhenTheCarLeavesTheAnchor() {
        val t = StationaryTracker()
        t.onFix(0f, false, 47.0, -122.0, true, 0L)
        assertTrue(t.onFix(0f, false, 47.0, -122.0, true, 60_000L))
        assertFalse(t.onFix(2f, false, 47.001, -122.0, true, 70_000L))
    }

    @Test
    fun staleFixesHoldTheState() {
        val t = StationaryTracker()
        t.onFix(0f, false, 47.0, -122.0, true, 0L)
        t.onFix(0f, false, 47.0, -122.0, true, 60_000L)
        assertTrue(t.onFix(40f, true, 47.1, -122.0, false, 61_000L))
    }

    // ---- Alert policy ----

    private fun threat(
        id: String = "t1",
        category: ThreatCategory = ThreatCategory.MOBILE_PATROL_ROUTER,
        rssi: Double = -80.0,
        trend: ApproachTrend = ApproachTrend.STEADY,
        name: String? = null,
        distM: Double? = null,
        source: SignalSource = SignalSource.WIFI
    ) = DetectedThreat(
        id = id, macOrId = id, displayName = "x", vendor = "v",
        category = category, confidence = ConfidenceLevel.MEDIUM, source = source,
        rawRssi = rssi.toInt(), smoothedRssi = rssi, signalBars = 3, trend = trend,
        firstSeenMs = 0, lastSeenMs = 0, observedName = name, distanceMeters = distM
    )

    @Test
    fun chirpedRouterIsSpokenAsSoonAsItQualifiesNotAfterTenSeconds() {
        val p = AlertPolicy()
        val faint = threat(rssi = -88.0)
        assertTrue(p.shouldAnnounce(faint, 0))
        p.markAnnounced(faint, 0)
        assertFalse("still faint: no repeat", p.shouldAnnounce(faint, 3_000))
        assertTrue("-83 at 7 s is spoken now", p.shouldAnnounce(faint.copy(smoothedRssi = -83.0), 7_000))
    }

    @Test
    fun cradlepointVehicleFactoryNamesAreSpokenEvenWhenFaint() {
        assertTrue(AlertPolicy.voiceAllowed(threat(rssi = -92.0, name = "R980-9f5")))
        assertTrue(AlertPolicy.voiceAllowed(threat(rssi = -92.0, name = "IBR900-bfd")))
        assertFalse("branch model", AlertPolicy.voiceAllowed(threat(rssi = -92.0, name = "R2105-a0c")))
        assertFalse("named SSID", AlertPolicy.voiceAllowed(threat(rssi = -92.0, name = "Joe's Cafe")))
    }

    @Test
    fun crowdReportsBeepOnlyOnTheFinalApproach() {
        val p = AlertPolicy()
        val far = threat(category = ThreatCategory.CROWD_POLICE, source = SignalSource.CROWD,
            trend = ApproachTrend.APPROACHING, distM = 2_400.0)
        assertFalse(p.beepsAllowed(far, 0))
        assertFalse("steady never beeps", p.beepsAllowed(far.copy(trend = ApproachTrend.STEADY, distanceMeters = 300.0), 0))
    }

    @Test
    fun crowdEncounterSurvivesAShortAbsenceWithoutReannouncing() {
        val p = AlertPolicy()
        val r = threat(category = ThreatCategory.CROWD_POLICE, source = SignalSource.CROWD).copy(
            confidence = ConfidenceLevel.HIGH
        )
        p.markAnnounced(r, 0)
        // Five minutes later (parked, it was hud-only meanwhile): the same encounter, not new, so
        // three on-route ticks (the crowd onset rule) do not voice it again.
        assertFalse(p.shouldAnnounce(r, 5 * 60_000L))
        assertFalse(p.shouldAnnounce(r, 5 * 60_000L + 1_000))
        assertFalse(p.shouldAnnounce(r, 5 * 60_000L + 2_000))
    }

    // ---- R8 telemetry ----

    @Test
    fun decodesTheRealR8TelemetryFrame() {
        val f = R8TelemetryDecoder.parse("14.1&0&SW,0,101,C&0&77".toByteArray())!!
        assertEquals(14.1, f.volts!!, 1e-9)
        assertNull(f.cameraType)
        assertEquals("SW", f.gpsHeading)
        assertEquals(0, f.gpsMph)
        assertEquals(101, f.gpsAltitudeFt)
        assertTrue(f.gpsFix)
        assertEquals(14.1, R8TelemetryDecoder.voltageOf("14.1&0&SW,0,101,C&0&77".toByteArray())!!, 1e-9)
    }

    @Test
    fun decodesCameraAndNoFix() {
        val f = R8TelemetryDecoder.parse("14.8&REDLIGHT,958,0&0,0,0,D&0&9".toByteArray())!!
        assertEquals(14.8, f.volts!!, 1e-9)
        assertEquals("REDLIGHT", f.cameraType)
        assertEquals(958, f.cameraFeet)
        assertFalse(f.gpsFix)
    }

    @Test
    fun alertFramesAndOldSpellingsAreNotTelemetryVolts() {
        assertNull(R8TelemetryDecoder.parse("0&0&0&0".toByteArray()))
        assertEquals(12.4, R8TelemetryDecoder.voltageOf("BATT=12.4".toByteArray())!!, 1e-9)
        assertNull(R8TelemetryDecoder.voltageOf("99.9&0&0,0,0,D&0&9".toByteArray()))
    }

    @Test
    fun telemetryLogGatePassesChangesAndAHeartbeat() {
        val g = R8TelemetryLogGate()
        assertTrue(g.allow("14.1&0&SW,0,101,C&0&10".toByteArray(), 0))
        assertFalse(g.allow("14.2&0&SW,3,101,C&0&10".toByteArray(), 1_000))
        assertTrue("GPS fix lost", g.allow("14.2&0&0,0,0,D&0&10".toByteArray(), 2_000))
        assertTrue("camera", g.allow("14.2&REDLIGHT,900,0&N,50,90,C&0&10".toByteArray(), 3_000))
        assertTrue("camera distance changes", g.allow("14.2&REDLIGHT,850,0&N,50,90,C&0&10".toByteArray(), 4_000))
        assertTrue("camera gone", g.allow("14.2&0&N,50,90,C&0&10".toByteArray(), 5_000))
        assertFalse(g.allow("14.3&0&N,51,90,C&0&10".toByteArray(), 6_000))
        assertTrue("heartbeat", g.allow("14.2&0&N,50,90,C&0&10".toByteArray(), 40_000))
    }

    @Test
    fun printableR8RowsDropTheRedundantHex() {
        val line = DriveLogFormat.r8RawLine(0L, "RX", "telemetry", "14.1&0&SW,0,101,C&0&77".toByteArray())
        assertFalse(line.contains("hex="))
        assertTrue(line.contains("ascii=14.1&0&SW,0,101,C&0&77"))
    }

    // ---- Road lookup while parked with no road ----

    @Test
    fun parkedCarWithNoRoadStillAsksAgainEveryMinute() {
        val p = RoadQueryPolicy()
        assertFalse(p.shouldQuery(30_000L, 47.0, -122.0, 0L, 47.0, -122.0, false, 0f, roadKnown = true))
        assertFalse(p.shouldQuery(30_000L, 47.0, -122.0, 0L, 47.0, -122.0, false, 0f, roadKnown = false))
        assertTrue(p.shouldQuery(61_000L, 47.0, -122.0, 0L, 47.0, -122.0, false, 0f, roadKnown = false))
        assertFalse(p.shouldQuery(61_000L, 47.0, -122.0, 0L, 47.0, -122.0, false, 0f, roadKnown = true))
    }
}
