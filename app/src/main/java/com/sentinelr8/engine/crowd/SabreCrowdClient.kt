package com.sentinelr8.engine.crowd

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.DetectedThreat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** An installed SABRE plugin's broadcast receiver. */
data class SabrePluginEndpoint(val packageName: String, val receiverClass: String)

/** The Android side of SABRE, injectable so the client is testable on the JVM. */
interface SabreTransport {
    /** Installed SABRE plugins, preferred first. */
    fun discoverPlugins(): List<SabrePluginEndpoint>

    /** Explicit broadcast to the plugin's receiver; false if Android refused it. */
    fun sendToPlugin(endpoint: SabrePluginEndpoint, action: String, data: String?): Boolean

    /** SABRE v1.1 alternative startup: bring the plugin to the foreground so its service may start. */
    fun launchAlternativeStartup(packageName: String, activityClass: String): Boolean
}

data class CrowdPollResult(
    val alerts: List<DetectedThreat>,
    val status: String,
    val state: CrowdLinkState,
    /** Police reports the plugin sent this poll, before the radius filter (-1 when no answer). */
    val policeReceived: Int = -1,
    /** All alerts the plugin sent this poll, any type (-1 when no answer). */
    val totalReceived: Int = -1
) {
    val isError: Boolean get() = state == CrowdLinkState.ERROR || state == CrowdLinkState.NO_PLUGIN
}

/**
 * SABRE v1.2 host: discovers an installed SABRE plugin, handshakes with it, and fetches crowd
 * reports around the car over broadcast intents. Police reports become [DetectedThreat]s through
 * [CrowdAlertProjector]; everything else the plugin sends (hazards, accidents) is ignored.
 *
 * Sentinel R8 never contacts a crowd service itself. Which service the plugin uses, and on what
 * terms, is the plugin's business.
 *
 * [poll] is called from one coroutine; [onBroadcast] may be called from any thread.
 */
class SabreCrowdClient(
    private val transport: SabreTransport,
    private val hostPackage: String,
    private val hostName: String = Edition.APP_NAME,
    /** Shown instead of the plugin's own name (which can name other companies); null = its own name. */
    private val pluginLabel: String? = null,
    /** A per-run random prefix, so nothing else can guess (and spoof) the reply actions. */
    responseActionPrefix: String = "$hostPackage.sabre.${UUID.randomUUID().toString().take(8)}",
    private val handshakeTimeoutMs: Long = HANDSHAKE_TIMEOUT_MS,
    private val fetchTimeoutMs: Long = FETCH_TIMEOUT_MS,
    private val requestIdFactory: () -> String = { UUID.randomUUID().toString() },
    private val log: (String) -> Unit = {},
    /**
     * Whether Sentinel's own UI is on screen. The plugin's alternative startup opens an activity;
     * from the background it would pop over the driver's navigation app, so it waits until the
     * user opens Sentinel (see [onHostForeground]).
     */
    private val isHostInForeground: () -> Boolean = { true }
) {
    val discoveryResponseAction = "$responseActionPrefix.DISCOVERY_RESPONSE"
    val fetchResponseAction = "$responseActionPrefix.FETCH_RESPONSE"

    /** Actions the Android receiver must listen for and pass to [onBroadcast]. */
    val responseActions: List<String> get() = listOf(discoveryResponseAction, fetchResponseAction)

    private val lock = Any()
    private var endpoint: SabrePluginEndpoint? = null
    private var plugin: SabrePluginInfo? = null
    private var pendingHandshake: CompletableDeferred<SabrePluginInfo>? = null
    private var pendingFetch: FetchCollector? = null

    /** Written by [poll] and by [shutdown], which the service may call from another thread. */
    @Volatile private var consecutiveFetchFailures = 0
    @Volatile private var lastAltStartupMs = Long.MIN_VALUE / 2
    /** An alternative startup that is waiting for Sentinel to come to the foreground. */
    @Volatile private var deferredStartup: Pair<String, String>? = null

    /** True while the plugin needs a restart that waits for the user to open Sentinel. */
    val startupPending: Boolean get() = deferredStartup != null
    private class RawCache(val raw: List<RawCrowdAlert>, val atMs: Long)

    /** Last police reports the plugin sent; read by [reproject] from another thread. */
    @Volatile private var cache = RawCache(emptyList(), 0L)

    val connectedPlugin: SabrePluginInfo? get() = synchronized(lock) { plugin }

    suspend fun poll(
        latitude: Double,
        longitude: Double,
        vehicleHeadingDegrees: Float,
        radiusMiles: Double,
        headingValid: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        currentRoadName: String? = null,
        sameRoadOnly: Boolean = true,
        speedMph: Float = 0f,
        lastHeadingDegrees: Float? = null,
        parkedQuietRadiusM: Double? = null
    ): CrowdPollResult {
        fun project(raw: List<RawCrowdAlert>) = CrowdAlertProjector.project(
            raw, latitude, longitude, vehicleHeadingDegrees, headingValid, radiusMiles, nowMs,
            currentRoadName = currentRoadName,
            sameRoadOnly = sameRoadOnly,
            speedMph = speedMph,
            lastHeadingDegrees = lastHeadingDegrees,
            parkedQuietRadiusM = parkedQuietRadiusM
        )

        fun cached(status: String, state: CrowdLinkState): CrowdPollResult {
            val c = cache
            val ageMs = nowMs - c.atMs
            if (!isCacheUsable(c, nowMs)) {
                return CrowdPollResult(emptyList(), status, state)
            }
            return CrowdPollResult(project(c.raw), "$status · cached ${(ageMs / 1000L).coerceAtLeast(0L)}s", state)
        }

        val info = synchronized(lock) { plugin } ?: when (val hs = handshake()) {
            is HandshakeOutcome.Connected -> hs.info
            is HandshakeOutcome.NoPlugin -> {
                cache = RawCache(emptyList(), 0L)
                return CrowdPollResult(emptyList(), if (pluginLabel == null) "No SABRE plugin installed" else "None installed", CrowdLinkState.NO_PLUGIN)
            }
            is HandshakeOutcome.NoAnswer -> return cached(
                "No answer from ${pluginLabel ?: hs.packageName} · allow ${Edition.APP_NAME} in the plugin",
                CrowdLinkState.AWAITING_APPROVAL
            )
        }
        val target = synchronized(lock) { endpoint } ?: return cached("Plugin lost", CrowdLinkState.ERROR)

        val requestId = requestIdFactory()
        val collector = FetchCollector(requestId)
        synchronized(lock) { pendingFetch = collector }
        val request = SabreProtocol.fetchRequest(
            requestId = requestId,
            latitude = latitude,
            longitude = longitude,
            radiusMeters = radiusMiles.coerceIn(CrowdAlertProjector.MIN_RADIUS_MILES, CrowdAlertProjector.MAX_RADIUS_MILES) *
                CrowdAlertProjector.METERS_PER_MILE,
            responseAction = fetchResponseAction,
            hostPackage = hostPackage,
            hostName = hostName
        )
        val sent = transport.sendToPlugin(target, info.requestAction, request)
        val completed = if (sent) withTimeoutOrNull(fetchTimeoutMs) { collector.done.await() } else null
        synchronized(lock) { if (pendingFetch === collector) pendingFetch = null }
        val label = pluginLabel ?: shortName(info.name)

        if (completed == null) {
            val partial = collector.snapshot()
            // Some batches arrived (an error batch would have completed the fetch): the plugin is
            // alive and answering, so this is not a failure that warrants restarting it or
            // re-handshaking; only some batches went missing.
            if (partial.isNotEmpty() && partial.all { it.errorMessage == null }) {
                log("fetch $requestId: partial answer (${partial.size} of ${partial.first().nBatches} batch(es))")
                onPluginAnswered()
                return accept(partial, label, nowMs, ::project, partialNote = " · partial")
            }
            consecutiveFetchFailures++
            log("fetch $requestId: no answer, failures=$consecutiveFetchFailures")
            maybeAlternativeStartup(info, nowMs)
            if (consecutiveFetchFailures >= REHANDSHAKE_AFTER_FAILURES) forgetPlugin()
            val hint = if (startupPending) " · open ${Edition.SHORT_NAME} to restart it" else ""
            return cached("No answer from $label$hint", CrowdLinkState.ERROR)
        }

        val error = completed.firstNotNullOfOrNull { it.errorMessage }
        if (error != null) {
            consecutiveFetchFailures++
            log("fetch $requestId: plugin error: $error")
            return cached("$label error: ${error.take(MAX_ERROR_CHARS)}", CrowdLinkState.ERROR)
        }
        onPluginAnswered()
        return accept(completed, label, nowMs, ::project, partialNote = "")
    }

    private fun accept(
        batches: List<SabreFetchBatch>,
        label: String,
        nowMs: Long,
        project: (List<RawCrowdAlert>) -> List<DetectedThreat>,
        partialNote: String
    ): CrowdPollResult {
        val raw = batches.flatMap { it.policeAlerts }.distinctBy { it.uuid }
        val total = batches.sumOf { it.totalAlerts }
        cache = RawCache(raw, nowMs)
        val alerts = project(raw)
        log("fetch ok: $total alert(s) from plugin, ${raw.size} police, ${alerts.size} within radius")
        val status = if (alerts.isEmpty()) "$label · Live · Clear$partialNote" else "$label · Live · ${alerts.size} Police$partialNote"
        return CrowdPollResult(alerts, status, CrowdLinkState.OK, policeReceived = raw.size, totalReceived = total)
    }

    private sealed interface HandshakeOutcome {
        data class Connected(val info: SabrePluginInfo) : HandshakeOutcome
        data object NoPlugin : HandshakeOutcome
        data class NoAnswer(val packageName: String) : HandshakeOutcome
    }

    private suspend fun handshake(): HandshakeOutcome {
        val candidate = runCatching { transport.discoverPlugins() }.getOrDefault(emptyList()).firstOrNull()
            ?: return HandshakeOutcome.NoPlugin
        val deferred = CompletableDeferred<SabrePluginInfo>()
        synchronized(lock) {
            endpoint = candidate
            pendingHandshake = deferred
        }
        val request = SabreProtocol.handshakeRequest(discoveryResponseAction, hostPackage, hostName)
        val sent = transport.sendToPlugin(candidate, SabreProtocol.ACTION_HANDSHAKE, request)
        log("handshake -> ${candidate.packageName} (sent=$sent)")
        val info = if (sent) withTimeoutOrNull(handshakeTimeoutMs) { deferred.await() } else null
        synchronized(lock) {
            if (pendingHandshake === deferred) pendingHandshake = null
            if (info != null) {
                plugin = info
                consecutiveFetchFailures = 0
            }
        }
        if (info == null) {
            log("handshake: no answer from ${candidate.packageName}")
            return HandshakeOutcome.NoAnswer(candidate.packageName)
        }
        log("handshake ok: ${info.name} ${info.version.orEmpty()} request_action=${info.requestAction}")
        return HandshakeOutcome.Connected(info)
    }

    /** Called by the Android receiver for every broadcast on one of [responseActions]. */
    fun onBroadcast(action: String?, data: String?) {
        when (action) {
            discoveryResponseAction -> {
                val deferred: CompletableDeferred<SabrePluginInfo>
                val pkg: String
                synchronized(lock) {
                    deferred = pendingHandshake ?: return
                    pkg = endpoint?.packageName ?: return
                }
                // Pinned to the package the handshake went to, whatever the reply claims.
                val info = SabreProtocol.parseDiscoveryResponse(pkg, data)
                if (info == null) {
                    log("discovery response unreadable")
                    return
                }
                deferred.complete(info)
            }
            fetchResponseAction -> {
                val batch = SabreProtocol.parseFetchResponse(data) ?: return
                val collector = synchronized(lock) { pendingFetch } ?: return
                if (batch.requestId != collector.requestId) {
                    log("fetch response for stale request ${batch.requestId} ignored")
                    return
                }
                collector.add(batch)
            }
        }
    }

    /** Tells the plugin the session is over (SABRE shutdown_action) and forgets it. */
    fun shutdown() {
        val (target, info) = synchronized(lock) { endpoint to plugin }
        val action = info?.shutdownAction
        if (target != null && action != null) {
            transport.sendToPlugin(target, action, null)
            log("shutdown -> ${target.packageName}")
        }
        forgetPlugin()
        // A plugin restart deferred until Sentinel is opened must not fire after the session ended
        // (e.g. crowd alerts were switched off): it would open the plugin's activity for nothing.
        deferredStartup = null
        cache = RawCache(emptyList(), 0L)
    }

    /**
     * Re-projects the last fetched reports from the car's current position, road and heading
     * without asking the plugin (polls are 30 s apart; at highway speed the car moves ~900 m and
     * "ahead / on my road" changes in between). Empty when nothing fresh is cached.
     */
    fun reproject(
        latitude: Double,
        longitude: Double,
        vehicleHeadingDegrees: Float,
        headingValid: Boolean,
        radiusMiles: Double,
        currentRoadName: String?,
        sameRoadOnly: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        speedMph: Float = 0f,
        lastHeadingDegrees: Float? = null,
        parkedQuietRadiusM: Double? = null
    ): List<DetectedThreat> {
        val c = cache
        if (!isCacheUsable(c, nowMs)) return emptyList()
        return CrowdAlertProjector.project(
            c.raw, latitude, longitude, vehicleHeadingDegrees, headingValid, radiusMiles, nowMs,
            currentRoadName = currentRoadName,
            sameRoadOnly = sameRoadOnly,
            speedMph = speedMph,
            lastHeadingDegrees = lastHeadingDegrees,
            parkedQuietRadiusM = parkedQuietRadiusM
        )
    }

    /**
     * Non-empty and at most [MAX_CACHE_AGE_MS] old. An age far below zero means the wall clock
     * jumped back (network time sync); without this check the reports would count as fresh until
     * the clock caught up again. A few seconds of negative age is normal: [reproject] may read a
     * cache written by a poll that started after its tick's timestamp.
     */
    private fun isCacheUsable(c: RawCache, nowMs: Long): Boolean {
        if (c.raw.isEmpty()) return false
        val ageMs = nowMs - c.atMs
        return ageMs in -CLOCK_SKEW_TOLERANCE_MS..MAX_CACHE_AGE_MS
    }

    /** The plugin answered a fetch: it is healthy, so no restart is owed. */
    private fun onPluginAnswered() {
        consecutiveFetchFailures = 0
        if (deferredStartup != null) log("deferred alternative startup dropped: the plugin answers again")
        deferredStartup = null
    }

    private fun forgetPlugin() {
        synchronized(lock) {
            plugin = null
            pendingHandshake = null
            pendingFetch = null
        }
        consecutiveFetchFailures = 0
    }

    private fun maybeAlternativeStartup(info: SabrePluginInfo, nowMs: Long) {
        val activity = info.alternativeStartupActivity ?: return
        if (consecutiveFetchFailures < ALT_STARTUP_AFTER_FAILURES) return
        if (nowMs - lastAltStartupMs < ALT_STARTUP_MIN_INTERVAL_MS) return
        if (!isHostInForeground()) {
            if (deferredStartup == null) log("alternative startup $activity deferred: ${Edition.SHORT_NAME} is in the background")
            deferredStartup = info.packageName to activity
            return
        }
        lastAltStartupMs = nowMs
        deferredStartup = null
        val launched = runCatching { transport.launchAlternativeStartup(info.packageName, activity) }.getOrDefault(false)
        log("alternative startup $activity launched=$launched")
    }

    /** Sentinel's UI came to the foreground: run a deferred alternative startup now. */
    fun onHostForeground(nowMs: Long = System.currentTimeMillis()) {
        val (pkg, activity) = deferredStartup ?: return
        deferredStartup = null
        lastAltStartupMs = nowMs
        val launched = runCatching { transport.launchAlternativeStartup(pkg, activity) }.getOrDefault(false)
        log("deferred alternative startup $activity launched=$launched")
    }

    /** Collects the batches of one fetch; completes when every batch id has arrived. */
    private class FetchCollector(val requestId: String) {
        val done = CompletableDeferred<List<SabreFetchBatch>>()
        private val batches = LinkedHashMap<Int, SabreFetchBatch>()

        @Synchronized
        fun add(batch: SabreFetchBatch) {
            batches[batch.batchId] = batch
            if (batch.errorMessage != null || batches.size >= batch.nBatches) {
                done.complete(batches.values.toList())
            }
        }

        @Synchronized
        fun snapshot(): List<SabreFetchBatch> = batches.values.toList()
    }

    companion object {
        const val HANDSHAKE_TIMEOUT_MS = 4_000L
        const val FETCH_TIMEOUT_MS = 15_000L
        /** Cached reports older than this are dropped rather than shown with stale positions. */
        const val MAX_CACHE_AGE_MS = 150_000L
        const val ALT_STARTUP_AFTER_FAILURES = 2
        const val ALT_STARTUP_MIN_INTERVAL_MS = 10 * 60_000L
        const val REHANDSHAKE_AFTER_FAILURES = 3
        /** Negative cache age tolerated before a backwards clock jump invalidates the cache. */
        const val CLOCK_SKEW_TOLERANCE_MS = 60_000L
        /** Plugin error text is shown in the HUD status: keep a misbehaving plugin from flooding it. */
        const val MAX_ERROR_CHARS = 120

        /** "SABRE Plus (CHP, Waze, Caltrans)" -> "SABRE Plus". */
        fun shortName(name: String): String = name.substringBefore(" (").trim().ifEmpty { name }.take(24)
    }
}
