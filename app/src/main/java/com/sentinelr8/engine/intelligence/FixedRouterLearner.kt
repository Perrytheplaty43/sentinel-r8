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
 * pass alerted as a patrol router. A router heard at the same spot (within [CLUSTER_RADIUS_M]) is
 * treated as fixed there (listed on the HUD, never voiced, lockout offered) only when every test
 * below says it cannot be a patrol car that keeps parking at the same place:
 *
 * - **Returns:** on 3+ occasions [MIN_SEPARATION_MS] apart, or on 2 at least [MIN_DAY_SPAN_MS] apart.
 *   A cruiser parked through one shift is heard on several occasions the same evening.
 * - **Never moves:** no sighting of it anywhere [MOBILE_DISTANCE_M] or more from the spot. Wi-Fi
 *   does not carry that far, so one such sighting proves it travels, and it is never learned.
 * - **Never with police:** never logged within [CORROBORATION_WINDOW_MS] and [CORROBORATION_RADIUS_M]
 *   of a HIGH-confidence patrol BLE unit (that is a patrol car's router).
 * - **Always there:** of the separate visits the car made to the spot (any sighting logged there),
 *   it was heard on at least [MIN_PRESENCE_RATIO] of them, once there are 3+ visits. A mounted router
 *   is heard on every pass; a cruiser comes and goes.
 *
 * It still alerts anywhere else, and a corroborating patrol BLE unit still lifts it.
 */
object FixedRouterLearner {
    const val CLUSTER_RADIUS_M = 150.0
    const val MIN_SEPARATION_MS = 60 * 60_000L
    const val MIN_DAY_SPAN_MS = 20 * 60 * 60_000L
    const val MOBILE_DISTANCE_M = 1_500.0
    const val CORROBORATION_WINDOW_MS = 120_000L
    const val CORROBORATION_RADIUS_M = 500.0
    const val MIN_PRESENCE_RATIO = 0.6
    /** Near a learned spot when the car is within this of it. */
    const val MATCH_RADIUS_M = 300.0

    fun deviceKey(macOrId: String): String =
        BssidFamily.familyKey(macOrId) ?: macOrId.uppercase(Locale.US)

    private fun isCandidate(it: SightingRecord): Boolean =
        it.category == ThreatCategory.MOBILE_PATROL_ROUTER &&
            it.source == SignalSource.WIFI &&
            it.confidence != ConfidenceLevel.HIGH &&
            (it.ruleId == null || CivilianSsidFilter.isGenericRouterRule(it.ruleId))

    /** [records]: geolocated sightings of every kind (the others are evidence of visits and police). */
    fun learn(records: List<SightingRecord>): List<FixedRouterSpot> {
        val located = records.filter { it.latitude != null && it.longitude != null }
        val patrolBle = located.filter {
            it.category == ThreatCategory.MOBILE_PATROL_BLE && it.confidence == ConfidenceLevel.HIGH
        }.sortedBy { it.timestampMs }
        val out = mutableListOf<FixedRouterSpot>()
        devices@ for ((key, rows) in located.filter(::isCandidate).groupBy { deviceKey(it.macOrId) }) {
            if (rows.any { r -> heardWithPolice(r, key, patrolBle) }) continue
            // The driver confirmed it as police in encounter review: never quiet it.
            if (rows.any { it.userLabel == com.sentinelr8.domain.model.UserLabel.POLICE.name }) continue
            val spots = mutableListOf<FixedRouterSpot>()
            val remaining = rows.sortedBy { it.timestampMs }.toMutableList()
            while (remaining.isNotEmpty()) {
                val seed = remaining.first()
                val cluster = remaining.filter { dist(seed, it.latitude!!, it.longitude!!) <= CLUSTER_RADIUS_M }
                remaining.removeAll(cluster.toSet())
                val lat = cluster.sumOf { it.latitude!! } / cluster.size
                val lng = cluster.sumOf { it.longitude!! } / cluster.size
                // Heard far from here: it travels. Nothing about this device is learned.
                if (rows.any { GeoMath.distanceMeters(lat, lng, it.latitude!!, it.longitude!!) >= MOBILE_DISTANCE_M }) continue@devices
                val times = cluster.map { it.timestampMs }
                val occasions = countOccasions(times)
                val span = times.max() - times.min()
                if (occasions < 3 && !(occasions >= 2 && span >= MIN_DAY_SPAN_MS)) continue
                val visits = countOccasions(
                    located.filter { GeoMath.distanceMeters(lat, lng, it.latitude!!, it.longitude!!) <= CLUSTER_RADIUS_M }
                        .map { it.timestampMs }
                )
                if (visits >= 3 && occasions.toDouble() / visits < MIN_PRESENCE_RATIO) continue
                spots += FixedRouterSpot(deviceKey = key, latitude = lat, longitude = lng, occasions = occasions)
            }
            out += spots
        }
        return out
    }

    private fun dist(seed: SightingRecord, lat: Double, lng: Double): Double =
        GeoMath.distanceMeters(seed.latitude!!, seed.longitude!!, lat, lng)

    /** A HIGH-confidence patrol BLE unit (another radio) logged at the same time and place. */
    private fun heardWithPolice(r: SightingRecord, key: String, patrolBle: List<SightingRecord>): Boolean {
        var i = lowerBound(patrolBle, r.timestampMs - CORROBORATION_WINDOW_MS)
        while (i < patrolBle.size && patrolBle[i].timestampMs <= r.timestampMs + CORROBORATION_WINDOW_MS) {
            val b = patrolBle[i]
            if (deviceKey(b.macOrId) != key &&
                GeoMath.distanceMeters(r.latitude!!, r.longitude!!, b.latitude!!, b.longitude!!) <= CORROBORATION_RADIUS_M
            ) return true
            i++
        }
        return false
    }

    private fun lowerBound(sorted: List<SightingRecord>, ts: Long): Int {
        var lo = 0
        var hi = sorted.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sorted[mid].timestampMs < ts) lo = mid + 1 else hi = mid
        }
        return lo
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
