package com.sentinelr8.engine.intelligence

import com.sentinelr8.engine.location.GeoMath
import com.sentinelr8.engine.r8.R8Encounter
import com.sentinelr8.engine.r8.R8EncounterTracker
import com.sentinelr8.engine.trip.TrackPoint
import kotlin.math.abs

/** A place where the R8 alerted on several separate occasions while driving the same way. */
data class R8Hotspot(
    val latitude: Double,
    val longitude: Double,
    /** Direction of travel when it alerted (R8 detection is directional), or null. */
    val headingDeg: Double?,
    val band: String,
    val occasions: Int,
    /** K/X only: the same frequency every time (likely a door opener or other fixed source). */
    val sameFrequency: Boolean,
    val lastMs: Long,
    /** Separate times the car drove past here the same way (trip recorder), or null without trips. */
    val passes: Int? = null
) {
    val warns: Boolean get() = R8EncounterTracker.isEnforcementBand(band)
}

data class R8HotspotAhead(val hotspot: R8Hotspot, val meters: Double)

/** Learns R8 hotspots from the alert history (pure, unit tested). */
object R8HotspotIndex {
    const val CLUSTER_RADIUS_M = 250.0
    const val HEADING_MATCH_DEG = 60.0
    const val OCCASION_GAP_MS = 30 * 60_000L
    const val MIN_OCCASIONS = 3
    const val AHEAD_MAX_M = 800.0
    const val AHEAD_HALF_ANGLE_DEG = 40.0
    const val PASS_RADIUS_M = 150.0

    fun learn(encounters: List<R8Encounter>): List<R8Hotspot> {
        val remaining = encounters.filter { it.latitude != null && it.longitude != null }
            .sortedBy { it.startMs }.toMutableList()
        val out = mutableListOf<R8Hotspot>()
        while (remaining.isNotEmpty()) {
            val seed = remaining.first()
            val group = bandGroup(seed.band)
            val cluster = remaining.filter {
                bandGroup(it.band) == group &&
                    GeoMath.distanceMeters(seed.latitude!!, seed.longitude!!, it.latitude!!, it.longitude!!) <= CLUSTER_RADIUS_M &&
                    headingsMatch(seed.headingDeg?.toDouble(), it.headingDeg?.toDouble())
            }
            remaining.removeAll(cluster.toSet())
            val occasions = occasions(cluster.map { it.startMs })
            if (occasions < MIN_OCCASIONS) continue
            val freqs = cluster.mapNotNull { it.frequencyGhz }
            val headings = cluster.mapNotNull { it.headingDeg?.toDouble() }
            out += R8Hotspot(
                latitude = cluster.sumOf { it.latitude!! } / cluster.size,
                longitude = cluster.sumOf { it.longitude!! } / cluster.size,
                headingDeg = if (headings.size * 2 >= cluster.size) meanHeading(headings) else null,
                band = group,
                occasions = occasions,
                sameFrequency = group != "KA" && group != "LASER" && freqs.size == cluster.size &&
                    freqs.max() - freqs.min() <= R8EncounterTracker.FREQ_TOLERANCE_GHZ,
                lastMs = cluster.maxOf { it.startMs }
            )
        }
        return out
    }

    /** Separate drives past [h] the same way, from breadcrumb points near it. */
    fun passes(h: R8Hotspot, points: List<TrackPoint>): Int = occasions(
        points.filter {
            GeoMath.distanceMeters(h.latitude, h.longitude, it.latitude, it.longitude) <= PASS_RADIUS_M &&
                (h.headingDeg == null || it.headingDeg == null || headingsMatch(h.headingDeg, it.headingDeg.toDouble()))
        }.map { it.timestampMs }
    )

    /** Nearest Ka/laser hotspot ahead, driving the way it alerted. */
    fun ahead(spots: List<R8Hotspot>, lat: Double?, lng: Double?, headingDeg: Double?): R8HotspotAhead? {
        if (spots.isEmpty() || lat == null || lng == null || headingDeg == null || headingDeg.isNaN()) return null
        return spots.filter { it.warns }.mapNotNull { h ->
            val m = GeoMath.distanceMeters(lat, lng, h.latitude, h.longitude)
            if (m > AHEAD_MAX_M) return@mapNotNull null
            val bearing = GeoMath.bearingDegrees(lat, lng, h.latitude, h.longitude)
            val inFront = angleBetween(bearing, headingDeg) <= AHEAD_HALF_ANGLE_DEG || m <= 60.0
            val sameWay = h.headingDeg == null || headingsMatch(h.headingDeg, headingDeg)
            if (inFront && sameWay) R8HotspotAhead(h, m) else null
        }.minByOrNull { it.meters }
    }

    fun bandGroup(band: String): String = band.uppercase(java.util.Locale.US)

    fun occasions(times: List<Long>): Int {
        var n = 0
        var last = Long.MIN_VALUE
        for (t in times.sorted()) {
            if (n == 0 || t - last >= OCCASION_GAP_MS) n++
            last = t
        }
        return n
    }

    private fun headingsMatch(a: Double?, b: Double?): Boolean =
        a == null || b == null || angleBetween(a, b) <= HEADING_MATCH_DEG

    fun angleBetween(a: Double, b: Double): Double = abs(((a - b) % 360.0 + 540.0) % 360.0 - 180.0)

    private fun meanHeading(h: List<Double>): Double {
        val x = h.sumOf { kotlin.math.cos(Math.toRadians(it)) }
        val y = h.sumOf { kotlin.math.sin(Math.toRadians(it)) }
        return (Math.toDegrees(kotlin.math.atan2(y, x)) + 360.0) % 360.0
    }
}
