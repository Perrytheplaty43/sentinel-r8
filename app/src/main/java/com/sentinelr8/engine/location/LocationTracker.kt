package com.sentinelr8.engine.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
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
    val timestampMs: Long = System.currentTimeMillis()
)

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

    private var activeListener: LocationListener? = null
    private var isTracking = false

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

    @SuppressLint("MissingPermission")
    fun start(onUpdate: ((LocationUpdate) -> Unit)? = null): Boolean {
        if (isTracking) return true
        if (!hasLocationPermission()) {
            Log.w(TAG, "Missing location permissions; skipping LocationTracker start")
            return false
        }

        val manager = locationManager ?: return false

        val listener = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                val update = loc.toLocationUpdate()
                _location.value = update
                onUpdate?.invoke(update)
            }

            @Deprecated("Deprecated in Android API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        var registeredAny = false
        val looper = Looper.getMainLooper()

        try {
            if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1_000L,
                    0f,
                    listener,
                    looper
                )
                registeredAny = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to request GPS_PROVIDER updates", t)
        }

        try {
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    2_000L,
                    0f,
                    listener,
                    looper
                )
                registeredAny = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to request NETWORK_PROVIDER updates", t)
        }

        // Seed with best last known location immediately
        try {
            val lastGps = runCatching { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
            val lastNet = runCatching { manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
            val best = pickBetterLocation(lastGps, lastNet)
            if (best != null) {
                val update = best.toLocationUpdate()
                _location.value = update
                onUpdate?.invoke(update)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error reading lastKnownLocation", t)
        }

        if (registeredAny) {
            activeListener = listener
            isTracking = true
        }
        return registeredAny
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val listener = activeListener
        activeListener = null
        isTracking = false
        if (listener != null) {
            try {
                locationManager?.removeUpdates(listener)
            } catch (t: Throwable) {
                Log.w(TAG, "Error stopping LocationTracker", t)
            }
        }
    }

    private fun Location.toLocationUpdate(): LocationUpdate {
        val mph = if (hasSpeed()) speed * MPS_TO_MPH else 0f
        val bearing = if (hasBearing()) bearing else (_location.value?.bearingDegrees ?: 0f)
        val acc = if (hasAccuracy()) accuracy else 50f
        return LocationUpdate(
            latitude = latitude,
            longitude = longitude,
            speedMph = mph.coerceAtLeast(0f),
            bearingDegrees = ((bearing % 360f) + 360f) % 360f,
            accuracyMeters = acc,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun pickBetterLocation(a: Location?, b: Location?): Location? {
        if (a == null) return b
        if (b == null) return a
        return if (a.time >= b.time) a else b
    }

    companion object {
        private const val TAG = "LocationTracker"
        private const val MPS_TO_MPH = 2.2369363f

        fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double =
            GeoMath.distanceMeters(lat1, lon1, lat2, lon2)

        fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double =
            GeoMath.bearingDegrees(lat1, lon1, lat2, lon2)
    }
}
