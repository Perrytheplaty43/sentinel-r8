package com.sentinelr8.engine.aircraft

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
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** One ADS-B position report kept for orbit detection. */
data class AircraftTrackPoint(
    val tsMs: Long,
    val lat: Double,
    val lon: Double,
    val trackDeg: Double?,
    val altFt: Int?,
    val gsKt: Double?
)

/**
 * Keeps the matched police aircraft between ADS-B polls (every 30 s) and turns them into
 * [DetectedThreat]s relative to the car every second, like the SABRE crowd projector.
 *
 *  - A rolling 3-minute track per ICAO hex feeds the orbit detector: a speed-trap or
 *    surveillance aircraft circles, so >= 180 degrees of turn in 180 s while low (<= 12,000 ft
 *    barometric, i.e. MSL) and slow (30..160 kt) sets [DetectedThreat.isOrbiting] and HIGH
 *    confidence.
 *  - Between polls a non-orbiting aircraft is dead-reckoned along its track for up to 30 s.
 *  - Aircraft not refreshed for [cacheTtlMs] (about three missed polls) are dropped.
 *
 * Thread-safe: ingest() runs on the poll coroutine, project() on the 1 s tick.
 */
class AircraftProjector(
    private val historyMs: Long = ORBIT_WINDOW_MS,
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS
) {
    private class Entry(
        var latest: MatchedAircraft,
        var receivedAtMs: Long,
        val track: ArrayDeque<AircraftTrackPoint> = ArrayDeque(),
        var orbiting: Boolean = false,
        val distances: ArrayDeque<Pair<Long, Double>> = ArrayDeque(),
        val firstSeenMs: Long,
        /** Inside the radius on the previous projection: only then does [RADIUS_SLACK] apply. */
        var shown: Boolean = false
    )

    private val entries = LinkedHashMap<String, Entry>()

    val size: Int @Synchronized get() = entries.size

    /** Adds one successful poll's matches. Aircraft missing from this poll stay until [cacheTtlMs]. */
    @Synchronized
    fun ingest(matched: List<MatchedAircraft>, nowMs: Long) {
        for (m in matched) {
            val hex = PoliceAircraftCatalog.normalizeHex(m.aircraft.hex) ?: continue
            val lat = m.aircraft.lat ?: continue
            val lon = m.aircraft.lon ?: continue
            val e = entries.getOrPut(hex) { Entry(latest = m, receivedAtMs = nowMs, firstSeenMs = nowMs) }
            e.latest = m
            e.receivedAtMs = nowMs
            val point = AircraftTrackPoint(m.positionTimeMs, lat, lon, m.aircraft.trackDeg, m.aircraft.altBaroFt, m.aircraft.groundSpeedKt)
            if (e.track.isEmpty() || point.tsMs > e.track.last().tsMs) e.track.addLast(point)
            while (e.track.isNotEmpty() && point.tsMs - e.track.first().tsMs > historyMs) e.track.removeFirst()
            e.orbiting = isOrbiting(e.track)
        }
        prune(nowMs)
    }

    /**
     * Projects every cached aircraft from the car's position. Heading invalid (stopped) gives
     * UNKNOWN direction, so nothing is called "ahead" from a stale heading.
     */
    @Synchronized
    fun project(
        carLat: Double,
        carLon: Double,
        headingDeg: Float,
        headingValid: Boolean,
        radiusMiles: Double,
        nowMs: Long
    ): List<DetectedThreat> {
        prune(nowMs)
        val enterM = radiusMiles * METERS_PER_MILE
        val keepM = enterM * RADIUS_SLACK
        val out = ArrayList<DetectedThreat>(entries.size)
        for ((hex, e) in entries) {
            val ac = e.latest.aircraft
            val (lat, lon) = extrapolate(e, nowMs) ?: continue
            val dist = GeoMath.distanceMeters(carLat, carLon, lat, lon)
            // Hysteresis: a new aircraft appears inside the user's radius; one already shown stays
            // until it is RADIUS_SLACK past it, so it does not flicker at the edge.
            e.shown = dist <= (if (e.shown) keepM else enterM)
            if (!e.shown) continue
            val compass = GeoMath.bearingDegrees(carLat, carLon, lat, lon)
            val rel = if (headingValid) KnownSiteIndex.computeRelativeBearing(compass, headingDeg.toDouble()) else null

            e.distances.addLast(nowMs to dist)
            while (e.distances.size > 1 && nowMs - e.distances.first().first > TREND_WINDOW_MS) e.distances.removeFirst()
            val trend = trendFrom(e.distances)

            val bars = signalBars(dist, radiusMiles)
            val syntheticRssi = -90.0 + ((bars - 1) / 7.0) * 45.0
            val match = e.latest.match
            val id = ID_PREFIX + hex
            out += DetectedThreat(
                id = id,
                macOrId = id,
                displayName = displayName(match, ac),
                vendor = match.operator ?: ac.ownOp ?: "ADS-B",
                category = ThreatCategory.POLICE_AIRCRAFT,
                confidence = confidenceFor(e.orbiting, dist, ac.altBaroFt),
                source = SignalSource.ADSB,
                rawRssi = syntheticRssi.roundToInt(),
                smoothedRssi = syntheticRssi,
                signalBars = bars,
                trend = trend,
                firstSeenMs = e.firstSeenMs,
                lastSeenMs = e.latest.positionTimeMs,
                latitude = lat,
                longitude = lon,
                distanceMeters = dist,
                bearingDegrees = compass,
                observedName = ac.callsign,
                ruleId = "adsb-${match.kind.name.lowercase(Locale.US)}",
                matchEvidence = match.evidence,
                spokenLabel = "Police aircraft",
                direction = DirectionEstimate(
                    relative = KnownSiteIndex.relativeDirectionFromBearing(rel),
                    source = DirectionSource.EXACT_GPS,
                    relativeBearingDeg = rel,
                    compassBearingDeg = compass,
                    angularUncertaintyDeg = KnownSiteIndex.positionalUncertaintyDeg(dist, positionErrorM = POSITION_ERROR_M),
                    confidence = if (headingValid) 0.95f else 0.70f
                ),
                distanceEstimate = DistanceEstimate(
                    meters = dist,
                    minMeters = dist,
                    maxMeters = dist,
                    isExact = true,
                    source = DirectionSource.EXACT_GPS
                ),
                altitudeFeet = ac.altBaroFt,
                groundSpeedKnots = ac.groundSpeedKt?.roundToInt(),
                registration = match.registration ?: ac.registration,
                aircraftType = match.type ?: ac.type,
                isOrbiting = e.orbiting,
                trackDegrees = ac.trackDeg
            )
        }
        return out.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
    }

    @Synchronized
    fun clear() = entries.clear()

    private fun prune(nowMs: Long) {
        val it = entries.values.iterator()
        while (it.hasNext()) if (nowMs - it.next().receivedAtMs > cacheTtlMs) it.remove()
    }

    /** Last reported position, moved along track at ground speed for up to 30 s (not while orbiting). */
    private fun extrapolate(e: Entry, nowMs: Long): Pair<Double, Double>? {
        val ac = e.latest.aircraft
        val lat = ac.lat ?: return null
        val lon = ac.lon ?: return null
        val track = ac.trackDeg
        val gs = ac.groundSpeedKt
        if (e.orbiting || track == null || gs == null || gs < 1.0) return lat to lon
        val dtSec = ((nowMs - e.latest.positionTimeMs) / 1000.0).coerceIn(0.0, MAX_DEAD_RECKON_SEC)
        return destination(lat, lon, track, gs * KT_TO_MPS * dtSec)
    }

    companion object {
        const val ID_PREFIX = "ADSB:"
        const val METERS_PER_MILE = 1609.344
        const val KT_TO_MPS = 0.514444
        const val ORBIT_WINDOW_MS = 180_000L
        const val ORBIT_MIN_TURN_DEG = 180.0
        /**
         * `alt_baro` is pressure altitude above sea level, not above the ground. The old 6,000 ft
         * cap made an orbit or hover impossible to flag over Denver, Colorado Springs, Salt Lake
         * or Albuquerque (4,200-6,000 ft terrain). The user's Max Altitude Ceiling already drops
         * anything higher before it gets here; this only guards against cruise-altitude turns.
         */
        const val ORBIT_MAX_ALT_FT = 12_000
        val ORBIT_GS_RANGE_KT = 30.0..160.0
        const val HOVER_MAX_GS_KT = 30.0
        const val HOVER_MIN_SPAN_MS = 60_000L
        const val HOVER_MAX_RADIUS_M = 1_500.0
        /** Heading jitter below this is ignored for the unsigned sum, so straight flight never adds up. */
        const val TURN_NOISE_DEG = 6.0
        /** Positions closer than this give no usable course. */
        const val MIN_LEG_M = 120.0
        const val DEFAULT_CACHE_TTL_MS = 95_000L
        const val MAX_DEAD_RECKON_SEC = 30.0
        const val HIGH_CONFIDENCE_RANGE_M = 5 * METERS_PER_MILE
        const val HIGH_CONFIDENCE_MAX_ALT_FT = 4_500
        const val TREND_WINDOW_MS = 8_000L
        const val TREND_MIN_CHANGE_M = 60.0
        /** Keep aircraft a little past the edge so they don't flicker at the radius boundary. */
        const val RADIUS_SLACK = 1.1
        /** ADS-B positions are good to tens of metres. */
        const val POSITION_ERROR_M = 50.0

        /** HIGH when circling, or close and low; MEDIUM otherwise. */
        fun confidenceFor(orbiting: Boolean, distanceMeters: Double, altFt: Int?): ConfidenceLevel =
            if (orbiting || (distanceMeters <= HIGH_CONFIDENCE_RANGE_M && altFt != null && altFt < HIGH_CONFIDENCE_MAX_ALT_FT)) {
                ConfidenceLevel.HIGH
            } else {
                ConfidenceLevel.MEDIUM
            }

        /** 8 bars at the car, 1 bar at the edge of the search radius. */
        fun signalBars(distanceMeters: Double, radiusMiles: Double): Int {
            val maxM = (radiusMiles * METERS_PER_MILE).coerceAtLeast(1.0)
            val ratio = (1.0 - distanceMeters / maxM).coerceIn(0.0, 1.0)
            return (1 + (ratio * 7.0).roundToInt()).coerceIn(1, 8)
        }

        /** Signed difference b - a in (-180, 180]. */
        fun turnDelta(a: Double, b: Double): Double {
            var d = ((b - a) % 360.0 + 360.0) % 360.0
            if (d > 180.0) d -= 360.0
            return d
        }

        /**
         * Course per report: ADS-B track when present, otherwise the bearing of the leg from the
         * previous position (when the aircraft moved at least [MIN_LEG_M]).
         */
        fun courses(points: List<AircraftTrackPoint>): List<Double> {
            val out = ArrayList<Double>(points.size)
            for (i in points.indices) {
                val p = points[i]
                val c = p.trackDeg ?: if (i > 0) {
                    val q = points[i - 1]
                    if (GeoMath.distanceMeters(q.lat, q.lon, p.lat, p.lon) >= MIN_LEG_M) {
                        GeoMath.bearingDegrees(q.lat, q.lon, p.lat, p.lon)
                    } else null
                } else null
                if (c != null) out += c
            }
            return out
        }

        /** (signed sum, unsigned sum) of course changes, ignoring sub-[TURN_NOISE_DEG] jitter in the unsigned sum. */
        fun cumulativeTurn(points: List<AircraftTrackPoint>): Pair<Double, Double> {
            val c = courses(points)
            var signed = 0.0
            var unsigned = 0.0
            for (i in 1 until c.size) {
                val d = turnDelta(c[i - 1], c[i])
                signed += d
                if (abs(d) >= TURN_NOISE_DEG) unsigned += abs(d)
            }
            return signed to unsigned
        }

        /**
         * Orbit: within the newest [ORBIT_WINDOW_MS] of reports, every report low and slow, and the
         * course has turned >= 180 degrees (signed, i.e. one direction, or unsigned, e.g. racetrack
         * or figure-eight loiter).
         */
        fun isOrbiting(track: Collection<AircraftTrackPoint>): Boolean {
            if (track.size < 3) return false
            val newest = track.maxOf { it.tsMs }
            val window = track.filter { newest - it.tsMs <= ORBIT_WINDOW_MS }.sortedBy { it.tsMs }
            if (window.size < 3) return false
            if (isHovering(window)) return true
            val envelopeOk = window.all { p ->
                (p.altFt == null || p.altFt <= ORBIT_MAX_ALT_FT) &&
                    (p.gsKt == null || p.gsKt in ORBIT_GS_RANGE_KT)
            }
            val last = window.last()
            if (!envelopeOk || last.altFt == null || last.gsKt == null) return false
            val (signed, unsigned) = cumulativeTurn(window)
            return abs(signed) >= ORBIT_MIN_TURN_DEG || unsigned >= ORBIT_MIN_TURN_DEG
        }

        /**
         * Hover / slow loiter: a helicopter parked over a scene flies under the orbit speed band
         * and barely turns. Low, under [HOVER_MAX_GS_KT] in the newest report, reports spanning at
         * least [HOVER_MIN_SPAN_MS], and all within [HOVER_MAX_RADIUS_M] of their centre.
         */
        fun isHovering(window: List<AircraftTrackPoint>): Boolean {
            if (window.size < 3) return false
            if (window.last().tsMs - window.first().tsMs < HOVER_MIN_SPAN_MS) return false
            val last = window.last()
            val gs = last.gsKt ?: return false
            if (gs >= HOVER_MAX_GS_KT) return false
            if (window.any { it.altFt != null && it.altFt > ORBIT_MAX_ALT_FT }) return false
            val cLat = window.sumOf { it.lat } / window.size
            val cLon = window.sumOf { it.lon } / window.size
            return window.all { GeoMath.distanceMeters(cLat, cLon, it.lat, it.lon) <= HOVER_MAX_RADIUS_M }
        }

        private fun trendFrom(d: ArrayDeque<Pair<Long, Double>>): ApproachTrend {
            if (d.size < 2) return ApproachTrend.STEADY
            val change = d.last().second - d.first().second
            return when {
                change <= -TREND_MIN_CHANGE_M -> ApproachTrend.APPROACHING
                change >= TREND_MIN_CHANGE_M -> ApproachTrend.RECEDING
                else -> ApproachTrend.STEADY
            }
        }

        private val SHORT_OPERATOR = mapOf(
            "washington state patrol" to "WSP",
            "california highway patrol" to "CHP",
            "oregon state police" to "OSP",
            "arizona department of public safety" to "AZ DPS",
            "arizona dept of public safety" to "AZ DPS",
            "texas department of public safety" to "Texas DPS",
            "texas dept of public safety" to "Texas DPS",
            "los angeles police dept" to "LAPD",
            "los angeles police department" to "LAPD",
            "los angeles county sheriff" to "LASD",
            "los angeles county sheriff's dept" to "LASD",
            "las vegas metropolitan police" to "LVMPD",
            "las vegas police dept" to "LVMPD",
            "las vegas pd" to "LVMPD",
            "phoenix police dept" to "Phoenix PD",
            "new york police dept" to "NYPD",
            "new york city police" to "NYPD",
            "florida highway patrol" to "FHP",
            "nevada highway patrol" to "NHP",
            "utah highway patrol" to "UHP",
            "idaho state police" to "ISP",
            "montana highway patrol" to "MHP",
            "wyoming highway patrol" to "WHP",
            "colorado state patrol" to "CSP"
        )

        private val TYPE_NAMES = mapOf(
            "C172" to "Cessna 172", "C182" to "Cessna 182", "C206" to "Cessna 206", "T206" to "Cessna 206",
            "C208" to "Cessna Caravan", "C210" to "Cessna 210", "GA8" to "Airvan", "PC12" to "PC-12",
            "KODI" to "Kodiak", "B407" to "Bell 407", "B429" to "Bell 429", "B505" to "Bell 505",
            "B412" to "Bell 412", "B06" to "Bell 206", "B206" to "Bell 206", "UH1" to "Huey",
            "AS50" to "AS350", "H125" to "H125", "EC35" to "EC135", "H135" to "H135", "EC45" to "EC145",
            "H145" to "H145", "EC20" to "EC120", "EC30" to "EC130", "H500" to "MD 500", "MD50" to "MD 500",
            "A139" to "AW139", "A119" to "AW119", "A109" to "AW109", "S76" to "S-76", "R44" to "R44"
        )

        fun shortOperator(operator: String?): String? {
            val op = operator?.trim()?.ifBlank { null } ?: return null
            return SHORT_OPERATOR[op.lowercase(Locale.US)] ?: op
        }

        fun typeLabel(type: String?): String? {
            val t = type?.trim()?.uppercase(Locale.US)?.ifBlank { null } ?: return null
            return TYPE_NAMES[t] ?: t
        }

        /** "WSP · Cessna 206", "King County Sheriff · Bell 407", or "Police aircraft · GUARDIAN1". */
        fun displayName(match: AircraftMatch, ac: AdsbAircraft): String {
            val op = shortOperator(match.operator)
            val type = typeLabel(match.type ?: ac.type)
            return when {
                op != null && type != null -> "$op · $type"
                op != null -> op
                type != null -> "Police aircraft · ${ac.callsign ?: type}"
                else -> "Police aircraft · ${ac.callsign ?: ac.registration ?: ac.hex.uppercase(Locale.US)}"
            }
        }

        /** Point [distM] metres from (lat, lon) along compass [bearingDeg]. */
        fun destination(lat: Double, lon: Double, bearingDeg: Double, distM: Double): Pair<Double, Double> {
            val r = 6_371_000.0
            val br = Math.toRadians(bearingDeg)
            val lat1 = Math.toRadians(lat)
            val lon1 = Math.toRadians(lon)
            val d = distM / r
            val lat2 = asin(sin(lat1) * cos(d) + cos(lat1) * sin(d) * cos(br))
            val lon2 = lon1 + atan2(sin(br) * sin(d) * cos(lat1), cos(d) - sin(lat1) * sin(lat2))
            return Math.toDegrees(lat2) to Math.toDegrees(lon2)
        }
    }
}
