package com.sentinelr8.engine.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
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

    /**
     * Two geocoder answers name the same road, however spelled ("I-405" and "Interstate 405",
     * "NE 8th St" and "Northeast 8th Street"). Opposite signed directions are different roads; a
     * direction on one side only is not a conflict.
     */
    fun sameRoad(a: String?, b: String?): Boolean {
        if (a == b) return true
        if (a == null || b == null) return false
        val na = RoadNameNormalizer.normalize(a) ?: return false
        val nb = RoadNameNormalizer.normalize(b) ?: return false
        if (na.key != nb.key || na.roadClass != nb.roadClass) return false
        return na.direction == null || nb.direction == null || na.direction == nb.direction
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
    val staleAfterMovedM: Double = STALE_AFTER_MOVED_M,
    /** Still within this of where the road was resolved, with fresh fixes: parked (see [isStale]). */
    val parkedRadiusM: Double = PARKED_RADIUS_M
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
        speedMph: Float = 0f,
        /** False while no road is known: then a parked car still asks again every [UNKNOWN_ROAD_REQUERY_MS]. */
        roadKnown: Boolean = true
    ): Boolean {
        if (lastQueryMs == null || lastQueryLat == null || lastQueryLng == null) return true
        val moved = GeoMath.distanceMeters(lastQueryLat, lastQueryLng, lat, lng)
        if (moved >= requeryDistanceFor(speedMph)) return true
        val elapsed = nowMs - lastQueryMs
        // Field (Dec 21): the road went blank in a parking lot and, the car not moving 30 m, was
        // never looked up again, which left crowd filtering without a road for the whole stop.
        if (!roadKnown && elapsed >= UNKNOWN_ROAD_REQUERY_MS) return true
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

    /**
     * The last resolved road no longer describes where the car is.
     *
     * @param lastFixMs when the latest fix ([lat], [lng]) arrived (null: unknown). While fixes keep
     *   arriving and the car is still within [parkedRadiusM] of where the road was resolved (a long
     *   red light, a stopped freeway queue), the road cannot have changed, so age alone does not
     *   expire it. Without fresh fixes (tunnel, GPS lost) age does.
     */
    fun isStale(
        nowMs: Long,
        lat: Double?,
        lng: Double?,
        resolvedAtMs: Long,
        resolvedLat: Double,
        resolvedLng: Double,
        lastFixMs: Long? = null
    ): Boolean {
        val moved = if (lat != null && lng != null) GeoMath.distanceMeters(resolvedLat, resolvedLng, lat, lng) else null
        if (moved != null && moved > staleAfterMovedM) return true
        if (nowMs - resolvedAtMs <= staleAfterMs) return false
        val parked = moved != null && moved <= parkedRadiusM &&
            lastFixMs != null && nowMs - lastFixMs in 0..PARKED_FIX_FRESH_MS
        return !parked
    }

    companion object {
        const val REQUERY_DISTANCE_M = 250.0
        const val REQUERY_INTERVAL_MS = 15_000L
        const val UNKNOWN_ROAD_REQUERY_MS = 60_000L
        const val MIN_MOVE_FOR_TIMED_REQUERY_M = 30.0
        const val STALE_AFTER_MS = 90_000L
        const val STALE_AFTER_MOVED_M = 2_000.0
        const val PARKED_RADIUS_M = 50.0
        const val PARKED_FIX_FRESH_MS = 10_000L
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
    /** Bumped for every lookup launched, abandoned or reset: an answer for an older one is dropped. */
    private var querySeq = 0L
    private var inFlightJob: Job? = null
    private var lastFixMs: Long? = null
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
        synchronized(lock) {
            lastLat = latitude
            lastLng = longitude
            lastFixMs = nowMs
            latestSpeedMph = speedMph
            expireLocked(nowMs)
            if (inFlight) {
                // A lookup that never returns (a geocoder that ignores its timeout) must not stop
                // road updates for the rest of the drive: give up on it and drop its late answer.
                val startedAt = lastQueryMs ?: nowMs
                if (nowMs - startedAt < STUCK_LOOKUP_MS) return
                log("road lookup stuck for ${nowMs - startedAt} ms, abandoned")
                abandonInFlightLocked()
                lastQueryFailed = true
                lookupsFailed++
            }
            if (!policy.shouldQuery(
                    nowMs, latitude, longitude, lastQueryMs, lastQueryLat, lastQueryLng, lastQueryFailed, speedMph,
                    roadKnown = _currentRoad.value != null
                )
            ) {
                return
            }
            inFlight = true
            lastQueryMs = nowMs
            lastQueryLat = latitude
            lastQueryLng = longitude
            val seq = ++querySeq
            // Launched under the lock so the job is recorded before its answer can arrive (an
            // unconfined or immediate scope could otherwise run it to completion right here).
            inFlightJob = scope.launch {
                val result = try {
                    lookup.lookup(latitude, longitude)
                } catch (e: CancellationException) {
                    synchronized(lock) { if (seq == querySeq) inFlight = false }
                    throw e
                } catch (t: Throwable) {
                    Result.failure(t)
                }
                onResult(seq, result, latitude, longitude, nowMs, latestSpeedMph)
            }
        }
    }

    private fun abandonInFlightLocked() {
        querySeq++
        inFlight = false
        inFlightJob?.cancel()
        inFlightJob = null
    }

    /** Clears a stale road even when no fixes arrive (call from a periodic tick). */
    fun expireIfStale(nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) { expireLocked(nowMs) }
    }

    fun reset() {
        synchronized(lock) {
            abandonInFlightLocked()
            lastFixMs = null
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

    private fun onResult(seq: Long, result: Result<String?>, lat: Double, lng: Double, queriedAtMs: Long, speedMph: Float = 0f) {
        synchronized(lock) {
            // Abandoned or reset since: a newer lookup (or none) owns the road now.
            if (seq != querySeq) return
            inFlight = false
            inFlightJob = null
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
                val agreeing = if (hasPending && RoadAgreement.sameRoad(pendingRoad, road)) pendingCount + 1 else 1
                val needed = RoadAgreement.lookupsNeeded(current, road, speedMph)
                // Another spelling of the current road ("Interstate 405" for "I-405") confirms it:
                // it must not count as a change, or alternating spellings would let it go stale.
                val confirms = RoadAgreement.sameRoad(road, current)
                if (confirms || agreeing >= needed) {
                    if (!confirms) {
                        log("road: ${road ?: "none"}")
                        _currentRoad.value = road
                    }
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
        if (policy.isStale(nowMs, lastLat, lastLng, resolvedAtMs, resolvedLat, resolvedLng, lastFixMs)) {
            log("road stale, cleared")
            _currentRoad.value = null
        }
    }

    companion object {
        private const val TAG = "CurrentRoadResolver"
        const val LOOKUP_TIMEOUT_MS = 8_000L
        /** An in-flight lookup older than this is given up on (well past [LOOKUP_TIMEOUT_MS]). */
        const val STUCK_LOOKUP_MS = 30_000L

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
                geocodeBlocking(geocoder, latitude, longitude)
            }
        } ?: return Result.failure(IllegalStateException("geocoder timeout"))
        return addresses.map { list ->
            CurrentRoadResolver.pickRoadNameFrom(
                list.map { RoadCandidate(it.thoroughfare, it.featureName, runCatching { it.getAddressLine(0) }.getOrNull()) },
                speedMph = speedMphProvider()
            )
        }
    }

    /**
     * Android 10-12: the only Geocoder call blocks, and a blocking call cannot be cancelled, so
     * the timeout around `withContext(Dispatchers.IO) { ... }` used to wait for it anyway (and
     * the resolver then waited with it). It runs on its own thread instead and the caller stops
     * waiting at the timeout. At most one such call is outstanding: while a hung one is still
     * running the next lookup fails at once rather than piling up threads.
     */
    private suspend fun geocodeBlocking(geocoder: Geocoder, lat: Double, lng: Double): Result<List<Address>> {
        if (!legacyCallRunning.compareAndSet(false, true)) {
            return Result.failure(IllegalStateException("previous geocoder call still running"))
        }
        val done = CompletableDeferred<Result<List<Address>>>()
        try {
            thread(name = "SentinelGeocoder", isDaemon = true) {
                val r: Result<List<Address>> = try {
                    @Suppress("DEPRECATION")
                    Result.success(geocoder.getFromLocation(lat, lng, CurrentRoadResolver.MAX_RESULTS).orEmpty())
                } catch (t: Throwable) {
                    Result.failure(t)
                } finally {
                    legacyCallRunning.set(false)
                }
                done.complete(r)
            }
        } catch (t: Throwable) {
            legacyCallRunning.set(false)
            return Result.failure(t)
        }
        return done.await()
    }

    private companion object {
        /** Process-wide: a hung call from an earlier session also counts. */
        val legacyCallRunning = AtomicBoolean(false)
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
