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

    fun crowdLine(nowMs: Long, status: String, alertCount: Int, lat: Double?, lon: Double?): String =
        listOf(
            iso(nowMs), "CROWD", "", "", "", "",
            lat?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            lon?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            "", "", "status=$status;alerts=$alertCount"
        ).joinToString(",") { RawRfCaptureFormatter.csvCell(it) }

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
 * Appends drive-log lines to files/drive_logs/drive-yyyyMMdd.csv on an IO coroutine. Lines are
 * queued (dropping the oldest if the disk falls behind) so the scan hot path never blocks.
 */
class DriveLogWriter(private val dir: File) {
    private val queue = Channel<String>(capacity = 8_192, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var job: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    fun start(scope: CoroutineScope) {
        if (isRunning) return
        job = scope.launch(Dispatchers.IO) {
            var writer: BufferedWriter? = null
            var currentName: String? = null
            try {
                while (true) {
                    val line = withTimeoutOrNull(FLUSH_INTERVAL_MS) { queue.receive() }
                    if (line == null) {
                        writer?.flush()
                        continue
                    }
                    val name = DriveLogFormat.fileNameFor(System.currentTimeMillis())
                    if (name != currentName) {
                        writer?.close()
                        dir.mkdirs()
                        val file = File(dir, name)
                        val isNew = !file.exists() || file.length() == 0L
                        writer = BufferedWriter(FileWriter(file, true))
                        if (isNew) {
                            writer.write(DriveLogFormat.HEADER)
                            writer.newLine()
                        }
                        currentName = name
                    }
                    writer?.write(line)
                    writer?.newLine()
                }
            } catch (t: Throwable) {
                if (t !is kotlinx.coroutines.CancellationException) Log.w(TAG, "Drive log writer stopped", t)
            } finally {
                runCatching { writer?.flush() }
                runCatching { writer?.close() }
            }
        }
    }

    fun enqueue(line: String) {
        if (isRunning) queue.trySend(line)
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** Newest drive log file, if any. */
    fun latestFile(): File? = dir.listFiles { f -> f.isFile && f.name.endsWith(".csv") }?.maxByOrNull { it.name }

    companion object {
        private const val TAG = "DriveLogWriter"
        private const val FLUSH_INTERVAL_MS = 2_000L
        const val DIR_NAME = "drive_logs"
    }
}
