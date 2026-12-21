package com.sentinelr8.engine.aircraft

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.audio.AlertPolicy
import com.sentinelr8.engine.audio.SentinelAudioEngine
import com.sentinelr8.engine.intelligence.SightingAccumulator
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import com.sentinelr8.engine.location.GeoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AircraftProjectorTest {

    // I-5 northbound through Seattle.
    private val carLat = 47.6101
    private val carLng = -122.3300
    private val t0 = 1_800_000_000_000L
    private val mile = 1609.344

    private fun at(bearingDeg: Double, distM: Double, lat: Double = carLat, lon: Double = carLng) =
        AircraftProjector.destination(lat, lon, bearingDeg, distM)

    private fun matched(
        lat: Double,
        lon: Double,
        posTimeMs: Long,
        hex: String = "A3323A",
        alt: Int? = 2000,
        gs: Double? = 90.0,
        track: Double? = null,
        operator: String? = "Washington State Patrol",
        type: String? = "C206"
    ) = MatchedAircraft(
        aircraft = AdsbAircraft(
            hex = hex, callsign = "WSP3", registration = "N305DK", type = type,
            altBaroFt = alt, groundSpeedKt = gs, trackDeg = track, lat = lat, lon = lon, seenSec = 0.0
        ),
        match = AircraftMatch(AircraftMatchKind.HEX_DB, operator, "N305DK", type, "ICAO $hex (plane-alert-db)"),
        positionTimeMs = posTimeMs
    )

    private fun point(ts: Long, track: Double?, alt: Int? = 1500, gs: Double? = 90.0, lat: Double = carLat, lon: Double = carLng) =
        AircraftTrackPoint(ts, lat, lon, track, alt, gs)

    // ------------------------------------------------------------------ orbit detection

    @Test
    fun fullCircleWithin180sIsAnOrbit() {
        val pts = listOf(0.0, 60.0, 120.0, 180.0, 240.0, 300.0, 0.0).mapIndexed { i, trk -> point(i * 30_000L, trk) }
        assertTrue(AircraftProjector.isOrbiting(pts))
        val (signed, _) = AircraftProjector.cumulativeTurn(pts)
        assertEquals(360.0, signed, 1e-6)
    }

    @Test
    fun halfCircleIsEnoughAndLeftTurnsCountToo() {
        val right = listOf(90.0, 150.0, 210.0, 270.0).mapIndexed { i, trk -> point(i * 30_000L, trk) }
        assertTrue(AircraftProjector.isOrbiting(right))
        val left = listOf(90.0, 30.0, 330.0, 270.0).mapIndexed { i, trk -> point(i * 30_000L, trk) }
        assertTrue(AircraftProjector.isOrbiting(left))
        assertEquals(-180.0, AircraftProjector.cumulativeTurn(left).first, 1e-6)
    }

    @Test
    fun racetrackLoiterCountsByUnsignedTurn() {
        // Back and forth along a road: signed sum ~0, unsigned 360.
        val pts = listOf(0.0, 90.0, 180.0, 90.0, 0.0).mapIndexed { i, trk -> point(i * 30_000L, trk) }
        assertTrue(kotlin.math.abs(AircraftProjector.cumulativeTurn(pts).first) < 1.0)
        assertTrue(AircraftProjector.isOrbiting(pts))
    }

    @Test
    fun straightFlightWithJitterIsNotAnOrbit() {
        val pts = listOf(10.0, 14.0, 9.0, 13.0, 8.0, 12.0, 10.0).mapIndexed { i, trk -> point(i * 30_000L, trk) }
        assertFalse(AircraftProjector.isOrbiting(pts))
    }

    @Test
    fun orbitNeedsLowAndSlowAndTheWindow() {
        val circle = listOf(0.0, 60.0, 120.0, 180.0, 240.0)
        assertFalse("Too high", AircraftProjector.isOrbiting(circle.mapIndexed { i, t -> point(i * 30_000L, t, alt = 13_000) }))
        // alt_baro is MSL: 1,000 ft over Colorado Springs (6,035 ft terrain) reads ~7,000 ft.
        assertTrue("High-terrain orbit", AircraftProjector.isOrbiting(circle.mapIndexed { i, t -> point(i * 30_000L, t, alt = 7_000) }))
        assertFalse("Too fast", AircraftProjector.isOrbiting(circle.mapIndexed { i, t -> point(i * 30_000L, t, gs = 200.0) }))
        // A helicopter hovering over one spot (under the 30 kt orbit band) now counts as loitering.
        assertTrue("Hovering", AircraftProjector.isOrbiting(circle.mapIndexed { i, t -> point(i * 30_000L, t, gs = 10.0) }))
        // The same 240 degrees spread over 8 minutes: only the newest 180 s count.
        assertFalse(AircraftProjector.isOrbiting(circle.mapIndexed { i, t -> point(i * 120_000L, t) }))
        assertFalse("Two points are not a track", AircraftProjector.isOrbiting(circle.take(2).mapIndexed { i, t -> point(i * 30_000L, t) }))
    }

    @Test
    fun courseIsDerivedFromPositionsWhenTrackIsMissing() {
        // A ~1 km square flown without any track field: four legs, 270 degrees of turn.
        val corners = listOf(0.0 to 0.0, 0.0 to 1000.0, 90.0 to 1000.0, 180.0 to 1000.0, 270.0 to 1000.0)
        var lat = carLat
        var lon = carLng
        val pts = corners.mapIndexed { i, (bearing, dist) ->
            if (dist > 0) at(bearing, dist, lat, lon).let { lat = it.first; lon = it.second }
            point(i * 30_000L, null, lat = lat, lon = lon)
        }
        val (signed, _) = AircraftProjector.cumulativeTurn(pts)
        assertEquals(270.0, signed, 2.0)
        assertTrue(AircraftProjector.isOrbiting(pts))
    }

    @Test
    fun ingestAcrossPollsSetsOrbitingAndHighConfidence() {
        val p = AircraftProjector()
        // 8 miles out (MEDIUM by distance), circling over one spot.
        val (lat, lon) = at(0.0, 8 * mile)
        listOf(0.0, 70.0, 140.0, 210.0).forEachIndexed { i, trk ->
            val ts = t0 + i * 30_000L
            p.ingest(listOf(matched(lat, lon, ts, track = trk, alt = 3000, gs = 85.0)), ts)
        }
        val t = p.project(carLat, carLng, 0f, true, 15.0, t0 + 90_000L).single()
        assertTrue(t.isOrbiting)
        assertEquals(ConfidenceLevel.HIGH, t.confidence)
    }

    // ------------------------------------------------------------------ projection

    @Test
    fun projectsIntoAPoliceAircraftThreat() {
        val p = AircraftProjector()
        val (lat, lon) = at(0.0, 3.8 * mile)
        p.ingest(listOf(matched(lat, lon, t0, alt = 2000, gs = 0.0)), t0)
        val t = p.project(carLat, carLng, 0f, true, 15.0, t0).single()

        assertEquals("ADSB:A3323A", t.id)
        assertEquals(ThreatCategory.POLICE_AIRCRAFT, t.category)
        assertEquals(SignalSource.ADSB, t.source)
        assertEquals("WSP · Cessna 206", t.displayName)
        assertEquals("Washington State Patrol", t.vendor)
        assertEquals(DirectionSource.EXACT_GPS, t.direction.source)
        assertEquals(RelativeDirection.AHEAD, t.direction.relative)
        assertTrue(t.distanceEstimate!!.isExact)
        assertEquals(3.8 * mile, t.distanceMeters!!, 5.0)
        assertEquals(2000, t.altitudeFeet)
        assertEquals("N305DK", t.registration)
        assertEquals("C206", t.aircraftType)
        assertEquals("WSP3", t.observedName)
        assertFalse(t.isOrbiting)
        assertEquals("Within 5 mi and under 4,500 ft", ConfidenceLevel.HIGH, t.confidence)
    }

    @Test
    fun reprojectsEverySecondFromTheMovingCarWithoutANewPoll() {
        val p = AircraftProjector()
        val (lat, lon) = at(0.0, 2 * mile)
        p.ingest(listOf(matched(lat, lon, t0, gs = 0.0)), t0)

        val first = p.project(carLat, carLng, 0f, true, 15.0, t0).single()
        assertEquals(RelativeDirection.AHEAD, first.direction.relative)

        // One second later the car has driven 30 m north: closer, same aircraft report.
        val (lat1, lon1) = at(0.0, 30.0)
        val second = p.project(lat1, lon1, 0f, true, 15.0, t0 + 1_000L).single()
        assertEquals(first.distanceMeters!! - 30.0, second.distanceMeters!!, 1.0)

        // The car turns around: the aircraft is now behind.
        val behind = p.project(lat1, lon1, 180f, true, 15.0, t0 + 2_000L).single()
        assertEquals(RelativeDirection.BEHIND, behind.direction.relative)

        // Stopped (heading invalid): no ahead/behind guess from a stale heading.
        val stopped = p.project(lat1, lon1, 180f, false, 15.0, t0 + 3_000L).single()
        assertEquals(RelativeDirection.UNKNOWN, stopped.direction.relative)
    }

    @Test
    fun closingDistanceReadsAsApproaching() {
        val p = AircraftProjector()
        val (lat, lon) = at(0.0, 2 * mile)
        p.ingest(listOf(matched(lat, lon, t0, gs = 0.0)), t0)
        var t: DetectedThreat? = null
        for (s in 0..5) {
            val (cl, cn) = at(0.0, s * 30.0)
            t = p.project(cl, cn, 0f, true, 15.0, t0 + s * 1_000L).single()
        }
        assertEquals(ApproachTrend.APPROACHING, t!!.trend)
    }

    @Test
    fun deadReckonsAlongTrackBetweenPolls() {
        val p = AircraftProjector()
        val (lat, lon) = at(90.0, 3 * mile)
        p.ingest(listOf(matched(lat, lon, t0, gs = 100.0, track = 0.0)), t0)
        val t = p.project(carLat, carLng, 0f, true, 15.0, t0 + 10_000L).single()
        val moved = GeoMath.distanceMeters(lat, lon, t.latitude!!, t.longitude!!)
        assertEquals("100 kt for 10 s", 514.4, moved, 5.0)
        assertTrue(t.latitude!! > lat)
        // Capped at 30 s of extrapolation.
        val late = p.project(carLat, carLng, 0f, true, 15.0, t0 + 80_000L).single()
        assertEquals(1543.3, GeoMath.distanceMeters(lat, lon, late.latitude!!, late.longitude!!), 10.0)
    }

    @Test
    fun confidenceAndBars() {
        assertEquals(ConfidenceLevel.HIGH, AircraftProjector.confidenceFor(false, 4 * mile, 3000))
        assertEquals(ConfidenceLevel.MEDIUM, AircraftProjector.confidenceFor(false, 4 * mile, 5000))
        assertEquals(ConfidenceLevel.MEDIUM, AircraftProjector.confidenceFor(false, 6 * mile, 1000))
        assertEquals("No altitude: not HIGH by range", ConfidenceLevel.MEDIUM, AircraftProjector.confidenceFor(false, 1 * mile, null))
        assertEquals(ConfidenceLevel.HIGH, AircraftProjector.confidenceFor(true, 14 * mile, 5500))

        assertEquals(8, AircraftProjector.signalBars(0.0, 15.0))
        assertEquals(1, AircraftProjector.signalBars(15 * mile, 15.0))
        assertEquals(1, AircraftProjector.signalBars(20 * mile, 15.0))
        val mid = AircraftProjector.signalBars(7.5 * mile, 15.0)
        assertTrue(mid in 4..5)
    }

    @Test
    fun outsideRadiusAndExpiredAircraftAreDropped() {
        val p = AircraftProjector()
        val (farLat, farLon) = at(0.0, 20 * mile)
        val (nearLat, nearLon) = at(0.0, 2 * mile)
        p.ingest(listOf(matched(farLat, farLon, t0, hex = "A00001"), matched(nearLat, nearLon, t0, hex = "A00002", gs = 0.0)), t0)
        assertEquals(listOf("ADSB:A00002"), p.project(carLat, carLng, 0f, true, 15.0, t0).map { it.id })
        // No refresh for longer than the cache TTL (about three missed polls): gone.
        assertTrue(p.project(carLat, carLng, 0f, true, 15.0, t0 + AircraftProjector.DEFAULT_CACHE_TTL_MS + 1).isEmpty())
        assertEquals(0, p.size)
    }

    @Test
    fun theRadiusSlackOnlyKeepsAircraftAlreadyShown() {
        val p = AircraftProjector()
        // 16 mi out with a 15 mi radius: inside the 10% slack band, but never shown yet.
        val (lat, lon) = at(0.0, 16 * mile)
        p.ingest(listOf(matched(lat, lon, t0, gs = 0.0)), t0)
        assertTrue("A new aircraft appears only inside the radius", p.project(carLat, carLng, 0f, true, 15.0, t0).isEmpty())

        // It comes inside 15 mi: shown. Then drifts back to 16 mi: kept (no flicker at the edge).
        val (inLat, inLon) = at(0.0, 14.5 * mile)
        p.ingest(listOf(matched(inLat, inLon, t0 + 1_000L, gs = 0.0)), t0 + 1_000L)
        assertEquals(1, p.project(carLat, carLng, 0f, true, 15.0, t0 + 1_000L).size)
        p.ingest(listOf(matched(lat, lon, t0 + 2_000L, gs = 0.0)), t0 + 2_000L)
        assertEquals(1, p.project(carLat, carLng, 0f, true, 15.0, t0 + 2_000L).size)

        // Past the slack (17 mi > 16.5 mi): dropped, and must re-enter the radius to come back.
        val (outLat, outLon) = at(0.0, 17 * mile)
        p.ingest(listOf(matched(outLat, outLon, t0 + 3_000L, gs = 0.0)), t0 + 3_000L)
        assertTrue(p.project(carLat, carLng, 0f, true, 15.0, t0 + 3_000L).isEmpty())
        p.ingest(listOf(matched(lat, lon, t0 + 4_000L, gs = 0.0)), t0 + 4_000L)
        assertTrue(p.project(carLat, carLng, 0f, true, 15.0, t0 + 4_000L).isEmpty())
    }

    @Test
    fun displayNames() {
        val ac = AdsbAircraft(hex = "abc123", callsign = "GUARDIAN1", type = "B407")
        assertEquals("King County Sheriff · Bell 407",
            AircraftProjector.displayName(AircraftMatch(AircraftMatchKind.HEX_DB, "King County Sheriff", null, "B407", ""), ac))
        assertEquals("Police aircraft · GUARDIAN1",
            AircraftProjector.displayName(AircraftMatch(AircraftMatchKind.CALLSIGN, null, null, "B407", ""), ac))
        assertEquals("CHP · AS350",
            AircraftProjector.displayName(AircraftMatch(AircraftMatchKind.HEX_DB, "California Highway Patrol", null, "AS50", ""), ac))
    }

    // ------------------------------------------------------------------ TTS callouts

    private fun projectedAt(bearingDeg: Double, miles: Double, alt: Int, headingDeg: Float = 0f, orbiting: Boolean = false): DetectedThreat {
        val p = AircraftProjector()
        val (lat, lon) = at(bearingDeg, miles * mile)
        p.ingest(listOf(matched(lat, lon, t0, alt = alt, gs = 0.0)), t0)
        return p.project(carLat, carLng, headingDeg, true, 15.0, t0).single().copy(isOrbiting = orbiting)
    }

    @Test
    fun directionalAircraftCallouts() {
        assertEquals("Police aircraft, 3.8 miles ahead, 2 thousand feet",
            SentinelAudioEngine.buildSpokenCallout(projectedAt(0.0, 3.8, 2000)))
        assertEquals("Police aircraft orbiting, 1.5 miles ahead",
            SentinelAudioEngine.buildSpokenCallout(projectedAt(5.0, 1.5, 1500, orbiting = true)))
        assertEquals("Police aircraft, 2.0 miles ahead right, 2 thousand 500 feet",
            SentinelAudioEngine.buildSpokenCallout(projectedAt(45.0, 2.0, 2480)))
        assertEquals("Police aircraft, 4.0 miles to the left, 800 feet",
            SentinelAudioEngine.buildSpokenCallout(projectedAt(270.0, 4.0, 820)))
        assertEquals("Police aircraft, 6.0 miles behind, 3 thousand feet",
            SentinelAudioEngine.buildSpokenCallout(projectedAt(180.0, 6.0, 3000)))
        assertEquals("Police aircraft, overhead, 1 thousand feet",
            SentinelAudioEngine.buildSpokenCallout(projectedAt(0.0, 0.1, 1000)))
    }

    // ------------------------------------------------------------------ alert policy

    private fun aircraftThreat(distM: Double, orbiting: Boolean = false, conf: ConfidenceLevel = ConfidenceLevel.MEDIUM) = DetectedThreat(
        id = "ADSB:A3323A", macOrId = "ADSB:A3323A", displayName = "WSP · Cessna 206", vendor = "WSP",
        category = ThreatCategory.POLICE_AIRCRAFT, confidence = conf, source = SignalSource.ADSB,
        rawRssi = -70, smoothedRssi = -70.0, signalBars = 4, trend = ApproachTrend.APPROACHING,
        firstSeenMs = 0, lastSeenMs = 0, distanceMeters = distM, isOrbiting = orbiting,
        direction = DirectionEstimate(RelativeDirection.AHEAD, DirectionSource.EXACT_GPS, 0.0, 0.0, 5.0, 0.95f)
    )

    @Test
    fun aircraftVoiceCooldownIsSixtySecondsPerHex() {
        val p = AlertPolicy()
        assertTrue(p.shouldAnnounce(aircraftThreat(8 * mile), 0))
        p.markAnnounced(aircraftThreat(8 * mile), 0)
        assertFalse("Bars/approach escalation does not re-announce an aircraft", p.shouldAnnounce(aircraftThreat(7.5 * mile), 15_000))
        assertFalse(p.shouldAnnounce(aircraftThreat(7.2 * mile), 59_000))
        assertFalse("After the cooldown, only escalation re-announces", p.shouldAnnounce(aircraftThreat(7.2 * mile), 61_000))
        assertTrue("A mile closer after the cooldown", p.shouldAnnounce(aircraftThreat(6.8 * mile), 62_000))
    }

    @Test
    fun aircraftReannouncesEarlyWhenItStartsOrbitingOrComesInsideThreeMiles() {
        val p = AlertPolicy()
        p.markAnnounced(aircraftThreat(8 * mile), 0)
        assertFalse("Still within the 10 s floor", p.shouldAnnounce(aircraftThreat(8 * mile, orbiting = true), 5_000))
        assertTrue(p.shouldAnnounce(aircraftThreat(8 * mile, orbiting = true), 12_000))
        p.markAnnounced(aircraftThreat(8 * mile, orbiting = true), 12_000)
        assertFalse("Orbit already announced", p.shouldAnnounce(aircraftThreat(7.9 * mile, orbiting = true), 30_000))
        assertTrue(p.shouldAnnounce(aircraftThreat(2.9 * mile, orbiting = true), 30_000))
        p.markAnnounced(aircraftThreat(2.9 * mile, orbiting = true), 30_000)
        assertFalse("Dipping back out and in does not re-trigger", p.shouldAnnounce(aircraftThreat(2.8 * mile, orbiting = true), 45_000))
    }

    @Test
    fun noGeigerBeepsForDistantAircraft() {
        val p = AlertPolicy()
        p.markAnnounced(aircraftThreat(4 * mile), 0)
        assertFalse(p.beepsAllowed(aircraftThreat(4 * mile), 1_000))
        assertTrue(p.beepsAllowed(aircraftThreat(2 * mile), 2_000))
    }

    // ------------------------------------------------------------------ fusion, logging

    @Test
    fun aircraftRankBelowLiveHighRfAndAboveDistantCrowd() {
        val closeOrbit = aircraftThreat(1 * mile, orbiting = true, conf = ConfidenceLevel.HIGH).copy(signalBars = 8)
        val highBle = DetectedThreat(
            id = "BLE:1", macOrId = "1", displayName = "Axon", vendor = "Axon", category = ThreatCategory.MOBILE_PATROL_BLE,
            confidence = ConfidenceLevel.HIGH, source = SignalSource.BLE, rawRssi = -95, smoothedRssi = -95.0,
            signalBars = 1, trend = ApproachTrend.STEADY, firstSeenMs = 0, lastSeenMs = 0
        )
        val crowd = highBle.copy(id = "CROWD:1", macOrId = "CROWD:1", category = ThreatCategory.CROWD_POLICE,
            source = SignalSource.CROWD, confidence = ConfidenceLevel.MEDIUM, signalBars = 6)
        val lowRf = highBle.copy(id = "WIFI:2", source = SignalSource.WIFI, category = ThreatCategory.CUSTOM,
            confidence = ConfidenceLevel.LOW, signalBars = 5)
        val farAircraft = aircraftThreat(12 * mile).copy(signalBars = 2, trend = ApproachTrend.STEADY)

        assertTrue(ThreatFusionEngine.priorityScore(highBle) > ThreatFusionEngine.priorityScore(closeOrbit))
        assertTrue(ThreatFusionEngine.priorityScore(closeOrbit) > ThreatFusionEngine.priorityScore(farAircraft))
        assertTrue(ThreatFusionEngine.priorityScore(farAircraft) > ThreatFusionEngine.priorityScore(crowd))
        assertTrue(ThreatFusionEngine.priorityScore(closeOrbit) > ThreatFusionEngine.priorityScore(lowRf))
    }

    @Test
    fun fusionMakesAnAircraftTheTopThreatAndAppliesTemporaryMute() {
        val engine = ThreatFusionEngine()
        val a = aircraftThreat(2 * mile, conf = ConfidenceLevel.HIGH)
        val snap = engine.evaluate(SentinelSettings(), emptyList(), carLat, carLng, 40f, aircraftAlerts = listOf(a), nowMs = t0)
        assertEquals(a.id, snap.topThreat?.id)
        assertEquals(1, snap.aircraftAlerts.size)
        assertTrue("Aircraft stay out of the RF list, like crowd reports", snap.activeThreats.isEmpty())

        engine.muteThreatTemporarily(a.macOrId, nowMs = t0)
        val muted = engine.evaluate(SentinelSettings(), emptyList(), carLat, carLng, 40f, aircraftAlerts = listOf(a), nowMs = t0 + 1)
        assertEquals(null, muted.topThreat)
        assertTrue(muted.aircraftAlerts.single().isMuted)
    }

    @Test
    fun aircraftAreNeverLoggedAsSightings() {
        val acc = SightingAccumulator()
        val a = aircraftThreat(2 * mile)
        acc.onTick(listOf(a), t0, carLat, carLng, 40f)
        assertTrue(acc.onTick(emptyList(), t0 + 1_000, carLat, carLng, 40f).isEmpty())
        assertTrue(acc.flushAll(t0 + 2_000, carLat, carLng).isEmpty())
    }

    @Test
    fun slowHoverOverOneSpotIsLoiterButASlowTransitIsNot() {
        // Field gap: a police helicopter holding over a scene at <30 kt never counted as orbiting.
        val dLat = 1.0 / 111_195.0
        val hover = (0..4).map { i -> point(i * 20_000L, null, alt = 1200, gs = 12.0, lat = carLat + (i % 2) * 200 * dLat) }
        assertTrue(AircraftProjector.isOrbiting(hover))
        val tooShort = hover.take(3).mapIndexed { i, p -> p.copy(tsMs = i * 10_000L) }
        assertFalse("Needs a minute of reports", AircraftProjector.isHovering(tooShort))
        val transit = (0..4).map { i -> point(i * 30_000L, 0.0, alt = 1200, gs = 25.0, lat = carLat + i * 800 * dLat) }
        assertFalse("Slow but going somewhere", AircraftProjector.isOrbiting(transit))
        val high = hover.map { it.copy(altFt = 13_000) }
        assertFalse(AircraftProjector.isOrbiting(high))
    }

    @Test
    fun pollsFasterWhileAPoliceAircraftIsInRange() {
        val idle = AdsbPollResult(AdsbAircraftClient.STATUS_OK, ok = true, matched = emptyList(), nextPollDelayMs = 30_000L)
        assertEquals(30_000L, AdsbAircraftClient.nextDelayMs(idle))
        val active = idle.copy(matched = listOf(matched(carLat, carLng, 0L)))
        assertEquals(15_000L, AdsbAircraftClient.nextDelayMs(active))
        val backoff = idle.copy(ok = false, nextPollDelayMs = 120_000L, matched = listOf(matched(carLat, carLng, 0L)))
        assertEquals("Errors keep their backoff", 120_000L, AdsbAircraftClient.nextDelayMs(backoff))
    }
}

