package com.sentinelr8.engine.scanner

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.engine.diagnostics.RawBleRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * BLE scanner with self-healing:
 *  - all state is confined to the main thread (scan callbacks arrive there anyway);
 *  - scan failures are handled in [ScanCallback.onScanFailed] (startScan reports errors there, it
 *    does not throw): FEATURE_UNSUPPORTED falls back to legacy settings, other errors retry with backoff;
 *  - Bluetooth off/on is followed via ACTION_STATE_CHANGED;
 *  - starts are rate-limited below Android's 5-starts-per-30-s limit;
 *  - while the screen is off it switches to a filtered scan, because Android 8.1+ pauses
 *    unfiltered scans with the screen off.
 */
class BleThreatScanner(
    private val context: Context
) {
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _filteredMode = MutableStateFlow(false)
    /** True while running the reduced, filter-based screen-off scan. */
    val filteredMode: StateFlow<Boolean> = _filteredMode.asStateFlow()

    @Volatile
    var packetCount: Long = 0L
        private set

    private val mainHandler = Handler(Looper.getMainLooper())

    private var scanner: BluetoothLeScanner? = null
    private var activeCallback: ScanCallback? = null
    @Volatile private var onObservation: ((RawSignalObservation) -> Unit)? = null

    /**
     * Advertisements are parsed here, not on the main thread: in dense traffic the UUID strings,
     * lists and raw-capture records built per packet competed with the HUD for the UI thread.
     * Ordered and lossless, so the Raw RF Capture buffer still sees every packet.
     */
    private val parser = LosslessSerialWorker("SentinelBleParse")

    /** Optional raw-packet tap for the "Capture Nearby Raw RF" diagnostic (every packet, unfiltered). */
    @Volatile
    var rawSink: ((RawBleRecord) -> Unit)? = null

    private var wanted = false
    private var extendedUnsupported = false
    private var retryAttempt = 0
    private var screenOffFilters: List<ScanFilter>? = null
    private var screenOn = true
    @Volatile private var canReadDeviceName = false
    private val recentStartsMs = ArrayDeque<Long>()
    private var btStateReceiver: BroadcastReceiver? = null
    private val startRunnable = Runnable { startNow() }

    fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Arms the scanner. Returns true if a scan session is running right away; when Bluetooth is
     * off or a start is rate-limited it stays armed and starts as soon as it can.
     */
    fun start(callback: ((RawSignalObservation) -> Unit)? = null): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { start(callback) }
            return false
        }
        onObservation = callback
        if (wanted) return _isScanning.value
        wanted = true
        retryAttempt = 0
        registerBluetoothStateReceiver()
        startNow()
        return _isScanning.value
    }

    fun stop() {
        runOnMain {
            wanted = false
            mainHandler.removeCallbacks(startRunnable)
            unregisterBluetoothStateReceiver()
            stopSession()
            onObservation = null
        }
    }

    /** Cycles the session to dodge Android's 30-minute opportunistic downgrade. */
    fun refreshScan() {
        runOnMain {
            if (!wanted) return@runOnMain
            Log.i(TAG, "Refreshing BLE scan session to avoid 30-min opportunistic downgrade")
            restartSession()
        }
    }

    /** Watchdog hook: restart if we should be scanning but are not. */
    fun ensureRunning() {
        runOnMain {
            if (wanted && !_isScanning.value && !mainHandler.hasCallbacks(startRunnable)) {
                startNow()
            }
        }
    }

    /** Filters used while the screen is off (rebuilt by the caller when rules change). */
    fun setScreenOffFilters(filters: List<ScanFilter>) {
        runOnMain {
            val changed = screenOffFilters?.size != filters.size || screenOffFilters != filters
            screenOffFilters = filters
            if (changed && !screenOn && wanted) restartSession()
        }
    }

    fun setScreenOn(on: Boolean) {
        runOnMain {
            if (screenOn == on) return@runOnMain
            screenOn = on
            if (wanted) restartSession()
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private fun restartSession() {
        stopSession()
        startNow()
    }

    @SuppressLint("MissingPermission")
    private fun startNow() {
        mainHandler.removeCallbacks(startRunnable)
        if (!wanted || activeCallback != null) return

        if (!hasRequiredPermissions()) {
            Log.w(TAG, "Missing BLE scan permissions; BLE stays idle")
            return
        }

        val adapter: BluetoothAdapter? =
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            Log.w(TAG, "Bluetooth adapter unavailable or disabled; waiting for STATE_ON")
            return
        }
        val bleScanner = adapter.bluetoothLeScanner ?: run {
            scheduleRetry("BluetoothLeScanner is null")
            return
        }

        // Rate limit: Android silently blocks the 6th start within 30 s.
        val now = SystemClock.elapsedRealtime()
        while (recentStartsMs.isNotEmpty() && now - recentStartsMs.first() > START_WINDOW_MS) {
            recentStartsMs.removeFirst()
        }
        if (recentStartsMs.size >= MAX_STARTS_PER_WINDOW) {
            val waitMs = START_WINDOW_MS - (now - recentStartsMs.first()) + 250L
            Log.w(TAG, "Deferring BLE start ${waitMs}ms to respect scan-start rate limit")
            mainHandler.postDelayed(startRunnable, waitMs)
            return
        }

        canReadDeviceName = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

        val useExtended = !extendedUnsupported &&
            (adapter.isLeExtendedAdvertisingSupported || adapter.isLeCodedPhySupported)
        val settings = buildScanSettings(useExtended)
        val filtered = !screenOn && !screenOffFilters.isNullOrEmpty()
        val filters: List<ScanFilter>? = if (filtered) screenOffFilters else null

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (activeCallback === this) emitResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                if (activeCallback !== this) return
                for (result in results) emitResult(result)
            }

            override fun onScanFailed(errorCode: Int) {
                if (activeCallback !== this) return
                Log.e(TAG, "BLE scan failed with errorCode=$errorCode (extended=$useExtended)")
                activeCallback = null
                scanner = null
                _isScanning.value = false
                if (errorCode == SCAN_FAILED_FEATURE_UNSUPPORTED && useExtended) {
                    extendedUnsupported = true
                    mainHandler.post(startRunnable)
                } else {
                    scheduleRetry("onScanFailed($errorCode)")
                }
            }
        }

        try {
            recentStartsMs.addLast(now)
            bleScanner.startScan(filters, settings, callback)
            scanner = bleScanner
            activeCallback = callback
            _isScanning.value = true
            _filteredMode.value = filtered
            retryAttempt = 0
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException starting BLE scan", se)
            _isScanning.value = false
        } catch (t: Throwable) {
            Log.e(TAG, "Error starting BLE scan", t)
            _isScanning.value = false
            scheduleRetry("startScan threw")
        }
    }

    private fun scheduleRetry(reason: String) {
        if (!wanted) return
        val delayMs = RETRY_BACKOFF_MS[retryAttempt.coerceAtMost(RETRY_BACKOFF_MS.lastIndex)]
        retryAttempt++
        Log.w(TAG, "BLE retry in ${delayMs}ms ($reason)")
        mainHandler.removeCallbacks(startRunnable)
        mainHandler.postDelayed(startRunnable, delayMs)
    }

    @SuppressLint("MissingPermission")
    private fun stopSession() {
        val currentScanner = scanner
        val currentCallback = activeCallback
        scanner = null
        activeCallback = null
        _isScanning.value = false
        _filteredMode.value = false

        if (currentScanner != null && currentCallback != null) {
            try {
                if (hasRequiredPermissions()) currentScanner.stopScan(currentCallback)
            } catch (t: Throwable) {
                Log.w(TAG, "Error stopping BLE scan", t)
            }
        }
    }

    private fun registerBluetoothStateReceiver() {
        if (btStateReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_ON -> {
                        Log.i(TAG, "Bluetooth turned on; resuming BLE scan")
                        retryAttempt = 0
                        // The stack needs a moment after STATE_ON before scans register reliably.
                        mainHandler.postDelayed(startRunnable, 750L)
                    }
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                        Log.i(TAG, "Bluetooth turning off; BLE scan paused")
                        mainHandler.removeCallbacks(startRunnable)
                        stopSession()
                    }
                }
            }
        }
        try {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            btStateReceiver = receiver
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to register Bluetooth state receiver", t)
        }
    }

    private fun unregisterBluetoothStateReceiver() {
        btStateReceiver?.let { r ->
            try {
                context.unregisterReceiver(r)
            } catch (t: Throwable) {
                Log.w(TAG, "Error unregistering Bluetooth state receiver", t)
            }
        }
        btStateReceiver = null
    }

    private fun buildScanSettings(useExtended: Boolean): ScanSettings {
        val builder = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setReportDelay(0L)

        if (useExtended) {
            builder
                .setLegacy(false)
                .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
        }
        return builder.build()
    }

    /** Main thread (scan callback): count the packet, stamp its arrival, hand it to the parser. */
    private fun emitResult(result: ScanResult) {
        if (onObservation == null) return
        packetCount++
        val receivedMs = System.currentTimeMillis()
        parser.submit { parseAndEmit(result, receivedMs) }
    }

    /** Parser thread. [receivedMs] is when the packet arrived, not when it was parsed. */
    @SuppressLint("MissingPermission")
    private fun parseAndEmit(result: ScanResult, receivedMs: Long) {
        val callback = onObservation ?: return
        val device = result.device ?: return
        val mac = device.address?.uppercase(Locale.US) ?: return
        val record = result.scanRecord

        val deviceName = record?.deviceName?.takeIf { it.isNotBlank() }
            ?: if (canReadDeviceName) {
                try {
                    device.name?.takeIf { it.isNotBlank() }
                } catch (_: SecurityException) {
                    null
                }
            } else {
                null
            }

        val serviceUuids = buildList {
            record?.serviceUuids?.forEach { add(it.uuid.toString().uppercase(Locale.US)) }
            record?.serviceData?.keys?.forEach { parcelUuid ->
                val uuidStr = parcelUuid.uuid.toString().uppercase(Locale.US)
                if (!contains(uuidStr)) add(uuidStr)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                record?.serviceSolicitationUuids?.forEach { parcelUuid ->
                    val uuidStr = parcelUuid.uuid.toString().uppercase(Locale.US)
                    if (!contains(uuidStr)) add(uuidStr)
                }
            }
        }

        val manufacturerIds = buildList {
            val mfgData = record?.manufacturerSpecificData
            if (mfgData != null) {
                for (i in 0 until mfgData.size()) add(mfgData.keyAt(i))
            }
        }

        val payloadTag = extractKnownPayloadTag(record)
        val resolvedName = when {
            deviceName == null -> payloadTag
            payloadTag != null && !deviceName.contains(payloadTag, ignoreCase = true) -> "$deviceName $payloadTag"
            else -> deviceName
        }

        val isRandom = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
            runCatching { device.addressType == BluetoothDevice.ADDRESS_TYPE_RANDOM }.getOrDefault(false)

        val resultTxPower = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            result.txPower.takeIf { it != ScanResult.TX_POWER_NOT_PRESENT && it in -127..20 }
        } else {
            null
        }
        val txPowerDbm = resultTxPower
            ?: record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE && it in -127..20 }
        val phyType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            result.primaryPhy
        } else {
            null
        }

        rawSink?.let { sink ->
            runCatching {
                sink(buildRawRecord(result, mac, resolvedName, isRandom, txPowerDbm, phyType, serviceUuids, receivedMs))
            }
        }
        callback(
            RawSignalObservation(
                macOrId = mac,
                nameOrSsid = resolvedName,
                rssi = result.rssi,
                source = SignalSource.BLE,
                serviceUuids = serviceUuids,
                manufacturerIds = manufacturerIds,
                frequencyMhz = null,
                timestampMs = receivedMs,
                isRandomAddress = isRandom,
                txPowerDbm = txPowerDbm,
                phyType = phyType,
                timestampNanos = result.timestampNanos
            )
        )
    }

    private fun buildRawRecord(
        result: ScanResult,
        mac: String,
        name: String?,
        isRandom: Boolean,
        txPowerDbm: Int?,
        phyType: Int?,
        serviceUuids: List<String>,
        receivedMs: Long
    ): RawBleRecord {
        val record = result.scanRecord
        val mfg = buildList {
            val data = record?.manufacturerSpecificData
            if (data != null) for (i in 0 until data.size()) add(data.keyAt(i) to (data.valueAt(i) ?: ByteArray(0)))
        }
        val svc = record?.serviceData?.map { (uuid, bytes) ->
            uuid.uuid.toString().uppercase(Locale.US) to (bytes ?: ByteArray(0))
        }.orEmpty()
        val connectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.isConnectable else null
        return RawBleRecord(
            tsMs = receivedMs,
            address = mac,
            rssi = result.rssi,
            name = name,
            isRandomAddress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) isRandom else null,
            txPowerDbm = txPowerDbm,
            primaryPhy = phyType,
            connectable = connectable,
            serviceUuids = serviceUuids,
            manufacturerData = mfg,
            serviceData = svc,
            rawAdvertisement = record?.bytes
        )
    }

    private fun extractKnownPayloadTag(record: ScanRecord?): String? {
        if (record == null) return null
        record.serviceData?.values?.forEach { bytes ->
            if (bytes != null && containsAsciiIgnoreCase(bytes, BWC_TAG)) return "BWCDEVICE"
        }
        val mfgData = record.manufacturerSpecificData ?: return null
        for (i in 0 until mfgData.size()) {
            val bytes = mfgData.valueAt(i) ?: continue
            if (containsAsciiIgnoreCase(bytes, BWC_TAG)) return "BWCDEVICE"
        }
        return null
    }

    companion object {
        private const val TAG = "BleThreatScanner"
        private const val START_WINDOW_MS = 30_000L
        private const val MAX_STARTS_PER_WINDOW = 4
        private val RETRY_BACKOFF_MS = longArrayOf(2_000L, 5_000L, 15_000L, 30_000L, 60_000L)
        private val BWC_TAG = "BWCDEVICE".toByteArray(Charsets.US_ASCII)
        private const val BASE_UUID_SUFFIX = "-0000-1000-8000-00805F9B34FB"
        /** Hardware filter slots are limited; beyond this the stack may refuse the scan. */
        private const val MAX_SCREEN_OFF_FILTERS = 32

        /** Flags, incomplete/complete 16-bit UUIDs, short/complete name, 16-bit service data, manufacturer data. */
        private val CATCH_ALL_AD_TYPES = intArrayOf(0x01, 0x02, 0x03, 0x08, 0x09, 0x16, 0xFF)

        /** Allocation-free case-insensitive ASCII search (avoids a String per packet). */
        fun containsAsciiIgnoreCase(haystack: ByteArray, upperNeedle: ByteArray): Boolean {
            if (upperNeedle.isEmpty() || haystack.size < upperNeedle.size) return false
            outer@ for (i in 0..haystack.size - upperNeedle.size) {
                for (j in upperNeedle.indices) {
                    var b = haystack[i + j].toInt()
                    if (b in 'a'.code..'z'.code) b -= 32
                    if (b != upperNeedle[j].toInt()) continue@outer
                }
                return true
            }
            return false
        }

        /**
         * Screen-off filters. Android stops unfiltered BLE scans while the screen is off, so the
         * screen-off scan must carry filters.
         *
         * Android 13+: catch-all filters on common AD types (flags, manufacturer data, names,
         * 16-bit UUIDs, service data) pass practically every advertisement, so name and OUI rules
         * and the RF capture keep working with the phone in a pocket. Field data (Dec 16-17): half
         * the RF captures taken with the screen off held zero BLE packets.
         *
         * Older versions: one filter per manufacturer ID and per service UUID from enabled
         * BLE-capable rules; name/OUI-only rules then only fire while the screen is on.
         */
        fun buildScreenOffFilters(rules: List<SignatureRule>): List<ScanFilter> {
            val filters = mutableListOf<ScanFilter>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                for (type in CATCH_ALL_AD_TYPES) {
                    filters += ScanFilter.Builder()
                        .setAdvertisingDataTypeWithData(type, ByteArray(0), ByteArray(0))
                        .build()
                }
            }
            val mfgIds = LinkedHashSet<Int>()
            val uuids = LinkedHashSet<UUID>()
            for (rule in rules) {
                if (!rule.enabled || SignalSource.BLE !in rule.allowedSources) continue
                mfgIds += rule.bleManufacturerIds
                for (raw in rule.bleServiceUuids) {
                    val up = raw.trim().uppercase(Locale.US)
                    val expanded = when (up.length) {
                        4 -> "0000$up$BASE_UUID_SUFFIX"
                        8 -> "$up$BASE_UUID_SUFFIX"
                        else -> up
                    }
                    runCatching { UUID.fromString(expanded) }.getOrNull()?.let { uuids += it }
                }
            }
            for (id in mfgIds) {
                filters += ScanFilter.Builder().setManufacturerData(id, ByteArray(0)).build()
            }
            for (uuid in uuids) {
                val parcel = ParcelUuid(uuid)
                filters += ScanFilter.Builder().setServiceUuid(parcel).build()
                filters += ScanFilter.Builder().setServiceData(parcel, ByteArray(0)).build()
            }
            return filters.take(MAX_SCREEN_OFF_FILTERS)
        }
    }
}
