package com.sentinelr8.engine.cameras

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import kotlin.math.cos
import kotlin.math.floor

/** A one-degree square of the map, named by its south-west corner. */
data class CameraTile(val lat: Int, val lon: Int) {
    val key: String get() = "${lat}_$lon"

    companion object {
        fun parse(key: String): CameraTile? {
            val parts = key.split('_')
            if (parts.size != 2) return null
            val lat = parts[0].toIntOrNull() ?: return null
            val lon = parts[1].toIntOrNull() ?: return null
            return if (lat in -90..89 && lon in -180..179) CameraTile(lat, lon) else null
        }
    }
}

/**
 * Where the public map of plate-reader cameras comes from, and how its replies are read.
 *
 * The data is OpenStreetMap's: every object tagged `man_made=surveillance` with
 * `surveillance:type=ALPR`, asked for through the public Overpass service. It is fetched one whole
 * one-degree square at a time (about 110 km a side) and kept on the phone, so the service is told
 * which square the car is in and nothing finer, and is asked about once a week.
 *
 * The Overpass service is run for people and for apps with few users. That fits the developer's own
 * build. A build with many users must not point at it: it needs the same squares served from its
 * own host. See docs/next-feature/HANDOFF.md.
 */
object CameraMapSource {
    /**
     * The public service, and a second public copy of it that is asked when the first is busy.
     * On the evening this was written the first answered "busy" six times in a row.
     */
    val ENDPOINTS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter"
    )

    /** The neighbouring square is fetched too once the car is this close to an edge. */
    const val EDGE_MARGIN_M = 10_000.0
    private const val METERS_PER_DEG = 111_320.0
    private const val QUERY_TIMEOUT_S = 60
    private const val MAX_TEXT = 60

    fun tileOf(lat: Double, lon: Double): CameraTile? {
        if (!lat.isFinite() || !lon.isFinite() || lat < -90.0 || lat >= 90.0 || lon < -180.0 || lon >= 180.0) return null
        return CameraTile(floor(lat).toInt(), floor(lon).toInt())
    }

    /** The car's own square first, then any neighbour whose edge is within [EDGE_MARGIN_M]. */
    fun tilesNeeded(lat: Double, lon: Double): List<CameraTile> {
        val own = tileOf(lat, lon) ?: return emptyList()
        val latMargin = EDGE_MARGIN_M / METERS_PER_DEG
        val lonMargin = EDGE_MARGIN_M / (METERS_PER_DEG * cos(Math.toRadians(lat)).coerceAtLeast(0.05))
        val dLat = when {
            lat - own.lat < latMargin -> -1
            own.lat + 1 - lat < latMargin -> 1
            else -> 0
        }
        val dLon = when {
            lon - own.lon < lonMargin -> -1
            own.lon + 1 - lon < lonMargin -> 1
            else -> 0
        }
        val out = mutableListOf(own)
        if (dLat != 0) out += CameraTile(own.lat + dLat, own.lon)
        if (dLon != 0) out += CameraTile(own.lat, own.lon + dLon)
        if (dLat != 0 && dLon != 0) out += CameraTile(own.lat + dLat, own.lon + dLon)
        return out.filter { it.lat in -90..89 && it.lon in -180..179 }
    }

    /** The question put to the service: every plate-reader camera in the square, with its tags. */
    fun query(tile: CameraTile): String =
        "[out:json][timeout:$QUERY_TIMEOUT_S];" +
            "node[\"man_made\"=\"surveillance\"][\"surveillance:type\"~\"ALPR\"]" +
            "(${tile.lat},${tile.lon},${tile.lat + 1},${tile.lon + 1});out body;"

    fun url(tile: CameraTile, endpoint: String = ENDPOINTS.first()): String =
        endpoint + "?data=" + URLEncoder.encode(query(tile), "UTF-8")

    @Serializable
    private data class Reply(val elements: List<Element>? = null, val remark: String? = null)

    @Serializable
    private data class Element(
        val type: String = "",
        val id: Long = 0,
        val lat: Double? = null,
        val lon: Double? = null,
        val tags: Map<String, String> = emptyMap()
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * The cameras in a reply, or null when the reply cannot be trusted as the whole answer: not the
     * expected shape, or carrying a remark. The service answers "200 OK" with a remark and a partial
     * list when a query ran out of time, and a partial list must never replace a full one.
     */
    fun parse(body: String): List<MapCamera>? {
        val reply = runCatching { json.decodeFromString(Reply.serializer(), body) }.getOrNull() ?: return null
        val elements = reply.elements ?: return null
        if (!reply.remark.isNullOrBlank()) return null
        return elements.mapNotNull { e ->
            val lat = e.lat ?: return@mapNotNull null
            val lon = e.lon ?: return@mapNotNull null
            if (e.type != "node" || !lat.isFinite() || !lon.isFinite()) return@mapNotNull null
            val kinds = e.tags["surveillance:type"]?.split(';')?.map { it.trim() }.orEmpty()
            if (kinds.none { it.equals("ALPR", ignoreCase = true) }) return@mapNotNull null
            MapCamera(
                id = e.id,
                latitude = lat,
                longitude = lon,
                facing = CameraMap.parseFacing(e.tags["direction"] ?: e.tags["camera:direction"]),
                operator = clean(e.tags["operator"]),
                maker = clean(e.tags["manufacturer"] ?: e.tags["brand"])
            )
        }
    }

    private fun clean(text: String?): String? =
        text?.filter { !it.isISOControl() }?.trim()?.take(MAX_TEXT)?.takeIf { it.isNotEmpty() }
}
