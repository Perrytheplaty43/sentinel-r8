package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.location.GeoMath
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/** A place where police were seen on several different days (opt-in "Patrol Spot Memory"). */
data class PatrolSpot(val latitude: Double, val longitude: Double, val days: Int, val lastMs: Long)

/** The nearest patrol spot ahead of the car, and how far. */
data class PatrolSpotAhead(val spot: PatrolSpot, val meters: Double)

/**
 * Learns recurring patrol spots from the sighting log (pure Kotlin, unit tested): patrol radios
 * logged within [CLUSTER_RADIUS_M] of each other on [MIN_DAYS] or more different days, while the
 * car was moving (so they were by the road, not where the driver parks). Learned fixed routers are
 * left out. These only warn ("patrol spot ahead"); they never silence anything.
 */
object PatrolSpotLearner {
    const val CLUSTER_RADIUS_M = 200.0
    const val MIN_DAYS = 2
    const val MIN_SPEED_MPH = 10f
    const val AHEAD_MAX_M = 800.0
    const val AHEAD_HALF_ANGLE_DEG = 40.0
    /** Without a usable heading only a spot this close counts. */
    const val NEAR_NO_HEADING_M = 300.0

    fun learn(
        records: List<SightingRecord>,
        fixedRouters: List<FixedRouterSpot>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<PatrolSpot> {
        val patrol = records.filter {
            (it.category == ThreatCategory.MOBILE_PATROL_BLE || it.category == ThreatCategory.MOBILE_PATROL_ROUTER) &&
                it.latitude != null && it.longitude != null && it.speedMph >= MIN_SPEED_MPH &&
                !FixedRouterLearner.isNearLearnedSpot(fixedRouters, it.macOrId, it.latitude, it.longitude)
        }.sortedBy { it.timestampMs }.toMutableList()
        val calendar = Calendar.getInstance(timeZone)
        val out = mutableListOf<PatrolSpot>()
        while (patrol.isNotEmpty()) {
            val seed = patrol.first()
            val cluster = patrol.filter {
                GeoMath.distanceMeters(seed.latitude!!, seed.longitude!!, it.latitude!!, it.longitude!!) <= CLUSTER_RADIUS_M
            }
            patrol.removeAll(cluster.toSet())
            val days = cluster.map {
                calendar.timeInMillis = it.timestampMs
                calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR)
            }.toSet().size
            if (days < MIN_DAYS) continue
            out += PatrolSpot(
                latitude = cluster.sumOf { it.latitude!! } / cluster.size,
                longitude = cluster.sumOf { it.longitude!! } / cluster.size,
                days = days,
                lastMs = cluster.maxOf { it.timestampMs }
            )
        }
        return out
    }

    /** Nearest spot within [AHEAD_MAX_M] in front of the car (or very close, with no heading). */
    fun ahead(spots: List<PatrolSpot>, lat: Double?, lng: Double?, headingDeg: Double?): PatrolSpotAhead? {
        if (spots.isEmpty() || lat == null || lng == null) return null
        return spots.mapNotNull { spot ->
            val m = GeoMath.distanceMeters(lat, lng, spot.latitude, spot.longitude)
            val inFront = if (headingDeg == null || headingDeg.isNaN()) {
                m <= NEAR_NO_HEADING_M
            } else {
                val bearing = GeoMath.bearingDegrees(lat, lng, spot.latitude, spot.longitude)
                val off = abs(((bearing - headingDeg) % 360.0 + 540.0) % 360.0 - 180.0)
                m <= AHEAD_MAX_M && (off <= AHEAD_HALF_ANGLE_DEG || m <= 60.0)
            }
            if (inFront) PatrolSpotAhead(spot, m) else null
        }.minByOrNull { it.meters }
    }
}

/** "Known patrol spot ahead.": once per spot, again after [REARM_MS]. */
object PatrolSpotPhrase {
    const val PHRASE = "Known patrol spot ahead."
    const val REARM_MS = 30 * 60_000L
}
