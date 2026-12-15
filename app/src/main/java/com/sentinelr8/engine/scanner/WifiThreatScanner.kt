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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class WifiThreatScanner(
    private val context: Context
) {
    private val _observations = MutableSharedFlow<RawSignalObservation>(
        replay = 0,
        extraBufferCapacity = 256
    )
    val observations: SharedFlow<RawSignalObservation> = _observations.asSharedFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _wifiThrottledDetected = MutableStateFlow(false)
    val wifiThrottledDetected: StateFlow<Boolean> = _wifiThrottledDetected.asStateFlow()

    private val _scanCount = MutableStateFlow(0L)
    val scanCount: StateFlow<Long> = _scanCount.asStateFlow()

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var receiver: BroadcastReceiver? = null
    private var scanLoopJob: Job? = null
    private var consecutiveThrottleSignals = 0
    private var onObservationCallback: ((RawSignalObservation) -> Unit)? = null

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

    fun start(
        scope: CoroutineScope,
        onObservation: ((RawSignalObservation) -> Unit)? = null
    ): Boolean {
        if (_isScanning.value) return true

        if (!hasRequiredPermissions()) {
            Log.w(TAG, "Missing Wi-Fi/Location permissions; skipping Wi-Fi scan")
            _isScanning.value = false
            return false
        }

        val manager = wifiManager
        if (manager == null) {
            Log.w(TAG, "WifiManager unavailable")
            _isScanning.value = false
            return false
        }

        onObservationCallback = onObservation
        consecutiveThrottleSignals = 0
        _wifiThrottledDetected.value = false

        val scanReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
                val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
                if (updated) {
                    consecutiveThrottleSignals = 0
                    _wifiThrottledDetected.value = false
                } else {
                    consecutiveThrottleSignals++
                    if (consecutiveThrottleSignals >= THROTTLE_THRESHOLD) {
                        _wifiThrottledDetected.value = true
                    }
                }
                processScanResults()
            }
        }

        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(scanReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(scanReceiver, filter)
            }
            receiver = scanReceiver
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to register Wi-Fi scan receiver", t)
            _isScanning.value = false
            return false
        }

        _isScanning.value = true

        // Emit any immediately cached scan results, then loop every 3.0s
        processScanResults()

        scanLoopJob = scope.launch {
            while (isActive && _isScanning.value) {
                triggerScan(manager)
                delay(SCAN_INTERVAL_MS)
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
    }

    @Suppress("DEPRECATION")
    private fun triggerScan(manager: WifiManager) {
        if (!hasRequiredPermissions()) return
        try {
            val started = manager.startScan()
            if (!started) {
                consecutiveThrottleSignals++
                if (consecutiveThrottleSignals >= THROTTLE_THRESHOLD) {
                    _wifiThrottledDetected.value = true
                }
                // Still read cached results so UI stays alive
                processScanResults()
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException calling startScan()", se)
        } catch (t: Throwable) {
            Log.w(TAG, "Error triggering Wi-Fi scan", t)
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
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

        val now = System.currentTimeMillis()
        val nowElapsedUs = SystemClock.elapsedRealtimeNanos() / 1_000L
        _scanCount.value = _scanCount.value + 1L

        for (sr in results) {
            val bssid = sr.BSSID?.uppercase(Locale.US)?.takeIf { it.isNotBlank() } ?: continue
            val ageMs = if (sr.timestamp > 0L) {
                ((nowElapsedUs - sr.timestamp).coerceAtLeast(0L)) / 1_000L
            } else {
                0L
            }
            if (ageMs > MAX_SCAN_RESULT_AGE_MS) {
                continue
            }
            val obsTimeMs = (now - ageMs).coerceAtMost(now)
            val ssid = extractSsid(sr)
            val obs = RawSignalObservation(
                macOrId = bssid,
                nameOrSsid = ssid,
                rssi = sr.level,
                source = SignalSource.WIFI,
                serviceUuids = emptyList(),
                manufacturerIds = emptyList(),
                frequencyMhz = sr.frequency,
                timestampMs = obsTimeMs
            )
            _observations.tryEmit(obs)
            onObservationCallback?.invoke(obs)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSsid(sr: ScanResult): String? {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sr.wifiSsid?.toString()?.trim('"')?.takeIf { it.isNotBlank() }
                ?: sr.SSID?.takeIf { it.isNotBlank() }
        } else {
            sr.SSID?.takeIf { it.isNotBlank() }
        }
        return raw?.takeUnless { it.equals("<unknown ssid>", ignoreCase = true) }
    }

    companion object {
        private const val TAG = "WifiThreatScanner"
        const val SCAN_INTERVAL_MS = 3_000L
        private const val THROTTLE_THRESHOLD = 2
        private const val MAX_SCAN_RESULT_AGE_MS = 15_000L
    }
}
