package com.sentinelr8.engine.scanner

import com.sentinelr8.engine.diagnostics.DriveProbe
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.sentinelr8.engine.intelligence.RttVelocitySample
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
import java.util.concurrent.Executors

/**
 * Phase 2: One-Sided Wi-Fi RTT (802.11mc & non-802.11mc active ranging) velocity engine.
 *
 * Uses Android's [WifiRttManager] on API 31+ (`RangingRequest.Builder.addNon80211mcCapableAccessPoint`)
 * to range up to 4 active matched Wi-Fi threat BSSIDs every 2 seconds. Because one-sided RTT carries
 * a constant AP-specific SIFS turnaround bias, differentiating consecutive distance measurements
 * (`closingVelocityMps = -(d_now - d_prev) / dt`) cancels the constant SIFS offset and yields
 * high-precision closing velocity to strengthen kinematic direction estimation.
 */
class WifiRttRangingEngine(
    context: Context
) {
    private val appContext = context.applicationContext
    private val rttManager: WifiRttManager? =
        appContext.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val historyLock = Any()
    private val rttHistory = HashMap<String, ArrayDeque<RttRangePoint>>()
    private var rangingJob: Job? = null

    // Request pacing (ranging loop thread + callback executor thread), guarded by requestLock.
    private val requestLock = Any()
    /** Id of the newest request; callbacks of older (timed-out or pre-stop) requests are ignored. */
    private var currentRequestId = 0L
    /** elapsedRealtime when [currentRequestId] was issued, 0 when no request is outstanding. */
    private var inFlightSinceMs = 0L
    private var consecutiveFailures = 0
    /** elapsedRealtime before which no new request is sent (failure backoff). */
    private var nextAttemptElapsedMs = 0L
    /** Target BSSIDs of the last request; a new set resets the backoff. Loop thread only. */
    private var lastTargetKey: Set<String> = emptySet()
    /** Level of the strongest router in the newest attempt (ranging loop thread only). */
    private var lastAttemptBestLevel = Int.MIN_VALUE

    fun hasRequiredPermissions(): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val wifiState = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_WIFI_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val changeWifi = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CHANGE_WIFI_STATE
        ) == PackageManager.PERMISSION_GRANTED
        // API 33+: WifiRttManager.startRanging additionally requires NEARBY_WIFI_DEVICES.
        val nearbyWifi = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        return fineLocation && wifiState && changeWifi && nearbyWifi
    }

    @Synchronized
    fun start(
        scope: CoroutineScope,
        scanResultsFlow: StateFlow<List<ScanResult>>,
        activeThreatBssidsProvider: () -> Set<String>,
        onVelocity: (String, RttVelocitySample) -> Unit
    ): Boolean {
        // A loop whose scope was cancelled underneath it must not leave the engine "running" forever.
        if (_isRunning.value && rangingJob?.isActive == true) return true
        rangingJob?.cancel()
        rangingJob = null
        _isRunning.value = false
        if (!isSupported(appContext)) {
            Log.i(TAG, "Wi-Fi RTT not supported on this device")
            return false
        }
        val manager = rttManager ?: return false
        if (!hasRequiredPermissions()) {
            Log.w(TAG, "Missing permissions for Wi-Fi RTT ranging")
            return false
        }

        resetRequestState()
        _isRunning.value = true
        rangingJob = scope.launch(Dispatchers.Default) {
            lastTargetKey = emptySet()
            while (isActive && _isRunning.value) {
                try {
                    if (manager.isAvailable && hasRequiredPermissions()) {
                        val activeBssids = activeThreatBssidsProvider()
                        if (activeBssids.isNotEmpty()) {
                            val nowElapsedMs = SystemClock.elapsedRealtime()
                            val targets = selectTargets(scanResultsFlow.value, activeBssids, nowElapsedMs)
                            if (targets.isNotEmpty()) {
                                val key = targets.mapNotNullTo(HashSet()) { it.BSSID?.uppercase(Locale.US) }
                                if (key != lastTargetKey) {
                                    lastTargetKey = key
                                    synchronized(requestLock) {
                                        consecutiveFailures = 0
                                        nextAttemptElapsedMs = 0L
                                    }
                                }
                                val best = targets[0].level
                                if (DriveProbe.enabled) {
                                    // Experimental, development build only: a router that did not answer
                                    // while faint gets another try as soon as it is clearly stronger,
                                    // instead of waiting out a backoff of up to 16 s.
                                    synchronized(requestLock) {
                                        if (nextAttemptElapsedMs != 0L && best >= lastAttemptBestLevel + BACKOFF_RESET_GAIN_DB) {
                                            consecutiveFailures = 0
                                            nextAttemptElapsedMs = 0L
                                        }
                                    }
                                }
                                val requestId = claimRequestSlot(nowElapsedMs)
                                if (requestId != null) {
                                    lastAttemptBestLevel = best
                                    DriveProbe.onAlertRequest(targets)
                                    requestRanging(manager, targets, requestId, onVelocity)
                                }
                            }
                        }
                    }
                } catch (se: SecurityException) {
                    Log.w(TAG, "SecurityException during Wi-Fi RTT loop", se)
                } catch (t: Throwable) {
                    Log.w(TAG, "Unexpected error during Wi-Fi RTT loop", t)
                }
                delay(RANGING_INTERVAL_MS)
            }
        }
        return true
    }

    @Synchronized
    fun stop() {
        _isRunning.value = false
        rangingJob?.cancel()
        rangingJob = null
        resetRequestState()
        synchronized(historyLock) {
            rttHistory.clear()
        }
    }

    /** Forgets any outstanding request (its late callback is then ignored) and the failure backoff. */
    private fun resetRequestState() {
        synchronized(requestLock) {
            currentRequestId++
            inFlightSinceMs = 0L
            consecutiveFailures = 0
            nextAttemptElapsedMs = 0L
        }
    }

    /**
     * Returns a new request id when a request may be sent now, else null: at most one request is
     * outstanding (the framework queues per-app requests and rejects the overflow, so a slow
     * radio would otherwise accumulate a backlog every 2 s), and repeated failures back off.
     */
    private fun claimRequestSlot(nowElapsedMs: Long): Long? {
        synchronized(requestLock) {
            if (inFlightSinceMs != 0L && nowElapsedMs - inFlightSinceMs < IN_FLIGHT_TIMEOUT_MS) return null
            if (nowElapsedMs < nextAttemptElapsedMs) return null
            currentRequestId++
            inFlightSinceMs = nowElapsedMs.coerceAtLeast(1L)
            return currentRequestId
        }
    }

    /** Records the outcome of request [requestId]; ignores requests that are no longer current. */
    private fun finishRequest(requestId: Long, success: Boolean) {
        synchronized(requestLock) {
            if (requestId != currentRequestId) return
            inFlightSinceMs = 0L
            if (success) {
                consecutiveFailures = 0
                nextAttemptElapsedMs = 0L
            } else {
                consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(MAX_BACKOFF_STEPS + 1)
                nextAttemptElapsedMs = if (consecutiveFailures < 2) {
                    0L
                } else {
                    // 2 failures in a row: 4 s, then 8 s, then 16 s between attempts.
                    SystemClock.elapsedRealtime() + (RANGING_INTERVAL_MS shl (consecutiveFailures - 1).coerceAtMost(MAX_BACKOFF_STEPS))
                }
            }
        }
    }

    private fun selectTargets(
        scanResults: List<ScanResult>,
        activeBssids: Set<String>,
        nowElapsedMs: Long
    ): List<ScanResult> {
        val seen = HashSet<String>()
        val nowElapsedUs = nowElapsedMs * 1_000L
        return scanResults
            .asSequence()
            .filter { sr ->
                val bssid = sr.BSSID?.uppercase(Locale.US) ?: return@filter false
                // A cached result for an AP that has since gone out of range only burns radio time
                // (and fails): same freshness bar as the Wi-Fi scanner applies to observations.
                bssid in activeBssids &&
                    WifiThreatScanner.scanResultAgeMs(nowElapsedUs, sr.timestamp) <= WifiThreatScanner.MAX_SCAN_RESULT_AGE_MS &&
                    seen.add(bssid)
            }
            .sortedByDescending { it.level }
            .take(MAX_TARGETS_PER_REQUEST)
            .toList()
    }

    private fun requestRanging(
        manager: WifiRttManager,
        targets: List<ScanResult>,
        requestId: Long,
        onVelocity: (String, RttVelocitySample) -> Unit
    ) {
        var started = false
        try {
            started = startRangingRequest(manager, targets, requestId, onVelocity)
        } finally {
            // Nothing was sent: release the slot (counts as a failure so a bad target set backs off).
            if (!started) finishRequest(requestId, success = false)
        }
    }

    @SuppressLint("MissingPermission", "NewApi")
    private fun startRangingRequest(
        manager: WifiRttManager,
        targets: List<ScanResult>,
        requestId: Long,
        onVelocity: (String, RttVelocitySample) -> Unit
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val builder = RangingRequest.Builder()
        var added = 0
        for (sr in targets) {
            try {
                if (sr.is80211mcResponder) {
                    builder.addAccessPoint(sr)
                } else {
                    builder.addNon80211mcCapableAccessPoint(sr)
                }
                added++
            } catch (t: Throwable) {
                Log.d(TAG, "Unable to add an AP to the RTT request", t)
            }
        }
        if (added == 0) return false

        val request = try {
            builder.build()
        } catch (t: Throwable) {
            Log.d(TAG, "Failed to build RangingRequest", t)
            return false
        }

        return try {
            manager.startRanging(
                request,
                callbackExecutor,
                object : RangingResultCallback() {
                    override fun onRangingFailure(code: Int) {
                        DriveProbe.onAlertRangingFailure(code)
                        Log.d(TAG, "Wi-Fi RTT ranging failed (code=$code)")
                        finishRequest(requestId, success = false)
                    }

                    override fun onRangingResults(results: List<RangingResult>) {
                        DriveProbe.onAlertRanging(results)
                        var anySuccess = false
                        try {
                            anySuccess = handleRangingResults(results, onVelocity)
                        } finally {
                            finishRequest(requestId, anySuccess)
                        }
                    }
                }
            )
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException calling WifiRttManager.startRanging", se)
            false
        } catch (t: Throwable) {
            Log.w(TAG, "Error calling WifiRttManager.startRanging", t)
            false
        }
    }

    /** Returns true when at least one target was ranged successfully. */
    @SuppressLint("NewApi")
    private fun handleRangingResults(
        results: List<RangingResult>,
        onVelocity: (String, RttVelocitySample) -> Unit
    ): Boolean {
        if (!_isRunning.value) return false
        val nowWallMs = System.currentTimeMillis()
        val nowElapsedMs = SystemClock.elapsedRealtime()
        var anySuccess = false
        for (res in results) {
            try {
                if (res.status != RangingResult.STATUS_SUCCESS) continue
                anySuccess = true
                val bssid = res.macAddress?.toString()?.uppercase(Locale.US)?.takeIf { it.isNotBlank() } ?: continue
                val distanceMm = res.distanceMm
                if (distanceMm < 0 || distanceMm > MAX_VALID_DISTANCE_MM) continue
                // Reject measurements the radio itself flags as poor.
                if (res.distanceStdDevMm > MAX_DISTANCE_STDDEV_MM) continue
                val isTrue80211mc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && res.is80211mcMeasurement
                // Radio timestamp (elapsedRealtime) gives a far better dt than callback arrival time.
                val measuredElapsedMs = res.rangingTimestampMillis.takeIf { it in 1..nowElapsedMs } ?: nowElapsedMs

                val velocitySample: RttVelocitySample? = synchronized(historyLock) {
                    val history = rttHistory.getOrPut(bssid) { ArrayDeque() }
                    history.addLast(RttRangePoint(distanceMm / 1000.0, measuredElapsedMs))
                    pruneHistoryLocked(nowElapsedMs)
                    RttVelocityMath.closingVelocity(history.toList(), isTrue80211mc, nowWallMs)
                }

                if (velocitySample != null) {
                    onVelocity(bssid, velocitySample)
                }
            } catch (t: Throwable) {
                // A malformed result must never kill the callback executor thread.
                Log.d(TAG, "Skipping RTT result", t)
            }
        }
        return anySuccess
    }

    private fun pruneHistoryLocked(nowElapsedMs: Long) {
        val cutoff = nowElapsedMs - RttVelocityMath.WINDOW_MS
        val iter = rttHistory.entries.iterator()
        while (iter.hasNext()) {
            val deque = iter.next().value
            while (deque.isNotEmpty() && (deque.first().elapsedMs < cutoff || deque.size > RttVelocityMath.MAX_POINTS)) {
                deque.removeFirst()
            }
            if (deque.isEmpty()) iter.remove()
        }
    }

    /** Releases the callback thread. Call once from the owning Service's onDestroy. */
    fun release() {
        stop()
        callbackExecutor.shutdown()
    }

    companion object {
        private const val TAG = "WifiRttRangingEngine"
        private const val RANGING_INTERVAL_MS = 2_000L
        /** Development build only: this much stronger than at the last attempt ends a backoff early. */
        private const val BACKOFF_RESET_GAIN_DB = 4
        private const val MAX_TARGETS_PER_REQUEST = 4
        private const val MAX_VALID_DISTANCE_MM = 500_000
        private const val MAX_DISTANCE_STDDEV_MM = 8_000
        /** A request with no callback after this long is presumed lost and no longer blocks the next. */
        private const val IN_FLIGHT_TIMEOUT_MS = 10_000L
        /** Backoff doubles from 4 s up to RANGING_INTERVAL_MS shl MAX_BACKOFF_STEPS = 16 s. */
        private const val MAX_BACKOFF_STEPS = 3

        fun isSupported(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
            val appCtx = context.applicationContext
            if (!appCtx.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)) return false
            val manager = appCtx.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
                ?: return false
            // getRttCharacteristics() and the ONE_SIDED_RTT key are API 34 (not 33).
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                return try {
                    val chars = manager.rttCharacteristics
                    if (chars.containsKey(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_ONE_SIDED_RTT)) {
                        chars.getBoolean(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_ONE_SIDED_RTT, false)
                    } else {
                        true
                    }
                } catch (t: Throwable) {
                    Log.d(TAG, "Unable to read rttCharacteristics; assuming RTT supported", t)
                    true
                }
            }
            return true
        }
    }
}

/** One RTT range: metres at radio elapsed-realtime milliseconds. */
data class RttRangePoint(val distanceMeters: Double, val elapsedMs: Long)

/**
 * Pure closing-velocity math (unit tested). A least-squares slope over the last few ranges within
 * [WINDOW_MS] replaces the old two-point difference: one-sided RTT ranges carry ~1-2 m (802.11mc)
 * to several metres (non-mc) of jitter, and a two-point difference over 2 s turned that straight
 * into +/-1-3 m/s of fake closing speed, right at the 2.5 m/s AHEAD/BEHIND threshold.
 * The constant SIFS/turnaround bias of one-sided RTT cancels in the slope.
 */
object RttVelocityMath {
    const val WINDOW_MS = 10_000L
    const val MAX_POINTS = 6
    private const val MIN_SPAN_MS = 1_500L
    private const val MAX_PLAUSIBLE_VELOCITY_MPS = 60.0

    fun closingVelocity(points: List<RttRangePoint>, isTrue80211mc: Boolean, wallNowMs: Long): RttVelocitySample? {
        if (points.size < 2) return null
        // Time order is not guaranteed (a result without a radio timestamp is stamped on arrival).
        val ordered = points.sortedBy { it.elapsedMs }
        val newest = ordered.last()
        val window = ordered.filter { newest.elapsedMs - it.elapsedMs in 0..WINDOW_MS }.takeLast(MAX_POINTS)
        // Non-mc ranging is much noisier: require three points before differentiating it.
        val minPoints = if (isTrue80211mc) 2 else 3
        if (window.size < minPoints) return null
        val spanMs = window.last().elapsedMs - window.first().elapsedMs
        if (spanMs < MIN_SPAN_MS) return null

        val t0 = window.first().elapsedMs
        var st = 0.0
        var sd = 0.0
        for (p in window) {
            st += (p.elapsedMs - t0) / 1000.0
            sd += p.distanceMeters
        }
        val n = window.size
        val tMean = st / n
        val dMean = sd / n
        var stt = 0.0
        var std = 0.0
        for (p in window) {
            val dt = (p.elapsedMs - t0) / 1000.0 - tMean
            stt += dt * dt
            std += dt * (p.distanceMeters - dMean)
        }
        if (stt <= 1e-9) return null
        val closing = -(std / stt)
        if (kotlin.math.abs(closing) > MAX_PLAUSIBLE_VELOCITY_MPS) return null
        return RttVelocitySample(
            closingVelocityMps = closing,
            rawDistanceMeters = newest.distanceMeters,
            isTrue80211mc = isTrue80211mc,
            timestampMs = wallNowMs
        )
    }
}
