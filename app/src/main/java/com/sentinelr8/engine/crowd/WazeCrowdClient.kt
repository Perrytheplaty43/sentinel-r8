package com.sentinelr8.engine.crowd

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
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
    val isError: Boolean = false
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

    private var consecutiveFailures = 0
    private var nextAllowedPollMs = 0L
    private var lastCachedAlerts: List<DetectedThreat> = emptyList()

    fun buildGeoRssUrl(latitude: Double, longitude: Double, radiusMiles: Double): String {
        val safeRadius = radiusMiles.coerceIn(0.5, 15.0)
        val latDelta = safeRadius / MILES_PER_DEG_LAT
        val cosLat = cos(Math.toRadians(latitude)).coerceAtLeast(0.01)
        val lonDelta = safeRadius / (MILES_PER_DEG_LON_AT_EQUATOR * cosLat)

        val top = latitude + latDelta
        val bottom = latitude - latDelta
        val left = longitude - lonDelta
        val right = longitude + lonDelta

        return String.format(
            Locale.US,
            "https://www.waze.com/live-map/api/georss?top=%.5f&bottom=%.5f&left=%.5f&right=%.5f&env=na&types=alerts",
            top,
            bottom,
            left,
            right
        )
    }

    fun pollPoliceAlerts(
        latitude: Double,
        longitude: Double,
        vehicleHeadingDegrees: Float,
        radiusMiles: Double,
        nowMs: Long = System.currentTimeMillis()
    ): WazePollResult {
        if (nowMs < nextAllowedPollMs) {
            val remainingSec = ((nextAllowedPollMs - nowMs) / 1000L).coerceAtLeast(1L)
            return WazePollResult(
                alerts = lastCachedAlerts,
                status = "Backoff (${remainingSec}s)",
                isError = false
            )
        }

        val url = buildGeoRssUrl(latitude, longitude, radiusMiles)
        return try {
            val response = fetcher(url)
            if (response.code == 429 || response.code == 403) {
                registerFailure(nowMs, baseBackoffMs = 60_000L)
                WazePollResult(
                    alerts = emptyList(),
                    status = "Rate-limited (${response.code})",
                    isError = true
                )
            } else if (response.code !in 200..299 || response.body.isNullOrBlank()) {
                registerFailure(nowMs, baseBackoffMs = 30_000L)
                WazePollResult(
                    alerts = emptyList(),
                    status = "HTTP ${response.code}",
                    isError = true
                )
            } else {
                consecutiveFailures = 0
                nextAllowedPollMs = 0L
                val parsed = parsePoliceAlerts(
                    jsonBody = response.body,
                    userLat = latitude,
                    userLng = longitude,
                    vehicleHeadingDegrees = vehicleHeadingDegrees,
                    radiusMiles = radiusMiles,
                    nowMs = nowMs
                )
                lastCachedAlerts = parsed
                val statusText = if (parsed.isEmpty()) {
                    "Live · Clear"
                } else {
                    "Live · ${parsed.size} Police"
                }
                WazePollResult(alerts = parsed, status = statusText, isError = false)
            }
        } catch (_: IOException) {
            registerFailure(nowMs, baseBackoffMs = 20_000L)
            WazePollResult(alerts = emptyList(), status = "Offline", isError = true)
        } catch (_: Throwable) {
            registerFailure(nowMs, baseBackoffMs = 30_000L)
            WazePollResult(alerts = emptyList(), status = "Unavailable", isError = true)
        }
    }

    fun parsePoliceAlerts(
        jsonBody: String,
        userLat: Double,
        userLng: Double,
        vehicleHeadingDegrees: Float,
        radiusMiles: Double,
        nowMs: Long = System.currentTimeMillis()
    ): List<DetectedThreat> {
        val root = runCatching { Json.parseToJsonElement(jsonBody) }.getOrNull() as? JsonObject
            ?: return emptyList()
        val alertsArray = root["alerts"] as? JsonArray ?: return emptyList()

        val maxDistanceMeters = radiusMiles.coerceAtLeast(0.25) * METERS_PER_MILE
        val results = mutableListOf<DetectedThreat>()

        for (element in alertsArray) {
            val obj = element as? JsonObject ?: continue
            val type = obj.stringOrNull("type") ?: continue
            if (!type.equals("POLICE", ignoreCase = true)) continue

            val locationObj = obj["location"] as? JsonObject ?: continue
            val alertLat = locationObj.doubleOrNull("y") ?: continue
            val alertLng = locationObj.doubleOrNull("x") ?: continue

            val distMeters = GeoMath.distanceMeters(userLat, userLng, alertLat, alertLng)
            if (distMeters > maxDistanceMeters) continue

            val compassBearing = GeoMath.bearingDegrees(userLat, userLng, alertLat, alertLng)
            val relativeBearing = computeRelativeBearing(compassBearing, vehicleHeadingDegrees.toDouble())
            val trend = if (relativeBearing <= 60.0 || relativeBearing >= 300.0) {
                ApproachTrend.APPROACHING
            } else if (relativeBearing in 120.0..240.0) {
                ApproachTrend.RECEDING
            } else {
                ApproachTrend.STEADY
            }

            val subtype = obj.stringOrNull("subtype")?.takeIf { it.isNotBlank() }
            val street = obj.stringOrNull("street")?.takeIf { it.isNotBlank() }
            val uuid = obj.stringOrNull("uuid")
                ?: "${alertLat}_${alertLng}_${obj.longOrNull("pubMillis") ?: nowMs}"
            val pubMillis = obj.longOrNull("pubMillis") ?: nowMs
            val reliability = obj.intOrNull("reliability") ?: 5

            val confidence = when {
                subtype.equals("POLICE_WITH_MOBILE_CAMERA", ignoreCase = true) -> ConfidenceLevel.HIGH
                reliability >= 7 -> ConfidenceLevel.HIGH
                reliability >= 5 -> ConfidenceLevel.MEDIUM
                else -> ConfidenceLevel.LOW
            }

            val bars = distanceToSignalBars(distMeters, maxDistanceMeters)
            val syntheticRssi = (-90.0 + ((bars - 1) / 7.0) * 45.0)

            val labelBase = formatSubtypeLabel(subtype)
            val displayName = if (street != null) "$labelBase · $street" else labelBase

            val id = "WAZE:$uuid"
            results.add(
                DetectedThreat(
                    id = id,
                    macOrId = id,
                    displayName = displayName,
                    vendor = street ?: "Waze Crowd",
                    category = ThreatCategory.CROWD_POLICE,
                    confidence = confidence,
                    source = SignalSource.WAZE,
                    rawRssi = syntheticRssi.roundToInt(),
                    smoothedRssi = syntheticRssi,
                    signalBars = bars,
                    trend = trend,
                    firstSeenMs = pubMillis,
                    lastSeenMs = nowMs,
                    latitude = alertLat,
                    longitude = alertLng,
                    distanceMeters = distMeters,
                    bearingDegrees = compassBearing,
                    isLockedOut = false,
                    isMuted = false,
                    subtype = subtype
                )
            )
        }

        return results.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
    }

    fun resetBackoff() {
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
