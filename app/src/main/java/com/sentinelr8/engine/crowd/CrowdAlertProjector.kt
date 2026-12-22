package com.sentinelr8.engine.crowd

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.intelligence.KnownSiteIndex
import com.sentinelr8.engine.location.GeoMath
import com.sentinelr8.engine.location.RoadMatchResult
import com.sentinelr8.engine.location.RoadNameNormalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A crowd police report as a SABRE plugin delivered it. Distance and bearing are not stored:
 * [CrowdAlertProjector] recomputes them from the car's current position on every evaluation.
 */
data class RawCrowdAlert(
    /** Unique across plugin sources: `<alert_source>:<alert_id>`. */
    val uuid: String,
    val latitude: Double,
    val longitude: Double,
    /** The SABRE alert type, e.g. POLICE_HIDING (always starts with POLICE). */
    val subtype: String?,
    val street: String?,
    val pubMillis: Long,
    /** True when the plugin reports a crowd confirmation (confirm_ts or n_confirmations). */
    val confirmed: Boolean = false,
    /** SABRE `heading_deg`: the reporter's direction of travel, [0, 360), or null when unknown. */
    val headingDegrees: Double? = null
)

/** Turns crowd reports into [DetectedThreat]s relative to the car: distance, bearing, ahead/behind. */
object CrowdAlertProjector {
    const val METERS_PER_MILE = 1609.344
    const val MIN_RADIUS_MILES = 0.5
    const val MAX_RADIUS_MILES = 15.0
    const val ID_PREFIX = "CROWD:"

    /**
     * @param headingValid false while stopped/crawling: ahead/behind is then unknown (STEADY), so
     * nothing is called out as "ahead" based on a stale heading.
     * @param currentRoadName the road the car is on (reverse geocoded), or null when unknown.
     * @param sameRoadOnly mute reports that are not on the car's road and direction of travel
     * (see [routeRelevance]). Muted reports are still returned, for the HUD and map.
     */
    fun project(
        raw: List<RawCrowdAlert>,
        userLat: Double,
        userLng: Double,
        vehicleHeadingDegrees: Float,
        headingValid: Boolean,
        radiusMiles: Double,
        nowMs: Long,
        currentRoadName: String? = null,
        sameRoadOnly: Boolean = true,
        speedMph: Float = 0f,
        lastHeadingDegrees: Float? = null,
        parkedQuietRadiusM: Double? = null
    ): List<DetectedThreat> {
        val maxDistanceMeters = (if (radiusMiles.isNaN()) MAX_RADIUS_MILES else radiusMiles)
            .coerceIn(MIN_RADIUS_MILES, MAX_RADIUS_MILES) * METERS_PER_MILE
        // A non-finite heading is no heading: NaN would silently pass every corridor comparison.
        val liveHeadingValid = headingValid && vehicleHeadingDegrees.isFinite()
        val retainedHeading = lastHeadingDegrees?.takeIf { it.isFinite() }
        val results = mutableListOf<DetectedThreat>()

        for (alert in raw) {
            val distMeters = GeoMath.distanceMeters(userLat, userLng, alert.latitude, alert.longitude)
            // NaN (bad fix) would pass the radius check and then crash roundToInt() below.
            if (!distMeters.isFinite() || distMeters > maxDistanceMeters) continue

            val compassBearing = GeoMath.bearingDegrees(userLat, userLng, alert.latitude, alert.longitude)
            val relativeBearing = if (liveHeadingValid) {
                computeRelativeBearing(compassBearing, vehicleHeadingDegrees.toDouble())
            } else {
                null
            }
            val trend = if (relativeBearing == null) {
                ApproachTrend.STEADY
            } else {
                when {
                    relativeBearing <= 60.0 || relativeBearing >= 300.0 -> ApproachTrend.APPROACHING
                    relativeBearing in 120.0..240.0 -> ApproachTrend.RECEDING
                    else -> ApproachTrend.STEADY
                }
            }
            val directionEst = DirectionEstimate(
                relative = KnownSiteIndex.relativeDirectionFromBearing(relativeBearing),
                source = DirectionSource.EXACT_GPS,
                relativeBearingDeg = relativeBearing,
                compassBearingDeg = compassBearing,
                // Crowd reports are placed by hand on a phone map: treat them as ~100 m accurate.
                angularUncertaintyDeg = KnownSiteIndex.positionalUncertaintyDeg(distMeters, positionErrorM = 100.0),
                confidence = 0.95f
            )
            val distanceEst = DistanceEstimate(
                meters = distMeters,
                minMeters = distMeters,
                maxMeters = distMeters,
                isExact = true,
                source = DirectionSource.EXACT_GPS
            )

            val confidence = when {
                alert.subtype.equals("POLICE_WITH_MOBILE_CAMERA", ignoreCase = true) -> ConfidenceLevel.HIGH
                alert.confirmed -> ConfidenceLevel.HIGH
                else -> ConfidenceLevel.MEDIUM
            }

            val bars = distanceToSignalBars(distMeters, maxDistanceMeters)
            val syntheticRssi = (-90.0 + ((bars - 1) / 7.0) * 45.0)
            val labelBase = formatSubtypeLabel(alert.subtype)
            val displayName = if (alert.street != null) "$labelBase · ${alert.street}" else labelBase
            val id = ID_PREFIX + alert.uuid
            val offRoute = sameRoadOnly && routeRelevance(
                distMeters = distMeters,
                relativeBearing = relativeBearing,
                compassBearing = compassBearing,
                vehicleHeadingDegrees = vehicleHeadingDegrees,
                headingValid = liveHeadingValid,
                alertHeadingDegrees = alert.headingDegrees,
                currentRoadName = currentRoadName,
                alertStreet = alert.street,
                speedMph = speedMph,
                lastHeadingDegrees = retainedHeading
            ) == RouteRelevance.OFF_ROUTE_MUTED

            results.add(
                DetectedThreat(
                    id = id,
                    macOrId = id,
                    displayName = displayName,
                    vendor = alert.street ?: "Crowd report",
                    category = ThreatCategory.CROWD_POLICE,
                    confidence = confidence,
                    source = SignalSource.CROWD,
                    rawRssi = syntheticRssi.roundToInt(),
                    smoothedRssi = syntheticRssi,
                    signalBars = bars,
                    trend = trend,
                    // A report "from the future" (plugin clock or unit mix-up) is shown as reported now.
                    firstSeenMs = if (alert.pubMillis in 1L..nowMs) alert.pubMillis else nowMs,
                    lastSeenMs = nowMs,
                    latitude = alert.latitude,
                    longitude = alert.longitude,
                    distanceMeters = distMeters,
                    bearingDegrees = compassBearing,
                    isLockedOut = false,
                    isMuted = offRoute,
                    subtype = alert.subtype,
                    direction = directionEst,
                    distanceEstimate = distanceEst,
                    routeRelevance = if (offRoute) RouteRelevance.OFF_ROUTE_MUTED else RouteRelevance.ON_ROUTE,
                    // Parked: far reports stay on the HUD and map but are never voiced or beeped.
                    hudOnly = parkedQuietRadiusM != null && distMeters > parkedQuietRadiusM
                )
            )
        }

        return results.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
    }

    /**
     * Is a crowd report on the car's route? Returns [RouteRelevance.ON_ROUTE] or
     * [RouteRelevance.OFF_ROUTE_MUTED]. Anything uncertain stays ON_ROUTE: a missed mute costs a
     * callout, a wrong mute costs a missed police report.
     *
     * - Heading invalid (stopped/crawling): when [lastHeadingDegrees] is provided (e.g. a recent
     *   valid heading retained through a red-light stop), Layers A/B/C still filter against it.
     *   Without any heading (cold start / parked), no opposite-direction guesses are made and only
     *   reports on clearly different roads beyond [STOPPED_DIFFERENT_ROAD_M] are muted.
     * - Layer A, SABRE `heading_deg` vs the car's heading: opposite (>= [OPPOSITE_HEADING_DEG]) is
     *   muted; crossing ([CROSS_HEADING_MIN_DEG] up to opposite) is muted beyond [CROSS_STREET_MIN_M].
     * - Layer B, road names ([RoadNameNormalizer.compareRoads]): opposite carriageway is muted; a
     *   different road is muted beyond [DIFFERENT_ROAD_MIN_M] (and always at freeway speed); the
     *   same road and direction is on route unless it is already behind.
     * - Layer C, forward corridor (no usable road names): behind, outside the forward cone, or
     *   laterally beyond a smooth speed-aware corridor is muted.
     */
    fun routeRelevance(
        distMeters: Double,
        relativeBearing: Double?,
        vehicleHeadingDegrees: Float,
        headingValid: Boolean,
        alertHeadingDegrees: Double?,
        currentRoadName: String?,
        alertStreet: String?,
        speedMph: Float = 0f,
        lastHeadingDegrees: Float? = null,
        compassBearing: Double? = null
    ): RouteRelevance {
        val useLiveHeading = headingValid && relativeBearing != null
        val useRetainedHeading = !useLiveHeading && lastHeadingDegrees != null && compassBearing != null
        val effectiveHeadingValid = useLiveHeading || useRetainedHeading
        val effectiveHeadingDeg = if (useLiveHeading) vehicleHeadingDegrees else (lastHeadingDegrees ?: vehicleHeadingDegrees)
        val effectiveRelBearing = when {
            useLiveHeading -> relativeBearing!!
            useRetainedHeading -> computeRelativeBearing(compassBearing!!, lastHeadingDegrees!!.toDouble())
            else -> null
        }

        val roadMatch = RoadNameNormalizer.compareRoads(
            currentRoadName, alertStreet, effectiveHeadingDeg, effectiveHeadingValid, speedMph
        )

        if (!effectiveHeadingValid || effectiveRelBearing == null) {
            // No heading at all: the route is unknown, so only nearby reports can be "on it". An
            // unbounded fallback made every report in the 3 mi radius ON_ROUTE in a parking lot
            // (no heading, road lookup empty) and voiced them all.
            return when (roadMatch) {
                RoadMatchResult.DIFFERENT_ROAD ->
                    if (distMeters > STOPPED_DIFFERENT_ROAD_M) RouteRelevance.OFF_ROUTE_MUTED else RouteRelevance.ON_ROUTE
                RoadMatchResult.UNKNOWN ->
                    if (distMeters > NO_HEADING_UNKNOWN_ROAD_MAX_M) RouteRelevance.OFF_ROUTE_MUTED else RouteRelevance.ON_ROUTE
                else ->
                    if (distMeters > NO_HEADING_SAME_ROAD_MAX_M) RouteRelevance.OFF_ROUTE_MUTED else RouteRelevance.ON_ROUTE
            }
        }

        // Layer A: the reporter's direction of travel.
        if (alertHeadingDegrees != null) {
            val diff = RoadNameNormalizer.angularDifference(alertHeadingDegrees, effectiveHeadingDeg.toDouble())
            if (diff >= OPPOSITE_HEADING_DEG) return RouteRelevance.OFF_ROUTE_MUTED
            if (diff >= CROSS_HEADING_MIN_DEG && distMeters > CROSS_STREET_MIN_M) return RouteRelevance.OFF_ROUTE_MUTED
        }

        // Layer B: road names.
        val isFreeway = speedMph >= RoadNameNormalizer.FREEWAY_SPEED_MPH
        when (roadMatch) {
            RoadMatchResult.SAME_ROAD_OPPOSITE_DIR -> return RouteRelevance.OFF_ROUTE_MUTED
            RoadMatchResult.DIFFERENT_ROAD -> return if (isFreeway || distMeters > DIFFERENT_ROAD_MIN_M) {
                RouteRelevance.OFF_ROUTE_MUTED
            } else {
                RouteRelevance.ON_ROUTE
            }
            RoadMatchResult.SAME_ROAD_SAME_DIR -> return if (
                distMeters > SAME_ROAD_BEHIND_MIN_M &&
                effectiveRelBearing in SAME_ROAD_BEHIND_FROM_DEG..SAME_ROAD_BEHIND_TO_DEG
            ) {
                RouteRelevance.OFF_ROUTE_MUTED
            } else {
                RouteRelevance.ON_ROUTE
            }
            RoadMatchResult.UNKNOWN -> Unit
        }

        // Layer C: forward geometry corridor (smooth, speed-aware, no 1,500 m step jump).
        if (effectiveRelBearing in CORRIDOR_BEHIND_FROM_DEG..CORRIDOR_BEHIND_TO_DEG && distMeters > CORRIDOR_BEHIND_MIN_M) {
            return RouteRelevance.OFF_ROUTE_MUTED
        }
        // Reports are placed by hand: right on top of the car the bearing says little.
        if (distMeters <= DIFFERENT_ROAD_MIN_M) return RouteRelevance.ON_ROUTE

        val offAxisDeg = RoadNameNormalizer.angularDifference(effectiveRelBearing, 0.0)
        val rad = Math.toRadians(effectiveRelBearing)
        val fwdM = (distMeters * cos(rad)).coerceAtLeast(0.0)
        val lateralM = abs(distMeters * sin(rad))

        if (!isFreeway) {
            if (offAxisDeg > CITY_CORRIDOR_CONE_HALF_DEG) return RouteRelevance.OFF_ROUTE_MUTED
            val halfWidth = (CORRIDOR_BASE_HALF_WIDTH_M + CORRIDOR_WIDENING_PER_M * fwdM)
                .coerceIn(CORRIDOR_BASE_HALF_WIDTH_M, CITY_CORRIDOR_MAX_HALF_WIDTH_M)
            return if (lateralM > halfWidth) RouteRelevance.OFF_ROUTE_MUTED else RouteRelevance.ON_ROUTE
        }

        // Freeway speed: tight lateral corridor up to CORRIDOR_CONE_MAX_M, then smoothly widen the
        // angular cone to FAR_CONE_HALF_DEG by CORRIDOR_FAR_RAMP_END_M for sweeping highway curves.
        if (distMeters <= CORRIDOR_CONE_MAX_M) {
            if (offAxisDeg > CORRIDOR_CONE_HALF_DEG) return RouteRelevance.OFF_ROUTE_MUTED
            val halfWidth = (CORRIDOR_BASE_HALF_WIDTH_M + CORRIDOR_WIDENING_PER_M * fwdM)
                .coerceIn(CORRIDOR_BASE_HALF_WIDTH_M, CORRIDOR_MAX_HALF_WIDTH_M)
            return if (lateralM > halfWidth) RouteRelevance.OFF_ROUTE_MUTED else RouteRelevance.ON_ROUTE
        }
        val baseDegAtMax = Math.toDegrees(asin((CORRIDOR_MAX_HALF_WIDTH_M / CORRIDOR_CONE_MAX_M).coerceIn(0.0, 1.0)))
        val ramp = ((distMeters - CORRIDOR_CONE_MAX_M) / (CORRIDOR_FAR_RAMP_END_M - CORRIDOR_CONE_MAX_M)).coerceIn(0.0, 1.0)
        val allowedDeg = baseDegAtMax + ramp * (FAR_CONE_HALF_DEG - baseDegAtMax)
        return if (offAxisDeg > allowedDeg) RouteRelevance.OFF_ROUTE_MUTED else RouteRelevance.ON_ROUTE
    }

    /** Relative bearing in [0, 360) where 0 is dead ahead, 90 is right, 180 is behind, 270 is left. */
    fun computeRelativeBearing(targetCompassBearing: Double, vehicleHeadingDegrees: Double): Double {
        return ((targetCompassBearing - vehicleHeadingDegrees) % 360.0 + 360.0) % 360.0
    }

    fun formatSubtypeLabel(subtype: String?): String = when (subtype?.uppercase(Locale.US)) {
        "POLICE_HIDING", "POLICE_HIDDEN" -> "Police Hiding"
        "POLICE_VISIBLE" -> "Police Visible"
        "POLICE_WITH_MOBILE_CAMERA" -> "Mobile Speed Camera"
        else -> "Police Reported"
    }

    const val STOPPED_DIFFERENT_ROAD_M = 150.0
    /** No heading and no road match: only reports this close are treated as on route. */
    const val NO_HEADING_UNKNOWN_ROAD_MAX_M = 800.0
    /** No heading but the same road (direction unknown): on route up to about a mile. */
    const val NO_HEADING_SAME_ROAD_MAX_M = 1_600.0
    /** Parked: crowd reports farther than this are shown but never voiced or beeped. */
    const val PARKED_QUIET_RADIUS_M = 400.0
    const val OPPOSITE_HEADING_DEG = 125.0
    const val CROSS_HEADING_MIN_DEG = 55.0
    const val CROSS_STREET_MIN_M = 60.0
    /** Different-road reports closer than this stay live below freeway speed (intersections). */
    const val DIFFERENT_ROAD_MIN_M = 50.0
    const val SAME_ROAD_BEHIND_MIN_M = 100.0
    const val SAME_ROAD_BEHIND_FROM_DEG = 125.0
    const val SAME_ROAD_BEHIND_TO_DEG = 235.0
    const val CORRIDOR_BEHIND_FROM_DEG = 120.0
    const val CORRIDOR_BEHIND_TO_DEG = 240.0
    const val CORRIDOR_BEHIND_MIN_M = 80.0
    const val CORRIDOR_CONE_HALF_DEG = 50.0
    const val CITY_CORRIDOR_CONE_HALF_DEG = 35.0
    const val CORRIDOR_BASE_HALF_WIDTH_M = 90.0
    const val CORRIDOR_WIDENING_PER_M = 0.16
    const val CORRIDOR_MAX_HALF_WIDTH_M = 320.0
    const val CITY_CORRIDOR_MAX_HALF_WIDTH_M = 400.0
    /** Above this distance at freeway speed, the cone ramps smoothly toward [FAR_CONE_HALF_DEG]. */
    const val CORRIDOR_CONE_MAX_M = 1_500.0
    const val CORRIDOR_FAR_RAMP_END_M = 3_000.0
    const val FAR_CONE_HALF_DEG = 60.0

    private fun distanceToSignalBars(distanceMeters: Double, maxDistanceMeters: Double): Int {
        val ratio = (1.0 - (distanceMeters / maxDistanceMeters)).coerceIn(0.0, 1.0)
        return (1 + (ratio * 7.0).roundToInt()).coerceIn(1, 8)
    }
}
