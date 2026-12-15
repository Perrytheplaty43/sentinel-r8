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
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

/**
 * Pure-Kotlin Uniden R8 / R8w BLE alert frame parser (unit-testable, zero Android dependencies).
 *
 * Supports both:
 *  - ASCII/CSV frames from characteristic `6eb675ab-8bd1-1b9a-7444-621e52ec6823`, e.g.:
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

    /**
     * One decoded notification. [isValid] is false when nothing in the payload was recognisable
     * (e.g. the tail fragment of a frame split across 20-byte notifications): callers must then
     * keep their current alerts instead of treating the frame as "all clear".
     */
    data class R8Frame(val alerts: List<DetectedThreat>, val isValid: Boolean)

    private val KNOWN_BANDS = setOf("X", "K", "KA", "KU", "LASER", "MRCD", "MRCT", "GATSO")
    private val CLEAR_TOKENS = setOf("NONE", "CLEAR", "IDLE")

    fun parse(bytes: ByteArray, nowMs: Long = System.currentTimeMillis()): List<DetectedThreat> =
        parseFrame(bytes, nowMs).alerts

    fun parseFrame(bytes: ByteArray, nowMs: Long = System.currentTimeMillis()): R8Frame {
        if (bytes.isEmpty()) return R8Frame(emptyList(), isValid = false)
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
        nowMs: Long
    ): DetectedThreat {
        val clampedBars = bars.coerceIn(1, 8)
        val bandKey = bandRaw.uppercase(Locale.US)
        val freqValue = freqRaw.toDoubleOrNull() ?: 0.0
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
            direction = direction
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

/**
 * Phase 3: Uniden R8 / R8w BLE GATT bridge client.
 *
 * Searches Android's bonded Bluetooth devices for a paired Uniden R8 (`name` containing `"R8"` or
 * `"Uniden"`), connects via GATT, subscribes to characteristic
 * `6eb675ab-8bd1-1b9a-7444-621e52ec6823`, and publishes live parsed [DetectedThreat] alerts.
 * Stale alerts expire after 3 seconds without updates; disconnects trigger exponential backoff
 * reconnection.
 */
class UnidenR8BleClient(
    context: Context
) {
    private val appContext = context.applicationContext
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val _status = MutableStateFlow("Off")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _alerts = MutableStateFlow<List<DetectedThreat>>(emptyList())
    val alerts: StateFlow<List<DetectedThreat>> = _alerts.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val lock = Any()
    private var activeGatt: BluetoothGatt? = null
    private var parentScope: CoroutineScope? = null
    private var reconnectJob: Job? = null
    private var expiryJob: Job? = null
    private var backoffMs: Long = INITIAL_BACKOFF_MS
    @Volatile private var lastAlertUpdateMs: Long = 0L

    fun hasBluetoothConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED

    fun start(scope: CoroutineScope) {
        synchronized(lock) {
            if (_isRunning.value) return
            _isRunning.value = true
            parentScope = scope
            backoffMs = INITIAL_BACKOFF_MS
        }

        expiryJob = scope.launch(Dispatchers.Default) {
            while (isActive && _isRunning.value) {
                delay(EXPIRY_CHECK_INTERVAL_MS)
                if (_alerts.value.isNotEmpty() &&
                    System.currentTimeMillis() - lastAlertUpdateMs > ALERT_STALE_MS
                ) {
                    _alerts.value = emptyList()
                }
            }
        }

        connectNow()
    }

    fun stop() {
        synchronized(lock) {
            _isRunning.value = false
            reconnectJob?.cancel()
            reconnectJob = null
            expiryJob?.cancel()
            expiryJob = null
            parentScope = null
            closeGattLocked()
        }
        _alerts.value = emptyList()
        _status.value = "Off"
    }

    @SuppressLint("MissingPermission")
    private fun connectNow() {
        if (!_isRunning.value) return
        if (!hasBluetoothConnectPermission()) {
            _status.value = "Bluetooth permission needed"
            scheduleReconnect(UNPAIRED_POLL_INTERVAL_MS)
            return
        }

        val adapter: BluetoothAdapter? = bluetoothManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _status.value = "Bluetooth off"
            scheduleReconnect(UNPAIRED_POLL_INTERVAL_MS)
            return
        }

        val device = findBondedR8(adapter)
        if (device == null) {
            _status.value = "Pair your Uniden R8 in Android Bluetooth settings"
            scheduleReconnect(UNPAIRED_POLL_INTERVAL_MS)
            return
        }

        val deviceName = try {
            device.name ?: "Uniden R8"
        } catch (_: SecurityException) {
            "Uniden R8"
        }

        synchronized(lock) {
            if (!_isRunning.value) return
            closeGattLocked()
            _status.value = "Connecting $deviceName..."
            activeGatt = try {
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
        }

        if (activeGatt == null) {
            scheduleReconnect(nextBackoffMs())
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
        return bonded.firstOrNull { dev ->
            val name = try {
                dev.name
            } catch (_: SecurityException) {
                null
            }
            name != null && isLikelyR8Name(name)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startDiscovery(gatt: BluetoothGatt) {
        _status.value = "Discovering R8..."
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

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (!_isRunning.value || !isCurrentGatt(gatt)) {
                // Late callback from a connection we already replaced or closed.
                safeClose(gatt)
                return
            }
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                synchronized(lock) { backoffMs = INITIAL_BACKOFF_MS }
                // Default ATT MTU is 23 (20-byte payloads): multi-alert ASCII frames would be split
                // across notifications. Ask for a large MTU first; discovery follows in onMtuChanged.
                val mtuRequested = try {
                    gatt.requestMtu(REQUESTED_MTU)
                } catch (_: SecurityException) {
                    false
                }
                if (mtuRequested) {
                    _status.value = "Negotiating R8 link..."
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
                _status.value = "R8 discovery failed"
                handleDisconnect(gatt)
                return
            }

            val alertChar = gatt.services
                ?.asSequence()
                ?.mapNotNull { it.getCharacteristic(ALERT_CHAR_UUID) }
                ?.firstOrNull()

            if (alertChar == null) {
                // Usually a stale GATT cache or a non-R8 device; the link reset to INITIAL_BACKOFF
                // on connect, so retry slowly instead of hammering the device every 2 s.
                handleDisconnect(
                    gatt,
                    retryDelayMs = MAX_BACKOFF_MS,
                    retryStatus = "R8 service not found - retrying"
                )
                return
            }

            try {
                gatt.setCharacteristicNotification(alertChar, true)
                val cccd = alertChar.getDescriptor(CCCD_UUID)
                if (cccd != null) {
                    writeCccd(gatt, cccd)
                }
                val devName = try {
                    gatt.device?.name ?: "R8"
                } catch (_: SecurityException) {
                    "R8"
                }
                _status.value = "Connected ($devName)"
            } catch (se: SecurityException) {
                Log.w(TAG, "SecurityException enabling R8 notifications", se)
                _status.value = "Bluetooth permission needed"
                handleDisconnect(gatt)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to enable R8 notifications", t)
                handleDisconnect(gatt)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid != ALERT_CHAR_UUID) return
            @Suppress("DEPRECATION")
            val payload = characteristic.value ?: return
            onAlertPayload(payload)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid != ALERT_CHAR_UUID) return
            onAlertPayload(value)
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeCccd(gatt: BluetoothGatt, cccd: BluetoothGattDescriptor) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            @Suppress("DEPRECATION")
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }
    }

    private fun onAlertPayload(payload: ByteArray) {
        if (!_isRunning.value) return
        val nowMs = System.currentTimeMillis()
        val frame = UnidenR8PacketParser.parseFrame(payload, nowMs)
        // Unrecognisable payloads (fragments, keep-alives) neither replace nor refresh alerts; the
        // 3 s staleness timer clears them if real frames stop arriving.
        if (!frame.isValid) return
        lastAlertUpdateMs = nowMs
        _alerts.value = frame.alerts
    }

    private fun handleDisconnect(
        gatt: BluetoothGatt,
        retryDelayMs: Long? = null,
        retryStatus: String = "Reconnecting R8..."
    ) {
        val wasCurrent = synchronized(lock) {
            if (activeGatt === gatt) {
                activeGatt = null
                true
            } else {
                false
            }
        }
        safeClose(gatt)
        // A stale callback for an old connection must not tear down the live one or its alerts.
        if (!wasCurrent) return
        _alerts.value = emptyList()
        if (_isRunning.value) {
            _status.value = retryStatus
            scheduleReconnect(retryDelayMs ?: nextBackoffMs())
        }
    }

    private fun scheduleReconnect(delayMs: Long) {
        val scope = synchronized(lock) {
            if (!_isRunning.value) return
            reconnectJob?.cancel()
            parentScope
        } ?: return

        reconnectJob = scope.launch(Dispatchers.Default) {
            delay(delayMs)
            if (isActive && _isRunning.value) {
                connectNow()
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

        private const val ALERT_STALE_MS = 3_000L
        private const val EXPIRY_CHECK_INTERVAL_MS = 1_000L
        private const val INITIAL_BACKOFF_MS = 2_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val UNPAIRED_POLL_INTERVAL_MS = 15_000L
        private const val REQUESTED_MTU = 247
        private val R8_NAME_REGEX = Regex("(^|[^A-Z0-9])R8([^0-9]|$)", RegexOption.IGNORE_CASE)

        /** "Uniden ..." or a standalone "R8" token ("R8", "R8w", "Uniden R8"), not e.g. "HR8000". */
        fun isLikelyR8Name(name: String): Boolean =
            name.contains("Uniden", ignoreCase = true) || R8_NAME_REGEX.containsMatchIn(name)
    }
}
