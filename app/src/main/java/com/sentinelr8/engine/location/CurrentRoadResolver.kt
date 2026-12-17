package com.sentinelr8.engine.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Reverse-geocodes a position to the name of the road there.
 * Returns success(null) when the lookup worked but found no road; failure when it could not run
 * (offline, no geocoder, timeout).
 */
fun interface RoadLookup {
    suspend fun lookup(latitude: Double, longitude: Double): Result<String?>
}

/**
 * When to ask the geocoder again, and when the last answer is too old to use. Pure Kotlin.
 */
class RoadQueryPolicy(
    val requeryDistanceM: Double = REQUERY_DISTANCE_M,
    val requeryIntervalMs: Long = REQUERY_INTERVAL_MS,
    /** Time-based re-queries are skipped while parked (moved less than this since the last one). */
    val minMoveForTimedRequeryM: Double = MIN_MOVE_FOR_TIMED_REQUERY_M,
    val staleAfterMs: Long = STALE_AFTER_MS,
    val staleAfterMovedM: Double = STALE_AFTER_MOVED_M
) {
    /**
     * @param lastQueryMs/lastQueryLat/lastQueryLng where the last query was made (null: never).
     * @param lastQueryFailed the last query could not run; retried on the timer even when parked.
     */
    fun shouldQuery(
        nowMs: Long,
        lat: Double,
        lng: Double,
        lastQueryMs: Long?,
        lastQueryLat: Double?,
        lastQueryLng: Double?,
        lastQueryFailed: Boolean
    ): Boolean {
        if (lastQueryMs == null || lastQueryLat == null || lastQueryLng == null) return true
        val moved = GeoMath.distanceMeters(lastQueryLat, lastQueryLng, lat, lng)
        if (moved >= requeryDistanceM) return true
        val elapsed = nowMs - lastQueryMs
        if (elapsed < requeryIntervalMs) return false
        return lastQueryFailed || moved >= minMoveForTimedRequeryM
    }

    /** The last resolved road no longer describes where the car is. */
    fun isStale(nowMs: Long, lat: Double?, lng: Double?, resolvedAtMs: Long, resolvedLat: Double, resolvedLng: Double): Boolean {
        if (nowMs - resolvedAtMs > staleAfterMs) return true
        if (lat == null || lng == null) return false
        return GeoMath.distanceMeters(resolvedLat, resolvedLng, lat, lng) > staleAfterMovedM
    }

    companion object {
        const val REQUERY_DISTANCE_M = 250.0
        const val REQUERY_INTERVAL_MS = 15_000L
        const val MIN_MOVE_FOR_TIMED_REQUERY_M = 30.0
        const val STALE_AFTER_MS = 90_000L
        const val STALE_AFTER_MOVED_M = 2_000.0
    }
}

/**
 * Keeps [currentRoad] up to date from location fixes, with no API key: Android's built-in
 * [Geocoder]. [onLocation] never blocks; lookups run in [scope], one at a time, throttled by
 * [policy]. A failed lookup keeps the previous road until it goes stale; a stale road is cleared
 * to null, so callers fall back to geometry.
 */
class CurrentRoadResolver(
    private val scope: CoroutineScope,
    private val lookup: RoadLookup,
    private val policy: RoadQueryPolicy = RoadQueryPolicy(),
    private val log: (String) -> Unit = {}
) {
    private val _currentRoad = MutableStateFlow<String?>(null)
    val currentRoad: StateFlow<String?> = _currentRoad.asStateFlow()

    private val lock = Any()
    private var inFlight = false
    private var lastQueryMs: Long? = null
    private var lastQueryLat: Double? = null
    private var lastQueryLng: Double? = null
    private var lastQueryFailed = false
    private var resolvedAtMs = 0L
    private var resolvedLat = 0.0
    private var resolvedLng = 0.0
    private var lastLat: Double? = null
    private var lastLng: Double? = null

    /** Called on every location fix. Cheap; never waits for the geocoder. */
    fun onLocation(latitude: Double, longitude: Double, nowMs: Long = System.currentTimeMillis()) {
        val launch = synchronized(lock) {
            lastLat = latitude
            lastLng = longitude
            expireLocked(nowMs)
            if (inFlight) return
            if (!policy.shouldQuery(nowMs, latitude, longitude, lastQueryMs, lastQueryLat, lastQueryLng, lastQueryFailed)) {
                return
            }
            inFlight = true
            lastQueryMs = nowMs
            lastQueryLat = latitude
            lastQueryLng = longitude
            true
        }
        if (launch) {
            scope.launch {
                val result = try {
                    lookup.lookup(latitude, longitude)
                } catch (e: CancellationException) {
                    synchronized(lock) { inFlight = false }
                    throw e
                } catch (t: Throwable) {
                    Result.failure(t)
                }
                onResult(result, latitude, longitude, nowMs)
            }
        }
    }

    /** Clears a stale road even when no fixes arrive (call from a periodic tick). */
    fun expireIfStale(nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) { expireLocked(nowMs) }
    }

    fun reset() {
        synchronized(lock) {
            lastQueryMs = null
            lastQueryLat = null
            lastQueryLng = null
            lastQueryFailed = false
            lastLat = null
            lastLng = null
            _currentRoad.value = null
        }
    }

    private fun onResult(result: Result<String?>, lat: Double, lng: Double, queriedAtMs: Long) {
        synchronized(lock) {
            inFlight = false
            if (result.isSuccess) {
                lastQueryFailed = false
                resolvedAtMs = queriedAtMs
                resolvedLat = lat
                resolvedLng = lng
                val road = result.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                if (road != _currentRoad.value) log("road: ${road ?: "none"}")
                _currentRoad.value = road
            } else {
                lastQueryFailed = true
                log("road lookup failed: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    private fun expireLocked(nowMs: Long) {
        if (_currentRoad.value == null) return
        if (policy.isStale(nowMs, lastLat, lastLng, resolvedAtMs, resolvedLat, resolvedLng)) {
            log("road stale, cleared")
            _currentRoad.value = null
        }
    }

    companion object {
        private const val TAG = "CurrentRoadResolver"
        const val LOOKUP_TIMEOUT_MS = 8_000L

        fun android(context: Context, scope: CoroutineScope): CurrentRoadResolver =
            CurrentRoadResolver(scope, AndroidGeocoderRoadLookup(context.applicationContext), log = { Log.d(TAG, it) })

        /**
         * The road name from a reverse-geocoded address: the feature name when it is a numbered
         * highway (Geocoder often puts "I-405" there and leaves thoroughfare empty), else the
         * thoroughfare.
         */
        fun pickRoadName(thoroughfare: String?, featureName: String?): String? {
            val feature = featureName?.trim()?.takeIf { it.isNotEmpty() }
            if (feature != null && RoadNameNormalizer.normalize(feature)?.isHighway == true) return feature
            return thoroughfare?.trim()?.takeIf { it.isNotEmpty() }
        }
    }
}

/** [RoadLookup] backed by Android's [Geocoder] (no API key). */
class AndroidGeocoderRoadLookup(private val context: Context) : RoadLookup {

    override suspend fun lookup(latitude: Double, longitude: Double): Result<String?> {
        if (!Geocoder.isPresent()) return Result.failure(IllegalStateException("no geocoder"))
        val geocoder = Geocoder(context, Locale.US)
        val addresses = withTimeoutOrNull(CurrentRoadResolver.LOOKUP_TIMEOUT_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                geocodeAsync(geocoder, latitude, longitude)
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocation(latitude, longitude, 1).orEmpty()
                    }
                }
            }
        } ?: return Result.failure(IllegalStateException("geocoder timeout"))
        return addresses.map { list ->
            list.firstOrNull()?.let { CurrentRoadResolver.pickRoadName(it.thoroughfare, it.featureName) }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun geocodeAsync(geocoder: Geocoder, lat: Double, lng: Double): Result<List<Address>> =
        suspendCancellableCoroutine { cont ->
            try {
                geocoder.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(Result.success(addresses))
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException(errorMessage ?: "geocoder error")))
                    }
                })
            } catch (t: Throwable) {
                if (cont.isActive) cont.resume(Result.failure(t))
            }
        }
}
