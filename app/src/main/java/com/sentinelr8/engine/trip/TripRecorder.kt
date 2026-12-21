package com.sentinelr8.engine.trip

import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.intelligence.BssidFamily
import com.sentinelr8.engine.location.GeoMath
import java.util.Locale
import kotlin.math.roundToInt

/** One breadcrumb point. */
data class TrackPoint(val timestampMs: Long, val latitude: Double, val longitude: Double, val speedMph: Float, val headingDeg: Float?)

/**
 * Turns the 1 Hz GPS stream into a light breadcrumb (pure, unit tested): a point every
 * [MIN_STEP_M], or every [MIN_INTERVAL_MS] once the car has moved [MIN_MOVE_M], so a parked car
 * adds nothing. Distance adds up between kept points, skipping GPS jumps faster than [MAX_SPEED_MPS].
 */
class TripRecorder {
    private var last: TrackPoint? = null
    var distanceMeters = 0.0
        private set
    var maxSpeedMph = 0f
        private set
    var pointCount = 0
        private set

    /** Returns the point to store, or null. Call only with fresh fixes. */
    fun offer(p: TrackPoint): TrackPoint? {
        if (!p.latitude.isFinite() || !p.longitude.isFinite()) return null
        if (p.speedMph.isFinite()) maxSpeedMph = maxOf(maxSpeedMph, p.speedMph.coerceAtMost(200f))
        val prev = last
        if (prev == null) {
            last = p
            pointCount++
            return p
        }
        if (p.timestampMs <= prev.timestampMs) return null
        val d = GeoMath.distanceMeters(prev.latitude, prev.longitude, p.latitude, p.longitude)
        val dt = p.timestampMs - prev.timestampMs
        val keep = d >= MIN_STEP_M || (dt >= MIN_INTERVAL_MS && d >= MIN_MOVE_M)
        if (!keep) return null
        // A jump no car can make is a bad fix: re-anchor there without counting the distance.
        if (d / (dt / 1000.0) <= MAX_SPEED_MPS) distanceMeters += d
        last = p
        pointCount++
        return p
    }

    companion object {
        const val MIN_STEP_M = 50.0
        const val MIN_MOVE_M = 15.0
        const val MIN_INTERVAL_MS = 10_000L
        const val MAX_SPEED_MPS = 90.0
    }
}

/** What happened on one trip. */
data class TripSummary(
    val durationMs: Long,
    val distanceMeters: Double,
    val patrolUnits: Int,
    val alprCameras: Int,
    val r8ByBand: Map<String, Int>,
    val policeReports: Int,
    val throttledMinutes: Int,
    val r8Confirmed: Int
) {
    /** "38 min, 24 mi • 3 patrol units, 1 ALPR camera • R8: 2 Ka, 5 K • 4 police reports". */
    fun text(): String = buildList {
        val miles = distanceMeters / 1609.344
        add(TripSummaries.duration(durationMs) + ", " + String.format(Locale.US, if (miles < 10) "%.1f mi" else "%.0f mi", miles))
        val seen = buildList {
            if (patrolUnits > 0) add(TripSummaries.plural(patrolUnits, "patrol unit"))
            if (alprCameras > 0) add(TripSummaries.plural(alprCameras, "ALPR camera"))
        }
        add(if (seen.isEmpty()) "no patrol or ALPR" else seen.joinToString(", "))
        if (r8ByBand.isNotEmpty()) {
            add("R8: " + r8ByBand.entries.sortedByDescending { it.value }.joinToString(", ") { "${it.value} ${it.key}" } +
                if (r8Confirmed > 0) " ($r8Confirmed with patrol)" else "")
        }
        if (policeReports > 0) add(TripSummaries.plural(policeReports, "police report"))
        if (throttledMinutes > 0) add("Wi-Fi throttled $throttledMinutes min")
    }.joinToString(" • ")
}

object TripSummaries {
    private val PATROL = setOf(ThreatCategory.MOBILE_PATROL_BLE, ThreatCategory.MOBILE_PATROL_ROUTER)

    fun build(
        startMs: Long,
        endMs: Long,
        distanceMeters: Double,
        sightings: List<SightingRecord>,
        r8Bands: List<Pair<String, Boolean>>,
        policeReports: Int,
        throttledMinutes: Int
    ): TripSummary {
        val inTrip = sightings.filter { it.timestampMs in startMs..endMs }
        // One unit, many rows (one per encounter, sibling radios): count distinct devices.
        fun units(cat: (ThreatCategory) -> Boolean) = inTrip.filter { cat(it.category) }
            .map { BssidFamily.familyKey(it.macOrId) ?: it.macOrId.uppercase(Locale.US) }.toSet().size
        return TripSummary(
            durationMs = (endMs - startMs).coerceAtLeast(0L),
            distanceMeters = distanceMeters,
            patrolUnits = units { it in PATROL },
            alprCameras = units { it == ThreatCategory.FIXED_ALPR },
            r8ByBand = r8Bands.groupingBy { bandLabel(it.first) }.eachCount(),
            policeReports = policeReports,
            throttledMinutes = throttledMinutes,
            r8Confirmed = r8Bands.count { it.second }
        )
    }

    fun bandLabel(band: String): String = when (band.uppercase(Locale.US)) {
        "KA" -> "Ka"
        "LASER" -> "laser"
        else -> band.uppercase(Locale.US)
    }

    fun duration(ms: Long): String {
        val min = (ms / 60_000.0).roundToInt()
        return if (min < 60) "$min min" else "${min / 60} h ${min % 60} min"
    }

    fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"
}
