package com.sentinelr8.engine.crowd

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.engine.location.GeoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class CrowdAlertProjectorTest {

    // Neutral synthetic position heading north.
    private val carLat = 47.6101
    private val carLng = -122.1880
    private val now = 1_800_000_000_000L

    /** A point [distM] from the car along compass [bearingDeg]. */
    private fun at(bearingDeg: Double, distM: Double): Pair<Double, Double> {
        val r = 6_371_000.0
        val br = Math.toRadians(bearingDeg)
        val lat1 = Math.toRadians(carLat)
        val lon1 = Math.toRadians(carLng)
        val d = distM / r
        val lat2 = asin(sin(lat1) * cos(d) + cos(lat1) * sin(d) * cos(br))
        val lon2 = lon1 + atan2(sin(br) * sin(d) * cos(lat1), cos(d) - sin(lat1) * sin(lat2))
        return Math.toDegrees(lat2) to Math.toDegrees(lon2)
    }

    private fun alert(
        bearingDeg: Double,
        distM: Double,
        street: String? = null,
        headingDeg: Double? = null,
        id: String = "a"
    ): RawCrowdAlert {
        val (lat, lng) = at(bearingDeg, distM)
        return RawCrowdAlert(
            uuid = "waze:$id", latitude = lat, longitude = lng, subtype = "POLICE_HIDING",
            street = street, pubMillis = now, headingDegrees = headingDeg
        )
    }

    private fun project(
        a: RawCrowdAlert,
        road: String? = null,
        heading: Float = 0f,
        headingValid: Boolean = true,
        sameRoadOnly: Boolean = true,
        radiusMiles: Double = 5.0,
        speedMph: Float = 0f,
        lastHeadingDegrees: Float? = null
    ): DetectedThreat = CrowdAlertProjector.project(
        listOf(a), carLat, carLng, heading, headingValid, radiusMiles, now,
        currentRoadName = road, sameRoadOnly = sameRoadOnly,
        speedMph = speedMph, lastHeadingDegrees = lastHeadingDegrees
    ).single()

    private fun assertOnRoute(t: DetectedThreat) {
        assertEquals(RouteRelevance.ON_ROUTE, t.routeRelevance)
        assertFalse(t.isMuted)
    }

    private fun assertMuted(t: DetectedThreat) {
        assertEquals(RouteRelevance.OFF_ROUTE_MUTED, t.routeRelevance)
        assertTrue(t.isMuted)
    }

    @Test
    fun sameInterstateSameDirectionIsOnRoute() {
        assertOnRoute(project(alert(1.0, 2_000.0, street = "I-405 N"), road = "Interstate 405"))
    }

    @Test
    fun oppositeCarriagewayOfSameInterstateIsMuted() {
        assertMuted(project(alert(2.0, 1_000.0, street = "I-405 S"), road = "I-405"))
    }

    @Test
    fun crossStreetMilesAheadWhileOnInterstateIsMuted() {
        val t = project(alert(10.0, 2.9 * CrowdAlertProjector.METERS_PER_MILE, street = "NE 116th St"), road = "I-405 N")
        assertMuted(t)
        // Still listed (for the dimmed HUD row and the map), with its real distance.
        assertEquals(2.9 * CrowdAlertProjector.METERS_PER_MILE, t.distanceMeters!!, 15.0)
    }

    @Test
    fun crossStreetReportRightAtTheCarStaysLiveBelowFreewaySpeedOnly() {
        // Below freeway speed, an intersection report within 50 m stays live; 90 m and 110 m mute.
        assertOnRoute(project(alert(30.0, 40.0, street = "NE 8th St", headingDeg = 90.0), road = "I-405", speedMph = 25f))
        assertMuted(project(alert(60.0, 90.0, street = "NE 8th St"), road = "I-405", speedMph = 25f))
        assertMuted(project(alert(30.0, 400.0, street = "NE 8th St"), road = "I-405", speedMph = 25f))
        // At freeway speed (>= 45 mph), even a 40 m different-road overpass report is muted.
        assertMuted(project(alert(30.0, 40.0, street = "NE 8th St"), road = "I-405", speedMph = 60f))
    }

    @Test
    fun sabreHeadingOppositeDirectionIsMuted() {
        assertMuted(project(alert(0.0, 800.0, headingDeg = 180.0)))
        assertMuted(project(alert(0.0, 80.0, headingDeg = 175.0)))
        assertMuted("Opposite heading beats a same-road name",
            project(alert(0.0, 800.0, street = "I-405", headingDeg = 185.0), road = "I-405"))
        assertOnRoute(project(alert(0.0, 800.0, headingDeg = 5.0)))
        assertOnRoute(project(alert(0.0, 800.0, headingDeg = 50.0)))
    }

    @Test
    fun sabreHeadingCrossStreetIsMutedBeyond60m() {
        assertMuted(project(alert(5.0, 400.0, headingDeg = 90.0)))
        assertMuted(project(alert(5.0, 130.0, headingDeg = 90.0)))
        assertMuted(project(alert(5.0, 400.0, headingDeg = 270.0)))
        // Very close in (<= 60 m), a crossing heading alone does not mute.
        assertOnRoute(project(alert(5.0, 50.0, headingDeg = 90.0)))
    }

    @Test
    fun sameRoadButBehindIsMuted() {
        assertMuted(project(alert(180.0, 300.0, street = "I-405 N"), road = "I-405"))
        assertOnRoute("Just behind, within 100 m", project(alert(180.0, 90.0, street = "I-405 N"), road = "I-405"))
        // Curving road: same name off to the side ahead is still on route.
        assertOnRoute(project(alert(70.0, 1_500.0, street = "I-405 N"), road = "I-405"))
    }

    @Test
    fun offlineCorridorFallback() {
        // No road names, no SABRE heading: geometry only.
        assertOnRoute(project(alert(3.0, 1_500.0)))
        // Parallel road ~500 m off-axis: 1000 m ahead, 500 m to the right.
        val parallel = alert(Math.toDegrees(atan2(500.0, 1_000.0)), Math.hypot(1_000.0, 500.0))
        assertMuted(project(parallel))
        assertMuted(project(alert(180.0, 600.0)))
        assertMuted("Outside the forward cone", project(alert(80.0, 300.0)))
        assertOnRoute("Corridor widens with distance", project(alert(8.0, 1_200.0)))
        assertOnRoute("Right on top of the car, bearing says little", project(alert(70.0, 40.0)))
        assertMuted("100 m to the side is outside the tightened near-field gate", project(alert(70.0, 100.0)))
    }

    @Test
    fun farReportsOnACurveAreNotMutedAtFreewaySpeedWithoutCliffJump() {
        // Field regression: at freeway speed, a report 3 km up a curving freeway at 55 deg off
        // the car's heading stays ON_ROUTE, while 70 deg is muted (tightened from 75 deg).
        assertOnRoute(project(alert(55.0, 3_000.0), speedMph = 60f))
        assertMuted("Tightened from 75 deg to 60 deg", project(alert(70.0, 3_000.0), speedMph = 60f))
        assertMuted("Still muted well off to the side", project(alert(100.0, 3_000.0), speedMph = 60f))
        assertMuted("Still muted behind", project(alert(180.0, 3_000.0), speedMph = 60f))

        // No 1,500 m cliff discontinuity: a report 35 deg off-axis at 1,501 m stays muted at both speeds.
        assertMuted("No cliff jump at 1,501 m on freeway", project(alert(35.0, 1_501.0), speedMph = 60f))
        assertMuted("City speed caps corridor width smoothly", project(alert(20.0, 2_000.0), speedMph = 30f))
        assertMuted("City speed caps cone at 35 deg", project(alert(55.0, 3_000.0), speedMph = 30f))
        assertOnRoute("City speed keeps straight-ahead arterial live", project(alert(4.0, 2_500.0), speedMph = 30f))
    }

    @Test
    fun retainedHeadingFiltersWhileStoppedAtARedLight() {
        // Stopped (headingValid=false) WITH a retained heading from approaching the light:
        // opposite carriageway, opposite heading, and behind reports stay muted.
        assertMuted(project(alert(2.0, 1_000.0, street = "I-405 S"), road = "I-405", headingValid = false, lastHeadingDegrees = 0f))
        assertMuted(project(alert(0.0, 800.0, headingDeg = 180.0), headingValid = false, lastHeadingDegrees = 0f))
        assertMuted(project(alert(180.0, 600.0), road = null, headingValid = false, lastHeadingDegrees = 0f))
        assertOnRoute(project(alert(0.0, 800.0, street = "I-405 N"), road = "I-405", headingValid = false, lastHeadingDegrees = 0f))
    }

    @Test
    fun stateRouteWithLocalNameFallsBackToGeometry() {
        assertOnRoute(project(alert(2.0, 1_000.0, street = "SR-99 N"), road = "Aurora Avenue North"))
        assertMuted(project(alert(150.0, 1_000.0, street = "SR-99 N"), road = "Aurora Avenue North"))
    }

    @Test
    fun stoppedNeverGuessesOppositeDirection() {
        assertOnRoute(project(alert(2.0, 1_000.0, street = "I-405 S"), road = "I-405", headingValid = false))
        assertOnRoute(project(alert(180.0, 700.0, headingDeg = 180.0), headingValid = false))
        assertOnRoute(project(alert(0.0, 500.0), road = null, headingValid = false))
        // No heading and no road (parked in a lot, Dec 21): far reports are not "on route".
        assertMuted(project(alert(0.0, 2_600.0, street = "I-405 N Exp Toll Ln"), road = null, headingValid = false))
        // Clearly a different road and not right here: muted even while stopped.
        assertMuted(project(alert(90.0, 400.0, street = "NE 116th St"), road = "I-405", headingValid = false))
        assertOnRoute(project(alert(90.0, 140.0, street = "NE 116th St"), road = "I-405", headingValid = false))
    }

    @Test
    fun sameRoadOnlyOffPassesEverything() {
        val cases = listOf(
            alert(2.0, 1_000.0, street = "I-405 S") to "I-405",
            alert(10.0, 4_600.0, street = "NE 116th St") to "I-405 N",
            alert(0.0, 800.0, headingDeg = 180.0) to null,
            alert(180.0, 600.0) to null
        )
        for ((a, road) in cases) assertOnRoute(project(a, road = road, sameRoadOnly = false))
    }

    @Test
    fun defaultParametersKeepOldCallersWorking() {
        val list = CrowdAlertProjector.project(
            listOf(alert(0.0, 1_000.0, id = "ahead"), alert(180.0, 1_000.0, id = "behind")),
            carLat, carLng, 0f, true, 3.0, now
        )
        assertEquals(listOf("CROWD:waze:ahead", "CROWD:waze:behind"), list.map { it.id }.sorted())
        assertEquals(RouteRelevance.ON_ROUTE, list.first { it.id.endsWith("ahead") }.routeRelevance)
        assertEquals(RouteRelevance.OFF_ROUTE_MUTED, list.first { it.id.endsWith("behind") }.routeRelevance)
    }

    @Test
    fun mutedAlertsStayInTheListAndRadiusStillApplies() {
        val list = CrowdAlertProjector.project(
            listOf(
                alert(0.0, 1_000.0, street = "I-405 N", id = "on"),
                alert(2.0, 1_000.0, street = "I-405 S", id = "opp"),
                alert(0.0, 10_000.0, street = "I-405 N", id = "far")
            ),
            carLat, carLng, 0f, true, 3.0, now, currentRoadName = "I-405"
        )
        assertEquals(setOf("CROWD:waze:on", "CROWD:waze:opp"), list.map { it.id }.toSet())
        assertEquals(1, list.count { it.isMuted })
        // Sanity check of the test geometry helper.
        val (lat, lng) = at(0.0, 1_000.0)
        assertEquals(1_000.0, GeoMath.distanceMeters(carLat, carLng, lat, lng), 0.5)
    }

    @Test
    fun nonFiniteHeadingIsNoHeadingAndABadFixDoesNotCrash() {
        val t = project(alert(180.0, 600.0), heading = Float.NaN, headingValid = true)
        assertEquals(com.sentinelr8.domain.model.ApproachTrend.STEADY, t.trend)
        assertEquals(null, t.direction.relativeBearingDeg)
        // A NaN retained heading is ignored too, rather than passing every corridor comparison.
        assertOnRoute(project(alert(180.0, 600.0), headingValid = false, lastHeadingDegrees = Float.NaN))
        // NaN position: skipped instead of crashing roundToInt() on the 1 s tick.
        assertTrue(
            CrowdAlertProjector.project(listOf(alert(0.0, 500.0)), Double.NaN, carLng, 0f, true, 3.0, now).isEmpty()
        )
    }

    @Test
    fun aReportFromTheFutureIsShownAsReportedNow() {
        val a = alert(0.0, 500.0).copy(pubMillis = now + 3_600_000L)
        assertEquals(now, project(a).firstSeenMs)
        assertEquals(now - 60_000L, project(a.copy(pubMillis = now - 60_000L)).firstSeenMs)
    }

    private fun assertOnRoute(message: String, t: DetectedThreat) {
        assertEquals(message, RouteRelevance.ON_ROUTE, t.routeRelevance)
        assertFalse(message, t.isMuted)
    }

    private fun assertMuted(message: String, t: DetectedThreat) {
        assertEquals(message, RouteRelevance.OFF_ROUTE_MUTED, t.routeRelevance)
        assertTrue(message, t.isMuted)
    }
}
