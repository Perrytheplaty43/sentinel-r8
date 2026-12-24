package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.location.GeoMath
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

data class KnownSite(
    val macOrId: String,
    val label: String,
    val vendor: String,
    val category: ThreatCategory,
    val latitude: Double,
    val longitude: Double,
    val sightingCount: Int,
    val peakRssi: Int,
    /**
     * Every sighting behind this spot came from a rule that is only a low-confidence hint (a
     * generic radio module that consumer gadgets carry too). Such a spot is shown, at low
     * confidence, and never sounded. Field (Dec 21-23): one second of such a hint at -84 dBm
     * became a spot that was announced by voice on every later pass.
     */
    val weak: Boolean = false,
    /** What the spot rests on, for the detail view; null for a spot learned from the phone's own sightings. */
    val evidence: String? = null
)

/**
 * Pure Kotlin spatial index of previously observed fixed ALPR / custom stationary emitters.
 * Enables early exact-GPS bearing & distance warnings before RF packets arrive, and co-fusion
 * with live RF bars when passing the site.
 */
object KnownSiteIndex {

    const val CLUSTER_RADIUS_METERS = 75.0
    const val AHEAD_RANGE_METERS = 800.0
    const val PASSING_RANGE_METERS = 150.0
    private const val FIXED_ALPR_SINGLE_RSSI_THRESHOLD = -85
    private const val MS_PER_DAY = 86_400_000L
    private const val METERS_PER_DEG_LAT = 111_320.0

    /**
     * 1-sigma position error of a learned site. The stored point is the CAR's position at peak RSSI
     * (closest approach on the road, +/- GPS error), not the emitter itself, which usually sits
     * 5-30 m off the travel lane.
     */
    const val SITE_POSITION_ERROR_M = 25.0

    /** True when [record] would still be logged under the same, enabled rule today. */
    fun stillMatchesCurrentRule(record: SightingRecord, rulesById: Map<String, SignatureRule>): Boolean {
        val rule = rulesById[record.ruleId ?: return false] ?: return false
        if (!rule.enabled || rule.category != record.category) return false
        val evidence = record.matchEvidence?.trim().orEmpty()
        if (!evidence.startsWith("OUI")) return true
        // "OUI 9C:53:22" / "OUI-28 1C:82:59:D": the prefix must still be in the rule.
        val prefix = hexOnly(evidence.substringAfter(' ', ""))
        if (prefix.isEmpty()) return true
        return rule.ouiPrefixes.any { hexOnly(it) == prefix } &&
            hexOnly(record.macOrId).startsWith(prefix)
    }

    private fun hexOnly(s: String): String = buildString {
        for (ch in s) if (ch.isDigit() || ch.uppercaseChar() in 'A'..'F') append(ch.uppercaseChar())
    }

    /**
     * Honest bearing uncertainty (deg) for a target whose position is only known to within
     * [positionErrorM]: atan(err / distance), clamped to [5, 60]. Far sites keep a tight
     * (exact-bearing) pinpoint; when passing close, the HUD falls back to a wedge.
     */
    fun positionalUncertaintyDeg(distanceMeters: Double, positionErrorM: Double = SITE_POSITION_ERROR_M): Double =
        Math.toDegrees(atan2(positionErrorM, distanceMeters.coerceAtLeast(0.1))).coerceIn(5.0, 60.0)

    /**
     * Builds the qualified list of known stationary sites from historical sighting records:
     *  - `FIXED_ALPR`: qualifies if `peakRssi >= -85` OR `>= 2` sightings within 75 m.
     *  - `CUSTOM`: qualifies if `>= 2` sightings on distinct UTC days within 75 m.
     *  - Computes a peak-RSSI weighted centroid.
     *  - Excludes sites whose MAC is locked out at that location.
     */
    fun build(
        records: List<SightingRecord>,
        lockouts: List<LockoutEntry>,
        /**
         * The current effective rules. When given, a sighting only counts if the rule that logged it
         * still exists, is enabled, has the same category and (for OUI evidence) still lists that
         * prefix. Field data: two Dec 14 rows logged 9C:53:22 as "Flock Safety ALPR" before that
         * OUI was dropped from the Flock rule, and the site kept alerting as a ghost camera.
         * Rows from before rule ids were logged (ruleId null) are skipped. Null: no validation.
         */
        rules: List<SignatureRule>? = null
    ): List<KnownSite> {
        val rulesById = rules?.associateBy { it.id }
        val candidates = records.filter { r ->
            r.latitude != null &&
                r.longitude != null &&
                (r.category == ThreatCategory.FIXED_ALPR || r.category == ThreatCategory.CUSTOM) &&
                (rulesById == null || stillMatchesCurrentRule(r, rulesById))
        }
        if (candidates.isEmpty()) return emptyList()

        // Wi-Fi radios of one access point are one device ([BssidFamily]): the fusion engine logs a
        // router under whichever radio it heard first, so one camera's rows can be split across its
        // BSSIDs. Grouped per MAC they became two sites (two LOCAL_MAP alerts for one camera), each
        // with half the sightings.
        val byDevice = candidates.groupBy { siteGroupKey(it) }
        val sites = mutableListOf<KnownSite>()

        for (group in byDevice.values) {
            val family = wifiFamily(group.first())
            val remaining = group.toMutableList()
            while (remaining.isNotEmpty()) {
                // Anchor on the strongest remaining sighting and peel everything within 75 m of it.
                val anchor = remaining.maxByOrNull { it.peakRssi } ?: break
                val anchorLat = anchor.latitude!!
                val anchorLon = anchor.longitude!!
                val cluster = remaining.filter { r ->
                    GeoMath.distanceMeters(anchorLat, anchorLon, r.latitude!!, r.longitude!!) <= CLUSTER_RADIUS_METERS
                }
                if (cluster.isEmpty()) break
                remaining.removeAll(cluster.toSet())

                val category = anchor.category
                val peakRssi = cluster.maxOf { it.peakRssi }

                val qualified = when (category) {
                    ThreatCategory.FIXED_ALPR ->
                        peakRssi >= FIXED_ALPR_SINGLE_RSSI_THRESHOLD || cluster.size >= 2
                    ThreatCategory.CUSTOM -> {
                        val distinctDays = cluster.map { it.timestampMs / MS_PER_DAY }.toSet().size
                        cluster.size >= 2 && distinctDays >= 2
                    }
                    else -> false
                }
                if (!qualified) continue

                // Peak-RSSI weighted centroid (linear power weighting strongly favors closest passes).
                var wSum = 0.0
                var latSum = 0.0
                var lonSum = 0.0
                for (r in cluster) {
                    val w = 10.0.pow(((r.peakRssi + 100.0) / 10.0).coerceIn(0.0, 8.0))
                    wSum += w
                    latSum += w * r.latitude!!
                    lonSum += w * r.longitude!!
                }
                val centroidLat = if (wSum > 0.0) latSum / wSum else anchorLat
                val centroidLon = if (wSum > 0.0) lonSum / wSum else anchorLon

                val clusterMacs = cluster.mapTo(HashSet()) { it.macOrId.uppercase(Locale.US) }
                val isLockedOut = lockouts.any { l ->
                    (l.macOrId.uppercase(Locale.US) in clusterMacs ||
                        (family != null && BssidFamily.familyKey(l.macOrId) == family)) &&
                        GeoMath.distanceMeters(centroidLat, centroidLon, l.latitude, l.longitude) <= l.radiusMeters
                }
                if (isLockedOut) continue

                val newest = cluster.maxByOrNull { it.timestampMs } ?: anchor
                val weak = rulesById != null && cluster.all { r ->
                    rulesById[r.ruleId]?.baseConfidence == ConfidenceLevel.LOW
                }
                sites.add(
                    KnownSite(
                        // Lowest address of the device's radios: stable across rebuilds, so the
                        // LOCAL_MAP id (and its alert encounter) does not change with each new row.
                        macOrId = clusterMacs.min(),
                        label = newest.label,
                        vendor = newest.vendor,
                        category = category,
                        latitude = centroidLat,
                        longitude = centroidLon,
                        sightingCount = cluster.size,
                        peakRssi = peakRssi,
                        weak = weak
                    )
                )
            }
        }

        return sites
    }

    /** [BssidFamily] key of a Wi-Fi sighting; null for BLE / other sources or malformed addresses. */
    private fun wifiFamily(record: SightingRecord): String? =
        if (record.source == SignalSource.WIFI) BssidFamily.familyKey(record.macOrId) else null

    /** Sites are learned per device: per access point for Wi-Fi, per address otherwise. */
    private fun siteGroupKey(record: SightingRecord): String =
        wifiFamily(record)?.let { "WIFI:$it" } ?: record.macOrId.uppercase(Locale.US)

    /**
     * Projects nearby known sites into `SignalSource.LOCAL_MAP` threats with exact GPS direction
     * and distance. Includes sites within 800 m ahead or 150 m passing.
     */
    fun projectNearby(
        sites: List<KnownSite>,
        lat: Double,
        lon: Double,
        headingDeg: Float,
        headingValid: Boolean,
        nowMs: Long
    ): List<DetectedThreat> {
        if (sites.isEmpty()) return emptyList()

        val latDelta = AHEAD_RANGE_METERS / METERS_PER_DEG_LAT
        val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.01)
        val lonDelta = AHEAD_RANGE_METERS / (METERS_PER_DEG_LAT * cosLat)
        val minLat = lat - latDelta
        val maxLat = lat + latDelta
        val minLon = lon - lonDelta
        val maxLon = lon + lonDelta

        val results = mutableListOf<DetectedThreat>()

        for (site in sites) {
            if (site.latitude < minLat || site.latitude > maxLat ||
                site.longitude < minLon || site.longitude > maxLon
            ) {
                continue
            }

            val distMeters = GeoMath.distanceMeters(lat, lon, site.latitude, site.longitude)
            // Negated so a NaN distance is skipped too (it would throw in roundToInt below).
            if (!(distMeters <= AHEAD_RANGE_METERS)) continue

            val compassBearing = GeoMath.bearingDegrees(lat, lon, site.latitude, site.longitude)
            val relativeBearing = if (headingValid) {
                computeRelativeBearing(compassBearing, headingDeg.toDouble())
            } else {
                null
            }

            val isAheadCone = relativeBearing != null &&
                (relativeBearing <= 60.0 || relativeBearing >= 300.0)
            if (!isAheadCone && distMeters > PASSING_RANGE_METERS) continue

            val relativeDir = relativeDirectionFromBearing(relativeBearing)
            val trend = when {
                relativeBearing == null -> ApproachTrend.STEADY
                relativeBearing <= 60.0 || relativeBearing >= 300.0 -> ApproachTrend.APPROACHING
                relativeBearing in 120.0..240.0 -> ApproachTrend.RECEDING
                else -> ApproachTrend.STEADY
            }

            val direction = DirectionEstimate(
                relative = relativeDir,
                source = DirectionSource.EXACT_GPS,
                relativeBearingDeg = relativeBearing,
                compassBearingDeg = compassBearing,
                angularUncertaintyDeg = positionalUncertaintyDeg(distMeters),
                confidence = if (headingValid) 0.95f else 0.70f,
                isFastClosing = false
            )
            val distanceEst = DistanceEstimate(
                meters = distMeters,
                minMeters = (distMeters - SITE_POSITION_ERROR_M).coerceAtLeast(0.0),
                maxMeters = distMeters + SITE_POSITION_ERROR_M,
                isExact = true,
                source = DirectionSource.EXACT_GPS
            )

            val bars = distanceToSignalBars(distMeters, AHEAD_RANGE_METERS)
            val syntheticRssi = -90.0 + ((bars - 1) / 7.0) * 45.0
            val confidence = when {
                site.weak -> ConfidenceLevel.LOW
                site.sightingCount >= 2 -> ConfidenceLevel.HIGH
                else -> ConfidenceLevel.MEDIUM
            }

            results.add(
                DetectedThreat(
                    id = "LOCAL_MAP:${site.macOrId}",
                    macOrId = site.macOrId,
                    displayName = site.label,
                    vendor = site.vendor,
                    category = site.category,
                    confidence = confidence,
                    source = SignalSource.LOCAL_MAP,
                    rawRssi = syntheticRssi.roundToInt(),
                    smoothedRssi = syntheticRssi,
                    signalBars = bars,
                    trend = trend,
                    firstSeenMs = nowMs,
                    lastSeenMs = nowMs,
                    latitude = site.latitude,
                    longitude = site.longitude,
                    distanceMeters = distMeters,
                    bearingDegrees = compassBearing,
                    isLockedOut = false,
                    isMuted = false,
                    peakRssi = site.peakRssi,
                    peakLatitude = site.latitude,
                    peakLongitude = site.longitude,
                    direction = direction,
                    distanceEstimate = distanceEst,
                    hudOnly = site.weak,
                    matchEvidence = site.evidence
                )
            )
        }

        // One device can have several learned clusters (build keeps them apart when they are far
        // from each other), but it is in one place: keep only the nearest. Two entries would also
        // share the id "LOCAL_MAP:<mac>", which crashes the HUD feed (duplicate LazyColumn keys)
        // and makes the alert policy treat them as one encounter flipping between two positions.
        return results
            .sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
            .distinctBy { it.id }
    }

    /** Relative bearing in [0, 360): 0 = ahead, 90 = right, 180 = behind, 270 = left. */
    fun computeRelativeBearing(targetCompassBearing: Double, vehicleHeadingDegrees: Double): Double =
        ((targetCompassBearing - vehicleHeadingDegrees) % 360.0 + 360.0) % 360.0

    fun relativeDirectionFromBearing(relativeBearingDeg: Double?): RelativeDirection {
        if (relativeBearingDeg == null || relativeBearingDeg.isNaN()) return RelativeDirection.UNKNOWN
        val b = ((relativeBearingDeg % 360.0) + 360.0) % 360.0
        return when {
            b <= 22.5 || b >= 337.5 -> RelativeDirection.AHEAD
            b < 67.5 -> RelativeDirection.AHEAD_RIGHT
            b > 292.5 -> RelativeDirection.AHEAD_LEFT
            b <= 112.5 || b >= 247.5 -> RelativeDirection.BESIDE
            else -> RelativeDirection.BEHIND
        }
    }

    private fun distanceToSignalBars(distanceMeters: Double, maxDistanceMeters: Double): Int {
        val ratio = (1.0 - (distanceMeters / maxDistanceMeters)).coerceIn(0.0, 1.0)
        return (1 + (ratio * 7.0).roundToInt()).coerceIn(1, 8)
    }
}
