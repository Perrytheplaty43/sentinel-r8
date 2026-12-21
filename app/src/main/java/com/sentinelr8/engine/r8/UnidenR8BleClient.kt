package com.sentinelr8.engine.r8

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

/**
 * Pure-Kotlin Uniden R8 / R8w BLE alert frame parser (unit-testable, zero Android dependencies).
 *
 * Supports:
 *  - The slot format documented for the R8 / R8w (community captures, AegisX86/UnidenR8wlink and
 *    JeremyWhittaker/unidenr8_bluetooth): up to four `&`-separated slots, each `0` (empty) or
 *    `active,alertId,BAND,strength,rawSignal,freqGHz,DIR,muteCode[,receiveMode]`, e.g.
 *    `"1,00,KA,3,33,33.7850,R,1&0&0&0"`. Only this format carries the R8's own mute state, so
 *    only it ([R8Frame.isSlotFormat]) can ever enable a hardware mute command.
 *  - Legacy ASCII/CSV frames from characteristic `6eb675ab-8bd1-1b9a-7444-621e52ec6823`, e.g.:
 *      `"KA,34.712,F,6"`, `"K,24.150,R,4"`, `"LASER,0,F,8"`, or multi-alert frames separated by
 *      `\n` or `;`.
 *  - Binary R8wlink alert frames (optional `0xAA` or `0xAA 0x55` header followed by 5-byte alert
 *    records: `[bandCode, freqHi, freqLo, dirByte, signalBars]`).
 */
object UnidenR8PacketParser {
    const val ALERT_CHARACTERISTIC_UUID_STR = "6eb675ab-8bd1-1b9a-7444-621e52ec6823"
    const val CCCD_UUID_STR = "00002902-0000-1000-8000-00805f9b34fb"

    private const val SYNC_BYTE_1: Byte = 0xAA.toByte()
    private const val SYNC_BYTE_2: Byte = 0x55.toByte()
    private const val MAX_SLOTS = 8

    /**
     * One decoded notification. [isValid] is false when nothing in the payload was recognisable
     * (e.g. the tail fragment of a frame split across 20-byte notifications): callers must then
     * keep their current alerts instead of treating the frame as "all clear".
     */
    data class R8Frame(
        val alerts: List<DetectedThreat>,
        val isValid: Boolean,
        /** Active slots, in the R8's slot order (first = the alert it is sounding). Slot format only. */
        val slots: List<R8Slot> = emptyList(),
        /** True only for the documented slot format, the one that reports the R8's mute state. */
        val isSlotFormat: Boolean = false
    )

    /** One active alert slot of a slot-format frame. [band] is normalized (KA, K, X, LASER, ...). */
    data class R8Slot(
        val index: Int,
        val band: String,
        val strength: Int,
        val frequencyGhz: Double?,
        val direction: RelativeDirection,
        /** The R8's own mute code for this alert ([R8MuteCodes]); null when unreadable. */
        val muteCode: Int?
    )

    private val KNOWN_BANDS = setOf("X", "K", "KA", "KU", "LASER", "MRCD", "MRCT", "GATSO")
    private val CLEAR_TOKENS = setOf("NONE", "CLEAR", "IDLE")

    fun parse(bytes: ByteArray, nowMs: Long = System.currentTimeMillis()): List<DetectedThreat> =
        parseFrame(bytes, nowMs).alerts

    fun parseFrame(bytes: ByteArray, nowMs: Long = System.currentTimeMillis()): R8Frame {
        if (bytes.isEmpty()) return R8Frame(emptyList(), isValid = false)
        if (looksLikeAscii(bytes)) {
            val text = String(bytes, StandardCharsets.US_ASCII).replace("\u0000", "").trim()
            if (looksLikeSlotFormat(text)) return parseSlotFrame(text, nowMs)
        }
        if (looksLikeAsciiCsv(bytes)) {
            return parseTextFrame(String(bytes, StandardCharsets.US_ASCII), nowMs)
        }
        return parseBinary(bytes, nowMs)
    }

    fun parseText(text: String, nowMs: Long = System.currentTimeMillis()): List<DetectedThreat> =
        parseTextFrame(text, nowMs).alerts

    fun parseTextFrame(text: String, nowMs: Long = System.currentTimeMillis()): R8Frame {
        val cleaned = text.replace("\u0000", "").trim()
        if (cleaned.isEmpty()) return R8Frame(emptyList(), isValid = false)

        val lines = cleaned.split('\n', '\r', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val results = ArrayList<DetectedThreat>(lines.size)
        var recognized = false
        for (line in lines) {
            val band = line.substringBefore(',').trim().uppercase(Locale.US)
            if (band in CLEAR_TOKENS) {
                recognized = true
                continue
            }
            if (band !in KNOWN_BANDS) continue // fragment or unknown token: never invent a band
            val threat = parseCsvLine(line, nowMs)
            if (threat != null) {
                recognized = true
                results.add(threat)
            } else if (isExplicitZeroBars(line)) {
                recognized = true // a well-formed "band ended" record
            }
            // Anything else (e.g. a truncated "K,24.150,R") is a fragment: ignored, not a clear.
        }
        return R8Frame(dedupe(results), isValid = recognized)
    }

    private val SLOT_RECORD_START = Regex("^[01],\\d{1,3},[A-Za-z]")

    /** `&`-separated slots, or a single record that starts like one (`1,00,KA,...`). */
    fun looksLikeSlotFormat(text: String): Boolean =
        text.contains('&') || SLOT_RECORD_START.containsMatchIn(text)

    /**
     * Strict: every `&` part must be an empty slot (`0`) or a complete record, otherwise the whole
     * frame is invalid (a fragment split across notifications must never clear or invent alerts).
     */
    fun parseSlotFrame(text: String, nowMs: Long = System.currentTimeMillis()): R8Frame {
        val parts = text.split('&').map { it.trim() }
        if (parts.isEmpty() || parts.size > MAX_SLOTS) return R8Frame(emptyList(), isValid = false)
        val slots = ArrayList<R8Slot>(parts.size)
        for ((index, part) in parts.withIndex()) {
            if (part == "0") continue
            val slot = parseSlotRecord(index, part) ?: return R8Frame(emptyList(), isValid = false)
            if (slot.strength > 0) slots.add(slot) // an inactive record ("0,...") parses with strength 0
        }
        val alerts = slots.map { slot ->
            buildThreat(
                bandRaw = slot.band,
                freqRaw = slot.frequencyGhz?.let { String.format(Locale.US, "%.3f", it) } ?: "0",
                relative = slot.direction,
                bars = slot.strength,
                nowMs = nowMs,
                muteCode = slot.muteCode
            )
        }
        return R8Frame(dedupe(alerts), isValid = true, slots = slots, isSlotFormat = true)
    }

    /** Null when malformed. An inactive record (`0,...`) parses with strength 0. */
    private fun parseSlotRecord(index: Int, record: String): R8Slot? {
        val f = record.split(',').map { it.trim() }
        if (f.size < 8) return null
        val active = f[0].toIntOrNull() ?: return null
        if (active != 0 && active != 1) return null
        if (f[1].toIntOrNull() == null) return null
        val band = normalizeSlotBand(f[2]) ?: return null
        val strength = f[3].toIntOrNull() ?: return null
        if (strength < 0) return null
        if (f[4].isNotEmpty() && f[4].toIntOrNull() == null) return null
        val freq = if (band == "LASER") null else f[5].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        val dir = f[6]
        if (dir.length != 1 || !dir[0].isLetter()) return null
        val muteCode = f[7].toIntOrNull()?.takeIf { it in R8MuteCodes.ALL }
        return R8Slot(
            index = index,
            band = band,
            strength = if (active == 1) strength else 0,
            frequencyGhz = freq,
            direction = parseDirectionText(dir),
            muteCode = muteCode
        )
    }

    private fun normalizeSlotBand(raw: String): String? {
        val b = raw.uppercase(Locale.US)
        if (b.isEmpty() || b.length > 6 || !b.all { it in 'A'..'Z' }) return null
        return when (b) {
            "L", "LSR", "LAS" -> "LASER"
            else -> b
        }
    }

    private fun looksLikeAscii(bytes: ByteArray): Boolean = bytes.all {
        val c = it.toInt() and 0xFF
        c == 0 || c == '\r'.code || c == '\n'.code || c == '\t'.code || c in 0x20..0x7E
    }

    private fun isExplicitZeroBars(line: String): Boolean {
        val parts = line.split(',').map { it.trim() }
        if (parts.size < 3) return false
        val barsRaw = if (parts.size >= 4) parts[3] else parts[2]
        val dirRaw = if (parts.size >= 4) parts[2] else parts[1]
        return barsRaw.toIntOrNull() == 0 && dirRaw.toIntOrNull() == null
    }

    /** One alert per id (band + frequency), keeping the strongest: duplicate ids crash Compose lists. */
    private fun dedupe(alerts: List<DetectedThreat>): List<DetectedThreat> {
        if (alerts.size < 2) return alerts
        val byId = LinkedHashMap<String, DetectedThreat>()
        for (a in alerts) {
            val prev = byId[a.id]
            if (prev == null || a.signalBars > prev.signalBars) byId[a.id] = a
        }
        return byId.values.toList()
    }

    private fun parseCsvLine(line: String, nowMs: Long): DetectedThreat? {
        val parts = line.split(',').map { it.trim() }
        if (parts.size < 3) return null

        val bandRaw = parts[0].uppercase(Locale.US)
        if (bandRaw !in KNOWN_BANDS) return null

        val freqRaw: String
        val dirRaw: String
        val barsRaw: String
        if (parts.size >= 4) {
            freqRaw = parts[1]
            dirRaw = parts[2]
            barsRaw = parts[3]
        } else {
            freqRaw = "0"
            dirRaw = parts[1]
            barsRaw = parts[2]
        }

        val bars = barsRaw.toIntOrNull() ?: return null
        if (bars <= 0) return null

        val relative = parseDirectionText(dirRaw)
        return buildThreat(
            bandRaw = bandRaw,
            freqRaw = freqRaw,
            relative = relative,
            bars = bars,
            nowMs = nowMs
        )
    }

    private fun parseBinary(bytes: ByteArray, nowMs: Long): R8Frame {
        var offset = 0
        if (bytes.size >= 6 && bytes[0] == SYNC_BYTE_1) {
            offset = if (bytes.size >= 7 && bytes[1] == SYNC_BYTE_2) 2 else 1
        }
        if (bytes.size - offset < 5) return R8Frame(emptyList(), isValid = false)

        val results = ArrayList<DetectedThreat>()
        var recognized = false
        while (offset + 5 <= bytes.size) {
            val bandCode = bytes[offset].toInt() and 0xFF
            val freqInt = ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                (bytes[offset + 2].toInt() and 0xFF)
            val dirByte = bytes[offset + 3].toInt() and 0xFF
            val bars = bytes[offset + 4].toInt() and 0xFF
            offset += 5

            val band = bandCodeToName(bandCode) ?: continue
            recognized = true
            if (bars <= 0) continue

            val freqStr = if (freqInt > 0) {
                String.format(Locale.US, "%.3f", freqInt / 1000.0)
            } else {
                "0"
            }
            val relative = parseDirectionByte(dirByte)
            results.add(
                buildThreat(
                    bandRaw = band,
                    freqRaw = freqStr,
                    relative = relative,
                    bars = bars,
                    nowMs = nowMs
                )
            )
        }
        return R8Frame(dedupe(results), isValid = recognized)
    }

    private fun buildThreat(
        bandRaw: String,
        freqRaw: String,
        relative: RelativeDirection,
        bars: Int,
        nowMs: Long,
        muteCode: Int? = null
    ): DetectedThreat {
        val clampedBars = bars.coerceIn(1, 8)
        val bandKey = bandRaw.uppercase(Locale.US)
        // "NaN" / "Infinity" parse as doubles: never let them into an alert id or a lockout key.
        val freqValue = freqRaw.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
        val freqKey = if (freqValue > 0.0) freqRaw else "0"
        val freqText = if (freqValue > 0.0) "$freqRaw GHz" else ""
        val displayBand = formatBandDisplay(bandKey)
        val displayName = if (freqText.isNotEmpty()) {
            "R8 $displayBand $freqText"
        } else {
            "R8 $displayBand"
        }

        val rssi = -95 + clampedBars * 7
        val trend = when (relative) {
            RelativeDirection.AHEAD -> ApproachTrend.APPROACHING
            RelativeDirection.BEHIND -> ApproachTrend.RECEDING
            else -> ApproachTrend.STEADY
        }
        val direction = DirectionEstimate(
            relative = relative,
            source = DirectionSource.UNIDEN_R8,
            angularUncertaintyDeg = if (relative == RelativeDirection.UNKNOWN) 180.0 else 35.0,
            confidence = if (relative == RelativeDirection.UNKNOWN) 0f else 0.95f
        )

        return DetectedThreat(
            id = "r8_${bandKey}_${freqKey}",
            macOrId = "R8:$bandKey",
            displayName = displayName,
            vendor = "Uniden R8",
            category = ThreatCategory.RADAR_BAND,
            confidence = ConfidenceLevel.HIGH,
            source = SignalSource.UNIDEN_R8,
            rawRssi = rssi,
            smoothedRssi = rssi.toDouble(),
            signalBars = clampedBars,
            trend = trend,
            firstSeenMs = nowMs,
            lastSeenMs = nowMs,
            matchEvidence = "R8 BLE",
            spokenLabel = "R8 $displayBand",
            direction = direction,
            r8MuteCode = muteCode,
            r8FrequencyGhz = freqValue.takeIf { it > 0.0 }
        )
    }

    private fun looksLikeAsciiCsv(bytes: ByteArray): Boolean {
        var hasComma = false
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (c == 0 || c == '\r'.code || c == '\n'.code || c == '\t'.code) continue
            if (c == ','.code) hasComma = true
            if (c < 0x20 || c > 0x7E) return false
        }
        return hasComma
    }

    private fun formatBandDisplay(bandUpper: String): String = when (bandUpper) {
        "KA" -> "Ka"
        "K" -> "K"
        "X" -> "X"
        "LASER" -> "Laser"
        "MRCD" -> "MRCD"
        "MRCT" -> "MRCT"
        "GATSO" -> "Gatso"
        else -> bandUpper
    }

    private fun bandCodeToName(code: Int): String? = when (code) {
        1 -> "X"
        2 -> "K"
        3 -> "KA"
        4 -> "LASER"
        5 -> "MRCD"
        6 -> "MRCT"
        7 -> "GATSO"
        else -> null
    }

    private fun parseDirectionText(raw: String): RelativeDirection = when (raw.uppercase(Locale.US)) {
        "F", "FRONT", "AHEAD" -> RelativeDirection.AHEAD
        "S", "SIDE", "BESIDE" -> RelativeDirection.BESIDE
        "R", "REAR", "BEHIND" -> RelativeDirection.BEHIND
        else -> RelativeDirection.UNKNOWN
    }

    private fun parseDirectionByte(byteVal: Int): RelativeDirection = when (byteVal) {
        'F'.code, 0x01 -> RelativeDirection.AHEAD
        'S'.code, 0x02 -> RelativeDirection.BESIDE
        'R'.code, 0x03 -> RelativeDirection.BEHIND
        else -> RelativeDirection.UNKNOWN
    }
}

/** One raw BLE exchange with the R8, for the drive log ("Phase 0" protocol capture). */
data class R8RawEvent(
    val timestampMs: Long,
    /** "RX" for a notification or read, "TX" for a write. */
    val direction: String,
    /** "alerts", "alerts-read", "cmd-response", "telemetry" or "cmd". */
    val channel: String,
    val bytes: ByteArray
)

/**
 * Phase 3: Uniden R8 / R8w BLE GATT bridge client.
 *
 * Searches Android's bonded Bluetooth devices for a paired Uniden R8 (`name` containing `"R8"` or
 * `"Uniden"`), connects via GATT, subscribes to the alerts characteristic
 * `6eb675ab-8bd1-1b9a-7444-621e52ec6823` (plus command-response and telemetry when present, which
 * are only logged), and publishes live parsed [DetectedThreat] alerts. Stale alerts expire after 3
 * seconds without updates; disconnects trigger exponential backoff reconnection.
 *
 * The only write it can make besides enabling notifications is [writeMuteAlert], whose payload is
 * fixed in [R8Commands]: there is no way to send the R8 anything else. GATT operations run one at a
 * time through a small queue (Android allows a single outstanding operation per connection).
 */
class UnidenR8BleClient(
    context: Context
) {
    private val appContext = context.applicationContext
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val _status = MutableStateFlow("Off")
    val status: StateFlow<String> = _status.asStateFlow()

    /** Car voltage and when it was read, if the R8's telemetry ever spells one out ([R8TelemetryDecoder]). */
    private val _voltage = MutableStateFlow<Pair<Double, Long>?>(null)
    val voltage: StateFlow<Pair<Double, Long>?> = _voltage.asStateFlow()

    private val _alerts = MutableStateFlow<List<DetectedThreat>>(emptyList())
    val alerts: StateFlow<List<DetectedThreat>> = _alerts.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _frames = MutableSharedFlow<UnidenR8PacketParser.R8Frame>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    /** Every valid alert frame (notifications and reads), for mute gating and confirmation. */
    val frames: SharedFlow<UnidenR8PacketParser.R8Frame> = _frames.asSharedFlow()

    private val _commandResponses = MutableSharedFlow<String>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    /** ASCII notifications from the command-response characteristic (e.g. `RDrespACK`). */
    val commandResponses: SharedFlow<String> = _commandResponses.asSharedFlow()

    private val _rawTraffic = MutableSharedFlow<R8RawEvent>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    /** Raw bytes in and out, for the drive log. */
    val rawTraffic: SharedFlow<R8RawEvent> = _rawTraffic.asSharedFlow()

    private val lock = Any()
    private var activeGatt: BluetoothGatt? = null
    private var parentScope: CoroutineScope? = null
    private var reconnectJob: Job? = null
    private var expiryJob: Job? = null
    private var backoffMs: Long = INITIAL_BACKOFF_MS
    private var adapterReceiver: BroadcastReceiver? = null

    /** Monotonic time of the last valid alert frame: a wall-clock jump must not freeze an alert. */
    @Volatile private var lastAlertUpdateElapsedMs: Long = 0L

    /** Last valid alert frame and when it arrived. */
    @Volatile private var lastFrame: Pair<UnidenR8PacketParser.R8Frame, Long>? = null

    // Per-connection state (guarded by [lock]), reset by [clearOpsLocked].
    private var alertChar: BluetoothGattCharacteristic? = null
    private var commandChar: BluetoothGattCharacteristic? = null
    private var mtuRequested = false
    private var discoveryStarted = false
    /** Alert notifications are enabled on the R8: the link is fully up. */
    private var linkReady = false
    private var setupWatchdogJob: Job? = null

    // Serialized GATT operations (guarded by [lock]).
    private val opQueue = ArrayDeque<GattOp>()
    private var opInFlight: GattOp? = null
    private var opTimeoutJob: Job? = null

    private sealed class GattOp {
        /** [required]: the alerts subscription. Without it the link is useless and is torn down. */
        class EnableNotify(val ch: BluetoothGattCharacteristic, val required: Boolean) : GattOp() {
            /** No CCCD to write, but Android is listening: as subscribed as this device allows. */
            var registeredWithoutCccd = false
        }
        class Read(val ch: BluetoothGattCharacteristic, val result: CompletableDeferred<ByteArray?>) : GattOp()
        class WriteNoResponse(
            val ch: BluetoothGattCharacteristic,
            val payload: ByteArray,
            val result: CompletableDeferred<Boolean>,
            /** Checked just before the write goes out: false sends nothing. */
            val stillValid: () -> Boolean
        ) : GattOp() {
            private val enqueuedAtNanos = System.nanoTime()
            /** The caller stopped waiting (guarded by the client's lock). */
            var abandoned = false

            /** Too late to send: the decision behind it may no longer hold. */
            fun expired(): Boolean =
                abandoned || System.nanoTime() - enqueuedAtNanos > WRITE_START_DEADLINE_MS * 1_000_000L
        }
    }

    fun hasBluetoothConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED

    /** Connected, subscribed to alerts, and the R8 exposes the command characteristic. */
    val isCommandReady: Boolean
        get() = synchronized(lock) {
            activeGatt != null && linkReady && commandChar != null && alertChar != null
        }

    /** The last valid alert frame and its arrival time, if any. */
    fun latestFrame(): Pair<UnidenR8PacketParser.R8Frame, Long>? = lastFrame

    fun start(scope: CoroutineScope) {
        synchronized(lock) {
            if (_isRunning.value) return
            _isRunning.value = true
            parentScope = scope
            backoffMs = INITIAL_BACKOFF_MS
            expiryJob?.cancel()
            expiryJob = scope.launch(Dispatchers.Default) { expireStaleAlerts() }
            registerAdapterReceiverLocked()
        }
        connectNow()
    }

    fun stop() {
        val receiver = synchronized(lock) {
            _isRunning.value = false
            reconnectJob?.cancel()
            reconnectJob = null
            expiryJob?.cancel()
            expiryJob = null
            parentScope = null
            clearOpsLocked()
            closeGattLocked()
            adapterReceiver.also { adapterReceiver = null }
        }
        receiver?.let {
            try {
                appContext.unregisterReceiver(it)
            } catch (t: Throwable) {
                Log.w(TAG, "Error unregistering Bluetooth state receiver", t)
            }
        }
        lastFrame = null
        _alerts.value = emptyList()
        _status.value = "Off"
    }

    /**
     * The R8 notifies on change, so a steady alert goes quiet without ending. Once alerts are
     * [ALERT_STALE_MS] old, ask the R8 what is alerting now (a read, never a write) before dropping
     * them; a failed read means the link is gone and the alerts are cleared.
     */
    private suspend fun CoroutineScope.expireStaleAlerts() {
        while (isActive && _isRunning.value) {
            delay(EXPIRY_CHECK_INTERVAL_MS)
            if (_alerts.value.isEmpty() || !alertsStale()) continue
            val fresh = try {
                readAlertFrame()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "R8 alert read failed", t)
                null
            }
            if (fresh == null && _isRunning.value && _alerts.value.isNotEmpty() && alertsStale()) {
                _alerts.value = emptyList()
            }
        }
    }

    private fun alertsStale(): Boolean =
        SystemClock.elapsedRealtime() - lastAlertUpdateElapsedMs > ALERT_STALE_MS

    /**
     * Reads the alerts characteristic now, for a decision that must not rest on an old notification
     * (the R8 notifies on change, so a steady alert can be seconds old). Null on any failure.
     */
    suspend fun readAlertFrame(timeoutMs: Long = READ_TIMEOUT_MS): Pair<UnidenR8PacketParser.R8Frame, Long>? {
        val ch = synchronized(lock) { alertChar } ?: return null
        val result = CompletableDeferred<ByteArray?>()
        enqueue(GattOp.Read(ch, result))
        val bytes = withTimeoutOrNull(timeoutMs) { result.await() } ?: return null
        val nowMs = System.currentTimeMillis()
        _rawTraffic.tryEmit(R8RawEvent(nowMs, "RX", "alerts-read", bytes))
        val frame = UnidenR8PacketParser.parseFrame(bytes, nowMs)
        if (!frame.isValid) return null
        publishFrame(frame, nowMs)
        return frame to nowMs
    }

    /**
     * Sends the R8 its Mute request for the alert it is sounding: the fixed [R8Commands] payload,
     * write-without-response to the command characteristic. Takes no payload on purpose. Callers
     * must have passed [R8MutePolicy]; [stillValid] repeats that check at the moment the write goes
     * out (it may wait behind another GATT operation), and false sends nothing. The write jumps the
     * queue, and is dropped unsent if it cannot start within [WRITE_START_DEADLINE_MS] or the
     * caller stops waiting. True only when the Bluetooth stack accepted the write.
     */
    @SuppressLint("MissingPermission")
    suspend fun writeMuteAlert(stillValid: () -> Boolean, timeoutMs: Long = WRITE_TIMEOUT_MS): Boolean {
        val ch = synchronized(lock) { commandChar.takeIf { linkReady } } ?: return false
        val op = GattOp.WriteNoResponse(ch, R8Commands.muteAlertPayload(), CompletableDeferred(), stillValid)
        enqueue(op, first = true)
        return try {
            withTimeoutOrNull(timeoutMs) { op.result.await() } ?: false
        } finally {
            // Never send later than the caller was told: a write that has not started is dropped.
            synchronized(lock) {
                op.abandoned = true
                opQueue.remove(op)
            }
        }
    }

    /** Status updates from connection work never overwrite "Off" after [stop]. */
    private fun setStatus(text: String) {
        if (_isRunning.value) _status.value = text
    }

    @SuppressLint("MissingPermission")
    private fun connectNow() {
        if (!_isRunning.value) return
        if (!hasBluetoothConnectPermission()) {
            setStatus("Bluetooth permission needed")
            scheduleReconnect(UNPAIRED_POLL_INTERVAL_MS)
            return
        }

        val adapter: BluetoothAdapter? = bluetoothManager?.adapter
        val enabled = try {
            adapter?.isEnabled == true
        } catch (_: Throwable) {
            false
        }
        if (adapter == null || !enabled) {
            setStatus("Bluetooth off")
            scheduleReconnect(UNPAIRED_POLL_INTERVAL_MS)
            return
        }

        val device = findBondedR8(adapter)
        if (device == null) {
            setStatus("Pair your Uniden R8 in Android Bluetooth settings")
            scheduleReconnect(UNPAIRED_POLL_INTERVAL_MS)
            return
        }

        val deviceName = try {
            device.name ?: "Uniden R8"
        } catch (_: SecurityException) {
            "Uniden R8"
        }

        val connecting = synchronized(lock) {
            if (!_isRunning.value) return
            clearOpsLocked()
            closeGattLocked()
            _status.value = "Connecting $deviceName..."
            val gatt = try {
                // Direct (not auto) connect over LE: a failed attempt (e.g. status 133) is closed
                // and retried with backoff on a fresh BluetoothGatt.
                device.connectGatt(
                    appContext,
                    false,
                    gattCallback,
                    BluetoothDevice.TRANSPORT_LE
                )
            } catch (se: SecurityException) {
                Log.w(TAG, "SecurityException connecting to R8 GATT", se)
                _status.value = "Bluetooth permission needed"
                null
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to connect to R8 GATT", t)
                _status.value = "R8 connect error"
                null
            }
            activeGatt = gatt
            if (gatt != null) armSetupWatchdogLocked(gatt)
            gatt != null
        }

        if (!connecting) {
            scheduleReconnect(nextBackoffMs())
        }
    }

    /**
     * A connection that never finishes setting up (no connect callback, a lost MTU or discovery
     * callback, a hung subscription) would otherwise sit at "Connecting" forever with no alerts.
     */
    private fun armSetupWatchdogLocked(gatt: BluetoothGatt) {
        setupWatchdogJob?.cancel()
        setupWatchdogJob = parentScope?.launch(Dispatchers.Default) {
            delay(LINK_SETUP_TIMEOUT_MS)
            val stuck = synchronized(lock) { activeGatt === gatt && !linkReady }
            if (stuck) {
                Log.w(TAG, "R8 link setup timed out")
                handleDisconnect(gatt, retryStatus = "R8 link timed out - retrying")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun findBondedR8(adapter: BluetoothAdapter): BluetoothDevice? {
        val bonded = try {
            adapter.bondedDevices ?: emptySet()
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException reading bondedDevices", se)
            return null
        } catch (t: Throwable) {
            Log.w(TAG, "Error reading bondedDevices", t)
            return null
        }
        val candidates = bonded.mapNotNull { dev ->
            val name = try {
                dev.name
            } catch (_: SecurityException) {
                null
            }
            if (name != null && isLikelyR8Name(name)) dev to name else null
        }
        // An explicit "R8" name beats another bonded Uniden product.
        return (candidates.firstOrNull { R8_NAME_REGEX.containsMatchIn(it.second) } ?: candidates.firstOrNull())
            ?.first
    }

    @SuppressLint("MissingPermission")
    private fun startDiscovery(gatt: BluetoothGatt) {
        synchronized(lock) {
            // Once per connection: a late or repeated MTU callback must not re-run discovery.
            if (activeGatt !== gatt || discoveryStarted) return
            discoveryStarted = true
        }
        setStatus("Discovering R8...")
        try {
            if (!gatt.discoverServices()) {
                Log.w(TAG, "discoverServices() returned false")
                handleDisconnect(gatt)
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException discovering R8 services", se)
            handleDisconnect(gatt)
        }
    }

    private fun isCurrentGatt(gatt: BluetoothGatt): Boolean = synchronized(lock) { activeGatt === gatt }

    private fun findCharacteristic(gatt: BluetoothGatt, uuid: UUID): BluetoothGattCharacteristic? =
        gatt.services?.asSequence()?.mapNotNull { it.getCharacteristic(uuid) }?.firstOrNull()

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (!_isRunning.value || !isCurrentGatt(gatt)) {
                // Late callback from a connection we already replaced or closed.
                safeClose(gatt)
                return
            }
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                val first = synchronized(lock) {
                    if (activeGatt !== gatt || mtuRequested) {
                        false
                    } else {
                        mtuRequested = true
                        true
                    }
                }
                if (!first) return
                // Default ATT MTU is 23 (20-byte payloads): multi-alert ASCII frames would be split
                // across notifications. Ask for a large MTU first; discovery follows in onMtuChanged.
                setStatus("Negotiating R8 link...")
                val requested = try {
                    gatt.requestMtu(REQUESTED_MTU)
                } catch (_: SecurityException) {
                    false
                }
                if (requested) {
                    // Some stacks never answer an MTU request: discover anyway after a short wait.
                    val scope = synchronized(lock) { parentScope }
                    scope?.launch(Dispatchers.Default) {
                        delay(MTU_CALLBACK_TIMEOUT_MS)
                        if (_isRunning.value) startDiscovery(gatt)
                    }
                } else {
                    startDiscovery(gatt)
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                handleDisconnect(gatt)
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (!_isRunning.value || !isCurrentGatt(gatt)) return
            // Discover even if the MTU request failed; we just keep 20-byte payloads.
            startDiscovery(gatt)
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (!_isRunning.value || !isCurrentGatt(gatt)) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                handleDisconnect(gatt, retryStatus = "R8 discovery failed - retrying")
                return
            }

            val alerts = findCharacteristic(gatt, ALERT_CHAR_UUID)
            if (alerts == null) {
                // Usually a stale GATT cache or a non-R8 device: retry slowly instead of hammering
                // the device every 2 s.
                handleDisconnect(
                    gatt,
                    retryDelayMs = MAX_BACKOFF_MS,
                    retryStatus = "R8 service not found - retrying"
                )
                return
            }
            val response = findCharacteristic(gatt, CMD_RESPONSE_CHAR_UUID)
            val telemetry = findCharacteristic(gatt, TELEMETRY_CHAR_UUID)
            val command = findCharacteristic(gatt, COMMAND_CHAR_UUID)?.takeIf {
                it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
            }
            synchronized(lock) {
                if (activeGatt !== gatt) return
                alertChar = alerts
                commandChar = command
            }

            // Alerts first: it is the one the HUD needs, and the link counts as up only once it is
            // subscribed ([onLinkReady]). The other two are logged only.
            enqueue(GattOp.EnableNotify(alerts, required = true))
            if (response != null) enqueue(GattOp.EnableNotify(response, required = false))
            if (telemetry != null) enqueue(GattOp.EnableNotify(telemetry, required = false))
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (!isCurrentGatt(gatt)) return
            val uuid = descriptor.characteristic?.uuid
            val op = synchronized(lock) { opInFlight as? GattOp.EnableNotify }
                ?.takeIf { it.ch.uuid == uuid } ?: return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w(TAG, "CCCD write for $uuid failed: $status")
                if (op.required) {
                    // No alert notifications would ever arrive while the HUD said "Connected".
                    handleDisconnect(gatt, retryStatus = SUBSCRIBE_FAILED_STATUS)
                    return
                }
            } else if (op.required) {
                onLinkReady(gatt)
            }
            finishOp { it === op }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            @Suppress("DEPRECATION")
            onRead(gatt, characteristic, characteristic.value, status)
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            onRead(gatt, characteristic, value, status)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (!isCurrentGatt(gatt)) return
            // The caller already has its answer (the stack accepted the write); this only frees
            // the queue for the next operation.
            val op = synchronized(lock) { opInFlight as? GattOp.WriteNoResponse }
                ?.takeIf { it.ch.uuid == characteristic.uuid } ?: return
            if (status != BluetoothGatt.GATT_SUCCESS) Log.w(TAG, "R8 command write reported status $status")
            finishOp { it === op }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val payload = characteristic.value ?: return
            onNotification(gatt, characteristic.uuid, payload.copyOf())
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            onNotification(gatt, characteristic.uuid, value)
        }
    }

    @SuppressLint("MissingPermission")
    private fun onLinkReady(gatt: BluetoothGatt) {
        synchronized(lock) {
            if (activeGatt !== gatt) return
            linkReady = true
            // Backoff resets only once the link really works, so a device that connects and then
            // fails discovery or subscription is retried with growing delays, not every 2 s.
            backoffMs = INITIAL_BACKOFF_MS
            setupWatchdogJob?.cancel()
            setupWatchdogJob = null
        }
        val devName = try {
            gatt.device?.name ?: "R8"
        } catch (_: SecurityException) {
            "R8"
        }
        setStatus("Connected ($devName)")
    }

    private fun onRead(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray?, status: Int) {
        if (!isCurrentGatt(gatt)) return
        val op = synchronized(lock) { opInFlight as? GattOp.Read }?.takeIf { it.ch.uuid == ch.uuid } ?: return
        op.result.complete(if (status == BluetoothGatt.GATT_SUCCESS) value?.copyOf() else null)
        finishOp { it === op }
    }

    private fun onNotification(gatt: BluetoothGatt, uuid: UUID, payload: ByteArray) {
        if (!_isRunning.value || !isCurrentGatt(gatt)) return
        val nowMs = System.currentTimeMillis()
        when (uuid) {
            ALERT_CHAR_UUID -> {
                _rawTraffic.tryEmit(R8RawEvent(nowMs, "RX", "alerts", payload.copyOf()))
                onAlertPayload(payload, nowMs)
            }
            CMD_RESPONSE_CHAR_UUID -> {
                _rawTraffic.tryEmit(R8RawEvent(nowMs, "RX", "cmd-response", payload.copyOf()))
                _commandResponses.tryEmit(String(payload, StandardCharsets.US_ASCII))
            }
            TELEMETRY_CHAR_UUID -> {
                _rawTraffic.tryEmit(R8RawEvent(nowMs, "RX", "telemetry", payload.copyOf()))
                R8TelemetryDecoder.voltageOf(payload)?.let { _voltage.value = it to nowMs }
            }
        }
    }

    private fun onAlertPayload(payload: ByteArray, nowMs: Long) {
        val frame = UnidenR8PacketParser.parseFrame(payload, nowMs)
        // Unrecognisable payloads (fragments, keep-alives) neither replace nor refresh alerts; the
        // 3 s staleness timer clears them if real frames stop arriving.
        if (!frame.isValid) return
        publishFrame(frame, nowMs)
    }

    private fun publishFrame(frame: UnidenR8PacketParser.R8Frame, nowMs: Long) {
        if (!_isRunning.value) return
        lastFrame = frame to nowMs
        lastAlertUpdateElapsedMs = SystemClock.elapsedRealtime()
        _alerts.value = frame.alerts
        _frames.tryEmit(frame)
    }

    // ---- Bluetooth adapter on / off ----

    private fun registerAdapterReceiverLocked() {
        if (adapterReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent == null || intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> onAdapterOff()
                    BluetoothAdapter.STATE_ON -> onAdapterOn()
                }
            }
        }
        try {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            adapterReceiver = receiver
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to register Bluetooth state receiver", t)
        }
    }

    /**
     * Bluetooth switched off: not every stack reports the lost link to GATT clients, so drop it
     * here instead of showing "Connected" with no alerts until Bluetooth comes back.
     */
    private fun onAdapterOff() {
        synchronized(lock) {
            if (!_isRunning.value) return
            clearOpsLocked()
            closeGattLocked()
        }
        lastFrame = null
        _alerts.value = emptyList()
        setStatus("Bluetooth off")
        scheduleReconnect(UNPAIRED_POLL_INTERVAL_MS)
    }

    /** Bluetooth back on: reconnect now instead of at the next 15 s poll. */
    private fun onAdapterOn() {
        synchronized(lock) {
            if (!_isRunning.value || activeGatt != null) return
            backoffMs = INITIAL_BACKOFF_MS
        }
        scheduleReconnect(ADAPTER_ON_CONNECT_DELAY_MS)
    }

    // ---- Serialized GATT operations ----

    private fun enqueue(op: GattOp, first: Boolean = false) {
        synchronized(lock) {
            if (activeGatt == null) {
                failOp(op)
                return
            }
            if (first) opQueue.addFirst(op) else opQueue.addLast(op)
        }
        drive()
    }

    /** Starts the next queued operation when none is in flight. */
    @SuppressLint("MissingPermission")
    private fun drive() {
        while (true) {
            var expired: GattOp? = null
            val claimed: Pair<BluetoothGatt, GattOp>? = synchronized(lock) {
                if (opInFlight != null) return
                val gatt = activeGatt ?: run {
                    clearOpsLocked()
                    return
                }
                val next = opQueue.removeFirstOrNull() ?: return
                if (next is GattOp.WriteNoResponse && next.expired()) {
                    expired = next
                    null
                } else {
                    opInFlight = next
                    gatt to next
                }
            }
            if (claimed == null) {
                expired?.let { failOp(it) }
                continue
            }
            val (gatt, op) = claimed
            val started = try {
                startOp(gatt, op)
            } catch (se: SecurityException) {
                Log.w(TAG, "SecurityException on R8 GATT operation", se)
                false
            } catch (t: Throwable) {
                Log.w(TAG, "R8 GATT operation failed", t)
                false
            }
            if (started) {
                armTimeout(op)
                return
            }
            synchronized(lock) { if (opInFlight === op) opInFlight = null }
            failOp(op)
            if (op is GattOp.EnableNotify && op.required) {
                if (op.registeredWithoutCccd) {
                    onLinkReady(gatt)
                } else {
                    Log.w(TAG, "Could not subscribe to R8 alerts")
                    handleDisconnect(gatt, retryStatus = SUBSCRIBE_FAILED_STATUS)
                    return
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startOp(gatt: BluetoothGatt, op: GattOp): Boolean = when (op) {
        is GattOp.EnableNotify -> {
            // Without the local registration Android drops the R8's notifications.
            val registered = gatt.setCharacteristicNotification(op.ch, true)
            val cccd = op.ch.getDescriptor(CCCD_UUID)
            if (cccd == null) {
                op.registeredWithoutCccd = registered
                false // nothing to write, so no callback to wait for
            } else {
                val props = op.ch.properties
                val indicateOnly = props and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0 &&
                    props and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0
                val value = if (indicateOnly) {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                }
                registered && writeCccd(gatt, cccd, value)
            }
        }
        is GattOp.Read -> gatt.readCharacteristic(op.ch)
        is GattOp.WriteNoResponse -> {
            // The policy's last word, right before anything leaves the phone.
            if (!op.stillValid()) {
                false
            } else {
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeCharacteristic(
                        op.ch,
                        op.payload,
                        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    ) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    op.ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    @Suppress("DEPRECATION")
                    op.ch.value = op.payload
                    @Suppress("DEPRECATION")
                    gatt.writeCharacteristic(op.ch)
                }
                if (ok) {
                    _rawTraffic.tryEmit(R8RawEvent(System.currentTimeMillis(), "TX", "cmd", op.payload.copyOf()))
                    op.result.complete(true)
                }
                ok
            }
        }
    }

    private fun armTimeout(op: GattOp) {
        val scope = synchronized(lock) { parentScope } ?: return
        val timeoutMs = if (op is GattOp.EnableNotify) CCCD_TIMEOUT_MS else OP_TIMEOUT_MS
        val job = scope.launch(Dispatchers.Default) {
            delay(timeoutMs)
            if (op is GattOp.EnableNotify && op.required) {
                val gatt = synchronized(lock) { activeGatt.takeIf { opInFlight === op } }
                if (gatt != null) {
                    Log.w(TAG, "R8 alert subscription timed out")
                    handleDisconnect(gatt, retryStatus = SUBSCRIBE_FAILED_STATUS)
                }
                return@launch
            }
            // No callback: an accepted write was already reported; a read or optional CCCD failed.
            finishOp { it === op }
        }
        synchronized(lock) {
            if (opInFlight === op) {
                opTimeoutJob?.cancel()
                opTimeoutJob = job
            } else {
                job.cancel()
            }
        }
    }

    private fun finishOp(matches: (GattOp) -> Boolean) {
        val done = synchronized(lock) {
            val op = opInFlight ?: return
            if (!matches(op)) return
            opInFlight = null
            opTimeoutJob?.cancel()
            opTimeoutJob = null
            op
        }
        failOp(done) // completes anything not already completed (timed-out reads)
        drive()
    }

    private fun failOp(op: GattOp) {
        when (op) {
            is GattOp.EnableNotify -> Unit
            is GattOp.Read -> op.result.complete(null)
            is GattOp.WriteNoResponse -> op.result.complete(false)
        }
    }

    private fun clearOpsLocked() {
        opTimeoutJob?.cancel()
        opTimeoutJob = null
        opInFlight?.let { failOp(it) }
        opInFlight = null
        while (opQueue.isNotEmpty()) failOp(opQueue.removeFirst())
        alertChar = null
        commandChar = null
        mtuRequested = false
        discoveryStarted = false
        linkReady = false
        setupWatchdogJob?.cancel()
        setupWatchdogJob = null
    }

    @SuppressLint("MissingPermission")
    private fun writeCccd(gatt: BluetoothGatt, cccd: BluetoothGattDescriptor, value: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, value) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.value = value
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }

    private fun handleDisconnect(
        gatt: BluetoothGatt,
        retryDelayMs: Long? = null,
        retryStatus: String = "Reconnecting R8..."
    ) {
        val wasCurrent = synchronized(lock) {
            if (activeGatt === gatt) {
                clearOpsLocked()
                activeGatt = null
                true
            } else {
                false
            }
        }
        safeClose(gatt)
        // A stale callback for an old connection must not tear down the live one or its alerts.
        if (!wasCurrent) return
        lastFrame = null
        _alerts.value = emptyList()
        if (_isRunning.value) {
            setStatus(retryStatus)
            scheduleReconnect(retryDelayMs ?: nextBackoffMs())
        }
    }

    private fun scheduleReconnect(delayMs: Long) {
        synchronized(lock) {
            if (!_isRunning.value) return
            val scope = parentScope ?: return
            // Replaced under the lock, so two failures at once can never leave two reconnect loops.
            reconnectJob?.cancel()
            reconnectJob = scope.launch(Dispatchers.Default) {
                delay(delayMs)
                if (isActive && _isRunning.value) {
                    connectNow()
                }
            }
        }
    }

    private fun nextBackoffMs(): Long = synchronized(lock) {
        val current = backoffMs
        backoffMs = (backoffMs * 2L).coerceAtMost(MAX_BACKOFF_MS)
        current
    }

    private fun closeGattLocked() {
        val g = activeGatt
        activeGatt = null
        if (g != null) safeClose(g)
    }

    @SuppressLint("MissingPermission")
    private fun safeClose(gatt: BluetoothGatt) {
        try {
            gatt.disconnect()
        } catch (_: Throwable) {
        }
        try {
            gatt.close()
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val TAG = "UnidenR8BleClient"
        private val ALERT_CHAR_UUID: UUID = UUID.fromString(UnidenR8PacketParser.ALERT_CHARACTERISTIC_UUID_STR)
        private val CCCD_UUID: UUID = UUID.fromString(UnidenR8PacketParser.CCCD_UUID_STR)
        /** Command service 1842467c-...: write-without-response, the only characteristic ever written. */
        private val COMMAND_CHAR_UUID: UUID = UUID.fromString("2c86686a-53dc-25b3-0c4a-f0e10c8dee20")
        /** Command responses (`RDrespACK`, `RDrptMUTE:...`): notify only. */
        private val CMD_RESPONSE_CHAR_UUID: UUID = UUID.fromString("5987b4ef-3bfa-76a8-e642-92933c31434f")
        /** Telemetry (voltage, GPS, ...): subscribed only for the drive log. */
        private val TELEMETRY_CHAR_UUID: UUID = UUID.fromString("6c290d2e-1c03-aca1-ab48-a9b908bae79e")

        private const val SUBSCRIBE_FAILED_STATUS = "R8 subscribe failed - retrying"

        private const val ALERT_STALE_MS = 3_000L
        private const val EXPIRY_CHECK_INTERVAL_MS = 1_000L
        private const val INITIAL_BACKOFF_MS = 2_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val UNPAIRED_POLL_INTERVAL_MS = 15_000L
        private const val ADAPTER_ON_CONNECT_DELAY_MS = 1_500L
        /** Longer than Android's own direct-connect timeout (~30 s), so it only catches real hangs. */
        private const val LINK_SETUP_TIMEOUT_MS = 45_000L
        private const val MTU_CALLBACK_TIMEOUT_MS = 3_000L
        private const val REQUESTED_MTU = 247
        private const val OP_TIMEOUT_MS = 1_500L
        /** A first CCCD write may wait for link encryption with the bonded R8. */
        private const val CCCD_TIMEOUT_MS = 5_000L
        private const val READ_TIMEOUT_MS = 1_000L
        private const val WRITE_TIMEOUT_MS = 2_000L
        /** A Mute that cannot start this soon after its decision is dropped, never sent late. */
        private const val WRITE_START_DEADLINE_MS = 750L
        private val R8_NAME_REGEX = Regex("(^|[^A-Z0-9])R8([^0-9]|$)", RegexOption.IGNORE_CASE)

        /** "Uniden ..." or a standalone "R8" token ("R8", "R8w", "Uniden R8"), not e.g. "HR8000". */
        fun isLikelyR8Name(name: String): Boolean =
            name.contains("Uniden", ignoreCase = true) || R8_NAME_REGEX.containsMatchIn(name)
    }
}
