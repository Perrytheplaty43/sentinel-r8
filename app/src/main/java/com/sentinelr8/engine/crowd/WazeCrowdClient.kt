package com.sentinelr8.engine.crowd

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.intelligence.KnownSiteIndex
import com.sentinelr8.engine.location.GeoMath
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt

data class WazePollResult(
    val alerts: List<DetectedThreat>,
    val status: String,
    val isError: Boolean = false,
    /**
     * Waze answered HTTP 403: the live-map endpoint refuses this client. Polling pauses for
     * [WazeCrowdClient.BLOCKED_PAUSE_MS]; no attempt is made to get around the block.
     */
    val isBlocked: Boolean = false
)

/**
 * Optional Waze live-map crowd police alert client.
 * Pure Kotlin + OkHttp with injectable fetcher for deterministic unit tests.
 * Never throws; backs off cleanly on HTTP errors, rate limits, or network failures.
 */
class WazeCrowdClient(
    private val fetcher: (url: String) -> FetchResponse = defaultOkHttpFetcher()
) {
    data class FetchResponse(
        val code: Int,
        val body: String?
    )

    /** Alert as parsed from the feed; distance/bearing are recomputed from the car's current position. */
    data class RawWazeAlert(
        val uuid: String,
        val latitude: Double,
        val longitude: Double,
        val subtype: String?,
        val street: String?,
        val pubMillis: Long,
        val reliability: Int
    )

    private var consecutiveFailures = 0
    private var nextAllowedPollMs = 0L
    private var cachedRaw: List<RawWazeAlert> = emptyList()
    private var cachedAtMs = 0L
    private var blocked = false

    fun buildGeoRssUrl(latitude: Double, longitude: Double, radiusMiles: Double): String {
        val safeRadius = radiusMiles.coerceIn(MIN_RADIUS_MILES, MAX_RADIUS_MILES)
        val latDelta = safeRadius / MILES_PER_DEG_LAT
        val cosLat = cos(Math.toRadians(latitude)).coerceAtLeast(0.01)
        val lonDelta = safeRadius / (MILES_PER_DEG_LON_AT_EQUATOR * cosLat)

        return String.format(
            Locale.US,
            "https://www.waze.com/live-map/api/georss?top=%.5f&bottom=%.5f&left=%.5f&right=%.5f&env=na&types=alerts",
            latitude + latDelta,
            latitude - latDelta,
            longitude - lonDelta,
            longitude + lonDelta
        )
    }

    /**
     * @param headingValid false while stopped/crawling: ahead/behind is then unknown (STEADY), so
     * nothing is called out as "ahead" based on a stale heading.
     */
    fun pollPoliceAlerts(
        latitude: Double,
        longitude: Double,
        vehicleHeadingDegrees: Float,
        radiusMiles: Double,
        nowMs: Long = System.currentTimeMillis(),
        headingValid: Boolean = true
    ): WazePollResult {
        fun cached(statusPrefix: String, isError: Boolean): WazePollResult {
            val ageMs = nowMs - cachedAtMs
            if (cachedRaw.isEmpty() || ageMs > MAX_CACHE_AGE_MS) {
                return WazePollResult(alerts = emptyList(), status = statusPrefix, isError = isError)
            }
            val projected = projectAlerts(
                cachedRaw, latitude, longitude, vehicleHeadingDegrees, headingValid, radiusMiles, nowMs
            )
            return WazePollResult(
                alerts = projected,
                status = "$statusPrefix · cached ${(ageMs / 1000L).coerceAtLeast(0L)}s",
                isError = isError
            )
        }

        if (blocked && nowMs < nextAllowedPollMs) {
            val remainingMin = ((nextAllowedPollMs - nowMs) / 60_000L).coerceAtLeast(1L)
            return WazePollResult(
                alerts = emptyList(),
                status = "$BLOCKED_STATUS · retry in ${remainingMin} min",
                isError = true,
                isBlocked = true
            )
        }
        if (nowMs < nextAllowedPollMs) {
            val remainingSec = ((nextAllowedPollMs - nowMs) / 1000L).coerceAtLeast(1L)
            return cached("Backoff (${remainingSec}s)", isError = false)
        }

        val url = buildGeoRssUrl(latitude, longitude, radiusMiles)
        return try {
            val response = fetcher(url)
            if (response.code == 403) {
                // Field probe Dec 16 2026: every request from the app's exact URL + headers got 403
                // from Waze's front end. That is a refusal, not a rate limit: stop polling for a long
                // pause instead of hammering it every 1-5 minutes, and say so on the HUD.
                blocked = true
                consecutiveFailures = 0
                nextAllowedPollMs = nowMs + BLOCKED_PAUSE_MS
                cachedRaw = emptyList()
                WazePollResult(alerts = emptyList(), status = "$BLOCKED_STATUS (HTTP 403)", isError = true, isBlocked = true)
            } else if (response.code == 429) {
                blocked = false
                registerFailure(nowMs, baseBackoffMs = 60_000L)
                cached("Rate-limited (${response.code})", isError = true)
            } else if (response.code !in 200..299 || response.body.isNullOrBlank()) {
                registerFailure(nowMs, baseBackoffMs = 30_000L)
                cached("HTTP ${response.code}", isError = true)
            } else {
                blocked = false
                consecutiveFailures = 0
                nextAllowedPollMs = 0L
                cachedRaw = parseRawAlerts(response.body)
                cachedAtMs = nowMs
                val parsed = projectAlerts(
                    cachedRaw, latitude, longitude, vehicleHeadingDegrees, headingValid, radiusMiles, nowMs
                )
                val statusText = if (parsed.isEmpty()) "Live · Clear" else "Live · ${parsed.size} Police"
                WazePollResult(alerts = parsed, status = statusText, isError = false)
            }
        } catch (_: IOException) {
            registerFailure(nowMs, baseBackoffMs = 20_000L)
            cached("Offline", isError = true)
        } catch (_: Throwable) {
            registerFailure(nowMs, baseBackoffMs = 30_000L)
            cached("Unavailable", isError = true)
        }
    }

    fun parsePoliceAlerts(
        jsonBody: String,
        userLat: Double,
        userLng: Double,
        vehicleHeadingDegrees: Float,
        radiusMiles: Double,
        nowMs: Long = System.currentTimeMillis(),
        headingValid: Boolean = true
    ): List<DetectedThreat> = projectAlerts(
        parseRawAlerts(jsonBody), userLat, userLng, vehicleHeadingDegrees, headingValid, radiusMiles, nowMs
    )

    /** Parses police alerts; one malformed element is skipped instead of failing the whole poll. */
    fun parseRawAlerts(jsonBody: String): List<RawWazeAlert> {
        val root = runCatching { Json.parseToJsonElement(jsonBody) }.getOrNull() as? JsonObject
            ?: return emptyList()
        val alertsArray = root["alerts"] as? JsonArray ?: return emptyList()
        val byId = LinkedHashMap<String, RawWazeAlert>()

        for (element in alertsArray) {
            val parsed = runCatching {
                val obj = element as? JsonObject ?: return@runCatching null
                val type = obj.stringOrNull("type") ?: return@runCatching null
                if (!type.equals("POLICE", ignoreCase = true) && !type.equals("POLICEMAN", ignoreCase = true)) {
                    return@runCatching null
                }
                val locationObj = obj["location"] as? JsonObject ?: return@runCatching null
                val lat = locationObj.doubleOrNull("y") ?: return@runCatching null
                val lng = locationObj.doubleOrNull("x") ?: return@runCatching null
                if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return@runCatching null
                val pubMillis = obj.longOrNull("pubMillis") ?: 0L
                RawWazeAlert(
                    uuid = obj.stringOrNull("uuid")?.takeIf { it.isNotBlank() }
                        ?: String.format(Locale.US, "%.5f_%.5f_%d", lat, lng, pubMillis),
                    latitude = lat,
                    longitude = lng,
                    subtype = obj.stringOrNull("subtype")?.takeIf { it.isNotBlank() },
                    street = obj.stringOrNull("street")?.takeIf { it.isNotBlank() },
                    pubMillis = pubMillis,
                    reliability = obj.intOrNull("reliability") ?: 5
                )
            }.getOrNull() ?: continue
            byId.putIfAbsent(parsed.uuid, parsed)
        }
        return byId.values.toList()
    }

    fun projectAlerts(
        raw: List<RawWazeAlert>,
        userLat: Double,
        userLng: Double,
        vehicleHeadingDegrees: Float,
        headingValid: Boolean,
        radiusMiles: Double,
        nowMs: Long
    ): List<DetectedThreat> {
        val maxDistanceMeters = radiusMiles.coerceIn(MIN_RADIUS_MILES, MAX_RADIUS_MILES) * METERS_PER_MILE
        val results = mutableListOf<DetectedThreat>()

        for (alert in raw) {
            val distMeters = GeoMath.distanceMeters(userLat, userLng, alert.latitude, alert.longitude)
            if (distMeters > maxDistanceMeters) continue

            val compassBearing = GeoMath.bearingDegrees(userLat, userLng, alert.latitude, alert.longitude)
            val relativeBearing = if (headingValid) {
                computeRelativeBearing(compassBearing, vehicleHeadingDegrees.toDouble())
            } else {
                null
            }
            val trend = if (relativeBearing == null) {
                ApproachTrend.STEADY
            } else {
                when {
                    relativeBearing <= 60.0 || relativeBearing >= 300.0 -> ApproachTrend.APPROACHING
                    relativeBearing in 120.0..240.0 -> ApproachTrend.RECEDING
                    else -> ApproachTrend.STEADY
                }
            }
            val directionEst = DirectionEstimate(
                relative = KnownSiteIndex.relativeDirectionFromBearing(relativeBearing),
                source = DirectionSource.EXACT_GPS,
                relativeBearingDeg = relativeBearing,
                compassBearingDeg = compassBearing,
                // Crowd reports are placed by hand on a phone map: treat them as ~100 m accurate.
                angularUncertaintyDeg = KnownSiteIndex.positionalUncertaintyDeg(distMeters, positionErrorM = 100.0),
                confidence = 0.95f
            )
            val distanceEst = DistanceEstimate(
                meters = distMeters,
                minMeters = distMeters,
                maxMeters = distMeters,
                isExact = true,
                source = DirectionSource.EXACT_GPS
            )

            val confidence = when {
                alert.subtype.equals("POLICE_WITH_MOBILE_CAMERA", ignoreCase = true) -> ConfidenceLevel.HIGH
                alert.reliability >= 7 -> ConfidenceLevel.HIGH
                alert.reliability >= 5 -> ConfidenceLevel.MEDIUM
                else -> ConfidenceLevel.LOW
            }

            val bars = distanceToSignalBars(distMeters, maxDistanceMeters)
            val syntheticRssi = (-90.0 + ((bars - 1) / 7.0) * 45.0)
            val labelBase = formatSubtypeLabel(alert.subtype)
            val displayName = if (alert.street != null) "$labelBase · ${alert.street}" else labelBase
            val id = "WAZE:${alert.uuid}"

            results.add(
                DetectedThreat(
                    id = id,
                    macOrId = id,
                    displayName = displayName,
                    vendor = alert.street ?: "Waze Crowd",
                    category = ThreatCategory.CROWD_POLICE,
                    confidence = confidence,
                    source = SignalSource.WAZE,
                    rawRssi = syntheticRssi.roundToInt(),
                    smoothedRssi = syntheticRssi,
                    signalBars = bars,
                    trend = trend,
                    firstSeenMs = if (alert.pubMillis > 0L) alert.pubMillis else nowMs,
                    lastSeenMs = nowMs,
                    latitude = alert.latitude,
                    longitude = alert.longitude,
                    distanceMeters = distMeters,
                    bearingDegrees = compassBearing,
                    isLockedOut = false,
                    isMuted = false,
                    subtype = alert.subtype,
                    direction = directionEst,
                    distanceEstimate = distanceEst
                )
            )
        }

        return results.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
    }

    /** Clears backoff and a 403 pause (e.g. when the user turns Waze off and on again). */
    fun resetBackoff() {
        blocked = false
        consecutiveFailures = 0
        nextAllowedPollMs = 0L
    }

    private fun registerFailure(nowMs: Long, baseBackoffMs: Long) {
        consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(6)
        val multiplier = 1L shl (consecutiveFailures - 1)
        val backoff = min(baseBackoffMs * multiplier, MAX_BACKOFF_MS)
        nextAllowedPollMs = nowMs + backoff
    }

    private fun formatSubtypeLabel(subtype: String?): String = when (subtype?.uppercase(Locale.US)) {
        "POLICE_HIDING" -> "Police Hiding"
        "POLICE_VISIBLE" -> "Police Visible"
        "POLICE_WITH_MOBILE_CAMERA" -> "Mobile Speed Camera"
        else -> "Police Reported"
    }

    private fun distanceToSignalBars(distanceMeters: Double, maxDistanceMeters: Double): Int {
        val ratio = (1.0 - (distanceMeters / maxDistanceMeters)).coerceIn(0.0, 1.0)
        return (1 + (ratio * 7.0).roundToInt()).coerceIn(1, 8)
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.doubleOrNull(key: String): Double? =
        this[key]?.jsonPrimitive?.doubleOrNull

    private fun JsonObject.intOrNull(key: String): Int? =
        this[key]?.jsonPrimitive?.intOrNull

    private fun JsonObject.longOrNull(key: String): Long? =
        this[key]?.jsonPrimitive?.longOrNull

    companion object {
        private const val MILES_PER_DEG_LAT = 69.0
        private const val MILES_PER_DEG_LON_AT_EQUATOR = 69.172
        const val METERS_PER_MILE = 1609.344
        private const val MAX_BACKOFF_MS = 300_000L
        const val BLOCKED_PAUSE_MS = 30L * 60_000L
        const val BLOCKED_STATUS = "Blocked by Waze"
        /** Cached alerts older than this are dropped rather than shown with stale positions. */
        const val MAX_CACHE_AGE_MS = 300_000L
        private const val MIN_RADIUS_MILES = 0.5
        private const val MAX_RADIUS_MILES = 15.0

        /**
         * Relative bearing in [0, 360) where 0 is dead ahead, 90 is right, 180 is behind, 270 is left.
         */
        fun computeRelativeBearing(targetCompassBearing: Double, vehicleHeadingDegrees: Double): Double {
            return ((targetCompassBearing - vehicleHeadingDegrees) % 360.0 + 360.0) % 360.0
        }

        private fun defaultOkHttpFetcher(): (String) -> FetchResponse {
            val client = OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.SECONDS)
                .build()

            return { url ->
                val request = Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 15; Pixel 10a) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Referer", "https://www.waze.com/live-map")
                    .header("Accept", "application/json")
                    .get()
                    .build()

                client.newCall(request).execute().use { resp ->
                    FetchResponse(code = resp.code, body = resp.body?.string())
                }
            }
        }
    }
}
