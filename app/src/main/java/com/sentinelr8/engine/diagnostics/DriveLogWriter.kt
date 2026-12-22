package com.sentinelr8.engine.diagnostics

import android.util.Log
import com.sentinelr8.domain.model.RawSignalObservation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Drive-log gate for R8 telemetry (~1 frame/s, mostly identical): passes a frame when the camera
 * or GPS-fix part changed, the frame is not the known five-part shape, or [INTERVAL_MS] passed.
 */
class R8TelemetryLogGate {
    private var lastSig: String? = null
    private var lastMs = Long.MIN_VALUE

    @Synchronized
    fun allow(bytes: ByteArray, nowMs: Long): Boolean {
        val frame = com.sentinelr8.engine.r8.R8TelemetryDecoder.parse(bytes)
        val sig = frame?.let { "${it.cameraType}|${it.cameraFeet}|${it.gpsFix}" }
            ?: return true.also { lastSig = null; lastMs = nowMs }
        val due = lastMs == Long.MIN_VALUE || nowMs - lastMs >= INTERVAL_MS || nowMs < lastMs
        if (!due && sig == lastSig) return false
        lastSig = sig
        lastMs = nowMs
        return true
    }

    companion object {
        const val INTERVAL_MS = 30_000L
    }
}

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
        onRouteDetails: String? = null,
        parked: Boolean? = null
    ): String {
        val extra = buildList {
            add("status=${sanitizeExtra(status)}")
            add("alerts=$alertCount")
            road?.takeIf { it.isNotBlank() }?.let { add("road=${sanitizeExtra(it)}") }
            headingDeg?.let { add(String.format(Locale.US, "hdg=%.0f", it)) }
            speedMph?.let { add(String.format(Locale.US, "spd=%.1f", it)) }
            onRouteCount?.let { add("on_route=$it") }
            onRouteDetails?.takeIf { it.isNotBlank() }?.let { add("on_route_alerts=${sanitizeExtra(it)}") }
            parked?.let { add("parked=${if (it) 1 else 0}") }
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
        val ascii = String(CharArray(bytes.size) { i ->
            val c = bytes[i].toInt() and 0xFF
            if (c in 0x20..0x7E) c.toChar() else '.'
        })
        // All printable: the ascii is lossless, so the hex would only double the row.
        val printable = bytes.isNotEmpty() && bytes.all { (it.toInt() and 0xFF) in 0x20..0x7E }
        val payload = if (printable) "ascii=$ascii" else "hex=${RawRfCaptureFormatter.hex(bytes)};ascii=$ascii"
        return listOf(iso(timestampMs), "R8", channel, "", "", "", "", "", "", "", "dir=$direction;$payload")
            .joinToString(",") { RawRfCaptureFormatter.csvCell(it) }
    }

    /**
     * An alert decision for the top threat (voice / chirp / silent:<reason>), written only when it
     * changes, so "did it alert, and why not?" can be answered after a drive.
     */
    fun alertLine(
        nowMs: Long,
        decision: String,
        threat: com.sentinelr8.domain.model.DetectedThreat,
        lat: Double?,
        lon: Double?,
        speedMph: Float
    ): String {
        val extra = buildList {
            add("decision=${sanitizeExtra(decision)}")
            add("cat=${threat.category.name}")
            add("conf=${threat.confidence.name}")
            add("src=${threat.source.name}")
            add("bars=${threat.signalBars}")
            add("trend=${threat.trend.name}")
            add("dir=${threat.direction.relative.name}")
            threat.distanceMeters?.let { add(String.format(Locale.US, "dist=%.0f", it)) }
            add("route=${threat.routeRelevance.name}")
            threat.matchEvidence?.takeIf { it.isNotBlank() }?.let { add("ev=${sanitizeExtra(it)}") }
        }.joinToString(";")
        return listOf(
            iso(nowMs),
            "ALERT",
            threat.macOrId,
            threat.displayName,
            threat.smoothedRssi.toInt().toString(),
            "",
            lat?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            lon?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            String.format(Locale.US, "%.1f", speedMph),
            threat.ruleId.orEmpty(),
            extra
        ).joinToString(",") { RawRfCaptureFormatter.csvCell(it) }
    }

    /** An R8 hardware-mute decision or result. */
    fun r8NoteLine(nowMs: Long, note: String): String =
        listOf(iso(nowMs), "R8", "mute", "", "", "", "", "", "", "", note)
            .joinToString(",") { RawRfCaptureFormatter.csvCell(it) }

    /** Daily file in the phone's current time zone (read per call, so a zone change applies). */
    fun fileNameFor(nowMs: Long): String =
        "drive-" + DAY.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(nowMs)) + ".csv"

    // java.time formatters are immutable and thread-safe: lines are formatted on the scan path for
    // every BLE device every second, where building a SimpleDateFormat per line was pure garbage.
    private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)
    private val ISO_UTC: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).withZone(ZoneOffset.UTC)

    private fun iso(ms: Long): String = ISO_UTC.format(Instant.ofEpochMilli(ms))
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
 * logs are pruned at start and at each day rollover ([DriveLogRetention]); written lines reach the
 * file within [FLUSH_INTERVAL_MS]; on stop the queued tail is written out before the file is closed.
 */
class DriveLogWriter(private val dir: File) {
    private val queue = Channel<String>(capacity = 8_192, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    @Volatile private var job: Job? = null
    /** The writer that was stopped last; a new one waits for it to finish its tail. */
    @Volatile private var previousJob: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    // ATOMIC: a writer stopped before it was ever dispatched (scanning toggled off right after on)
    // still runs its finally block, so its queued lines are written instead of leaking into the
    // next session.
    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun start(scope: CoroutineScope) {
        if (isRunning) return
        val previous = previousJob
        job = scope.launch(Dispatchers.IO, start = CoroutineStart.ATOMIC) {
            var writer: BufferedWriter? = null
            var currentFile: File? = null
            var currentName: String? = null
            var dirty = false
            var lastFlushNs = System.nanoTime()

            fun closeCurrent() {
                runCatching { writer?.close() }
                writer = null
                currentFile = null
                currentName = null
            }

            fun flush() {
                writer?.flush()
                dirty = false
                lastFlushNs = System.nanoTime()
                // Deleted underneath us (DELETE DRIVE LOGS racing a restart): appending to an
                // unlinked file would silently lose the rest of the drive. Reopen on the next line.
                if (currentFile?.exists() == false) closeCurrent()
            }

            fun write(line: String) {
                val name = DriveLogFormat.fileNameFor(System.currentTimeMillis())
                if (name != currentName) {
                    val rollover = currentName != null
                    closeCurrent()
                    dir.mkdirs()
                    val file = File(dir, name)
                    val isNew = !file.exists() || file.length() == 0L
                    val w = BufferedWriter(OutputStreamWriter(FileOutputStream(file, true), Charsets.UTF_8))
                    writer = w
                    currentFile = file
                    currentName = name
                    if (isNew) {
                        w.write(DriveLogFormat.HEADER)
                        w.newLine()
                    }
                    // A drive across midnight: keep the 14-file / 200 MB bound without a restart.
                    if (rollover) runCatching { prune() }.onFailure { Log.w(TAG, "Drive log prune failed", it) }
                }
                writer?.write(line)
                writer?.newLine()
                dirty = true
            }

            try {
                previous?.join()
                runCatching { prune() }.onFailure { Log.w(TAG, "Drive log prune failed", it) }
                while (true) {
                    // Nothing unflushed: sleep until the next line (no timer wakeups while idle).
                    // Otherwise wake by the flush deadline. select's onTimeout, unlike
                    // withTimeoutOrNull around receive(), can't drop a line it already dequeued.
                    val line = if (!dirty) {
                        queue.receive()
                    } else {
                        val waitMs = FLUSH_INTERVAL_MS - (System.nanoTime() - lastFlushNs) / 1_000_000L
                        if (waitMs <= 0L) null else receiveOrNull(waitMs)
                    }
                    if (line != null) write(line)
                    // Bounded staleness even under a constant stream of lines (a crash or a
                    // process kill loses at most the last couple of seconds).
                    if (dirty && System.nanoTime() - lastFlushNs >= FLUSH_INTERVAL_MS * 1_000_000L) flush()
                }
            } catch (t: Throwable) {
                if (t !is kotlinx.coroutines.CancellationException) Log.w(TAG, "Drive log writer stopped", t)
            } finally {
                // Cancelled while still waiting for the previous writer: never write alongside it.
                runCatching { withContext(NonCancellable) { previous?.join() } }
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

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun receiveOrNull(timeoutMs: Long): String? = select<String?> {
        queue.onReceive { it }
        onTimeout(timeoutMs) { null }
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
