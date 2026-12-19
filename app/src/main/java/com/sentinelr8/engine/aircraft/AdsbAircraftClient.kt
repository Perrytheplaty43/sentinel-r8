package com.sentinelr8.engine.aircraft

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/** One aircraft from a readsb v2 `"ac"` array. Only the fields Sentinel R8 uses. */
data class AdsbAircraft(
    val hex: String,
    /** Trimmed `flight` (callsign), or null. */
    val callsign: String? = null,
    /** `r`: registration / tail number. */
    val registration: String? = null,
    /** `t`: ICAO type designator. */
    val type: String? = null,
    /** `desc`: long type description (not returned by every aggregator). */
    val desc: String? = null,
    /** `ownOp`: owner / operator (not returned by every aggregator). */
    val ownOp: String? = null,
    /** `alt_baro` in feet; null when absent or "ground". */
    val altBaroFt: Int? = null,
    /** True when `alt_baro` is the string "ground". */
    val onGround: Boolean = false,
    val groundSpeedKt: Double? = null,
    /** `track`, falling back to `true_heading` then `mag_heading` (track is missing on many aircraft). */
    val trackDeg: Double? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val squawk: String? = null,
    /** Seconds since any message from this aircraft. */
    val seenSec: Double? = null,
    /** Seconds since the last position. */
    val seenPosSec: Double? = null
)

data class AdsbParseResult(
    /** Server `now` (epoch ms), when present. */
    val serverNowMs: Long?,
    val aircraft: List<AdsbAircraft>
)

/**
 * Pure-Kotlin parser for the readsb v2 JSON served by adsb.lol / airplanes.live
 * (`{"ac":[{...}], "now": ..., "msg": "No error", ...}`), verified against a live
 * `GET https://api.adsb.lol/v2/point/47.61/-122.33/25` (HTTP 200, Dec 16 2026).
 */
object AdsbJsonParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** @throws IllegalArgumentException when [body] is not a JSON object with an `ac` array (or null `ac`). */
    fun parse(body: String): AdsbParseResult {
        val root = json.parseToJsonElement(body) as? JsonObject
            ?: throw IllegalArgumentException("ADS-B response is not a JSON object")
        val now = (root["now"] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
        val ac = root["ac"]
        val list = when (ac) {
            is JsonArray -> ac.mapNotNull { (it as? JsonObject)?.let(::parseAircraft) }
            null -> if (root.containsKey("msg")) emptyList() else throw IllegalArgumentException("No 'ac' array")
            else -> if (ac is JsonPrimitive && ac.content == "null") emptyList()
                else throw IllegalArgumentException("'ac' is not an array")
        }
        return AdsbParseResult(now, list)
    }

    fun parseAircraft(o: JsonObject): AdsbAircraft? {
        val hex = o.str("hex")?.trim()?.ifBlank { null } ?: return null
        val altEl = o["alt_baro"] as? JsonPrimitive
        val onGround = altEl != null && altEl.isString && altEl.content.equals("ground", ignoreCase = true)
        val alt = if (altEl == null || onGround) null else altEl.doubleOrNull?.roundToInt()
        return AdsbAircraft(
            hex = hex,
            callsign = o.str("flight")?.trim()?.ifBlank { null },
            registration = o.str("r")?.trim()?.ifBlank { null },
            type = o.str("t")?.trim()?.uppercase(Locale.US)?.ifBlank { null },
            desc = o.str("desc")?.trim()?.ifBlank { null },
            ownOp = o.str("ownOp")?.trim()?.ifBlank { null },
            altBaroFt = alt,
            onGround = onGround,
            groundSpeedKt = o.num("gs"),
            trackDeg = (o.num("track") ?: o.num("true_heading") ?: o.num("mag_heading"))
                ?.let { ((it % 360.0) + 360.0) % 360.0 },
            lat = o.num("lat"),
            lon = o.num("lon"),
            squawk = o.str("squawk")?.trim()?.ifBlank { null },
            seenSec = o.num("seen"),
            seenPosSec = o.num("seen_pos")
        )
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.num(key: String): Double? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { !it.isNaN() }
}

/** A catalog/heuristic hit with the ADS-B state it was seen in. */
data class MatchedAircraft(
    val aircraft: AdsbAircraft,
    val match: AircraftMatch,
    /** Wall-clock time of the position, i.e. poll time minus `seen_pos`. */
    val positionTimeMs: Long
)

data class AdsbPollResult(
    /** For [com.sentinelr8.domain.model.SentinelHudState.adsbStatus]. */
    val status: String,
    /** True when an aggregator answered with usable JSON (an empty sky is still a success). */
    val ok: Boolean,
    val matched: List<MatchedAircraft>,
    /** Every usable aircraft in the reply (low, airborne, fresh), matched or not. */
    val usableCount: Int = 0,
    /** When to poll next. */
    val nextPollDelayMs: Long,
    /** Which aggregator answered, when one did. */
    val endpoint: String? = null
)

/** Minimal blocking HTTP GET; swapped for a fake in unit tests. */
fun interface AdsbHttp {
    /** @throws IOException on network failure or timeout. */
    fun get(url: String, headers: Map<String, String>): AdsbHttpResponse
}

data class AdsbHttpResponse(val code: Int, val body: String, val retryAfterSec: Long? = null)

/** java.net implementation (no extra dependency). */
class UrlConnectionAdsbHttp(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 12_000
) : AdsbHttp {
    override fun get(url: String, headers: Map<String, String>): AdsbHttpResponse {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val retryAfter = conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
            return AdsbHttpResponse(code, body, retryAfter)
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Polls a public ADS-B aggregator around the car and keeps the law-enforcement aircraft.
 *
 *  - Primary: `https://api.adsb.lol/v2/point/{lat}/{lon}/{radiusNm}` (optional `x-api-key` header;
 *    keyless use is ~500 requests/day per IP, i.e. about 4 hours at one poll per 30 s).
 *  - On HTTP 429 / 5xx the primary is backed off (Retry-After, else exponential) and
 *    `https://api.airplanes.live/v2/point/...` is used meanwhile. An endpoint that cannot be
 *    reached while the other one answers is backed off the same way.
 *  - When no endpoint can be reached at all the fault is the phone's own connection (Wi-Fi to
 *    cellular handover, a dead spot): nothing is backed off and the poll is retried after a flat
 *    [LOCAL_RETRY_MS]. Treating that like a rate limit kept aircraft detection off for up to ten
 *    minutes after the signal came back.
 *  - The car's position is rounded to 0.01 degrees (~1 km) before it leaves the phone: the search
 *    circle is 5-25 nm, so this costs nothing and leaks less.
 *
 * Not thread-safe: call [poll] from one coroutine.
 */
class AdsbAircraftClient(
    private val http: AdsbHttp = UrlConnectionAdsbHttp(),
    private val primaryBaseUrl: String = PRIMARY_BASE_URL,
    private val fallbackBaseUrl: String? = FALLBACK_BASE_URL,
    private val userAgent: String = DEFAULT_USER_AGENT,
    /**
     * Wall clock read when a reply arrives. Aircraft positions are dated from the reply, not from
     * the start of a request that can take seconds. Null (tests): the poll's own `nowMs`.
     */
    private val clock: (() -> Long)? = null
) {
    private var primaryBackoffUntilMs = 0L
    private var primaryFailures = 0
    private var fallbackBackoffUntilMs = 0L
    private var fallbackFailures = 0

    /** Blocking: call on an IO dispatcher. */
    fun poll(
        lat: Double,
        lon: Double,
        radiusMiles: Double,
        maxAltitudeFt: Int,
        apiKey: String,
        catalog: PoliceAircraftCatalog,
        nowMs: Long
    ): AdsbPollResult {
        val radiusNm = radiusNm(radiusMiles)
        var lastStatus = STATUS_OFFLINE

        val attempts = buildList {
            if (nowMs >= primaryBackoffUntilMs) add(true)
            if (fallbackBaseUrl != null && nowMs >= fallbackBackoffUntilMs) add(false)
        }
        if (attempts.isEmpty()) {
            val wait = (min(primaryBackoffUntilMs, if (fallbackBaseUrl != null) fallbackBackoffUntilMs else Long.MAX_VALUE) - nowMs)
                .coerceIn(MIN_RETRY_MS, MAX_BACKOFF_MS)
            return AdsbPollResult(STATUS_RATE_LIMITED, ok = false, matched = emptyList(), nextPollDelayMs = wait)
        }

        // Endpoints that could not be reached at all in this poll. Whether that is their fault or
        // the phone's is only known once another endpoint has (or has not) answered.
        val unreachable = mutableListOf<Boolean>()
        var anyReply = false

        for (primary in attempts) {
            val base = if (primary) primaryBaseUrl else fallbackBaseUrl!!
            val url = buildUrl(base, lat, lon, radiusNm)
            val headers = buildMap {
                put("User-Agent", userAgent)
                if (primary && apiKey.isNotBlank()) put(API_KEY_HEADER, apiKey.trim())
            }
            val response = try {
                http.get(url, headers)
            } catch (e: IOException) {
                unreachable += primary
                lastStatus = STATUS_OFFLINE
                continue
            } catch (e: RuntimeException) {
                unreachable += primary
                lastStatus = STATUS_OFFLINE
                continue
            }
            anyReply = true
            val receivedMs = clock?.invoke() ?: nowMs
            when {
                response.code == 200 -> {
                    val parsed = runCatching { AdsbJsonParser.parse(response.body) }.getOrNull()
                    if (parsed == null) {
                        onFailure(primary, nowMs, null)
                        lastStatus = STATUS_BAD_DATA
                        continue
                    }
                    onSuccess(primary)
                    // The network works, so an endpoint that did not answer is itself down.
                    unreachable.forEach { onFailure(it, nowMs, null) }
                    val usable = filterUsable(parsed.aircraft, maxAltitudeFt)
                    val matched = usable.mapNotNull { ac ->
                        PoliceAircraftMatcher.match(ac, catalog, maxAltitudeFt)?.let { m ->
                            MatchedAircraft(ac, m, receivedMs - ((ac.seenPosSec ?: ac.seenSec ?: 0.0) * 1000.0).toLong())
                        }
                    }
                    return AdsbPollResult(
                        status = if (primary) STATUS_OK else STATUS_OK_FALLBACK,
                        ok = true,
                        matched = matched,
                        usableCount = usable.size,
                        nextPollDelayMs = POLL_INTERVAL_MS,
                        endpoint = base
                    )
                }
                response.code == 429 -> {
                    onFailure(primary, nowMs, response.retryAfterSec)
                    lastStatus = STATUS_RATE_LIMITED
                }
                response.code in 500..599 -> {
                    onFailure(primary, nowMs, response.retryAfterSec)
                    lastStatus = "ADS-B ${response.code}"
                }
                response.code == 401 || response.code == 403 -> {
                    // A bad key must not lock the user out: retry keyless via the fallback, back off the primary.
                    onFailure(primary, nowMs, null)
                    lastStatus = if (primary && apiKey.isNotBlank()) STATUS_BAD_KEY else "ADS-B ${response.code}"
                }
                else -> {
                    onFailure(primary, nowMs, null)
                    lastStatus = "ADS-B ${response.code}"
                }
            }
        }
        if (!anyReply) {
            // Nothing answered: the phone is offline or between networks. No backoff, flat retry.
            return AdsbPollResult(STATUS_OFFLINE, ok = false, matched = emptyList(), nextPollDelayMs = LOCAL_RETRY_MS)
        }
        unreachable.forEach { onFailure(it, nowMs, null) }
        return AdsbPollResult(lastStatus, ok = false, matched = emptyList(), nextPollDelayMs = retryDelayMs(nowMs))
    }

    /** Clears backoff state (scanning restarted or the API key changed). */
    fun resetBackoff() {
        primaryBackoffUntilMs = 0L
        primaryFailures = 0
        fallbackBackoffUntilMs = 0L
        fallbackFailures = 0
    }

    private fun onSuccess(primary: Boolean) {
        if (primary) {
            primaryFailures = 0
            primaryBackoffUntilMs = 0L
        } else {
            fallbackFailures = 0
            fallbackBackoffUntilMs = 0L
        }
    }

    private fun onFailure(primary: Boolean, nowMs: Long, retryAfterSec: Long?) {
        val failures = if (primary) ++primaryFailures else ++fallbackFailures
        val delay = backoffMs(failures, retryAfterSec)
        if (primary) primaryBackoffUntilMs = nowMs + delay else fallbackBackoffUntilMs = nowMs + delay
    }

    /** Next poll: the normal interval, unless both endpoints are backed off for longer. */
    private fun retryDelayMs(nowMs: Long): Long {
        val earliest = min(
            primaryBackoffUntilMs,
            if (fallbackBaseUrl != null) fallbackBackoffUntilMs else Long.MAX_VALUE
        )
        return (earliest - nowMs).coerceIn(POLL_INTERVAL_MS, MAX_BACKOFF_MS)
    }

    companion object {
        const val PRIMARY_BASE_URL = "https://api.adsb.lol"
        const val FALLBACK_BASE_URL = "https://api.airplanes.live"
        /** adsb.lol OpenAPI `securitySchemes.ApiKey`: header `x-api-key`. */
        const val API_KEY_HEADER = "x-api-key"
        const val DEFAULT_USER_AGENT = "SentinelR8/1.0 (Android)"

        const val POLL_INTERVAL_MS = 30_000L
        /** While a police aircraft is in range: poll this often, so an orbit or hover shows quickly. */
        const val ACTIVE_POLL_INTERVAL_MS = 15_000L

        /** The delay before the next poll: shorter while a police aircraft is being tracked. */
        fun nextDelayMs(result: AdsbPollResult): Long =
            if (result.ok && result.matched.isNotEmpty()) {
                minOf(result.nextPollDelayMs, ACTIVE_POLL_INTERVAL_MS)
            } else {
                result.nextPollDelayMs
            }
        const val MIN_RETRY_MS = 15_000L
        /** Retry after a poll in which no endpoint could be reached (the phone's own connection). */
        const val LOCAL_RETRY_MS = 20_000L
        const val MAX_BACKOFF_MS = 10 * 60_000L
        const val MAX_SEEN_SEC = 60.0
        const val NM_PER_MILE = 0.868976

        const val STATUS_OK = "ADS-B OK"
        const val STATUS_OK_FALLBACK = "ADS-B OK (alt)"
        const val STATUS_RATE_LIMITED = "ADS-B 429"
        const val STATUS_OFFLINE = "ADS-B Offline"
        const val STATUS_OFF = "ADS-B Off"
        const val STATUS_NO_GPS = "ADS-B No GPS"
        const val STATUS_BAD_DATA = "ADS-B Bad data"
        const val STATUS_BAD_KEY = "ADS-B Key rejected"

        fun radiusNm(radiusMiles: Double): Int = (radiusMiles * NM_PER_MILE).roundToInt().coerceIn(5, 25)

        fun buildUrl(base: String, lat: Double, lon: Double, radiusNm: Int): String =
            String.format(Locale.US, "%s/v2/point/%.2f/%.2f/%d", base.trimEnd('/'), lat, lon, radiusNm)

        /** Retry-After when the server gave one, else 60 s doubling per failure; capped at 10 min. */
        fun backoffMs(failures: Int, retryAfterSec: Long?): Long {
            if (retryAfterSec != null && retryAfterSec > 0) {
                return (retryAfterSec * 1000L).coerceIn(MIN_RETRY_MS, MAX_BACKOFF_MS)
            }
            val exp = 60_000L shl (failures - 1).coerceIn(0, 4)
            return exp.coerceAtMost(MAX_BACKOFF_MS)
        }

        /** Airborne, at or below the ceiling, heard within 60 s, with a position. */
        fun filterUsable(list: List<AdsbAircraft>, maxAltitudeFt: Int): List<AdsbAircraft> = list.filter { ac ->
            !ac.onGround &&
                ac.lat != null && ac.lon != null &&
                (ac.altBaroFt == null || ac.altBaroFt <= maxAltitudeFt) &&
                (ac.seenSec ?: 0.0) <= MAX_SEEN_SEC &&
                (ac.seenPosSec ?: 0.0) <= MAX_SEEN_SEC
        }
    }
}
