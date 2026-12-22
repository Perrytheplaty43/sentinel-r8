package com.sentinelr8.engine.diagnostics

import com.sentinelr8.Edition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** One raw radio packet / scan result, kept verbatim for the "Capture Nearby Raw RF" diagnostic. */
sealed interface RawRfRecord {
    val tsMs: Long
    val address: String
    val rssi: Int
}

data class RawBleRecord(
    override val tsMs: Long,
    override val address: String,
    override val rssi: Int,
    val name: String?,
    val isRandomAddress: Boolean?,
    val txPowerDbm: Int?,
    val primaryPhy: Int?,
    val connectable: Boolean?,
    val serviceUuids: List<String>,
    /** Company id -> payload bytes. */
    val manufacturerData: List<Pair<Int, ByteArray>>,
    /** Service UUID -> payload bytes. */
    val serviceData: List<Pair<String, ByteArray>>,
    /** The full advertisement (AD structures) as received. */
    val rawAdvertisement: ByteArray?
) : RawRfRecord

data class RawVendorIe(val id: Int, val idExt: Int, val bytes: ByteArray)

data class RawWifiRecord(
    override val tsMs: Long,
    override val address: String,
    override val rssi: Int,
    val ssid: String?,
    val frequencyMhz: Int,
    val channelWidth: Int?,
    val capabilities: String?,
    /** Vendor-specific (221) and other information elements, verbatim. */
    val informationElements: List<RawVendorIe>
) : RawRfRecord

/**
 * Thread-safe ring buffer of every raw BLE packet and Wi-Fi scan result from the last
 * [retentionMs] (pure Kotlin, unit tested). Fed by both scanners while scanning; read only when the
 * user taps "Capture Nearby Raw RF". Bounded by [maxRecords] so a BLE flood cannot grow it without
 * limit (oldest records go first).
 */
class RawRfRecorder(
    private val retentionMs: Long = DEFAULT_RETENTION_MS,
    private val maxRecords: Int = DEFAULT_MAX_RECORDS
) {
    private val buffer = ArrayDeque<RawRfRecord>()

    @Synchronized
    fun add(record: RawRfRecord) {
        buffer.addLast(record)
        val cutoff = record.tsMs - retentionMs
        while (buffer.isNotEmpty() && (buffer.size > maxRecords || buffer.first().tsMs < cutoff)) {
            buffer.removeFirst()
        }
    }

    /** Records from the last [windowMs] before [nowMs], oldest first. */
    @Synchronized
    fun snapshot(nowMs: Long, windowMs: Long = DEFAULT_CAPTURE_WINDOW_MS): List<RawRfRecord> {
        val from = nowMs - windowMs
        return buffer.filter { it.tsMs in from..nowMs }.sortedBy { it.tsMs }
    }

    @Synchronized
    fun size(): Int = buffer.size

    @Synchronized
    fun clear() = buffer.clear()

    companion object {
        /**
         * 45 s: drivers tap Capture after the patrol car has passed (often 20-40 s later, once it is
         * safe), so the old 15 s window usually missed the pass itself (Dec 21 2026 drive).
         */
        const val DEFAULT_CAPTURE_WINDOW_MS = 45_000L
        /** Kept longer than the capture window so a capture tapped late still has the full 45 s. */
        const val DEFAULT_RETENTION_MS = 60_000L
        /**
         * Unchanged by the longer window on purpose: the capture is formatted in memory, so this
         * bounds both the ring buffer and the CSV string. In a dense BLE flood the cap, not the
         * window, limits how far back a capture reaches (the newest records are always kept).
         */
        const val DEFAULT_MAX_RECORDS = 40_000
    }
}

/** Context written at the top of a capture file. */
data class CaptureContext(
    val capturedAtMs: Long,
    val windowMs: Long,
    val latitude: Double?,
    val longitude: Double?,
    val speedMph: Float,
    val headingDegrees: Float,
    val appVersion: String,
    val note: String? = null,
    /** Scanner state, so an empty capture explains itself (null: unknown). */
    val screenOn: Boolean? = null,
    val bleScanning: Boolean? = null,
    /** BLE ran in screen-off filtered mode (only filter-matching packets are delivered). */
    val bleFilteredMode: Boolean? = null,
    val wifiScanning: Boolean? = null,
    val wifiThrottled: Boolean? = null,
    /** Wi-Fi scans completed since scanning started. */
    val wifiScanCount: Long? = null
)

/** Pure formatter for raw RF capture files (CSV with a commented summary header). */
object RawRfCaptureFormatter {

    val CSV_HEADER = listOf(
        "type", "time_utc", "ms_before_capture", "address", "name_or_ssid", "rssi", "freq_mhz",
        "tx_power_dbm", "random_addr", "connectable", "phy_or_width", "service_uuids",
        "manufacturer_data", "service_data", "wifi_capabilities", "wifi_information_elements",
        "raw_advertisement_hex", "matched_rule"
    ).joinToString(",")

    /**
     * @param ruleMatcher optional: returns the signature rule id a record matches (or a reason it was
     * filtered), so the capture shows at a glance whether Sentinel would have alerted.
     * @param userCivilianSsids optional: user-muted SSIDs (trimmed, lower-case) so dropped Wi-Fi
     * networks are annotated as civilian-dropped instead of blank when [ruleMatcher] returns null.
     */
    fun format(
        records: List<RawRfRecord>,
        context: CaptureContext,
        ruleMatcher: ((RawRfRecord) -> String?)? = null,
        userCivilianSsids: Set<String> = emptySet()
    ): String {
        val sb = StringBuilder(records.size * 160 + 2048)
        val iso = isoFormatter()
        sb.append("# ${Edition.APP_NAME} raw RF capture\n")
        sb.append("# captured_at_utc=").append(iso.format(Date(context.capturedAtMs)))
            .append(" window_s=").append(context.windowMs / 1000).append('\n')
        sb.append("# position=")
            .append(context.latitude?.let { String.format(Locale.US, "%.6f", it) } ?: "unknown").append(',')
            .append(context.longitude?.let { String.format(Locale.US, "%.6f", it) } ?: "unknown")
            .append(String.format(Locale.US, " speed_mph=%.1f heading_deg=%.0f", context.speedMph, context.headingDegrees))
            .append(" app=").append(commentText(context.appVersion)).append('\n')
        context.note?.takeIf { it.isNotBlank() }?.let { sb.append("# note=").append(commentText(it)).append('\n') }

        val ble = records.filterIsInstance<RawBleRecord>()
        val wifi = records.filterIsInstance<RawWifiRecord>()
        val windowS = (context.windowMs / 1000.0).coerceAtLeast(1.0)
        fun flag(v: Boolean?) = when (v) { null -> "?"; true -> "on"; false -> "off" }
        sb.append("# scanner screen=").append(flag(context.screenOn))
            .append(" ble=").append(flag(context.bleScanning))
            .append(" ble_mode=").append(when (context.bleFilteredMode) { null -> "?"; true -> "screen-off-filtered"; false -> "unfiltered" })
            .append(String.format(Locale.US, " ble_packets_per_s=%.1f", ble.size / windowS))
            .append(" wifi=").append(flag(context.wifiScanning))
            .append(" wifi_throttled=").append(flag(context.wifiThrottled))
            .append(" wifi_scans_total=").append(context.wifiScanCount?.toString() ?: "?")
            .append('\n')
        sb.append("# records=").append(records.size)
            .append(" ble_packets=").append(ble.size)
            .append(" ble_devices=").append(ble.map { it.address }.distinct().size)
            .append(" wifi_results=").append(wifi.size)
            .append(" wifi_bssids=").append(wifi.map { it.address }.distinct().size).append('\n')

        val normalizedUserCivilian = if (userCivilianSsids.isEmpty()) emptySet() else {
            userCivilianSsids.mapTo(HashSet(userCivilianSsids.size)) { it.trim().lowercase(Locale.US) }
        }
        val matches = java.util.IdentityHashMap<RawRfRecord, String?>()
        records.forEach { rec ->
            val matched = if (ruleMatcher != null) runCatching { ruleMatcher(rec) }.getOrNull() else null
            matches[rec] = matched ?: if (rec is RawWifiRecord && normalizedUserCivilian.isNotEmpty()) {
                val key = rec.ssid?.trim()?.lowercase(Locale.US)
                if (!key.isNullOrEmpty() && key in normalizedUserCivilian) "filtered-civilian-ssid (user)" else null
            } else {
                null
            }
        }

        sb.append("# --- strongest devices (peak RSSI) ---\n")
        records.groupBy { (if (it is RawBleRecord) "BLE " else "WIFI ") + it.address }
            .map { (key, list) -> Triple(key, list.maxOf { it.rssi }, list) }
            .sortedByDescending { it.second }
            .take(SUMMARY_ROWS)
            .forEach { (key, peak, list) ->
                val name = list.firstNotNullOfOrNull { r ->
                    when (r) {
                        is RawBleRecord -> r.name
                        is RawWifiRecord -> r.ssid
                    }
                }
                val match = list.firstNotNullOfOrNull { matches[it] }
                sb.append("# ").append(key).append("  peak=").append(peak).append("dBm  n=").append(list.size)
                if (name != null) sb.append("  name='").append(commentText(name)).append('\'')
                if (match != null) sb.append("  rule=").append(commentText(match))
                sb.append('\n')
            }

        sb.append(CSV_HEADER).append('\n')
        for (r in records) {
            val cells = when (r) {
                is RawBleRecord -> listOf(
                    "BLE",
                    iso.format(Date(r.tsMs)),
                    (context.capturedAtMs - r.tsMs).toString(),
                    r.address,
                    r.name.orEmpty(),
                    r.rssi.toString(),
                    "",
                    r.txPowerDbm?.toString().orEmpty(),
                    r.isRandomAddress?.toString().orEmpty(),
                    r.connectable?.toString().orEmpty(),
                    r.primaryPhy?.toString().orEmpty(),
                    r.serviceUuids.joinToString(" "),
                    r.manufacturerData.joinToString(" ") { (id, bytes) -> String.format(Locale.US, "0x%04X=%s", id, hex(bytes)) },
                    r.serviceData.joinToString(" ") { (uuid, bytes) -> "$uuid=${hex(bytes)}" },
                    "",
                    "",
                    r.rawAdvertisement?.let { hex(trimTrailingZeros(it)) }.orEmpty(),
                    matches[r].orEmpty()
                )
                is RawWifiRecord -> listOf(
                    "WIFI",
                    iso.format(Date(r.tsMs)),
                    (context.capturedAtMs - r.tsMs).toString(),
                    r.address,
                    r.ssid.orEmpty(),
                    r.rssi.toString(),
                    r.frequencyMhz.toString(),
                    "",
                    "",
                    "",
                    r.channelWidth?.toString().orEmpty(),
                    "",
                    "",
                    "",
                    r.capabilities.orEmpty(),
                    r.informationElements.joinToString(" ") { ie -> formatIe(ie) },
                    "",
                    matches[r].orEmpty()
                )
            }
            cells.joinTo(sb, ",") { csvCell(it) }
            sb.append('\n')
        }
        return sb.toString()
    }

    /** "221:00:50:F2=hex" for vendor IEs (OUI split out), "id=hex" otherwise. */
    fun formatIe(ie: RawVendorIe): String {
        if (ie.id == 221 && ie.bytes.size >= 3) {
            val oui = String.format(Locale.US, "%02X:%02X:%02X", ie.bytes[0].toInt() and 0xFF, ie.bytes[1].toInt() and 0xFF, ie.bytes[2].toInt() and 0xFF)
            return "221:$oui=${hex(ie.bytes.copyOfRange(3, ie.bytes.size))}"
        }
        val id = if (ie.id == 255) "255.${ie.idExt}" else ie.id.toString()
        return "$id=${hex(ie.bytes)}"
    }

    fun hex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX[v ushr 4]
            chars[i * 2 + 1] = HEX[v and 0x0F]
        }
        return String(chars)
    }

    /**
     * Legacy advertisements come back zero-padded to 62 bytes; walk TLV AD structures (length byte
     * followed by `length` bytes) and trim only after the terminating `0x00` length byte so
     * legitimate trailing `0x00` bytes inside a payload are preserved.
     */
    fun trimTrailingZeros(bytes: ByteArray): ByteArray {
        var i = 0
        while (i < bytes.size) {
            val len = bytes[i].toInt() and 0xFF
            if (len == 0) return if (i == bytes.size) bytes else bytes.copyOf(i)
            val next = i + 1 + len
            if (next > bytes.size) return bytes
            i = next
        }
        return bytes
    }

    /** CSV cell with spreadsheet-formula neutralization (same rules as the sightings export). */
    fun csvCell(value: String): String {
        // Plain numbers (RSSI "-72") are data, not formulas.
        val numeric = NUMBER.matches(value)
        val guarded = if (!numeric && value.isNotEmpty() && value[0] in FORMULA_TRIGGERS) "'$value" else value
        return if (guarded.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${guarded.replace("\"", "\"\"")}\""
        } else {
            guarded
        }
    }

    /**
     * Text inside a `#` summary line. Those lines are not CSV-quoted, so a spreadsheet splits them
     * at commas: a device named `x,=HYPERLINK(...)` would otherwise put a live formula in its own
     * cell. Separators, quotes and control characters become spaces, keeping the line one cell.
     */
    fun commentText(value: String): String = buildString(value.length) {
        for (c in value) append(if (c == ',' || c == '"' || c < ' ' || c == '\u007F') ' ' else c)
    }

    fun isoFormatter(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    private val FORMULA_TRIGGERS = charArrayOf('=', '+', '-', '@', '\t', '\r')
    private val NUMBER = Regex("^-?[0-9]+(\\.[0-9]+)?$")
    private val HEX = "0123456789ABCDEF".toCharArray()
    private const val SUMMARY_ROWS = 40
}
