package com.sentinelr8.engine.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class LocationUpdate(
    val latitude: Double,
    val longitude: Double,
    val speedMph: Float,
    val bearingDegrees: Float,
    val accuracyMeters: Float,
    val timestampMs: Long = System.currentTimeMillis(),
    /** False when bearing is meaningless (stopped / crawling or never reported). */
    val headingValid: Boolean = false,
    val provider: String = LocationManager.GPS_PROVIDER
)

/** Raw fix as delivered by a provider; plain values so [LocationFixMerger] is JVM-testable. */
data class RawFix(
    val provider: String,
    val latitude: Double,
    val longitude: Double,
    val speedMps: Float?,
    val bearingDegrees: Float?,
    val accuracyMeters: Float?,
    /** Monotonic receive time (elapsedRealtime) in ms. */
    val elapsedMs: Long,
    /** Wall-clock receive time in ms. */
    val wallMs: Long,
    /**
     * Monotonic time (elapsedRealtime ms) the fix was computed, from
     * [Location.getElapsedRealtimeNanos]; null when unknown. Older than [elapsedMs] when the
     * provider delivers late or hands over a cached position.
     */
    val fixElapsedMs: Long? = null
)

/**
 * Merges GPS and network fixes so a speed-less network fix can never knock speed to 0 at highway
 * speed (which used to flicker Quiet Ride on), and so a coarse network position never overrides a
 * fresh GPS one.
 */
class LocationFixMerger(
    private val gpsPreferenceWindowMs: Long = 5_000L,
    private val speedHoldMs: Long = 10_000L,
    private val headingMinMph: Float = 5f,
    /** A fix computed longer ago than this is useless as "where the car is" and is dropped. */
    private val maxFixAgeMs: Long = GpsFreshness.POSITION_GRACE_MS
) {
    /** Receive time of the last GPS fix (the preference window is about arrival, not fix time). */
    private var lastGpsElapsedMs: Long? = null
    private var lastAccepted: RawFix? = null
    /** Fix time ([fixTimeOf]) of the newest accepted fix per provider. */
    private val lastFixTimeByProvider = HashMap<String, Long>()
    /** Fix time of the seeded last-known position: nothing older replaces it. */
    private var seedFixTimeMs: Long? = null
    private var lastSpeedMph: Float = 0f
    private var lastSpeedElapsedMs: Long? = null
    private var lastBearing: Float? = null

    fun reset() {
        lastGpsElapsedMs = null
        lastAccepted = null
        lastFixTimeByProvider.clear()
        seedFixTimeMs = null
        lastSpeedMph = 0f
        lastSpeedElapsedMs = null
        lastBearing = null
    }

    /**
     * A position was published from outside the merger (the last-known seed) with this fix time
     * (elapsedRealtime ms): a live fix that is not newer must not replace it.
     */
    fun noteSeed(fixTimeMs: Long) {
        seedFixTimeMs = maxOf(seedFixTimeMs ?: fixTimeMs, fixTimeMs)
    }

    /** Returns the merged update, or null when the fix should be ignored. */
    fun accept(fix: RawFix): LocationUpdate? {
        val fixTime = fixTimeOf(fix)
        val ageMs = fix.elapsedMs - fixTime
        // A cached or late position: too old to describe where the car is.
        if (ageMs > maxFixAgeMs) return null
        // Not newer than what this provider (or the seed) already gave: a repeat or out of order.
        seedFixTimeMs?.let { if (fixTime <= it) return null }
        lastFixTimeByProvider[fix.provider]?.let { if (fixTime <= it) return null }

        val isGps = fix.provider == LocationManager.GPS_PROVIDER
        if (!isGps) {
            // Computed before the GPS fix already shown (delivered late): it would move the car
            // back. Only network fixes are dropped on this cross-clock comparison, never GPS ones.
            lastFixTimeByProvider[LocationManager.GPS_PROVIDER]?.let { if (fixTime <= it) return null }
            val gpsAge = lastGpsElapsedMs?.let { fix.elapsedMs - it }
            if (gpsAge != null && gpsAge in 0..gpsPreferenceWindowMs) return null
        }

        val prev = lastAccepted?.takeIf { it.provider == fix.provider }
        val prevTime = prev?.let { fixTimeOf(it) }
        val fixAcc = fix.accuracyMeters?.takeIf { !it.isNaN() } ?: 50f
        val prevAcc = prev?.accuracyMeters?.takeIf { !it.isNaN() } ?: 50f
        val measuredMph: Float? = when {
            fix.speedMps != null && !fix.speedMps.isNaN() -> (fix.speedMps * MPS_TO_MPH).coerceAtLeast(0f)
            prev != null && prevTime != null && (fixTime - prevTime) in 500L..10_000L &&
                fixAcc <= 25f && prevAcc <= 25f -> {
                val meters = GeoMath.distanceMeters(prev.latitude, prev.longitude, fix.latitude, fix.longitude)
                // A jump inside the fixes' own error is noise, not travel: parked Wi-Fi fixes
                // wandering 20 m in 2 s are not 22 mph.
                if (meters > maxOf(fixAcc, prevAcc)) {
                    (meters / ((fixTime - prevTime) / 1000.0) * MPS_TO_MPH).toFloat()
                } else {
                    null
                }
            }
            else -> null
        }
        val heldSince = lastSpeedElapsedMs
        val speedMph: Float = when {
            measuredMph != null -> {
                lastSpeedMph = measuredMph
                lastSpeedElapsedMs = fix.elapsedMs
                measuredMph
            }
            // No speed in this fix: hold the last measured speed briefly instead of reporting 0.
            heldSince != null && fix.elapsedMs - heldSince <= speedHoldMs -> lastSpeedMph
            else -> 0f
        }

        val bearing = fix.bearingDegrees?.takeIf { !it.isNaN() }
        if (bearing != null && speedMph >= headingMinMph) {
            lastBearing = ((bearing % 360f) + 360f) % 360f
        }
        val headingValid = lastBearing != null && speedMph >= headingMinMph

        if (isGps) lastGpsElapsedMs = fix.elapsedMs
        lastAccepted = fix
        lastFixTimeByProvider[fix.provider] = fixTime

        return LocationUpdate(
            latitude = fix.latitude,
            longitude = fix.longitude,
            speedMph = speedMph,
            bearingDegrees = lastBearing ?: 0f,
            accuracyMeters = fixAcc,
            // When the fix was taken, not when it arrived: freshness checks and the location
            // history then place a late delivery correctly.
            timestampMs = fix.wallMs - ageMs,
            headingValid = headingValid,
            provider = fix.provider
        )
    }

    companion object {
        const val MPS_TO_MPH = 2.2369363f
        /** Fix times this far after the receive time are a broken clock base; use the receive time. */
        private const val FUTURE_TOLERANCE_MS = 1_000L

        /** Monotonic time the fix describes: its own fix time when plausible, else when it arrived. */
        fun fixTimeOf(fix: RawFix): Long {
            val t = fix.fixElapsedMs ?: return fix.elapsedMs
            if (t <= 0L || t > fix.elapsedMs + FUTURE_TOLERANCE_MS) return fix.elapsedMs
            return minOf(t, fix.elapsedMs)
        }
    }
}

/**
 * Pure Kotlin geographic math utilities safe to call from JVM unit tests without Android runtime.
 */
object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Haversine great-circle distance between two WGS84 coordinates in meters.
     */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2.0).pow(2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2.0).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Initial compass bearing from (lat1, lon1) to (lat2, lon2) in degrees [0, 360).
     */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)

        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val rawDeg = Math.toDegrees(atan2(y, x))
        return (rawDeg + 360.0) % 360.0
    }
}

class LocationTracker(
    private val context: Context
) {
    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _location = MutableStateFlow<LocationUpdate?>(null)
    val location: StateFlow<LocationUpdate?> = _location.asStateFlow()

    private val _locationEnabled = MutableStateFlow(true)
    /** Mirrors the system Location toggle; BLE and Wi-Fi scans return nothing while it is off. */
    val locationEnabled: StateFlow<Boolean> = _locationEnabled.asStateFlow()

    private val merger = LocationFixMerger()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeListener: LocationListener? = null
    private var providersReceiver: BroadcastReceiver? = null
    private var onUpdateCallback: ((LocationUpdate) -> Unit)? = null
    private val registeredProviders = mutableSetOf<String>()
    private var wanted = false

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationServiceEnabled(): Boolean {
        val manager = locationManager ?: return false
        return try {
            manager.isLocationEnabled
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Starts tracking. Returns true if at least one provider is registered now; if none is (e.g.
     * Location toggle off) tracking stays armed and providers are registered as soon as they
     * become available.
     */
    fun start(onUpdate: ((LocationUpdate) -> Unit)? = null): Boolean {
        runOnMain {
            if (wanted) {
                // Already tracking: take the new callback and retry any provider that could not be
                // registered before (e.g. permission granted since the first start).
                onUpdateCallback = onUpdate
                refreshProviders()
                return@runOnMain
            }
            wanted = true
            onUpdateCallback = onUpdate
            merger.reset()
            registerProvidersReceiver()
            refreshProviders()
            seedLastKnown()
        }
        return hasLocationPermission()
    }

    fun stop() {
        runOnMain {
            wanted = false
            onUpdateCallback = null
            unregisterAllProviders()
            providersReceiver?.let { r ->
                try {
                    context.unregisterReceiver(r)
                } catch (t: Throwable) {
                    Log.w(TAG, "Error unregistering providers receiver", t)
                }
            }
            providersReceiver = null
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private val listener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            val update = merger.accept(loc.toRawFix()) ?: return
            _location.value = update
            onUpdateCallback?.invoke(update)
        }

        @Deprecated("Deprecated in Android API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) {
            refreshProviders()
        }
        override fun onProviderDisabled(provider: String) {
            refreshProviders()
        }
    }

    private fun registerProvidersReceiver() {
        if (providersReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshProviders()
            }
        }
        val filter = IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION).apply {
            addAction(LocationManager.MODE_CHANGED_ACTION)
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            providersReceiver = receiver
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to register providers receiver", t)
        }
    }

    @SuppressLint("MissingPermission")
    private fun refreshProviders() {
        _locationEnabled.value = isLocationServiceEnabled()
        if (!wanted) return
        val manager = locationManager ?: return
        if (!hasLocationPermission()) {
            unregisterAllProviders()
            return
        }
        val desired = listOf(
            LocationManager.GPS_PROVIDER to 1_000L,
            LocationManager.NETWORK_PROVIDER to 2_000L
        )
        for ((provider, intervalMs) in desired) {
            val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
            if (enabled && provider !in registeredProviders) {
                try {
                    manager.requestLocationUpdates(provider, intervalMs, 0f, listener, Looper.getMainLooper())
                    registeredProviders += provider
                } catch (t: Throwable) {
                    Log.w(TAG, "Unable to request $provider updates", t)
                }
            }
        }
        activeListener = if (registeredProviders.isNotEmpty()) listener else null
    }

    private fun unregisterAllProviders() {
        if (registeredProviders.isEmpty() && activeListener == null) return
        try {
            locationManager?.removeUpdates(listener)
        } catch (t: Throwable) {
            Log.w(TAG, "Error removing location updates", t)
        }
        registeredProviders.clear()
        activeListener = null
    }

    @SuppressLint("MissingPermission")
    private fun seedLastKnown() {
        val manager = locationManager ?: return
        if (!hasLocationPermission()) return
        try {
            val lastGps = runCatching { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
            val lastNet = runCatching { manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
            val best = pickBetterLocation(lastGps, lastNet) ?: return
            // Only seed position; a stale seed must not look like a fresh fix, so it carries its
            // original fix time and no speed.
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val fixElapsedMs = best.elapsedRealtimeNanos / 1_000_000L
            val ageMs = if (fixElapsedMs in 1..nowElapsedMs) nowElapsedMs - fixElapsedMs else 0L
            val update = LocationUpdate(
                latitude = best.latitude,
                longitude = best.longitude,
                speedMph = 0f,
                bearingDegrees = 0f,
                accuracyMeters = if (best.hasAccuracy()) best.accuracy else 50f,
                timestampMs = System.currentTimeMillis() - ageMs.coerceAtLeast(0L),
                headingValid = false,
                provider = best.provider ?: LocationManager.NETWORK_PROVIDER
            )
            // A live fix older than the seed must not replace it.
            if (fixElapsedMs in 1..nowElapsedMs) merger.noteSeed(fixElapsedMs)
            _location.value = update
            onUpdateCallback?.invoke(update)
        } catch (t: Throwable) {
            Log.w(TAG, "Error reading lastKnownLocation", t)
        }
    }

    private fun Location.toRawFix(): RawFix = RawFix(
        provider = provider ?: LocationManager.GPS_PROVIDER,
        latitude = latitude,
        longitude = longitude,
        speedMps = if (hasSpeed()) speed else null,
        bearingDegrees = if (hasBearing()) bearing else null,
        accuracyMeters = if (hasAccuracy()) accuracy else null,
        elapsedMs = SystemClock.elapsedRealtime(),
        wallMs = System.currentTimeMillis(),
        fixElapsedMs = (elapsedRealtimeNanos / 1_000_000L).takeIf { it > 0L }
    )

    private fun pickBetterLocation(a: Location?, b: Location?): Location? {
        if (a == null) return b
        if (b == null) return a
        return if (a.elapsedRealtimeNanos >= b.elapsedRealtimeNanos) a else b
    }

    companion object {
        private const val TAG = "LocationTracker"

        fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double =
            GeoMath.distanceMeters(lat1, lon1, lat2, lon2)

        fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double =
            GeoMath.bearingDegrees(lat1, lon1, lat2, lon2)
    }
}
