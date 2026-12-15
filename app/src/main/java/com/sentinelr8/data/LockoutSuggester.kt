package com.sentinelr8.data

import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.engine.location.GeoMath
import java.util.TimeZone

data class LockoutSuggestion(
    val macOrId: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val distinctDays: Int,
    val sightingCount: Int
)

/**
 * Auto-learned lockout suggestions (similar to a radar detector's auto-lockout): a device logged
 * while slow/stopped at the same spot on several different days (home or work routers, a store's
 * Cradlepoint) is suggested for a lockout. Pure Kotlin so it is unit tested.
 */
object LockoutSuggester {

    fun suggest(
        sightings: List<SightingRecord>,
        existingLockouts: List<LockoutEntry>,
        radiusMeters: Double,
        minDistinctDays: Int = 3,
        maxSpeedMph: Float = 10f,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<LockoutSuggestion> {
        val suggestions = mutableListOf<LockoutSuggestion>()
        val slow = sightings.filter { it.speedMph < maxSpeedMph && it.latitude != null && it.longitude != null }

        for ((mac, records) in slow.groupBy { it.macOrId.uppercase() }) {
            val clusters = mutableListOf<MutableList<SightingRecord>>()
            for (r in records.sortedBy { it.timestampMs }) {
                val home = clusters.firstOrNull { c ->
                    val (cLat, cLng) = centroid(c)
                    GeoMath.distanceMeters(cLat, cLng, r.latitude!!, r.longitude!!) <= radiusMeters
                }
                if (home != null) home += r else clusters += mutableListOf(r)
            }
            for (cluster in clusters) {
                val days = cluster.map { localDay(it.timestampMs, timeZone) }.toSet().size
                if (days < minDistinctDays) continue
                val (lat, lng) = centroid(cluster)
                val alreadyLocked = existingLockouts.any { l ->
                    l.macOrId.equals(mac, ignoreCase = true) &&
                        GeoMath.distanceMeters(lat, lng, l.latitude, l.longitude) <= maxOf(l.radiusMeters, radiusMeters)
                }
                if (alreadyLocked) continue
                suggestions += LockoutSuggestion(
                    macOrId = mac,
                    label = cluster.last().label,
                    latitude = lat,
                    longitude = lng,
                    distinctDays = days,
                    sightingCount = cluster.size
                )
            }
        }
        return suggestions.sortedByDescending { it.distinctDays }
    }

    private fun centroid(records: List<SightingRecord>): Pair<Double, Double> =
        records.sumOf { it.latitude!! } / records.size to records.sumOf { it.longitude!! } / records.size

    private fun localDay(timestampMs: Long, tz: TimeZone): Long =
        Math.floorDiv(timestampMs + tz.getOffset(timestampMs), 86_400_000L)
}
