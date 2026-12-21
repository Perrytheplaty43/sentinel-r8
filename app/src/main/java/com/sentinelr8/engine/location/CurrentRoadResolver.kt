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

/** One reverse-geocoded result, as far as the road name goes. */
data class RoadCandidate(val thoroughfare: String?, val featureName: String?, val addressLine: String?)

/**
 * How many lookups in a row must agree before the displayed road changes (pure Kotlin).
 *  - Below freeway speed the first road is shown at once, and a change needs 2 agreeing lookups.
 *  - At freeway speed even the first road needs 2 (no flashing a cross street on the way in),
 *    and leaving a numbered highway for a local street (or no road) needs 3: on an interstate the
 *    Geocoder keeps answering with overpass and frontage streets.
 */
object RoadAgreement {
    fun lookupsNeeded(current: String?, candidate: String?, speedMph: Float): Int {
        val fast = speedMph >= RoadNameNormalizer.FREEWAY_SPEED_MPH
        val currentIsHighway = current != null && RoadNameNormalizer.normalize(current)?.isHighway == true
        val candidateIsHighway = candidate != null && RoadNameNormalizer.normalize(candidate)?.isHighway == true
        return when {
            current == null -> if ((fast && !candidateIsHighway) || (!fast && candidateIsHighway)) 2 else 1
            fast && currentIsHighway && !candidateIsHighway -> 3
            else -> 2
        }
    }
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
        lastQueryFailed: Boolean,
        /** Our speed: the distance trigger stretches at highway speed (see [requeryDistanceFor]). */
        speedMph: Float = 0f
    ): Boolean {
        if (lastQueryMs == null || lastQueryLat == null || lastQueryLng == null) return true
        val moved = GeoMath.distanceMeters(lastQueryLat, lastQueryLng, lat, lng)
        if (moved >= requeryDistanceFor(speedMph)) return true
        val elapsed = nowMs - lastQueryMs
        if (elapsed < requeryIntervalMs) return false
        return lastQueryFailed || moved >= minMoveForTimedRequeryM
    }

    /**
     * Distance that triggers a new lookup. A fixed 250 m is one lookup every 8 s at 70 mph and
     * every 6 s at 90; above about 55 mph it grows to [SPEED_SCALED_SECONDS] of travel, capped, so
     * the rate levels off at six a minute however fast the car goes. Town speeds keep the base
     * distance, and a road change still needs the same number of agreeing answers.
     */
    fun requeryDistanceFor(speedMph: Float): Double {
        val metersPerSecond = speedMph.coerceAtLeast(0f) * 0.44704
        return (metersPerSecond * SPEED_SCALED_SECONDS).coerceIn(requeryDistanceM, maxOf(requeryDistanceM, MAX_REQUERY_DISTANCE_M))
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
        const val SPEED_SCALED_SECONDS = 10.0
        const val MAX_REQUERY_DISTANCE_M = 450.0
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

    /** Lookups that answered / failed since start (for the per-minute session log). */
    @Volatile var lookupsOk: Int = 0
        private set
    @Volatile var lookupsFailed: Int = 0
        private set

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
    @Volatile private var latestSpeedMph: Float = 0f
    /** A different road seen [pendingCount] times in a row; replaces [currentRoad] once enough agree. */
    private var pendingRoad: String? = null
    private var hasPending = false
    private var pendingCount = 0

    /** Called on every location fix. Cheap; never waits for the geocoder. */
    fun onLocation(
        latitude: Double,
        longitude: Double,
        nowMs: Long = System.currentTimeMillis(),
        /** Our speed: at freeway speed a highway is kept against stray local-street answers. */
        speedMph: Float = 0f
    ) {
        val launch = synchronized(lock) {
            lastLat = latitude
            lastLng = longitude
            latestSpeedMph = speedMph
            expireLocked(nowMs)
            if (inFlight) return
            if (!policy.shouldQuery(nowMs, latitude, longitude, lastQueryMs, lastQueryLat, lastQueryLng, lastQueryFailed, speedMph)) {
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
                onResult(result, latitude, longitude, nowMs, latestSpeedMph)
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
            hasPending = false
            pendingRoad = null
            pendingCount = 0
            _currentRoad.value = null
        }
    }

    private fun onResult(result: Result<String?>, lat: Double, lng: Double, queriedAtMs: Long, speedMph: Float = 0f) {
        synchronized(lock) {
            inFlight = false
            if (result.isSuccess) lookupsOk++ else lookupsFailed++
            if (result.isSuccess) {
                lastQueryFailed = false
                val road = result.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                val current = _currentRoad.value
                // Never let an empty Geocoder answer wipe a valid non-stale road; expiry clears it
                // once time or distance says it is no longer trustworthy.
                if (road == null && current != null) {
                    log("road lookup empty, keeping $current")
                    hasPending = false
                    pendingRoad = null
                    pendingCount = 0
                    return
                }
                // A single answer on a freeway is often the overpass or frontage street (field:
                // the road under the speed readout jumped between local streets on interstates).
                val agreeing = if (hasPending && pendingRoad == road) pendingCount + 1 else 1
                val needed = RoadAgreement.lookupsNeeded(current, road, speedMph)
                if (road == current || agreeing >= needed) {
                    if (road != current) log("road: ${road ?: "none"}")
                    _currentRoad.value = road
                    hasPending = false
                    pendingRoad = null
                    pendingCount = 0
                    resolvedAtMs = queriedAtMs
                    resolvedLat = lat
                    resolvedLng = lng
                } else {
                    log("road candidate: ${road ?: "none"} ($agreeing/$needed, keeping $current)")
                    hasPending = true
                    pendingRoad = road
                    pendingCount = agreeing
                }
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

        fun android(context: Context, scope: CoroutineScope): CurrentRoadResolver {
            var resolverRef: CurrentRoadResolver? = null
            val lookup = AndroidGeocoderRoadLookup(context.applicationContext) { resolverRef?.latestSpeedMph ?: 0f }
            return CurrentRoadResolver(scope, lookup, log = { Log.d(TAG, it) }).also { resolverRef = it }
        }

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

        /**
         * The road from several reverse-geocoded candidates (thoroughfare to feature name), nearest
         * first. A numbered highway among them wins: the nearest result on a freeway is often the
         * street on the overpass or beside the freeway. Otherwise the nearest one's road.
         */
        fun pickRoadName(candidates: List<Pair<String?, String?>>): String? =
            pickRoadNameFrom(candidates.map { (t, f) -> RoadCandidate(t, f, null) })

        const val HIGHWAY_PROMOTION_MIN_SPEED_MPH = 35f

        /**
         * As [pickRoadName], also reading the first part of each formatted address line
         * ("I-5, Springfield, ST 00000"): for freeway positions the Geocoder often names the highway
         * only there, with thoroughfare and feature name empty or set to a nearby street.
         *
         * Below [HIGHWAY_PROMOTION_MIN_SPEED_MPH], only candidate [0] is checked for a highway so
         * driving slowly parallel to or over an interstate never snaps the road to candidates [1..4].
         */
        fun pickRoadNameFrom(candidates: List<RoadCandidate>, speedMph: Float = 0f): String? {
            val scanLimit = if (speedMph >= HIGHWAY_PROMOTION_MIN_SPEED_MPH) candidates.size else minOf(1, candidates.size)
            for (i in 0 until scanLimit) {
                val c = candidates[i]
                val firstPart = c.addressLine?.substringBefore(',')
                for (name in listOf(c.featureName, c.thoroughfare, firstPart)) {
                    val n = name?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                    if (RoadNameNormalizer.normalize(n)?.isHighway == true) return n
                }
            }
            return candidates.firstNotNullOfOrNull { pickRoadName(it.thoroughfare, it.featureName) }
        }

        const val MAX_RESULTS = 5
    }
}

/** [RoadLookup] backed by Android's [Geocoder] (no API key). */
class AndroidGeocoderRoadLookup(
    private val context: Context,
    private val speedMphProvider: () -> Float = { 0f }
) : RoadLookup {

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
                        geocoder.getFromLocation(latitude, longitude, CurrentRoadResolver.MAX_RESULTS).orEmpty()
                    }
                }
            }
        } ?: return Result.failure(IllegalStateException("geocoder timeout"))
        return addresses.map { list ->
            CurrentRoadResolver.pickRoadNameFrom(
                list.map { RoadCandidate(it.thoroughfare, it.featureName, runCatching { it.getAddressLine(0) }.getOrNull()) },
                speedMph = speedMphProvider()
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun geocodeAsync(geocoder: Geocoder, lat: Double, lng: Double): Result<List<Address>> =
        suspendCancellableCoroutine { cont ->
            try {
                geocoder.getFromLocation(lat, lng, CurrentRoadResolver.MAX_RESULTS, object : Geocoder.GeocodeListener {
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
