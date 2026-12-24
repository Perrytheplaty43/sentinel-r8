package com.sentinelr8.engine.cameras

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.intelligence.KnownSite
import com.sentinelr8.engine.location.GeoMath
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * One plate-reader camera from the public map of camera positions (OpenStreetMap data).
 * [facing] holds the compass directions it points, when the map says: one for a single camera,
 * several where one map entry stands for a pole with more than one.
 */
@Serializable
data class MapCamera(
    val id: Long,
    val latitude: Double,
    val longitude: Double,
    val facing: List<Float> = emptyList(),
    val operator: String? = null,
    val maker: String? = null
)

/**
 * Plate-reader cameras from the public map, held in a grid so the few near the car are found
 * without walking the whole list. Pure Kotlin.
 *
 * The phone hears almost nothing it can recognise as a camera (none in six and a half hours of
 * recordings on 23 December 2026), so this does not depend on radio at all: it is a list of
 * positions. It is as right as the map is. A camera the map lacks is not shown, and a camera that
 * was taken down may still be listed, so every entry is medium confidence and says where it comes
 * from.
 *
 * Cameras closer together than [MERGE_WITHIN_M] are one entry: two cameras on one pole would
 * otherwise be two alerts for the same spot.
 */
class CameraMap(cameras: List<MapCamera>) {

    private class Spot(val camera: MapCamera, var count: Int = 1)

    private val cells = HashMap<Long, MutableList<Spot>>()

    /** Entries after merging cameras that share a pole. */
    val size: Int

    init {
        var n = 0
        for (c in cameras) {
            if (!c.latitude.isFinite() || !c.longitude.isFinite() || abs(c.latitude) > 90.0 || abs(c.longitude) > 180.0) continue
            val twin = spotsAround(c.latitude, c.longitude, MERGE_WITHIN_M).firstOrNull {
                GeoMath.distanceMeters(c.latitude, c.longitude, it.camera.latitude, it.camera.longitude) <= MERGE_WITHIN_M
            }
            if (twin != null) {
                twin.count++
            } else {
                cells.getOrPut(cellKey(c.latitude, c.longitude)) { ArrayList(2) }.add(Spot(c))
                n++
            }
        }
        size = n
    }

    private fun spotsAround(lat: Double, lon: Double, radiusM: Double): Sequence<Spot> {
        val dLat = radiusM / METERS_PER_DEG
        val dLon = radiusM / (METERS_PER_DEG * cos(Math.toRadians(lat)).coerceAtLeast(0.05))
        val r0 = floor((lat - dLat) / CELL_DEG).toInt()
        val r1 = floor((lat + dLat) / CELL_DEG).toInt()
        val c0 = floor((lon - dLon) / CELL_DEG).toInt()
        val c1 = floor((lon + dLon) / CELL_DEG).toInt()
        return sequence {
            for (r in r0..r1) for (c in c0..c1) cells[pack(r, c)]?.let { yieldAll(it) }
        }
    }

    /**
     * The cameras within [radiusM] of the car as spots the fusion engine already knows how to show
     * (direction and distance by GPS). One that sits within [SAME_AS_LEARNED_M] of a spot the phone
     * learned by itself is left out: that spot is the same camera, with better evidence.
     */
    fun sitesNear(
        lat: Double,
        lon: Double,
        learned: List<KnownSite> = emptyList(),
        radiusM: Double = NEAR_RADIUS_M
    ): List<KnownSite> {
        if (cells.isEmpty() || !lat.isFinite() || !lon.isFinite()) return emptyList()
        val own = learned.filter { !it.weak && it.category == ThreatCategory.FIXED_ALPR }
        val out = ArrayList<KnownSite>()
        for (spot in spotsAround(lat, lon, radiusM)) {
            val c = spot.camera
            if (GeoMath.distanceMeters(lat, lon, c.latitude, c.longitude) > radiusM) continue
            if (own.any { GeoMath.distanceMeters(it.latitude, it.longitude, c.latitude, c.longitude) <= SAME_AS_LEARNED_M }) continue
            out += KnownSite(
                macOrId = ID_PREFIX + c.id,
                label = if (spot.count > 1) "Plate cameras (${spot.count})" else "Plate camera",
                vendor = c.operator?.takeIf { it.isNotBlank() } ?: c.maker?.takeIf { it.isNotBlank() } ?: "Public map",
                category = ThreatCategory.FIXED_ALPR,
                latitude = c.latitude,
                longitude = c.longitude,
                // One listing, not checked by this phone: medium confidence.
                sightingCount = 1,
                peakRssi = MAP_SPOT_RSSI,
                evidence = evidence(c, spot.count)
            )
        }
        return out
    }

    companion object {
        /** Ids of map cameras start with this, so a mute or a lockout of one never touches a radio. */
        const val ID_PREFIX = "OSM:"
        const val NEAR_RADIUS_M = 2_000.0
        const val MERGE_WITHIN_M = 20.0
        const val SAME_AS_LEARNED_M = 75.0
        private const val CELL_DEG = 0.02
        private const val METERS_PER_DEG = 111_320.0
        private const val MAP_SPOT_RSSI = -70

        private fun pack(row: Int, col: Int): Long = (row.toLong() shl 32) or (col.toLong() and 0xFFFFFFFFL)

        private fun cellKey(lat: Double, lon: Double): Long =
            pack(floor(lat / CELL_DEG).toInt(), floor(lon / CELL_DEG).toInt())

        /** In a town centre a dozen can be within reach; a list that long cannot be read at a glance. */
        const val MAX_SHOWN = 3

        /**
         * [threats] with at most [max] cameras from the public map, the nearest ones. Everything
         * that is not a map camera is kept.
         */
        fun nearestOnly(threats: List<DetectedThreat>, max: Int = MAX_SHOWN): List<DetectedThreat> {
            val fromMap = threats.filter { isMapCamera(it) }
            if (fromMap.size <= max) return threats
            val keep = fromMap.sortedWith(compareBy({ it.isLockedOut }, { it.distanceMeters ?: Double.MAX_VALUE }))
                .take(max).mapTo(HashSet()) { it.id }
            return threats.filter { !isMapCamera(it) || it.id in keep }
        }

        /** True for an alert that comes from the public map and not from anything the phone heard. */
        fun isMapCamera(threat: DetectedThreat): Boolean =
            threat.source == SignalSource.LOCAL_MAP && threat.macOrId.startsWith(ID_PREFIX)

        fun evidence(camera: MapCamera, count: Int = 1): String = buildString {
            append("Public map (OpenStreetMap)")
            val words = camera.facing.map { compassWord(it) }.distinct()
            if (count == 1 && words.size in 1..3) {
                append(", faces ")
                append(if (words.size == 1) words[0] else words.dropLast(1).joinToString(", ") + " and " + words.last())
            }
        }

        private val COMPASS = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

        fun compassWord(deg: Float): String = COMPASS[(((deg % 360f) + 360f) % 360f / 45f).roundToInt() % 8]

        /**
         * Directions as the map writes them: degrees ("225", "-90"), a compass word ("SW", "NNE"),
         * a sweep ("90-180", clockwise from the first to the second: its middle), or several of
         * these separated by ";" or ",". Anything else ("forward", "both") is left out, and a full
         * circle ("0-360") is no direction at all.
         */
        fun parseFacing(raw: String?): List<Float> {
            if (raw.isNullOrBlank()) return emptyList()
            val out = ArrayList<Float>(2)
            for (token in raw.split(';', ',')) {
                val t = token.trim().uppercase()
                if (t.isEmpty()) continue
                val one = angle(t)
                if (one != null) {
                    out += one
                    continue
                }
                // A sweep: the dash that separates the two ends is never the first character.
                val dash = t.indexOf('-', startIndex = 1)
                if (dash < 0) continue
                val from = angle(t.substring(0, dash).trim()) ?: continue
                val to = angle(t.substring(dash + 1).trim()) ?: continue
                val span = ((to - from) % 360f + 360f) % 360f
                if (span == 0f) continue
                out += (from + span / 2f) % 360f
            }
            return out.distinct().take(MAX_FACINGS)
        }

        private fun angle(token: String): Float? {
            CARDINALS[token]?.let { return it }
            val deg = token.toFloatOrNull() ?: return null
            return if (deg.isFinite()) ((deg % 360f) + 360f) % 360f else null
        }

        private const val MAX_FACINGS = 4

        private val CARDINALS: Map<String, Float> = listOf(
            "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"
        ).withIndex().associate { (i, name) -> name to i * 22.5f }
    }
}
