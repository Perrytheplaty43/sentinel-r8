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
     * Ordered and lossless, so the Raw RF Capture buffer still sees every packet (packets are
     * dropped only past [MAX_PARSE_BACKLOG], a memory guard no real traffic reaches).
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
    private var reducedPower = false
    @Volatile private var canReadDeviceName = false
    private val startLimiter = ScanStartLimiter()
    private var btStateReceiver: BroadcastReceiver? = null
    private val startRunnable = Runnable { startNow() }
    /** A restart that was postponed (start-rate limit) while the current session kept running. */
    private val restartRunnable = Runnable { if (wanted) restartSession() }

    /** Stall watchdog (main thread): when the current session started / last delivered a packet. */
    private var sessionStartedMs = 0L
    private var lastProgressMs = 0L
    private var lastWatchdogPacketCount = -1L
    private var droppedPackets = 0L

    /**
     * BLUETOOTH_SCAN is declared without `neverForLocation`, so on Android 12+ the stack still
     * withholds every scan result unless fine location is granted too. Without it a scan "runs"
     * but delivers nothing (and the HUD would show BLE as active).
     */
    fun hasRequiredPermissions(): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fineLocation && hasScanPermission()
    }

    /** What startScan / stopScan themselves require. */
    private fun hasScanPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED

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
            mainHandler.removeCallbacks(restartRunnable)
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

    /**
     * Watchdog hook (called about every 30 s): restart if we should be scanning but are not, or
     * if a session that should hear traffic has delivered nothing for [STALL_RESTART_MS]. The
     * stack can drop a scanner without telling us (silently blocked start, controller reset, a
     * scan registered while location was withheld), which otherwise lasts until the 25-min refresh.
     */
    fun ensureRunning() {
        runOnMain {
            if (!wanted) return@runOnMain
            if (!_isScanning.value) {
                if (!mainHandler.hasCallbacks(startRunnable)) startNow()
                return@runOnMain
            }
            val now = SystemClock.elapsedRealtime()
            val count = packetCount
            if (count != lastWatchdogPacketCount) {
                lastWatchdogPacketCount = count
                lastProgressMs = now
            }
            val quietSinceMs = maxOf(lastProgressMs, sessionStartedMs)
            if (isStalled(now, quietSinceMs, screenOn, _filteredMode.value, Build.VERSION.SDK_INT)) {
                Log.w(TAG, "No BLE packets for ${(now - quietSinceMs) / 1000}s; restarting the scan session")
                restartSession()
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

    /** Heat / power saving: BALANCED scan mode instead of LOW_LATENCY. Restarts the session on a change. */
    fun setReducedPower(on: Boolean) {
        runOnMain {
            if (reducedPower == on) return@runOnMain
            reducedPower = on
            Log.i(TAG, "BLE scan mode: " + if (on) "BALANCED (reduced power)" else "LOW_LATENCY")
            if (wanted) restartSession()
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
        mainHandler.removeCallbacks(restartRunnable)
        if (activeCallback != null) {
            val waitMs = startLimiter.deferralMs(SystemClock.elapsedRealtime())
            if (waitMs > 0L) {
                // Stopping now would leave BLE blind until a start slot frees up (screen toggled a
                // few times in a row): keep the running session and switch when the slot is free.
                Log.w(TAG, "Postponing BLE session restart ${waitMs}ms (scan-start rate limit)")
                mainHandler.postDelayed(restartRunnable, waitMs)
                return
            }
        }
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
        val deferMs = startLimiter.deferralMs(now)
        if (deferMs > 0L) {
            Log.w(TAG, "Deferring BLE start ${deferMs}ms to respect scan-start rate limit")
            mainHandler.postDelayed(startRunnable, deferMs)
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
                } else if (errorCode == SCAN_FAILED_TOO_FREQUENTLY) {
                    // Retrying in 2-5 s would only be refused again: wait out the 30 s window.
                    Log.w(TAG, "BLE start refused as too frequent; retrying in ${START_WINDOW_MS}ms")
                    mainHandler.removeCallbacks(startRunnable)
                    mainHandler.postDelayed(startRunnable, START_WINDOW_MS)
                } else {
                    scheduleRetry("onScanFailed($errorCode)")
                }
            }
        }

        try {
            startLimiter.record(now)
            bleScanner.startScan(filters, settings, callback)
            scanner = bleScanner
            activeCallback = callback
            _isScanning.value = true
            _filteredMode.value = filtered
            sessionStartedMs = now
            // retryAttempt is reset by the first packet, not here: startScan reports failures
            // later through onScanFailed, so resetting on return kept the backoff stuck at 2 s.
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
                if (hasScanPermission()) currentScanner.stopScan(currentCallback)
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
                        mainHandler.removeCallbacks(restartRunnable)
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
            .setScanMode(if (reducedPower) ScanSettings.SCAN_MODE_BALANCED else ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setReportDelay(0L)

        if (useExtended) {
            // setLegacy(false) still receives legacy advertising plus extended advertising whose
            // primary channel is 1M. The PHY is pinned to 1M on purpose: PHY_LE_ALL_SUPPORTED makes
            // many controllers alternate the scan window between 1M and Coded PHY, roughly halving
            // 1M listen time. On the Dec 21 2026 drive strong nearby devices were heard in only
            // 10-38% of the seconds they were in range. Police BLE gear (Axon etc.) advertises on
            // the 1M primary (legacy or extended), and Coded PHY (long range) is not used by it.
            // (minSdk 29 > API 26, so setLegacy/setPhy need no version guard.)
            builder
                .setLegacy(false)
                .setPhy(android.bluetooth.BluetoothDevice.PHY_LE_1M)
        }
        return builder.build()
    }

    /** Main thread (scan callback): count the packet, stamp its arrival, hand it to the parser. */
    private fun emitResult(result: ScanResult) {
        com.sentinelr8.engine.diagnostics.DriveProbe.onBle(result)
        if (onObservation == null) return
        packetCount++
        retryAttempt = 0
        if (parser.backlog >= MAX_PARSE_BACKLOG) {
            // Only reached if the parser thread is starved for many seconds: each queued task pins a
            // ScanResult, so an unbounded pile-up over a long drive would end in an OutOfMemoryError.
            if (droppedPackets++ % 5_000L == 0L) {
                Log.w(TAG, "BLE parser backlog ${parser.backlog}; dropped $droppedPackets packets so far")
            }
            return
        }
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
            record?.serviceSolicitationUuids?.forEach { parcelUuid ->
                val uuidStr = parcelUuid.uuid.toString().uppercase(Locale.US)
                if (!contains(uuidStr)) add(uuidStr)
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

        val resultTxPower = result.txPower.takeIf { it != ScanResult.TX_POWER_NOT_PRESENT && it in -127..20 }
        val txPowerDbm = resultTxPower
            ?: record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE && it in -127..20 }
        val phyType: Int? = result.primaryPhy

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
        val connectable: Boolean? = result.isConnectable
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
        internal const val START_WINDOW_MS = 30_000L
        internal const val MAX_STARTS_PER_WINDOW = 4
        /** ScanCallback.SCAN_FAILED_SCANNING_TOO_FREQUENTLY (public only from API 33). */
        private const val SCAN_FAILED_TOO_FREQUENTLY = 6
        /** A session expected to hear traffic that stays silent this long is restarted. */
        internal const val STALL_RESTART_MS = 120_000L
        /** Far above any real backlog (tens of seconds of the densest traffic); bounds memory only. */
        private const val MAX_PARSE_BACKLOG = 20_000
        private val RETRY_BACKOFF_MS = longArrayOf(2_000L, 5_000L, 15_000L, 30_000L, 60_000L)

        /**
         * True when a running session should have delivered packets by now. An unfiltered scan
         * only runs with the screen on; a filtered one passes nearly everything only on Android
         * 13+ (catch-all filters), while older filtered scans match rare rule IDs and may
         * legitimately stay silent.
         */
        internal fun isStalled(
            nowMs: Long,
            quietSinceMs: Long,
            screenOn: Boolean,
            filtered: Boolean,
            sdkInt: Int
        ): Boolean {
            val expectsTraffic = if (filtered) sdkInt >= Build.VERSION_CODES.TIRAMISU else screenOn
            return expectsTraffic && nowMs - quietSinceMs >= STALL_RESTART_MS
        }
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
         *
         * On 13+ the per-rule manufacturer-ID and 16-bit UUID filters are left out: the catch-all
         * 0xFF / 0x02 / 0x03 / 0x16 filters already pass them. That keeps the list small (fewer
         * controller filter slots) and stops custom rules from pushing 128-bit UUID filters such
         * as Flock's past [MAX_SCREEN_OFF_FILTERS].
         */
        fun buildScreenOffFilters(rules: List<SignatureRule>): List<ScanFilter> {
            val filters = mutableListOf<ScanFilter>()
            val catchAll = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            if (catchAll) {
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
            if (!catchAll) {
                for (id in mfgIds) {
                    filters += ScanFilter.Builder().setManufacturerData(id, ByteArray(0)).build()
                }
            }
            for (uuid in uuids) {
                if (catchAll && isBase16BitUuid(uuid)) continue
                val parcel = ParcelUuid(uuid)
                filters += ScanFilter.Builder().setServiceUuid(parcel).build()
                filters += ScanFilter.Builder().setServiceData(parcel, ByteArray(0)).build()
            }
            return filters.take(MAX_SCREEN_OFF_FILTERS)
        }

        /** 0000xxxx-0000-1000-8000-00805F9B34FB: a 16-bit SIG UUID (AD types 0x02 / 0x03 / 0x16). */
        internal fun isBase16BitUuid(uuid: UUID): Boolean {
            val s = uuid.toString().uppercase(Locale.US)
            return s.startsWith("0000") && s.endsWith(BASE_UUID_SUFFIX)
        }
    }
}

/**
 * Android refuses (often silently) the 6th BLE scan start within 30 s; this keeps an app at
 * [maxStarts] per [windowMs]. Pure Kotlin, main thread only.
 */
internal class ScanStartLimiter(
    private val windowMs: Long = BleThreatScanner.START_WINDOW_MS,
    private val maxStarts: Int = BleThreatScanner.MAX_STARTS_PER_WINDOW
) {
    private val startsMs = ArrayDeque<Long>()

    /** 0 when a start is allowed at [nowMs]; otherwise how long to wait for a free slot. */
    fun deferralMs(nowMs: Long): Long {
        while (startsMs.isNotEmpty() && nowMs - startsMs.first() > windowMs) startsMs.removeFirst()
        if (startsMs.size < maxStarts) return 0L
        return (windowMs - (nowMs - startsMs.first()) + SLOT_MARGIN_MS).coerceAtLeast(1L)
    }

    fun record(nowMs: Long) {
        startsMs.addLast(nowMs)
    }

    private companion object {
        const val SLOT_MARGIN_MS = 250L
    }
}
