package com.sentinelr8.engine.scanner

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.engine.diagnostics.RawVendorIe
import com.sentinelr8.engine.diagnostics.RawWifiRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure pacing policy for Wi-Fi scans so it can be unit tested.
 *
 * Android 9+ allows a foreground app 4 scans per rolling 2 minutes. Firing every 3 s burns that
 * quota in ~12 s and leaves ~108 s blind, so once a scan request is refused we space requests
 * 30 s apart (4 per 2 min, evenly). Every 10 minutes in throttled mode one extra probe checks
 * whether throttling was turned off in Developer options; if it succeeds we go back to fast pacing.
 */
class WifiScanPacer(
    private val fastIntervalMs: Long = 3_000L,
    private val throttledIntervalMs: Long = 30_000L,
    private val probeEveryMs: Long = 600_000L,
    private val probeDelayMs: Long = 3_000L
) {
    var throttled: Boolean = false
        private set
    private var throttledSinceMs: Long = 0L
    private var lastProbeMs: Long = 0L
    private var probing = false

    fun reset() {
        throttled = false
        probing = false
        throttledSinceMs = 0L
        lastProbeMs = 0L
    }

    /**
     * Wi-Fi and "Wi-Fi scanning" are both off, so a refused scan says nothing about throttling.
     * Returns how soon to look again.
     */
    fun onScanningOff(): Long {
        reset()
        return SCANNING_OFF_RECHECK_MS
    }

    companion object {
        const val SCANNING_OFF_RECHECK_MS = 5_000L
    }

    /** Records the outcome of a startScan() call and returns the delay before the next one. */
    fun onScanRequested(accepted: Boolean, nowMs: Long): Long {
        if (probing) {
            probing = false
            if (accepted) {
                throttled = false
                return fastIntervalMs
            }
            return throttledIntervalMs
        }
        if (!accepted) {
            if (!throttled) {
                throttled = true
                throttledSinceMs = nowMs
                lastProbeMs = nowMs
            }
            return throttledIntervalMs
        }
        if (!throttled) return fastIntervalMs
        if (nowMs - lastProbeMs >= probeEveryMs) {
            lastProbeMs = nowMs
            probing = true
            return probeDelayMs
        }
        return throttledIntervalMs
    }
}

class WifiThreatScanner(
    private val context: Context
) {
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    /** Heat / power saving: never request scans closer together than this (0 = normal pacing). */
    @Volatile
    var minScanIntervalMs: Long = 0L

    private val _wifiThrottledDetected = MutableStateFlow(false)
    val wifiThrottledDetected: StateFlow<Boolean> = _wifiThrottledDetected.asStateFlow()

    private val _wifiScanningOff = MutableStateFlow(false)
    /** The phone cannot scan for Wi-Fi at all: Wi-Fi and the system's "Wi-Fi scanning" are both off. */
    val wifiScanningOff: StateFlow<Boolean> = _wifiScanningOff.asStateFlow()

    private val _scanCount = MutableStateFlow(0L)
    /** Number of genuinely new scan result sets delivered (not cached re-reads). */
    val scanCount: StateFlow<Long> = _scanCount.asStateFlow()

    private val _latestScanResults = MutableStateFlow<List<ScanResult>>(emptyList())
    val latestScanResults: StateFlow<List<ScanResult>> = _latestScanResults.asStateFlow()

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var receiver: BroadcastReceiver? = null
    private var scanLoopJob: Job? = null
    @Volatile private var onObservationCallback: ((RawSignalObservation) -> Unit)? = null

    /** Optional raw tap for the "Capture Nearby Raw RF" diagnostic: every fresh scan result, verbatim. */
    @Volatile
    var rawSink: ((RawWifiRecord) -> Unit)? = null

    /**
     * getScanResults() and startScan() are binder calls that wait for the system's Wi-Fi thread
     * (up to seconds when it is busy), and a dense street returns hundreds of results with their
     * information elements. Results are therefore read and parsed on this ordered worker, never
     * on the main thread that draws the HUD.
     */
    private val worker = LosslessSerialWorker("SentinelWifiParse")
    /** Coalesces broadcasts that arrive while a read is already queued. */
    private val processQueued = AtomicBoolean(false)

    /**
     * BSSID -> last processed ScanResult.timestamp (µs since boot); de-duplicates re-deliveries.
     * Touched only on [worker].
     */
    private val lastProcessedTimestampUs = HashMap<String, Long>()

    fun hasRequiredPermissions(): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val wifiState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_WIFI_STATE
        ) == PackageManager.PERMISSION_GRANTED
        return fineLocation && wifiState
    }

    /**
     * Call start/stop on the main thread (the receiver runs there too). The scan-request loop
     * runs on the IO dispatcher and result processing on [worker], whose order keeps the
     * de-duplication map single-threaded.
     */
    fun start(
        scope: CoroutineScope,
        onObservation: ((RawSignalObservation) -> Unit)? = null
    ): Boolean {
        if (_isScanning.value) return true

        if (!hasRequiredPermissions()) {
            Log.w(TAG, "Missing Wi-Fi/Location permissions; skipping Wi-Fi scan")
            return false
        }

        val manager = wifiManager
        if (manager == null) {
            Log.w(TAG, "WifiManager unavailable")
            return false
        }

        onObservationCallback = onObservation
        worker.submit { lastProcessedTimestampUs.clear() }
        _wifiThrottledDetected.value = false

        val scanReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
                if (intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)) {
                    _scanCount.value = _scanCount.value + 1L
                }
                requestProcessing()
            }
        }

        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        try {
            ContextCompat.registerReceiver(context, scanReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiver = scanReceiver
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to register Wi-Fi scan receiver", t)
            return false
        }

        _isScanning.value = true
        requestProcessing()

        scanLoopJob = scope.launch(Dispatchers.IO) {
            // One pacer per session: a cancelled loop still finishing a blocking startScan() can
            // then never mix its outcome into the new session's pacing.
            val pacer = WifiScanPacer()
            while (isActive && _isScanning.value) {
                val off = isScanningOff(manager)
                _wifiScanningOff.value = off
                val nextDelay = if (off) pacer.onScanningOff() else {
                    val accepted = triggerScan(manager)
                    if (!isActive) break
                    pacer.onScanRequested(accepted, SystemClock.elapsedRealtime())
                }
                _wifiThrottledDetected.value = pacer.throttled
                delay(maxOf(nextDelay, minScanIntervalMs))
            }
        }

        return true
    }

    fun stop() {
        _isScanning.value = false
        scanLoopJob?.cancel()
        scanLoopJob = null
        onObservationCallback = null

        receiver?.let { r ->
            try {
                context.unregisterReceiver(r)
            } catch (t: Throwable) {
                Log.w(TAG, "Error unregistering Wi-Fi receiver", t)
            }
        }
        receiver = null
        // Queued behind any read still in flight, so nothing it publishes outlives the stop.
        worker.submit {
            lastProcessedTimestampUs.clear()
            _latestScanResults.value = emptyList()
        }
    }

    private fun requestProcessing() {
        if (processQueued.compareAndSet(false, true)) {
            worker.submit {
                processQueued.set(false)
                if (_isScanning.value) processScanResults()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun isScanningOff(manager: WifiManager): Boolean =
        runCatching { !manager.isWifiEnabled && !manager.isScanAlwaysAvailable }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun triggerScan(manager: WifiManager): Boolean {
        if (!hasRequiredPermissions()) return false
        return try {
            manager.startScan()
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException calling startScan()", se)
            false
        } catch (t: Throwable) {
            Log.w(TAG, "Error triggering Wi-Fi scan", t)
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun processScanResults() {
        val manager = wifiManager ?: return
        if (!hasRequiredPermissions()) return

        val results: List<ScanResult> = try {
            manager.scanResults ?: emptyList()
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException reading Wi-Fi scanResults", se)
            return
        } catch (t: Throwable) {
            Log.w(TAG, "Error reading Wi-Fi scanResults", t)
            return
        }

        _latestScanResults.value = results

        val now = System.currentTimeMillis()
        val nowElapsedUs = SystemClock.elapsedRealtimeNanos() / 1_000L

        for (sr in results) {
            val bssid = sr.BSSID?.uppercase(Locale.US)?.takeIf { it.isNotBlank() } ?: continue
            val ageMs = scanResultAgeMs(nowElapsedUs, sr.timestamp)
            if (ageMs > MAX_SCAN_RESULT_AGE_MS) continue
            if (sr.timestamp > 0L && lastProcessedTimestampUs[bssid] == sr.timestamp) continue
            lastProcessedTimestampUs[bssid] = sr.timestamp
            val ssid = extractSsid(sr)
            rawSink?.let { sink -> runCatching { sink(buildRawRecord(sr, bssid, ssid, (now - ageMs).coerceAtMost(now))) } }

            val obs = RawSignalObservation(
                macOrId = bssid,
                nameOrSsid = ssid,
                rssi = sr.level,
                source = SignalSource.WIFI,
                frequencyMhz = sr.frequency,
                timestampMs = (now - ageMs).coerceAtMost(now),
                txPowerDbm = extractTxPowerDbm(sr),
                timestampNanos = sr.timestamp.takeIf { it > 0L }?.let { it * 1_000L }
            )
            onObservationCallback?.invoke(obs)
        }

        if (lastProcessedTimestampUs.size > DEDUPE_MAP_LIMIT) {
            val cutoffUs = nowElapsedUs - DEDUPE_RETENTION_US
            // Entries with an unknown (0) timestamp go too, or they would never leave the map.
            lastProcessedTimestampUs.entries.removeAll { it.value < cutoffUs }
        }
    }

    private fun buildRawRecord(sr: ScanResult, bssid: String, ssid: String?, tsMs: Long): RawWifiRecord {
        val ies = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                sr.informationElements.orEmpty().map { ie ->
                    val buf = ie.bytes.duplicate()
                    val bytes = ByteArray(buf.remaining())
                    buf.get(bytes)
                    RawVendorIe(id = ie.id, idExt = ie.idExt, bytes = bytes)
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return RawWifiRecord(
            tsMs = tsMs,
            address = bssid,
            rssi = sr.level,
            ssid = ssid,
            frequencyMhz = sr.frequency,
            channelWidth = sr.channelWidth,
            capabilities = sr.capabilities,
            informationElements = ies
        )
    }

    @Suppress("DEPRECATION")
    private fun extractSsid(sr: ScanResult): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            cleanSsid(sr.wifiSsid?.toString()?.trim('"')) ?: cleanSsid(sr.SSID)
        } else {
            cleanSsid(sr.SSID)
        }
    }

    private fun extractTxPowerDbm(sr: ScanResult): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val ies = sr.informationElements ?: return@runCatching null
            for (ie in ies) {
                if (ie.id == IE_ID_TPC_REPORT) {
                    val buf = ie.bytes ?: continue
                    if (buf.remaining() >= 1) {
                        val txPower = buf.get(buf.position()).toInt()
                        if (txPower in -30..36) return@runCatching txPower
                    }
                }
            }
            null
        }.getOrNull()
    }

    companion object {
        private const val TAG = "WifiThreatScanner"
        private const val IE_ID_TPC_REPORT = 35
        /** Must stay below ThreatFusionEngine.WIFI_STALE_TIMEOUT_MS so accepted results never arrive pre-expired. */
        const val MAX_SCAN_RESULT_AGE_MS = 45_000L
        private const val DEDUPE_MAP_LIMIT = 2_000
        private const val DEDUPE_RETENTION_US = 5L * 60L * 1_000_000L

        /**
         * Null for a hidden network. Besides an empty SSID that includes one made only of NUL
         * bytes (APs that hide their name by zeroing it): since Android 13 that can decode as a
         * string of NUL characters rather than "", which would otherwise read as a named fleet
         * router instead of a hidden one.
         */
        fun cleanSsid(raw: String?): String? {
            if (raw == null || raw.all { it.isWhitespace() || it.isISOControl() }) return null
            if (raw.equals("<unknown ssid>", ignoreCase = true)) return null
            return raw
        }

        /** ScanResult.timestamp is µs since boot (elapsedRealtime); returns age in ms, 0 if unknown. */
        fun scanResultAgeMs(nowElapsedUs: Long, resultTimestampUs: Long): Long =
            if (resultTimestampUs > 0L) ((nowElapsedUs - resultTimestampUs).coerceAtLeast(0L)) / 1_000L else 0L
    }
}
