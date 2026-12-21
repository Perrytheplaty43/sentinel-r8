package com.sentinelr8.engine.crowd

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.Locale

/** What a plugin's discovery (handshake) response told us. */
data class SabrePluginInfo(
    val packageName: String,
    val id: String,
    val name: String,
    val version: String?,
    val requestAction: String,
    val shutdownAction: String?,
    /** SABRE v1.1: activity the host may launch to bring the plugin to the foreground. */
    val alternativeStartupActivity: String?
)

/** One broadcast of a (possibly multi-batch) fetch response. */
data class SabreFetchBatch(
    val requestId: String,
    val errorMessage: String?,
    val nBatches: Int,
    val batchId: Int,
    /** Police reports only; every other alert type is dropped while parsing. */
    val policeAlerts: List<RawCrowdAlert>,
    /** All alerts in the batch, police or not, for diagnostics. */
    val totalAlerts: Int
)

/**
 * The open SABRE v1.2 broadcast protocol (https://sabre-landing.pages.dev/tech), host side.
 *
 * Every message is a broadcast whose `data` string extra is JSON; unknown fields are ignored by
 * both sides. Sentinel R8 only builds requests and parses replies: it never talks to any crowd
 * service itself, the user's installed plugin does.
 */
object SabreProtocol {
    const val PROTOCOL_VERSION = 1
    const val ACTION_HANDSHAKE = "app.sabre.HANDSHAKE"
    const val PLUGIN_PACKAGE_PREFIX = "app.sabre."
    /** The plugin id Highway Radar looks for; preferred when several plugins are installed. */
    const val PREFERRED_PLUGIN_PACKAGE = "app.sabre.wzsabre"
    const val EXTRA_DATA = "data"

    /**
     * Optional request fields naming the host (SABRE Plus host allowlist, upstream PR #57). A plugin
     * that pins replies to Highway Radar answers nothing until the user allows this host.
     */
    const val FIELD_HOST_PACKAGE = "host_package"
    const val FIELD_HOST_NAME = "host_name"

    /** Out-of-range heading the plugins use for "no direction". */
    const val HEADING_UNKNOWN = -720.0

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun handshakeRequest(responseAction: String, hostPackage: String, hostName: String): String =
        buildJsonObject {
            put("protocol_version", PROTOCOL_VERSION)
            put("response_action", responseAction)
            put(FIELD_HOST_PACKAGE, hostPackage)
            put(FIELD_HOST_NAME, hostName)
        }.toString()

    fun fetchRequest(
        requestId: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        responseAction: String,
        hostPackage: String,
        hostName: String
    ): String = buildJsonObject {
        put("request_id", requestId)
        put("lat", latitude)
        put("lon", longitude)
        put("radius_m", radiusMeters)
        put("response_action", responseAction)
        put(FIELD_HOST_PACKAGE, hostPackage)
        put(FIELD_HOST_NAME, hostName)
    }.toString()

    /**
     * Null when the reply is not valid JSON or lacks the request action a fetch needs.
     *
     * [packageName] is the package the handshake was sent to. It is always used as the plugin's
     * package, never a `package_name` the reply claims: the alternative startup activity is
     * launched in that package, and a reply must not be able to point it at another app (or at one
     * of Sentinel's own non-exported activities).
     */
    fun parseDiscoveryResponse(packageName: String, data: String?): SabrePluginInfo? {
        val obj = parseObject(data) ?: return null
        val requestAction = obj.nonBlankString("request_action") ?: return null
        return SabrePluginInfo(
            packageName = packageName,
            id = obj.nonBlankString("id") ?: packageName,
            name = obj.nonBlankString("name") ?: packageName,
            version = obj.nonBlankString("version"),
            requestAction = requestAction,
            shutdownAction = obj.nonBlankString("shutdown_action"),
            alternativeStartupActivity = obj.nonBlankString("alternative_startup_activity")
                ?.let { qualifyActivity(packageName, it) }
        )
    }

    /** The spec does not say whether the activity name is qualified: ".Alt" means "<package>.Alt". */
    private fun qualifyActivity(packageName: String, activity: String): String =
        if (activity.startsWith(".")) packageName + activity else activity

    /** Null when the reply is not valid JSON or carries no request id. */
    fun parseFetchResponse(data: String?): SabreFetchBatch? {
        val obj = parseObject(data) ?: return null
        val requestId = obj.string("request_id") ?: return null
        val error = obj.string("error_message")?.takeIf { it.isNotBlank() }
        val response = obj["response"] as? JsonObject
        if (error != null || response == null) {
            return SabreFetchBatch(
                requestId = requestId,
                errorMessage = error ?: "empty response",
                nBatches = 1,
                batchId = 0,
                policeAlerts = emptyList(),
                totalAlerts = 0
            )
        }
        val alerts = response["alerts"] as? JsonArray ?: JsonArray(emptyList())
        val nBatches = (response.int("n_batches") ?: 1).coerceAtLeast(1)
        val batchId = (response.int("batch_id") ?: 0).coerceIn(0, nBatches - 1)
        return SabreFetchBatch(
            requestId = requestId,
            errorMessage = null,
            nBatches = nBatches,
            batchId = batchId,
            policeAlerts = alerts.mapNotNull { runCatching { parsePoliceAlert(it as? JsonObject) }.getOrNull() },
            totalAlerts = alerts.size
        )
    }

    /** SABRE police types all start with POLICE (POLICE_VISIBLE, POLICE_HIDING, POLICE_WITH_MOBILE_CAMERA...). */
    fun isPoliceType(type: String?): Boolean = type?.uppercase(Locale.US)?.startsWith("POLICE") == true

    private fun parsePoliceAlert(obj: JsonObject?): RawCrowdAlert? {
        if (obj == null) return null
        val type = obj.string("type")
        if (!isPoliceType(type)) return null
        val lat = obj.double("lat") ?: return null
        val lon = obj.double("lon") ?: return null
        if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        val reportTs = obj.long("report_ts") ?: 0L
        val source = obj.string("alert_source")?.takeIf { it.isNotBlank() } ?: "sabre"
        val alertId = obj.string("alert_id")?.takeIf { it.isNotBlank() }
            ?: String.format(Locale.US, "%.5f_%.5f_%d", lat, lon, reportTs)
        val confirmations = obj.int("n_confirmations") ?: 0
        return RawCrowdAlert(
            uuid = "$source:$alertId",
            latitude = lat,
            longitude = lon,
            subtype = type?.uppercase(Locale.US),
            street = obj.string("street_name")?.takeIf { it.isNotBlank() },
            pubMillis = unixTimestampToMillis(reportTs),
            // confirm_ts is nullable; 0 (or a negative placeholder) is "never confirmed", not a confirmation.
            confirmed = (obj.long("confirm_ts") ?: 0L) > 0L || confirmations > 0,
            headingDegrees = parseHeading(obj.double("heading_deg"))
        )
    }

    /**
     * SABRE `heading_deg`: the reported direction of travel, compass degrees. [HEADING_UNKNOWN]
     * (-720), NaN and anything outside -360..360 mean "no direction"; valid values are normalized
     * to [0, 360).
     */
    fun parseHeading(raw: Double?): Double? {
        if (raw == null || raw.isNaN() || raw.isInfinite()) return null
        if (raw == HEADING_UNKNOWN || raw < -360.0 || raw > 360.0) return null
        val normalized = ((raw % 360.0) + 360.0) % 360.0
        return if (normalized >= 360.0) 0.0 else normalized
    }

    /**
     * SABRE `report_ts` is "a UNIX timestamp" without a unit. SABRE Plus sends seconds; a value
     * this large can only be milliseconds (1e11 s is the year 5138, 1e11 ms is 1973), and
     * multiplying it by 1000 again would overflow into a nonsense date.
     */
    fun unixTimestampToMillis(ts: Long): Long = when {
        ts <= 0L -> 0L
        ts >= MILLIS_THRESHOLD -> ts
        else -> ts * 1000L
    }

    private const val MILLIS_THRESHOLD = 100_000_000_000L

    private fun parseObject(data: String?): JsonObject? {
        if (data.isNullOrBlank()) return null
        return runCatching { json.parseToJsonElement(data) }.getOrNull() as? JsonObject
    }

    private fun JsonObject.primitive(key: String): JsonPrimitive? {
        val e = this[key] ?: return null
        if (e is JsonNull) return null
        return e as? JsonPrimitive
    }

    private fun JsonObject.string(key: String): String? = primitive(key)?.contentOrNull

    private fun JsonObject.nonBlankString(key: String): String? = string(key)?.takeIf { it.isNotBlank() }

    private fun JsonObject.double(key: String): Double? = primitive(key)?.doubleOrNull

    /** Integers may arrive as 2, "2" or 2.0 (the spec's examples quote some numbers as strings). */
    private fun JsonObject.int(key: String): Int? = primitive(key)?.let { p ->
        p.intOrNull ?: p.doubleOrNull
            ?.takeIf { it.isFinite() && it >= Int.MIN_VALUE.toDouble() && it <= Int.MAX_VALUE.toDouble() }
            ?.toInt()
    }

    private fun JsonObject.long(key: String): Long? = primitive(key)?.let { p ->
        p.longOrNull ?: p.doubleOrNull
            ?.takeIf { it.isFinite() && it >= Long.MIN_VALUE.toDouble() && it <= Long.MAX_VALUE.toDouble() }
            ?.toLong()
    }
}
