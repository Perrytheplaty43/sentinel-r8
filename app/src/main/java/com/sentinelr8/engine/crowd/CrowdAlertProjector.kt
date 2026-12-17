package com.sentinelr8.engine.crowd

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.intelligence.KnownSiteIndex
import com.sentinelr8.engine.location.GeoMath
import java.util.Locale
import kotlin.math.roundToInt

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
    val confirmed: Boolean = false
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
     */
    fun project(
        raw: List<RawCrowdAlert>,
        userLat: Double,
        userLng: Double,
        vehicleHeadingDegrees: Float,
        headingValid: Boolean,
        radiusMiles: Double,
        nowMs: Long
    ): List<DetectedThreat> {
        val maxDistanceMeters = radiusMiles.coerceIn(MIN_RADIUS_MILES, MAX_RADIUS_MILES) * METERS_PER_MILE
        val results = mutableListOf<DetectedThreat>()

        for (alert in raw) {
            val distMeters = GeoMath.distanceMeters(userLat, userLng, alert.latitude, alert.longitude)
            if (distMeters > maxDistanceMeters) continue

            val compassBearing = GeoMath.bearingDegrees(userLat, userLng, alert.latitude, alert.longitude)
            val relativeBearing = if (headingValid) {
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
                    firstSeenMs = if (alert.pubMillis > 0L) alert.pubMillis else nowMs,
                    lastSeenMs = nowMs,
                    latitude = alert.latitude,
                    longitude = alert.longitude,
                    distanceMeters = distMeters,
                    bearingDegrees = compassBearing,
                    isLockedOut = false,
                    isMuted = false,
                    subtype = alert.subtype,
                    direction = directionEst,
                    distanceEstimate = distanceEst
                )
            )
        }

        return results.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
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

    private fun distanceToSignalBars(distanceMeters: Double, maxDistanceMeters: Double): Int {
        val ratio = (1.0 - (distanceMeters / maxDistanceMeters)).coerceIn(0.0, 1.0)
        return (1 + (ratio * 7.0).roundToInt()).coerceIn(1, 8)
    }
}
