package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.CivilianSsidFilter
import com.sentinelr8.engine.location.GeoMath
import java.util.Locale

/** A router logged at the same spot on separate occasions: almost certainly mounted there. */
data class FixedRouterSpot(
    /** [BssidFamily.familyKey] of the router (or the upper-cased address when it has none). */
    val deviceKey: String,
    val latitude: Double,
    val longitude: Double,
    val occasions: Int
)

/**
 * Learns fixed routers from the sighting log (pure Kotlin, unit tested).
 *
 * Field data (Dec 16-17): one generic-OUI router was logged 18 times in one evening at the same
 * spot with the car parked, and two others recurred at the same places on different days; every
 * pass alerted as a patrol router. A router heard at the same spot (within [CLUSTER_RADIUS_M]) on
 * at least two occasions [MIN_SEPARATION_MS] apart is treated as fixed there: listed on the HUD,
 * never voiced, and the HUD offers a lockout. It still alerts anywhere else, and a corroborating
 * patrol BLE unit still lifts it.
 */
object FixedRouterLearner {
    const val CLUSTER_RADIUS_M = 150.0
    const val MIN_SEPARATION_MS = 60 * 60_000L
    /** Near a learned spot when the car is within this of it. */
    const val MATCH_RADIUS_M = 300.0

    fun deviceKey(macOrId: String): String =
        BssidFamily.familyKey(macOrId) ?: macOrId.uppercase(Locale.US)

    fun learn(records: List<SightingRecord>): List<FixedRouterSpot> {
        val routers = records.filter {
            it.category == ThreatCategory.MOBILE_PATROL_ROUTER &&
                it.source == SignalSource.WIFI &&
                it.latitude != null && it.longitude != null &&
                it.confidence != ConfidenceLevel.HIGH &&
                (it.ruleId == null || CivilianSsidFilter.isGenericRouterRule(it.ruleId))
        }
        val out = mutableListOf<FixedRouterSpot>()
        for ((key, rows) in routers.groupBy { deviceKey(it.macOrId) }) {
            val remaining = rows.sortedBy { it.timestampMs }.toMutableList()
            while (remaining.isNotEmpty()) {
                val seed = remaining.first()
                val cluster = remaining.filter {
                    GeoMath.distanceMeters(seed.latitude!!, seed.longitude!!, it.latitude!!, it.longitude!!) <= CLUSTER_RADIUS_M
                }
                remaining.removeAll(cluster.toSet())
                val occasions = countOccasions(cluster.map { it.timestampMs })
                if (occasions >= 2) {
                    out += FixedRouterSpot(
                        deviceKey = key,
                        latitude = cluster.sumOf { it.latitude!! } / cluster.size,
                        longitude = cluster.sumOf { it.longitude!! } / cluster.size,
                        occasions = occasions
                    )
                }
            }
        }
        return out
    }

    /** Sightings closer together than [MIN_SEPARATION_MS] are one occasion. */
    private fun countOccasions(timestamps: List<Long>): Int {
        var count = 0
        var lastStart = Long.MIN_VALUE
        for (ts in timestamps.sorted()) {
            if (count == 0 || ts - lastStart >= MIN_SEPARATION_MS) {
                count++
                lastStart = ts
            }
        }
        return count
    }

    /** True when [macOrId] is a learned fixed router and the car is near where it was learned. */
    fun isNearLearnedSpot(spots: List<FixedRouterSpot>, macOrId: String, lat: Double?, lng: Double?): Boolean {
        if (spots.isEmpty() || lat == null || lng == null) return false
        val key = deviceKey(macOrId)
        return spots.any { it.deviceKey == key && GeoMath.distanceMeters(it.latitude, it.longitude, lat, lng) <= MATCH_RADIUS_M }
    }
}
