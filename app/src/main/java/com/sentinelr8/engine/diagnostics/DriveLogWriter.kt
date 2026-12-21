package com.sentinelr8.engine.diagnostics

import android.util.Log
import com.sentinelr8.domain.model.RawSignalObservation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Pure line formatting for the opt-in drive log (unit tested). */
object DriveLogFormat {
    const val HEADER = "time_utc,source,address,name_or_ssid,rssi,freq_mhz,lat,lon,speed_mph,matched_rule,extra"

    fun observationLine(
        obs: RawSignalObservation,
        lat: Double?,
        lon: Double?,
        speedMph: Float,
        matchedRule: String?
    ): String {
        val extra = buildList {
            if (obs.serviceUuids.isNotEmpty()) add("uuids=" + obs.serviceUuids.joinToString(" "))
            if (obs.manufacturerIds.isNotEmpty()) {
                add("mfg=" + obs.manufacturerIds.joinToString(" ") { String.format(Locale.US, "0x%04X", it) })
            }
            if (obs.isRandomAddress) add("random")
            obs.txPowerDbm?.let { add("tx=$it") }
        }.joinToString(";")
        return listOf(
            iso(obs.timestampMs),
            obs.source.name,
            obs.macOrId,
            obs.nameOrSsid.orEmpty(),
            obs.rssi.toString(),
            obs.frequencyMhz?.toString().orEmpty(),
            lat?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            lon?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            String.format(Locale.US, "%.1f", speedMph),
            matchedRule.orEmpty(),
            extra
        ).joinToString(",") { RawRfCaptureFormatter.csvCell(it) }
    }

    fun crowdLine(
        nowMs: Long,
        status: String,
        alertCount: Int,
        lat: Double?,
        lon: Double?,
        road: String? = null,
        headingDeg: Float? = null,
        speedMph: Float? = null,
        onRouteCount: Int? = null,
        onRouteDetails: String? = null
    ): String {
        val extra = buildList {
            add("status=${sanitizeExtra(status)}")
            add("alerts=$alertCount")
            road?.takeIf { it.isNotBlank() }?.let { add("road=${sanitizeExtra(it)}") }
            headingDeg?.let { add(String.format(Locale.US, "hdg=%.0f", it)) }
            speedMph?.let { add(String.format(Locale.US, "spd=%.1f", it)) }
            onRouteCount?.let { add("on_route=$it") }
            onRouteDetails?.takeIf { it.isNotBlank() }?.let { add("on_route_alerts=${sanitizeExtra(it)}") }
        }.joinToString(";")
        return listOf(
            iso(nowMs), "CROWD", "", "", "", "",
            lat?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            lon?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            speedMph?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
            "", extra
        ).joinToString(",") { RawRfCaptureFormatter.csvCell(it) }
    }

    /** Compact ADS-B poll telemetry row (`source=ADSB`). */
    fun adsbLine(
        nowMs: Long,
        status: String,
        usableCount: Int,
        matchedCount: Int,
        endpoint: String? = null,
        matchedDetails: String? = null,
        lat: Double? = null,
        lon: Double? = null
    ): String {
        val extra = buildList {
            add("status=${sanitizeExtra(status)}")
            add("usable=$usableCount")
            add("matched=$matchedCount")
            endpoint?.takeIf { it.isNotBlank() }?.let { add("ep=${sanitizeExtra(it)}") }
            matchedDetails?.takeIf { it.isNotBlank() }?.let { add("ac=${sanitizeExtra(it)}") }
        }.joinToString(";")
        return listOf(
            iso(nowMs), "ADSB", "", "", "", "",
            lat?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            lon?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            "", "", extra
        ).joinToString(",") { RawRfCaptureFormatter.csvCell(it) }
    }

    private fun sanitizeExtra(value: String): String = value.replace(';', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    /**
     * Raw Uniden R8 BLE traffic (protocol capture): address = channel (alerts, cmd-response,
     * telemetry, cmd), extra = direction, hex and printable ASCII.
     */
    fun r8RawLine(timestampMs: Long, direction: String, channel: String, bytes: ByteArray): String {
        val hex = bytes.joinToString("") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
        val ascii = String(CharArray(bytes.size) { i ->
            val c = bytes[i].toInt() and 0xFF
            if (c in 0x20..0x7E) c.toChar() else '.'
        })
        return listOf(iso(timestampMs), "R8", channel, "", "", "", "", "", "", "", "dir=$direction;hex=$hex;ascii=$ascii")
            .joinToString(",") { RawRfCaptureFormatter.csvCell(it) }
    }

    /** An R8 hardware-mute decision or result. */
    fun r8NoteLine(nowMs: Long, note: String): String =
        listOf(iso(nowMs), "R8", "mute", "", "", "", "", "", "", "", note)
            .joinToString(",") { RawRfCaptureFormatter.csvCell(it) }

    fun fileNameFor(nowMs: Long): String =
        "drive-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs)) + ".csv"

    private fun iso(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date(ms))
}

/**
 * Per-key rate limiter (pure): BLE advertisers repeat many times a second, so the drive log keeps
 * at most one line per device per [minIntervalMs]. Bounded to [maxKeys] entries.
 */
class DriveLogThrottle(
    private val minIntervalMs: Long = 1_000L,
    private val maxKeys: Int = 5_000
) {
    private val last = object : LinkedHashMap<String, Long>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > maxKeys
    }

    @Synchronized
    fun allow(key: String, nowMs: Long): Boolean {
        val prev = last[key]
        if (prev != null && nowMs - prev < minIntervalMs) return false
        last[key] = nowMs
        return true
    }
}

/**
 * Which drive logs to delete so the folder stays bounded (pure, unit tested). Nothing used to
 * delete them: a log of every Wi-Fi result and BLE device grows without limit.
 *
 * Keeps the newest [keepFiles] daily files, then drops the oldest of those while the total is over
 * [maxTotalBytes]. The newest file is never deleted.
 */
object DriveLogRetention {
    const val KEEP_FILES = 14
    const val MAX_TOTAL_BYTES = 200L * 1024 * 1024

    /** @param files name to size in bytes. Names sort by date (`drive-yyyyMMdd.csv`). */
    fun filesToDelete(
        files: List<Pair<String, Long>>,
        keepFiles: Int = KEEP_FILES,
        maxTotalBytes: Long = MAX_TOTAL_BYTES
    ): List<String> {
        val newestFirst = files.sortedByDescending { it.first }
        val keep = newestFirst.take(keepFiles.coerceAtLeast(1)).toMutableList()
        val delete = newestFirst.drop(keepFiles.coerceAtLeast(1)).map { it.first }.toMutableList()
        while (keep.size > 1 && keep.sumOf { it.second } > maxTotalBytes) {
            delete += keep.removeAt(keep.size - 1).first
        }
        return delete
    }
}

/**
 * Appends drive-log lines to files/drive_logs/drive-yyyyMMdd.csv on an IO coroutine. Lines are
 * queued (dropping the oldest if the disk falls behind) so the scan hot path never blocks. Old
 * logs are pruned at start ([DriveLogRetention]); on stop the queued tail is written out before
 * the file is closed.
 */
class DriveLogWriter(private val dir: File) {
    private val queue = Channel<String>(capacity = 8_192, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    @Volatile private var job: Job? = null
    /** The writer that was stopped last; a new one waits for it to finish its tail. */
    @Volatile private var previousJob: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    @Synchronized
    fun start(scope: CoroutineScope) {
        if (isRunning) return
        val previous = previousJob
        job = scope.launch(Dispatchers.IO) {
            var writer: BufferedWriter? = null
            var currentName: String? = null

            fun write(line: String) {
                val name = DriveLogFormat.fileNameFor(System.currentTimeMillis())
                if (name != currentName) {
                    writer?.close()
                    dir.mkdirs()
                    val file = File(dir, name)
                    val isNew = !file.exists() || file.length() == 0L
                    writer = BufferedWriter(FileWriter(file, true))
                    if (isNew) {
                        writer?.write(DriveLogFormat.HEADER)
                        writer?.newLine()
                    }
                    currentName = name
                }
                writer?.write(line)
                writer?.newLine()
            }

            try {
                previous?.join()
                runCatching { prune() }.onFailure { Log.w(TAG, "Drive log prune failed", it) }
                while (true) {
                    val line = withTimeoutOrNull(FLUSH_INTERVAL_MS) { queue.receive() }
                    if (line == null) {
                        writer?.flush()
                        continue
                    }
                    write(line)
                }
            } catch (t: Throwable) {
                if (t !is kotlinx.coroutines.CancellationException) Log.w(TAG, "Drive log writer stopped", t)
            } finally {
                // Stopped: the last seconds of the drive are still queued. Plain file writes, so
                // this runs to the end even though the coroutine is cancelled.
                runCatching {
                    while (true) write(queue.tryReceive().getOrNull() ?: break)
                }
                runCatching { writer?.flush() }
                runCatching { writer?.close() }
            }
        }
    }

    fun enqueue(line: String) {
        if (isRunning) queue.trySend(line)
    }

    /** Convenience helper to append an ADS-B poll summary when the writer is running. */
    fun logAdsb(
        nowMs: Long,
        status: String,
        usableCount: Int,
        matchedCount: Int,
        endpoint: String? = null,
        matchedDetails: String? = null,
        lat: Double? = null,
        lon: Double? = null
    ) {
        if (isRunning) {
            queue.trySend(DriveLogFormat.adsbLine(nowMs, status, usableCount, matchedCount, endpoint, matchedDetails, lat, lon))
        }
    }

    @Synchronized
    fun stop() {
        val running = job ?: return
        previousJob = running
        job = null
        running.cancel()
    }

    /** Stops the writer, waits for it to close its file, and deletes every drive log. */
    suspend fun deleteAll(): Int {
        stop()
        previousJob?.join()
        return deleteAllIn(dir)
    }

    private fun prune() {
        val files = logFiles(dir)
        val doomed = DriveLogRetention.filesToDelete(files.map { it.name to it.length() }).toSet()
        files.filter { it.name in doomed }.forEach { it.delete() }
    }

    /** Newest drive log file, if any. */
    fun latestFile(): File? = logFiles(dir).maxByOrNull { it.name }

    companion object {
        private const val TAG = "DriveLogWriter"
        private const val FLUSH_INTERVAL_MS = 2_000L
        const val DIR_NAME = "drive_logs"

        fun logFiles(dir: File): List<File> =
            dir.listFiles { f -> f.isFile && f.name.endsWith(".csv") }?.toList().orEmpty()

        /** Deletes every drive log in [dir]; returns how many files were removed. */
        fun deleteAllIn(dir: File): Int = logFiles(dir).count { it.delete() }
    }
}
