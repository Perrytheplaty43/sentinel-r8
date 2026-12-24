package com.sentinelr8.engine.cameras

import com.sentinelr8.engine.aircraft.AdsbHttp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

/** One square of the camera map as kept on the phone. */
@Serializable
data class SavedCameraTile(val fetchedAtMs: Long, val cameras: List<MapCamera>)

/** Squares of the camera map as files, one per square, in a folder of the app's own. */
class CameraMapStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun file(tile: CameraTile) = File(dir, "${tile.key}.json")

    fun read(tile: CameraTile): SavedCameraTile? = runCatching {
        val f = file(tile)
        if (!f.isFile) null else json.decodeFromString(SavedCameraTile.serializer(), f.readText())
    }.getOrNull()

    /** Written beside the old file and then swapped in, so a stop half way leaves the old one whole. */
    fun write(tile: CameraTile, saved: SavedCameraTile): Boolean = runCatching {
        dir.mkdirs()
        val tmp = File(dir, "${tile.key}.tmp")
        tmp.writeText(json.encodeToString(SavedCameraTile.serializer(), saved))
        val target = file(tile)
        if (!tmp.renameTo(target)) {
            target.delete()
            check(tmp.renameTo(target))
        }
        true
    }.getOrDefault(false)

    /** Keeps [keep] and the most recently written others, [maxTiles] in all. */
    fun prune(keep: Set<CameraTile>, maxTiles: Int = MAX_TILES) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return
        val others = files.filter { f -> CameraTile.parse(f.name.removeSuffix(".json")) !in keep }
            .sortedByDescending { it.lastModified() }
        others.drop((maxTiles - keep.size).coerceAtLeast(0)).forEach { it.delete() }
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        const val MAX_TILES = 12
    }
}

/**
 * Keeps the camera map for the squares around the car: loads them from the phone, downloads one
 * that is missing or over a week old, and keeps the old copy when a download fails.
 *
 * One square at most per call, and failures are backed off (1 minute, doubling, up to 6 hours):
 * the services that answer are shared public ones.
 */
class CameraMapUpdater(
    private val store: CameraMapStore,
    private val http: AdsbHttp,
    private val userAgent: String
) {
    /** [changed] is true when [map] is not the one the last call returned. */
    data class State(val map: CameraMap, val status: String, val changed: Boolean)

    private val loaded = LinkedHashMap<CameraTile, SavedCameraTile>()
    private var map = CameraMap(emptyList())
    private var mapOf: List<Pair<CameraTile, Long>> = emptyList()
    private var failures = 0
    private var retryAtMs = 0L
    private var lastFailure: String? = null

    @Synchronized
    fun update(lat: Double, lon: Double, online: Boolean, nowMs: Long): State {
        val needed = CameraMapSource.tilesNeeded(lat, lon)
        if (needed.isEmpty()) return State(map, "Waiting for a position", changed = false)
        loaded.keys.retainAll(needed.toSet())
        for (tile in needed) if (tile !in loaded) store.read(tile)?.let { loaded[tile] = it }

        val want = needed.firstOrNull { tile ->
            val have = loaded[tile] ?: return@firstOrNull true
            val age = nowMs - have.fetchedAtMs
            age > REFRESH_AFTER_MS || age < -CLOCK_SLACK_MS
        }
        var downloading = false
        if (want != null && online && nowMs >= retryAtMs) {
            downloading = true
            val fresh = download(want)
            if (fresh != null) {
                val saved = SavedCameraTile(nowMs, fresh)
                loaded[want] = saved
                store.write(want, saved)
                store.prune(needed.toSet())
                failures = 0
                lastFailure = null
                // Never two downloads back to back, even when several squares are wanted.
                retryAtMs = nowMs + MIN_GAP_MS
            } else {
                failures++
                retryAtMs = nowMs + (FIRST_RETRY_MS shl (failures - 1).coerceAtMost(10)).coerceAtMost(MAX_RETRY_MS)
            }
        }

        val stamp = needed.mapNotNull { t -> loaded[t]?.let { t to it.fetchedAtMs } }
        val changed = stamp != mapOf
        if (changed) {
            map = CameraMap(needed.flatMap { loaded[it]?.cameras.orEmpty() })
            mapOf = stamp
        }
        return State(map, status(needed, online, nowMs, stillWanted = want != null && (!downloading || lastFailure != null)), changed)
    }

    /** Asks each copy of the service in turn and takes the first whole answer. */
    private fun download(tile: CameraTile): List<MapCamera>? {
        for (endpoint in CameraMapSource.ENDPOINTS) {
            val response = try {
                http.get(CameraMapSource.url(tile, endpoint), mapOf("User-Agent" to userAgent))
            } catch (e: Exception) {
                lastFailure = "no answer"
                continue
            }
            if (response.code !in 200..299) {
                lastFailure = "the map service is busy (${response.code})"
                continue
            }
            val cameras = CameraMapSource.parse(response.body)
            if (cameras != null) return cameras
            lastFailure = "the answer was incomplete"
        }
        return null
    }

    private fun status(needed: List<CameraTile>, online: Boolean, nowMs: Long, stillWanted: Boolean): String {
        val have = needed.mapNotNull { loaded[it] }
        val why = when {
            !stillWanted -> null
            !online -> "no internet"
            else -> lastFailure
        }
        if (loaded[needed.first()] == null) {
            return if (why != null) "No cameras stored for this area yet: $why. It will try again." else "Getting the cameras for this area"
        }
        val oldest = have.minOf { it.fetchedAtMs }
        val days = ((nowMs - oldest) / DAY_MS).coerceAtLeast(0)
        val age = when (days) {
            0L -> "today"
            1L -> "yesterday"
            else -> "$days days ago"
        }
        val count = if (map.size == 1) "1 camera spot" else String.format(Locale.US, "%,d camera spots", map.size)
        val late = if (why != null && nowMs - oldest > REFRESH_AFTER_MS) " An update is due: $why." else ""
        return "$count stored for this area, updated $age.$late"
    }

    /** Forgets what is in memory (the feature was switched off). The files stay for next time. */
    @Synchronized
    fun reset() {
        loaded.clear()
        map = CameraMap(emptyList())
        mapOf = emptyList()
    }

    companion object {
        const val DAY_MS = 86_400_000L
        const val REFRESH_AFTER_MS = 7 * DAY_MS
        const val CLOCK_SLACK_MS = DAY_MS
        const val MIN_GAP_MS = 30_000L
        const val FIRST_RETRY_MS = 60_000L
        const val MAX_RETRY_MS = 6 * 3_600_000L
        /** The busiest squares hold some ten thousand cameras, about 4 MB of text. */
        const val MAX_REPLY_BYTES = 16 * 1024 * 1024
    }
}
