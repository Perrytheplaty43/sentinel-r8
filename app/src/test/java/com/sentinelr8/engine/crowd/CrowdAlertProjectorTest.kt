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

    // On I-405 in Bellevue, heading north.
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
        radiusMiles: Double = 5.0
    ): DetectedThreat = CrowdAlertProjector.project(
        listOf(a), carLat, carLng, heading, headingValid, radiusMiles, now,
        currentRoadName = road, sameRoadOnly = sameRoadOnly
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
    fun crossStreetReportRightAtTheCarStaysLive() {
        // An intersection / on-ramp report within 120 m passes even on a different road and crossing heading.
        assertOnRoute(project(alert(30.0, 90.0, street = "NE 8th St", headingDeg = 90.0), road = "I-405"))
        assertOnRoute(project(alert(60.0, 110.0, street = "NE 8th St"), road = "I-405"))
        assertMuted(project(alert(30.0, 400.0, street = "NE 8th St"), road = "I-405"))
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
    fun sabreHeadingCrossStreetIsMutedBeyond150m() {
        assertMuted(project(alert(5.0, 400.0, headingDeg = 90.0)))
        assertMuted(project(alert(5.0, 400.0, headingDeg = 270.0)))
        // Close in, a crossing heading alone does not mute.
        assertOnRoute(project(alert(5.0, 130.0, headingDeg = 90.0)))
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
        assertOnRoute("Right next to the car, bearing says little", project(alert(70.0, 100.0)))
    }

    @Test
    fun farReportsOnACurveAreNotMutedByTheNarrowCone() {
        // Field regression: with no road name, a report 3 km up a curving freeway sat 55 deg off
        // the car's heading and was muted by the 50 deg cone and the 320 m lateral corridor.
        assertOnRoute(project(alert(55.0, 3_000.0)))
        assertMuted("Still muted well off to the side", project(alert(100.0, 3_000.0)))
        assertMuted("Still muted behind", project(alert(180.0, 3_000.0)))
    }

    @Test
    fun stateRouteWithLocalNameFallsBackToGeometry() {
        assertOnRoute(project(alert(2.0, 1_000.0, street = "SR-99 N"), road = "Aurora Avenue North"))
        assertMuted(project(alert(150.0, 1_000.0, street = "SR-99 N"), road = "Aurora Avenue North"))
    }

    @Test
    fun stoppedNeverGuessesOppositeDirection() {
        assertOnRoute(project(alert(2.0, 1_000.0, street = "I-405 S"), road = "I-405", headingValid = false))
        assertOnRoute(project(alert(180.0, 1_000.0, headingDeg = 180.0), headingValid = false))
        assertOnRoute(project(alert(0.0, 500.0), road = null, headingValid = false))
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

    private fun assertOnRoute(message: String, t: DetectedThreat) {
        assertEquals(message, RouteRelevance.ON_ROUTE, t.routeRelevance)
        assertFalse(message, t.isMuted)
    }

    private fun assertMuted(message: String, t: DetectedThreat) {
        assertEquals(message, RouteRelevance.OFF_ROUTE_MUTED, t.routeRelevance)
        assertTrue(message, t.isMuted)
    }
}
