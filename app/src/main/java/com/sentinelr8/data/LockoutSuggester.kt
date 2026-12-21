package com.sentinelr8.data

import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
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

    /** A spot one device was seen at; the centroid is kept as running sums (no re-summing per record). */
    private class Cluster {
        val records = mutableListOf<SightingRecord>()
        var sumLat = 0.0
        var sumLng = 0.0
        val lat: Double get() = sumLat / records.size
        val lng: Double get() = sumLng / records.size

        fun add(r: SightingRecord) {
            records += r
            sumLat += r.latitude!!
            sumLng += r.longitude!!
        }
    }

    fun suggest(
        sightings: List<SightingRecord>,
        existingLockouts: List<LockoutEntry>,
        radiusMeters: Double,
        minDistinctDays: Int = 3,
        maxSpeedMph: Float = 10f,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<LockoutSuggestion> {
        val suggestions = mutableListOf<LockoutSuggestion>()
        val slow = sightings.filter {
            it.speedMph < maxSpeedMph && it.latitude != null && it.longitude != null &&
                // Only a radio of our own can be GPS-locked out (the HUD refuses crowd, R8, map and
                // aircraft lockouts); older builds also logged those sources.
                (it.source == SignalSource.BLE || it.source == SignalSource.WIFI)
        }

        for ((mac, records) in slow.groupBy { it.macOrId.uppercase() }) {
            val clusters = mutableListOf<Cluster>()
            for (r in records.sortedBy { it.timestampMs }) {
                val home = clusters.firstOrNull { c ->
                    GeoMath.distanceMeters(c.lat, c.lng, r.latitude!!, r.longitude!!) <= radiusMeters
                }
                (home ?: Cluster().also { clusters += it }).add(r)
            }
            for (cluster in clusters) {
                val days = cluster.records.mapTo(HashSet()) { localDay(it.timestampMs, timeZone) }.size
                if (days < minDistinctDays) continue
                val lat = cluster.lat
                val lng = cluster.lng
                val alreadyLocked = existingLockouts.any { l ->
                    l.macOrId.equals(mac, ignoreCase = true) &&
                        GeoMath.distanceMeters(lat, lng, l.latitude, l.longitude) <= maxOf(l.radiusMeters, radiusMeters)
                }
                if (alreadyLocked) continue
                suggestions += LockoutSuggestion(
                    macOrId = mac,
                    label = cluster.records.last().label,
                    latitude = lat,
                    longitude = lng,
                    distinctDays = days,
                    sightingCount = cluster.records.size
                )
            }
        }
        return suggestions.sortedByDescending { it.distinctDays }
    }

    private fun localDay(timestampMs: Long, tz: TimeZone): Long =
        Math.floorDiv(timestampMs + tz.getOffset(timestampMs), 86_400_000L)
}
