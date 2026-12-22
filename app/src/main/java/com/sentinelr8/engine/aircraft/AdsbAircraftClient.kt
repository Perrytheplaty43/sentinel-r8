package com.sentinelr8.engine.aircraft

import com.sentinelr8.Edition
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Locale
import kotlin.math.ceil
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

    /**
     * @throws IllegalArgumentException when [body] is not a JSON object with an `ac` array. A missing
     * or null `ac` is an empty sky only when `msg` is absent or "No error": a 200 that carries an
     * error message instead of aircraft (quota, maintenance) must fail over, not read as clear sky.
     */
    fun parse(body: String): AdsbParseResult {
        val root = json.parseToJsonElement(body) as? JsonObject
            ?: throw IllegalArgumentException("ADS-B response is not a JSON object")
        val now = (root["now"] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
        val ac = root["ac"]
        val list: List<AdsbAircraft> = when {
            ac is JsonArray -> ac.mapNotNull { (it as? JsonObject)?.let(::parseAircraft) }
            ac == null && !root.containsKey("msg") -> throw IllegalArgumentException("No 'ac' array")
            ac == null || ac is JsonNull -> {
                val msg = root.str("msg")?.trim()
                if (msg == null || msg.isEmpty() || msg.equals(NO_ERROR_MSG, ignoreCase = true)) emptyList()
                else throw IllegalArgumentException("ADS-B error: ${msg.take(80)}")
            }
            else -> throw IllegalArgumentException("'ac' is not an array")
        }
        return AdsbParseResult(now, list)
    }

    private const val NO_ERROR_MSG = "No error"

    fun parseAircraft(o: JsonObject): AdsbAircraft? {
        val hex = o.str("hex")?.trim()?.ifBlank { null } ?: return null
        val altEl = o["alt_baro"] as? JsonPrimitive
        val onGround = altEl != null && altEl.isString && altEl.content.equals("ground", ignoreCase = true)
        // alt_baro is missing on some MLAT / UAT targets that still carry alt_geom: use it so the
        // ceiling filter and the callout still have an altitude.
        val alt = if (onGround) null else (altEl?.doubleOrNull?.takeIf { it.isFinite() } ?: o.num("alt_geom"))
            ?.takeIf { it.isFinite() }?.roundToInt()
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
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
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

/**
 * java.net implementation (no extra dependency). gzip is negotiated and decoded transparently by
 * Android's HttpURLConnection, so no Accept-Encoding header is set here.
 *
 *  - Redirects are followed by hand (at most [MAX_REDIRECTS], never https -> http) so the
 *    `x-api-key` header is dropped when a redirect leaves the original host: the key only ever
 *    goes to the host it was configured for.
 *  - Only 2xx bodies are read, capped at [maxBodyBytes]; a larger reply comes back as an empty
 *    body (it then fails to parse, i.e. "Bad data") instead of exhausting memory.
 *  - [totalTimeoutMs] bounds the whole exchange: the read timeout alone restarts on every byte,
 *    so a server trickling a reply could otherwise hold the poll loop for minutes. Each hop's
 *    connect and read timeouts are clamped to the time left; a read that started just before the
 *    deadline can still finish (overrun at most one read, itself no longer than the time left).
 */
class UrlConnectionAdsbHttp(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 12_000,
    private val totalTimeoutMs: Long = 30_000L,
    private val maxBodyBytes: Int = MAX_BODY_BYTES
) : AdsbHttp {
    override fun get(url: String, headers: Map<String, String>): AdsbHttpResponse {
        val deadlineNs = System.nanoTime() + totalTimeoutMs * 1_000_000L
        var target = URL(url)
        var sendHeaders = headers
        var lastCode = -1
        for (hop in 0..MAX_REDIRECTS) {
            checkDeadline(deadlineNs)
            val conn = target.openConnection() as HttpURLConnection
            try {
                // Every blocking step (connect, response code, each read) is bounded by what is
                // left of the total budget, so the deadline holds even across redirect hops.
                val remainingMs = ((deadlineNs - System.nanoTime()) / 1_000_000L).coerceAtLeast(1L)
                conn.connectTimeout = minOf(connectTimeoutMs.toLong(), remainingMs).toInt()
                conn.readTimeout = minOf(readTimeoutMs.toLong(), remainingMs).toInt()
                conn.requestMethod = "GET"
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.setRequestProperty("Accept", "application/json")
                sendHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }
                val code = conn.responseCode
                lastCode = code
                val retryAfter = conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
                if (code in REDIRECT_CODES) {
                    val location = conn.getHeaderField("Location") ?: return AdsbHttpResponse(code, "", retryAfter)
                    val next = URL(target, location)
                    val downgrade = target.protocol.equals("https", ignoreCase = true) &&
                        !next.protocol.equals("https", ignoreCase = true)
                    if (downgrade) return AdsbHttpResponse(code, "", retryAfter)
                    if (!next.host.equals(target.host, ignoreCase = true)) {
                        sendHeaders = sendHeaders.filterKeys { !it.equals(AdsbAircraftClient.API_KEY_HEADER, ignoreCase = true) }
                    }
                    target = next
                    continue
                }
                if (code !in 200..299) return AdsbHttpResponse(code, "", retryAfter)
                val declared = conn.contentLengthLong
                if (declared > maxBodyBytes) return AdsbHttpResponse(code, "", retryAfter)
                val body = conn.inputStream.use { readCapped(it, deadlineNs) }.orEmpty()
                return AdsbHttpResponse(code, body, retryAfter)
            } finally {
                conn.disconnect()
            }
        }
        // Too many redirects.
        return AdsbHttpResponse(lastCode, "")
    }

    /** The body as UTF-8, or null when it exceeds [maxBodyBytes]. */
    private fun readCapped(stream: InputStream, deadlineNs: Long): String? {
        val out = ByteArrayOutputStream(16 * 1024)
        val buf = ByteArray(8 * 1024)
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            if (out.size() + n > maxBodyBytes) return null
            out.write(buf, 0, n)
            checkDeadline(deadlineNs)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun checkDeadline(deadlineNs: Long) {
        if (System.nanoTime() - deadlineNs > 0) throw SocketTimeoutException("ADS-B request exceeded ${totalTimeoutMs} ms")
    }

    companion object {
        const val MAX_REDIRECTS = 3
        /** A 25 nm reply over a busy metro is ~100-300 KB; 2 MB is far past anything legitimate. */
        const val MAX_BODY_BYTES = 2 * 1024 * 1024
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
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
 *  - The car's position is rounded to [positionGridDeg] before it leaves the phone (0.01 degrees is
 *    ~1 km): the search circle is 5-25 nm and widened to match, so this costs nothing and leaks less.
 *
 * [poll] and [resetBackoff] are serialised: a scan restart can briefly leave the old poll loop
 * finishing its request while the new one starts, and the backoff state must not be torn.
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
    private val clock: (() -> Long)? = null,
    private val positionGridDeg: Double = DEFAULT_GRID_DEG
) {
    private var primaryBackoffUntilMs = 0L
    private var primaryFailures = 0
    private var fallbackBackoffUntilMs = 0L
    private var fallbackFailures = 0

    /** Blocking: call on an IO dispatcher. */
    @Synchronized
    fun poll(
        lat: Double,
        lon: Double,
        radiusMiles: Double,
        maxAltitudeFt: Int,
        apiKey: String,
        catalog: PoliceAircraftCatalog,
        nowMs: Long
    ): AdsbPollResult {
        val radiusNm = radiusNm(radiusMiles, positionGridDeg)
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

        val key = apiKey.trim()
        for (primary in attempts) {
            val base = if (primary) primaryBaseUrl else fallbackBaseUrl!!
            if (primary && key.isNotEmpty() && !isValidApiKey(key)) {
                // A header value with spaces, control or non-ASCII characters (a bad paste) makes
                // the HTTP stack throw, which would read as "endpoint unreachable" forever. Report
                // it as a rejected key and use the keyless fallback, as for a 401.
                onFailure(true, nowMs, null)
                lastStatus = STATUS_BAD_KEY
                continue
            }
            val url = buildUrl(base, lat, lon, radiusNm, positionGridDeg)
            val headers = buildMap {
                put("User-Agent", userAgent)
                if (primary && key.isNotEmpty()) put(API_KEY_HEADER, key)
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
        if (!anyReply && unreachable.isNotEmpty()) {
            // Nothing answered: the phone is offline or between networks. No backoff, flat retry.
            return AdsbPollResult(STATUS_OFFLINE, ok = false, matched = emptyList(), nextPollDelayMs = LOCAL_RETRY_MS)
        }
        unreachable.forEach { onFailure(it, nowMs, null) }
        return AdsbPollResult(lastStatus, ok = false, matched = emptyList(), nextPollDelayMs = retryDelayMs(nowMs))
    }

    /** Clears backoff state (scanning restarted or the API key changed). */
    @Synchronized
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
        val DEFAULT_USER_AGENT: String = Edition.USER_AGENT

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
        /** Below this `alt_baro` (feet) AND under [PARKED_MAX_GS_KT] an aircraft is parked or taxiing. */
        const val PARKED_MAX_ALT_FT = 200
        const val PARKED_MAX_GS_KT = 30.0

        /**
         * On the ground: `alt_baro` "ground", or a low, slow target. Dec 21 2026: a sheriff
         * helicopter sitting at its base near the parked user reported 125-175 ft barometric
         * altitude (airborne-format messages, so no "ground" flag) and alerted. Both conditions
         * are required, so a helicopter flying low but moving (>= 30 kt) is kept, and so is one
         * with no ground speed reported (unknown, not known-parked). `alt_baro` is above sea level,
         * so this only catches ground targets near sea level; higher bases still rely on "ground".
         */
        fun isParkedOrTaxiing(ac: AdsbAircraft): Boolean {
            if (ac.onGround) return true
            val alt = ac.altBaroFt ?: return false
            val gs = ac.groundSpeedKt ?: return false
            return alt < PARKED_MAX_ALT_FT && gs < PARKED_MAX_GS_KT
        }
        const val NM_PER_MILE = 0.868976

        const val STATUS_OK = "ADS-B OK"
        const val STATUS_OK_FALLBACK = "ADS-B OK (alt)"
        const val STATUS_RATE_LIMITED = "ADS-B 429"
        const val STATUS_OFFLINE = "ADS-B Offline"
        const val STATUS_OFF = "ADS-B Off"
        const val STATUS_NO_GPS = "ADS-B No GPS"
        const val STATUS_BAD_DATA = "ADS-B Bad data"
        const val STATUS_BAD_KEY = "ADS-B Key rejected"

        const val MIN_RADIUS_NM = 5
        const val MAX_RADIUS_NM = 25
        /** Worst-case shift of the search centre from rounding the car to 0.01 degrees (~750 m). */
        const val POSITION_ROUNDING_NM = 0.41
        private const val DEFAULT_GRID_DEG = 0.01

        /**
         * Search radius sent to the aggregator, in whole nautical miles. Rounded up and widened so
         * the circle around the rounded position still covers everything the projector shows (the
         * user's radius plus [AircraftProjector.RADIUS_SLACK]): rounding 15 mi down to 13 nm
         * from a centre up to 750 m off dropped edge aircraft, and aircraft in the slack band
         * stopped being refreshed and sat frozen on the HUD until their cache entry expired.
         */
        fun radiusNm(radiusMiles: Double, gridDeg: Double = DEFAULT_GRID_DEG): Int {
            if (radiusMiles.isNaN()) return MIN_RADIUS_NM
            val nm = radiusMiles.coerceIn(0.0, 1_000.0) * AircraftProjector.RADIUS_SLACK * NM_PER_MILE +
                POSITION_ROUNDING_NM * maxOf(1.0, gridDeg / DEFAULT_GRID_DEG)
            return ceil(nm).toInt().coerceIn(MIN_RADIUS_NM, MAX_RADIUS_NM)
        }

        /** Printable ASCII without spaces: anything else cannot be sent as an HTTP header value. */
        fun isValidApiKey(key: String): Boolean = key.isNotEmpty() && key.all { it in '!'..'~' }

        fun buildUrl(base: String, lat: Double, lon: Double, radiusNm: Int, gridDeg: Double = DEFAULT_GRID_DEG): String {
            // %.2f already rounds to the default grid.
            fun snap(v: Double) = if (gridDeg > DEFAULT_GRID_DEG) Math.round(v / gridDeg) * gridDeg else v
            return String.format(Locale.US, "%s/v2/point/%.2f/%.2f/%d", base.trimEnd('/'), snap(lat), snap(lon), radiusNm)
        }

        /** Retry-After when the server gave one, else 60 s doubling per failure; capped at 10 min. */
        fun backoffMs(failures: Int, retryAfterSec: Long?): Long {
            if (retryAfterSec != null && retryAfterSec > 0) {
                return (retryAfterSec * 1000L).coerceIn(MIN_RETRY_MS, MAX_BACKOFF_MS)
            }
            val exp = 60_000L shl (failures - 1).coerceIn(0, 4)
            return exp.coerceAtMost(MAX_BACKOFF_MS)
        }

        /** Airborne (not parked or taxiing), at or below the ceiling, heard within 60 s, with a position. */
        fun filterUsable(list: List<AdsbAircraft>, maxAltitudeFt: Int): List<AdsbAircraft> = list.filter { ac ->
            !isParkedOrTaxiing(ac) &&
                ac.lat != null && ac.lon != null &&
                (ac.altBaroFt == null || ac.altBaroFt <= maxAltitudeFt) &&
                (ac.seenSec ?: 0.0) <= MAX_SEEN_SEC &&
                (ac.seenPosSec ?: 0.0) <= MAX_SEEN_SEC
        }
    }
}
