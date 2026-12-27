package com.sentinelr8.service

import com.sentinelr8.Edition
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.BatteryManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.sentinelr8.MainActivity
import com.sentinelr8.data.LockoutSuggestion
import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.model.ScanCounters
import com.sentinelr8.domain.signatures.CivilianSsidFilter
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.domain.signatures.SignatureMatcher
import com.sentinelr8.engine.diagnostics.CaptureContext
import com.sentinelr8.engine.diagnostics.DriveLogFormat
import com.sentinelr8.engine.diagnostics.DriveLogThrottle
import com.sentinelr8.engine.diagnostics.DriveLogWriter
import com.sentinelr8.engine.diagnostics.RawBleRecord
import com.sentinelr8.engine.diagnostics.RawRfCaptureFormatter
import com.sentinelr8.engine.diagnostics.RawRfRecord
import com.sentinelr8.engine.diagnostics.RawRfRecorder
import com.sentinelr8.engine.diagnostics.SessionMinuteMeter
import com.sentinelr8.data.db.SessionStatEntity
import com.sentinelr8.engine.diagnostics.RawWifiRecord
import com.sentinelr8.engine.aircraft.AdsbAircraftClient
import com.sentinelr8.engine.auto.CarBluetoothRules
import com.sentinelr8.engine.auto.ParkedTimer
import com.sentinelr8.engine.readiness.ReadinessAnnouncer
import com.sentinelr8.engine.readiness.ReadinessCheck
import com.sentinelr8.engine.readiness.StatusSpeech
import com.sentinelr8.engine.power.PowerAnnouncer
import com.sentinelr8.FirstRun
import com.sentinelr8.engine.auto.IdleTimer
import com.sentinelr8.engine.power.ScanSessionWatch
import com.sentinelr8.engine.intelligence.AlertInsights
import com.sentinelr8.engine.intelligence.AreaActivityMonitor
import com.sentinelr8.engine.intelligence.CarriedDevices
import com.sentinelr8.engine.power.PowerGovernor
import com.sentinelr8.engine.power.PowerInputs
import com.sentinelr8.engine.power.PowerLevel
import com.sentinelr8.engine.power.PowerPlan
import com.sentinelr8.engine.power.PowerState
import com.sentinelr8.engine.aircraft.AircraftProjector
import com.sentinelr8.engine.aircraft.PoliceAircraftCatalog
import com.sentinelr8.engine.aircraft.PoliceAircraftCatalogLoader
import com.sentinelr8.engine.audio.SentinelAudioEngine
import com.sentinelr8.engine.crowd.AndroidSabreTransport
import com.sentinelr8.engine.crowd.SabreCrowdClient
import com.sentinelr8.engine.intelligence.BssidFamily
import com.sentinelr8.engine.intelligence.FusionSnapshot
import com.sentinelr8.engine.cameras.CameraMap
import com.sentinelr8.engine.cameras.CameraMapStore
import com.sentinelr8.engine.cameras.CameraMapUpdater
import com.sentinelr8.engine.intelligence.KnownSite
import com.sentinelr8.engine.intelligence.KnownSiteIndex
import com.sentinelr8.engine.intelligence.FixedRouterLearner
import com.sentinelr8.engine.intelligence.FixedRouterSpot
import com.sentinelr8.engine.intelligence.ObservationOutcome
import com.sentinelr8.engine.intelligence.PatrolCarPrivacy
import com.sentinelr8.engine.intelligence.SightingAccumulator
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import com.sentinelr8.engine.location.CurrentRoadResolver
import com.sentinelr8.engine.location.GeoMath
import com.sentinelr8.engine.location.GpsFreshness
import com.sentinelr8.engine.location.LocationHistory
import com.sentinelr8.engine.location.LocationTracker
import com.sentinelr8.engine.location.LocationUpdate
import com.sentinelr8.engine.location.RoadLookupPolicy
import com.sentinelr8.engine.r8.R8LockoutKey
import com.sentinelr8.engine.r8.R8MutePolicy
import com.sentinelr8.engine.r8.R8MuteSender
import com.sentinelr8.engine.r8.R8MuteTarget
import com.sentinelr8.engine.r8.R8MuteTrigger
import com.sentinelr8.engine.r8.UnidenR8BleClient
import com.sentinelr8.engine.scanner.BleThreatScanner
import com.sentinelr8.engine.scanner.WifiRttRangingEngine
import com.sentinelr8.engine.scanner.WifiThreatScanner
import com.sentinelr8.ui.overlay.FloatingMiniHudController
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

enum class LockoutResult { SAVED, PENDING_GPS, REMOVED }

/**
 * Last line of defence for the long-lived scopes: without a handler an exception escaping any
 * launched coroutine goes to the thread's uncaught-exception handler and kills the whole process
 * (scanning, audio and the foreground service) in the middle of a drive.
 */
internal fun loggingExceptionHandler(tag: String): CoroutineExceptionHandler =
    CoroutineExceptionHandler { _, t ->
        if (t is Exception) {
            Log.e(tag, "Uncaught coroutine failure", t)
        } else {
            // An Error (OutOfMemoryError, StackOverflowError...) leaves the process in an unknown
            // state. Logging it would let a dead loop sit behind an "Armed" HUD for the rest of the
            // drive; crashing lets START_STICKY bring scanning back up cleanly.
            val thread = Thread.currentThread()
            thread.uncaughtExceptionHandler?.uncaughtException(thread, t)
                ?: Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(thread, t)
                ?: throw t
        }
    }

/**
 * Crowd alerts that could not be re-projected (no usable GPS) keep their last projection only until
 * the SABRE report retention runs out. Each projection stamps [DetectedThreat.lastSeenMs] with its
 * own time, so an alert older than [SabreCrowdClient.MAX_CACHE_AGE_MS] has not been placed against
 * a real position for that long and is dropped. A few seconds in the future is normal (a poll may
 * stamp after the tick's clock read); far in the future means the clock moved back: stale.
 */
internal fun expireUnprojectedCrowdAlerts(alerts: List<DetectedThreat>, nowMs: Long): List<DetectedThreat> =
    alerts.filter { val age = nowMs - it.lastSeenMs; age in -60_000L..SabreCrowdClient.MAX_CACHE_AGE_MS }

/**
 * Aircraft alerts kept while GPS is unusable: [DetectedThreat.lastSeenMs] is the ADS-B position
 * time, so one older than the projector's own cache TTL is no longer a current position.
 */
internal fun expireUnprojectedAircraftAlerts(alerts: List<DetectedThreat>, nowMs: Long): List<DetectedThreat> =
    alerts.filter { val age = nowMs - it.lastSeenMs; age in -60_000L..AircraftProjector.DEFAULT_CACHE_TTL_MS }

/**
 * Runs one iteration of a long-lived loop or collector. A failure is logged and the loop carries
 * on with the next packet / tick / poll instead of ending for the rest of the drive (a dead tick
 * loop freezes the HUD and audio; a dead ingest loop silently stops every RF alert).
 * Cancellation is never swallowed.
 */
internal inline fun runGuarded(tag: String, what: String, block: () -> Unit): Boolean =
    try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        GuardedFailureLog.report(tag, what, e)
        false
    }

/**
 * Rate limit for [runGuarded]: a failure that repeats on every BLE packet would otherwise write
 * hundreds of stack traces a second for the whole drive. The first failure of each kind is logged
 * in full, then at most one line per [INTERVAL_MS] with the number suppressed in between.
 */
internal object GuardedFailureLog {
    const val INTERVAL_MS = 10_000L
    private class State(var lastLoggedMs: Long, var suppressed: Int)
    private val states = HashMap<String, State>()

    /** Returns true when this failure was written to the log. */
    fun report(tag: String, what: String, e: Exception, nowMs: Long = android.os.SystemClock.elapsedRealtime()): Boolean {
        val suppressedBefore: Int
        synchronized(states) {
            val st = states[what]
            if (st != null && nowMs - st.lastLoggedMs < INTERVAL_MS) {
                st.suppressed++
                return false
            }
            suppressedBefore = st?.suppressed ?: 0
            states[what] = State(nowMs, 0)
        }
        if (suppressedBefore == 0) Log.e(tag, "$what failed", e)
        else Log.e(tag, "$what failed ($suppressedBefore more since the last report): $e")
        return true
    }

    internal fun resetForTest() = synchronized(states) { states.clear() }
}

/**
 * App-wide controller. Bound to the repository at process start ([bind]) so settings, rules and
 * lockouts are correct before the service ever runs; the repository is the single source of truth.
 */
object SentinelServiceController {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + loggingExceptionHandler(TAG))

    private val _hudState = MutableStateFlow(SentinelHudState())
    val hudState: StateFlow<SentinelHudState> = _hudState.asStateFlow()

    private val _rules = MutableStateFlow(Edition.builtInRules)
    val rules: StateFlow<List<SignatureRule>> = _rules.asStateFlow()

    /** "Police activity nearby": what an edition that does not track carried devices says instead. */
    internal val areaActivity = AreaActivityMonitor()

    internal val fusionEngine = ThreatFusionEngine(
        areaOnly = if (Edition.TRACKS_CARRIED_DEVICES) null else { obs, match -> CarriedDevices.mayBeCarried(obs, match.rule) },
        onAreaSignal = ::onAreaSignal
    )

    private fun onAreaSignal(timestampMs: Long, confidence: ConfidenceLevel) {
        val now = System.currentTimeMillis()
        val state = _hudState.value
        val started = areaActivity.onSignal(
            signalMs = timestampMs,
            confidence = confidence,
            speedMph = state.speedMph,
            gpsFresh = GpsFreshness.isFresh(state.locationTimestampMs, now),
            lat = state.currentLatitude,
            lng = state.currentLongitude,
            nowMs = now
        )
        if (started) {
            _hudState.update { it.copy(areaActivity = true) }
            activeService?.onAreaNotice(now)
        }
    }

    /** Last ~20 s of every raw BLE packet and Wi-Fi result, for "Capture Nearby Raw RF". */
    internal val rawRecorder = RawRfRecorder()

    @Volatile internal var latestLockouts: List<LockoutEntry> = emptyList()
    @Volatile internal var latestCrowdAlerts: List<DetectedThreat> = emptyList()
    @Volatile internal var latestR8Alerts: List<DetectedThreat> = emptyList()
    /** ADS-B police aircraft, re-projected from the car's position on every 1 s tick. */
    @Volatile internal var latestAircraftAlerts: List<DetectedThreat> = emptyList()
    @Volatile internal var latestKnownSites: List<KnownSite> = emptyList()
    /** The public camera map around the car, kept current by the service while that feature is on. */
    @Volatile internal var latestCameraMap: CameraMap? = null
    @Volatile internal var latestFixedRouters: List<FixedRouterSpot> = emptyList()
    @Volatile internal var latestPatrolSpots: List<com.sentinelr8.engine.intelligence.PatrolSpot> = emptyList()
    @Volatile internal var latestR8Hotspots: List<com.sentinelr8.engine.intelligence.R8Hotspot> = emptyList()
    /** The R8's last voltage reading, set by the service from its R8 client. */
    @Volatile internal var r8VoltageReading: Pair<Double, Long>? = null

    /** A voltage read within the last minute, or null. */
    fun latestR8Voltage(nowMs: Long): Double? =
        r8VoltageReading?.takeIf { nowMs - it.second in 0..60_000L }?.first
    @Volatile internal var activeService: SentinelScanService? = null

    private var repository: SentinelRepository? = null
    private val pendingLockouts = mutableListOf<DetectedThreat>()
    private var testAlertCleanupJob: Job? = null

    val latestRules: List<SignatureRule> get() = _rules.value

    fun bind(repo: SentinelRepository) {
        if (repository != null) return
        repository = repo
        _hudState.update { it.copy(settings = repo.currentSettings()) }

        controllerScope.launch {
            repo.observeSettings().collect { settings ->
                _hudState.update { it.copy(settings = settings) }
                activeService?.onSettingsChanged()
            }
        }
        controllerScope.launch {
            repo.observeLockouts().collect { lockouts ->
                latestLockouts = lockouts
                rebuildKnownSites(repo)
                runGuarded(TAG, "HUD refresh after lockout change") { refreshHudFromEngine() }
            }
        }
        // Rebuilds asked for by logged sightings: one at a time, and at most one per interval,
        // however many sightings were logged meanwhile (each rebuild is three table scans).
        controllerScope.launch {
            for (request in knownSiteRequests) {
                rebuildKnownSites(repo)
                runGuarded(TAG, "HUD refresh after known-site rebuild") { refreshHudFromEngine() }
                delay(KNOWN_SITE_REBUILD_MIN_INTERVAL_MS)
            }
        }
        controllerScope.launch {
            repo.observeEffectiveRules().collect { rules ->
                _rules.value = rules
                // Known sites are re-validated against the rules: a disabled or edited rule must not
                // keep projecting sites it logged earlier.
                rebuildKnownSites(repo)
                runGuarded(TAG, "HUD refresh after rule change") { refreshHudFromEngine() }
            }
        }
        refreshKnownSites()
    }

    private val knownSiteRequests = Channel<Unit>(Channel.CONFLATED)
    private val knownSiteMutex = Mutex()

    /** Asks for a known-site rebuild; requests made while one is running or cooling down coalesce. */
    internal fun refreshKnownSites() {
        knownSiteRequests.trySend(Unit)
    }

    /** Serialized, and reads the lockouts when it runs, so a slow rebuild can't overwrite a newer one. */
    private suspend fun rebuildKnownSites(repo: SentinelRepository) = knownSiteMutex.withLock {
        val lockouts = latestLockouts
        runCatching {
            val sightings = repo.getKnownFixedSightings()
            latestKnownSites = KnownSiteIndex.build(sightings, lockouts, _rules.value)
        }.onFailure {
            Log.w(TAG, "Failed to rebuild KnownSiteIndex", it)
        }
        runCatching {
            val evidence = repo.getLearnerSightings()
            latestFixedRouters = FixedRouterLearner.learn(evidence)
            latestPatrolSpots = com.sentinelr8.engine.intelligence.PatrolSpotLearner.learn(evidence, latestFixedRouters)
        }.onFailure {
            Log.w(TAG, "Failed to learn fixed routers", it)
        }
        runCatching {
            latestR8Hotspots = if (_hudState.value.settings.r8HotspotMemoryEnabled) {
                val now = System.currentTimeMillis()
                com.sentinelr8.engine.intelligence.R8HotspotIndex.learn(
                    repo.r8Encounters(now - com.sentinelr8.data.db.R8AlertDao.RETENTION_MS)
                ).map { h ->
                    // Passes are known only for drives the trip recorder saw; fewer than the alerts means it was off.
                    val passes = com.sentinelr8.engine.intelligence.R8HotspotIndex.passes(
                        h, repo.trackPointsNear(h.latitude, h.longitude, com.sentinelr8.engine.intelligence.R8HotspotIndex.PASS_RADIUS_M)
                    )
                    h.copy(passes = passes.takeIf { it >= h.occasions })
                }
            } else {
                emptyList()
            }
        }.onFailure {
            Log.w(TAG, "Failed to learn R8 hotspots", it)
        }
        runCatching {
            val count = repo.suggestLockouts(lockouts, _hudState.value.settings.lockoutRadiusMeters).size
            if (_hudState.value.lockoutSuggestionCount != count) {
                _hudState.update { it.copy(lockoutSuggestionCount = count) }
            }
        }.onFailure {
            Log.w(TAG, "Failed to count lockout suggestions", it)
        }
    }

    fun startScanning(context: Context, automatic: Boolean = false) {
        // Nothing is scanned or sent before the driver has been through the first-run screens.
        if (!FirstRun.isComplete(context)) return
        val intent = Intent(context, SentinelScanService::class.java).apply {
            action = SentinelScanService.ACTION_START
            if (automatic) putExtra(SentinelScanService.EXTRA_AUTOMATIC, true)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    /**
     * Last known state of the car's Bluetooth link (the device picked in Setup), from
     * [CarBluetoothReceiver]. False after a process restart until the next connect event.
     */
    @Volatile var carConnected: Boolean = false
        private set

    /** The car's Bluetooth device connected or disconnected (only called with a car automation on). */
    fun onCarBluetooth(context: Context, connected: Boolean) {
        carConnected = connected
        val service = activeService
        if (!connected) {
            service?.onCarDisconnected()
            return
        }
        service?.onCarConnected()
        val state = _hudState.value
        if (!state.settings.autoStartOnCarConnect || state.isScanning) return
        if (!Edition.STARTS_IN_BACKGROUND) {
            AutoScanNotifier.postTapToStart(context, "Ready when you are.")
            return
        }
        val fine = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!fine) {
            AutoScanNotifier.postTapToStart(context, "${Edition.APP_NAME} needs precise location before it can start by itself.")
            return
        }
        try {
            Log.i(TAG, "Car Bluetooth connected: starting scan")
            startScanning(context, automatic = true)
        } catch (t: Throwable) {
            // Android 12+ may refuse a foreground-service start from the background; the driver
            // can always start it with one tap (opening the app is allowed to).
            Log.w(TAG, "Auto start refused", t)
            AutoScanNotifier.postTapToStart(context, "Android did not let ${Edition.APP_NAME} start in the background.")
        }
    }

    fun stopScanning(context: Context) {
        if (activeService == null) {
            _hudState.update { it.copy(isScanning = false) }
            return
        }
        val intent = Intent(context, SentinelScanService::class.java).apply {
            action = SentinelScanService.ACTION_STOP
        }
        try {
            context.startService(intent)
        } catch (_: Throwable) {
            context.stopService(Intent(context, SentinelScanService::class.java))
        }
    }

    /** "What is it?": reads out everything about [threatId], or the top alert when null. */
    fun speakWhatIsIt(threatId: String? = null) {
        activeService?.speakWhatIsIt(threatId)
    }

    fun toggleMasterMute() {
        val target = !_hudState.value.settings.masterMuted
        updateSettings { it.copy(masterMuted = target) }
        // One-way: switching Master Mute ON may mute the R8's current alert; switching it off sends nothing.
        if (target && _hudState.value.settings.r8MuteWithMasterMute) {
            // Ask for the alert the R8 itself is sounding (its priority slot), not Sentinel's top
            // ranked one: the mute policy refuses any other, so with two R8 alerts up the first in
            // Sentinel's list would usually be skipped and Master Mute would not reach the R8.
            val live = _hudState.value.activeThreats.filter { isLiveR8Alert(it) }
            val targets = live.map {
                R8MuteTarget(it.macOrId.substringAfter("R8:", "").uppercase(Locale.US), it.r8FrequencyGhz)
            }
            val pick = R8MutePolicy.priorityTargetIndex(targets, activeService?.latestR8Frame())
            live.getOrNull(pick)?.let { requestR8HardwareMute(it, R8MuteTrigger.MASTER_MUTE) }
        }
    }

    /**
     * Asks the R8 to mute [threat] (a live R8 alert only, never a Test Alert). Does nothing unless
     * "Send Mute to R8" is on; [R8MutePolicy] then decides whether anything is actually sent.
     * There is no unmute counterpart.
     */
    internal fun requestR8HardwareMute(threat: DetectedThreat, trigger: R8MuteTrigger) {
        if (!_hudState.value.settings.r8HardwareMuteEnabled) return
        if (!isLiveR8Alert(threat)) return
        val band = threat.macOrId.substringAfter("R8:", missingDelimiterValue = "").uppercase(Locale.US)
        if (band.isEmpty()) return
        activeService?.requestR8Mute(R8MuteTarget(band, threat.r8FrequencyGhz), trigger)
    }

    /** Parsed from a real R8 frame (the Test Alert demo's R8 entry has a "TEST:" id). */
    private fun isLiveR8Alert(threat: DetectedThreat): Boolean =
        threat.source == SignalSource.UNIDEN_R8 && threat.id.startsWith(R8_LIVE_ID_PREFIX)

    /** The live R8 alert behind a HUD / mini-HUD mute tap, if that is what was tapped. */
    private fun liveR8Alert(muteKey: String): DetectedThreat? =
        _hudState.value.activeThreats.firstOrNull {
            isLiveR8Alert(it) && ThreatFusionEngine.muteKey(it).equals(muteKey, ignoreCase = true)
        }

    /**
     * Tells the audio engine the driver dismissed these threats, so none of them is announced as
     * "signal lost" a few seconds after being muted, locked out or marked not police.
     */
    private fun forgetAudioEncounters(match: (DetectedThreat) -> Boolean) {
        val service = activeService ?: return
        val state = _hudState.value
        (state.activeThreats + state.crowdAlerts + state.aircraftAlerts)
            .filter(match)
            .forEach { service.forgetAudioEncounter(it.id) }
    }

    private val _scanCounters = MutableStateFlow(ScanCounters())
    val scanCounters: StateFlow<ScanCounters> = _scanCounters.asStateFlow()

    internal fun updateScanCounters(counters: ScanCounters) {
        _scanCounters.value = counters
    }

    private val _appInForeground = MutableStateFlow(false)
    /** True while MainActivity is visible; the floating mini-HUD hides itself then. */
    val appInForeground: StateFlow<Boolean> = _appInForeground.asStateFlow()

    fun setAppInForeground(visible: Boolean) {
        _appInForeground.value = visible
    }

    /**
     * Mutes one threat for the engine's temporary mute window (HUD card or floating mini-HUD).
     * A police aircraft is muted for as long as it stays around instead.
     * [muteKey] is [ThreatFusionEngine.muteKey]: the radio's id, or band plus frequency for an R8 alert.
     */
    fun muteThreatTemporarily(muteKey: String) {
        val r8 = liveR8Alert(muteKey)
        val aircraft = _hudState.value.aircraftAlerts.any { ThreatFusionEngine.muteKey(it).equals(muteKey, ignoreCase = true) }
        if (aircraft) fusionEngine.muteWhileAround(muteKey) else fusionEngine.muteThreatTemporarily(muteKey)
        forgetAudioEncounters { ThreatFusionEngine.muteKey(it).equals(muteKey, ignoreCase = true) }
        refreshHudFromEngine()
        r8?.let { requestR8HardwareMute(it, R8MuteTrigger.MANUAL_TAP) }
    }

    /**
     * "Not police (bus / fleet)": the router's SSID is added to the user's civilian list, so it
     * never alerts again (removable in Settings), and the current track is dropped.
     */
    fun markSsidNotPolice(threat: DetectedThreat): Boolean {
        if (threat.source != SignalSource.WIFI || threat.category != ThreatCategory.MOBILE_PATROL_ROUTER) return false
        val ssid = threat.observedName?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val key = CivilianSsidFilter.normalizeUserSsid(ssid)
        updateSettings { it.copy(civilianSsids = it.civilianSsids + key) }
        fusionEngine.forgetTrack(threat.id)
        activeService?.forgetAudioEncounter(threat.id)
        refreshHudFromEngine()
        return true
    }

    /**
     * Tap once to mute for 5 minutes; tap again to unmute. For an R8 alert the first tap may also
     * mute it on the R8; the second tap only undoes Sentinel's own mute and never writes to the R8.
     */
    fun toggleThreatMute(muteKey: String) {
        if (fusionEngine.isMuted(muteKey)) {
            fusionEngine.unmuteThreat(muteKey)
            refreshHudFromEngine()
        } else {
            muteThreatTemporarily(muteKey)
        }
    }

    /**
     * Toggles a lockout: removes it when the threat is already locked out here, otherwise saves
     * one at the threat's peak position. Without any GPS fix the lockout is queued and saved at
     * the next fix instead of being stored at 0,0.
     */
    fun lockoutThreat(threat: DetectedThreat): LockoutResult {
        val state = _hudState.value
        val radius = state.settings.lockoutRadiusMeters
        val isR8 = threat.source == SignalSource.UNIDEN_R8
        val mac = lockoutKey(threat)
        val sameEmitter: (LockoutEntry) -> Boolean = if (isR8) {
            { l -> R8LockoutKey.matches(l.macOrId, threat.macOrId, threat.r8FrequencyGhz) }
        } else if (threat.source == SignalSource.WIFI) {
            // The engine treats a Wi-Fi lockout on any radio of the router as covering the whole
            // router (BSSID family), so unlocking must find a lockout saved on a sibling radio too.
            { l -> l.macOrId.equals(mac, ignoreCase = true) || BssidFamily.sameDevice(l.macOrId, mac) }
        } else {
            { l -> l.macOrId.equals(mac, ignoreCase = true) }
        }

        val here = usablePosition(state)
        // Which saved lockouts this tap refers to: those around the car, or without a usable fix
        // around where the threat itself was placed. With no position at all only an unlock can
        // match (the engine already reports it as locked out here); a new lockout waits for GPS
        // instead of being reported saved because the same router is locked out somewhere else.
        val threatLat = threat.peakLatitude ?: threat.latitude
        val threatLng = threat.peakLongitude ?: threat.longitude
        val reference = here ?: if (threatLat != null && threatLng != null) threatLat to threatLng else null
        val existing = latestLockouts.filter { l ->
            sameEmitter(l) && if (reference == null) threat.isLockedOut
            else GeoMath.distanceMeters(reference.first, reference.second, l.latitude, l.longitude) <= l.radiusMeters
        }
        if (threat.isLockedOut && existing.isNotEmpty()) {
            latestLockouts = latestLockouts - existing.toSet()
            refreshHudFromEngine()
            controllerScope.launch {
                existing.forEach { l -> runCatching { repository?.deleteLockout(l.id) } }
            }
            return LockoutResult.REMOVED
        }
        if (existing.isNotEmpty()) return LockoutResult.SAVED

        val lat = threat.peakLatitude ?: threat.latitude ?: here?.first
        val lng = threat.peakLongitude ?: threat.longitude ?: here?.second
        if (lat == null || lng == null) {
            synchronized(pendingLockouts) {
                val alreadyPending = pendingLockouts.any { p ->
                    val key = lockoutKey(p)
                    key.equals(mac, true) ||
                        (threat.source == SignalSource.WIFI && p.source == SignalSource.WIFI && BssidFamily.sameDevice(key, mac))
                }
                if (!alreadyPending) pendingLockouts += threat
                _hudState.update { it.copy(pendingLockoutCount = pendingLockouts.size) }
            }
            activeService?.forgetAudioEncounter(threat.id)
            return LockoutResult.PENDING_GPS
        }
        saveLockout(mac, threat.displayName, lat, lng, radius)
        activeService?.forgetAudioEncounter(threat.id)
        return LockoutResult.SAVED
    }

    /** Lockout id: the radio's id, or band plus frequency for an R8 alert (not the whole band). */
    private fun lockoutKey(threat: DetectedThreat): String =
        if (threat.source == SignalSource.UNIDEN_R8) {
            R8LockoutKey.forAlert(threat.macOrId, threat.r8FrequencyGhz)
        } else {
            threat.macOrId.uppercase(Locale.US)
        }

    fun lockoutTopThreat(): LockoutResult? {
        val top = _hudState.value.topThreat ?: return null
        if (!ScanNotificationText.canLockOut(top)) return null
        return lockoutThreat(top.copy(isLockedOut = false))
    }

    fun acceptLockoutSuggestion(s: LockoutSuggestion) {
        saveLockout(s.macOrId, s.label, s.latitude, s.longitude, _hudState.value.settings.lockoutRadiusMeters)
    }

    suspend fun lockoutSuggestions(): List<LockoutSuggestion> =
        repository?.suggestLockouts(latestLockouts, _hudState.value.settings.lockoutRadiusMeters) ?: emptyList()

    private fun saveLockout(mac: String, label: String, lat: Double, lng: Double, radius: Double) {
        val entry = LockoutEntry(macOrId = mac, label = label, latitude = lat, longitude = lng, radiusMeters = radius)
        latestLockouts = latestLockouts + entry
        refreshHudFromEngine()
        controllerScope.launch {
            runCatching { repository?.addLockout(entry) }
                .onFailure { Log.w(TAG, "Failed to persist lockout", it) }
        }
    }

    fun toggleCrowd(enabled: Boolean) {
        updateSettings { it.copy(crowdEnabled = enabled) }
        if (!enabled) {
            latestCrowdAlerts = emptyList()
            _hudState.update {
                it.copy(crowdAlerts = emptyList(), crowdStatus = "Disabled", crowdState = CrowdLinkState.OFF)
            }
            refreshHudFromEngine()
        }
    }

    /**
     * Writes the last [windowMs] of raw BLE + Wi-Fi traffic to cache/rf_captures and returns the
     * file (share it with FileProvider authority "<package>.exports"). Each row is tagged with the
     * signature rule it matches, or why a router OUI was filtered as civilian.
     */
    suspend fun captureRawRf(
        context: Context,
        windowMs: Long = RawRfRecorder.DEFAULT_CAPTURE_WINDOW_MS,
        nowMs: Long = System.currentTimeMillis()
    ): File = withContext(Dispatchers.IO) {
        val records = rawRecorder.snapshot(nowMs, windowMs)
        val state = _hudState.value
        val rules = latestRules
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
        val text = RawRfCaptureFormatter.format(
            records = records,
            context = CaptureContext(
                capturedAtMs = nowMs,
                windowMs = windowMs,
                latitude = state.currentLatitude,
                longitude = state.currentLongitude,
                speedMph = state.speedMph,
                headingDegrees = state.headingDegrees,
                appVersion = version,
                note = if (!state.isScanning) "Scanning was OFF: start scanning before capturing." else null,
                screenOn = runCatching {
                    (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive
                }.getOrNull(),
                bleScanning = state.bleActive,
                bleFilteredMode = state.bleScreenOffFilteredMode,
                wifiScanning = state.wifiActive,
                wifiThrottled = state.wifiThrottledDetected,
                wifiScanCount = scanCounters.value.wifiScans
            ),
            ruleMatcher = { r -> describeMatch(r, rules, state.settings.civilianSsids) },
            userCivilianSsids = state.settings.civilianSsids
        )
        val dir = File(context.cacheDir, RF_CAPTURE_DIR).apply { mkdirs() }
        // Keep the 20 newest captures.
        dir.listFiles()?.sortedByDescending { it.name }?.drop(19)?.forEach { it.delete() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(nowMs))
        File(dir, "rf-capture-$stamp.csv").apply { writeText(text) }
    }

    private fun describeMatch(record: RawRfRecord, rules: List<SignatureRule>, civilianSsids: Set<String>): String? {
        val obs = when (record) {
            is RawBleRecord -> RawSignalObservation(
                macOrId = record.address,
                nameOrSsid = record.name,
                rssi = record.rssi,
                source = SignalSource.BLE,
                serviceUuids = record.serviceUuids,
                manufacturerIds = record.manufacturerData.map { it.first },
                timestampMs = record.tsMs,
                isRandomAddress = record.isRandomAddress == true
            )
            is RawWifiRecord -> RawSignalObservation(
                macOrId = record.address,
                nameOrSsid = record.ssid,
                rssi = record.rssi,
                source = SignalSource.WIFI,
                frequencyMhz = record.frequencyMhz,
                timestampMs = record.tsMs
            )
        }
        // Matched exactly as the live engine matches it, the driver's "not police" names included.
        SignatureMatcher.matchDetailed(obs, rules, civilianSsids)?.let {
            return "${it.rule.id} (${it.evidenceLabel})" + if (it.hudOnly) " hud-only-fleet" else ""
        }
        // Explain silent drops of generic router OUIs (including user-muted SSIDs) so the capture is unambiguous.
        if (record is RawWifiRecord) {
            val ssid = record.ssid
            val isBuiltInCivilian = CivilianSsidFilter.isCivilian(ssid)
            val isUserCivilian = !ssid.isNullOrBlank() &&
                civilianSsids.any { CivilianSsidFilter.normalizeUserSsid(it) == CivilianSsidFilter.normalizeUserSsid(ssid) }
            if (isBuiltInCivilian || isUserCivilian) {
                val wouldMatch = SignatureMatcher.matchDetailed(obs.copy(nameOrSsid = null), rules, civilianSsids)
                if (wouldMatch != null && CivilianSsidFilter.isGenericRouterRule(wouldMatch.rule.id)) {
                    val tag = if (isUserCivilian && !isBuiltInCivilian) "filtered-civilian-ssid-user" else "filtered-civilian-ssid"
                    return "$tag (${wouldMatch.rule.id})"
                }
                if (isUserCivilian) return "filtered-civilian-ssid-user"
            }
        }
        return null
    }

    /** Newest drive log, or null when none has been written. */
    fun latestDriveLog(context: Context): File? =
        DriveLogWriter.logFiles(File(context.filesDir, DriveLogWriter.DIR_NAME)).maxByOrNull { it.name }

    /** Size of all drive logs on disk, in bytes. */
    fun driveLogBytes(context: Context): Long =
        DriveLogWriter.logFiles(File(context.filesDir, DriveLogWriter.DIR_NAME)).sumOf { it.length() }

    /** Deletes every drive log (logging, if on, carries on in a new file). Returns files removed. */
    suspend fun deleteDriveLogs(context: Context): Int = withContext(Dispatchers.IO) {
        activeService?.deleteDriveLogs()
            ?: DriveLogWriter.deleteAllIn(File(context.filesDir, DriveLogWriter.DIR_NAME))
    }

    fun updateSettings(transform: (SentinelSettings) -> SentinelSettings) {
        val repo = repository
        val previous = _hudState.value.settings
        val updated = repo?.updateSettings(transform) ?: transform(previous)
        _hudState.update { it.copy(settings = updated) }
        // Master Mute, Visual Only and the volume reach the audio engine now, not on the next 1 s
        // tick: muting must cut a sentence that is being spoken straight away.
        if (previous.r8HotspotMemoryEnabled != updated.r8HotspotMemoryEnabled) refreshKnownSites()
        val audioChanged = previous.masterMuted != updated.masterMuted ||
            previous.audioMode != updated.audioMode ||
            previous.alertVolume != updated.alertVolume
        refreshHudFromEngine(triggerAudio = audioChanged)
    }

    /** Recent fixes: old Wi-Fi results are placed where the car was when they were received. */
    val locationHistory = LocationHistory()

    /** Recent valid heading (for keeping crowd route filtering active during short red-light stops). */
    @Volatile internal var lastValidHeadingDeg: Float? = null
    @Volatile internal var lastValidHeadingMs: Long = 0L

    internal fun retainedHeading(nowMs: Long = System.currentTimeMillis()): Float? {
        val hdg = lastValidHeadingDeg ?: return null
        return if (nowMs - lastValidHeadingMs <= LAST_HEADING_RETENTION_MS) hdg else null
    }

    /** Parked right now (for crowd parked-quiet); fed from every fix. */
    val stationary = com.sentinelr8.engine.auto.StationaryTracker()

    /** Crowd reports beyond this are hud-only while parked, or null when not parked / the option is off. */
    internal fun crowdParkedQuietRadiusM(settings: SentinelSettings): Double? =
        if (settings.crowdParkedQuiet && stationary.isParked) {
            com.sentinelr8.engine.crowd.CrowdAlertProjector.PARKED_QUIET_RADIUS_M
        } else {
            null
        }

    internal fun onLocationUpdate(loc: LocationUpdate) {
        stationary.onFix(
            speedMph = loc.speedMph,
            headingValid = loc.headingValid,
            latitude = loc.latitude,
            longitude = loc.longitude,
            gpsFresh = System.currentTimeMillis() - loc.timestampMs <= GPS_FRESH_MS,
            nowMs = loc.timestampMs
        )
        if (loc.headingValid) {
            lastValidHeadingDeg = loc.bearingDegrees
            lastValidHeadingMs = loc.timestampMs
        }
        locationHistory.record(
            LocationHistory.Fix(loc.timestampMs, loc.latitude, loc.longitude, loc.speedMph, loc.bearingDegrees, loc.headingValid)
        )
        _hudState.update { state ->
            state.copy(
                speedMph = loc.speedMph,
                headingDegrees = loc.bearingDegrees,
                headingValid = loc.headingValid,
                currentLatitude = loc.latitude,
                currentLongitude = loc.longitude,
                locationTimestampMs = loc.timestampMs
            )
        }
        val fresh = System.currentTimeMillis() - loc.timestampMs <= GPS_FRESH_MS
        if (fresh) {
            val queued = synchronized(pendingLockouts) {
                pendingLockouts.toList().also { pendingLockouts.clear() }
            }
            if (queued.isNotEmpty()) {
                _hudState.update { it.copy(pendingLockoutCount = 0) }
                queued.forEach { t ->
                    saveLockout(lockoutKey(t), t.displayName, loc.latitude, loc.longitude,
                        _hudState.value.settings.lockoutRadiusMeters)
                }
            }
        }
    }

    /** Test-only crowd / aircraft entries, merged into the live lists until [testAlertExpiryMs]. */
    @Volatile private var testCrowdAlerts: List<DetectedThreat> = emptyList()
    @Volatile private var testAircraftAlerts: List<DetectedThreat> = emptyList()
    @Volatile private var testAlertExpiryMs: Long = 0L

    /** Crowd reports to show: live ones plus any active test-scenario reports. */
    internal fun crowdAlertsForDisplay(nowMs: Long = System.currentTimeMillis()): List<DetectedThreat> =
        if (nowMs < testAlertExpiryMs) latestCrowdAlerts + testCrowdAlerts else latestCrowdAlerts

    /** Police aircraft to show: live ones plus any active test-scenario aircraft. */
    internal fun aircraftAlertsForDisplay(nowMs: Long = System.currentTimeMillis()): List<DetectedThreat> =
        if (nowMs < testAlertExpiryMs) latestAircraftAlerts + testAircraftAlerts else latestAircraftAlerts

    /** Point [distM] metres from (lat, lon) along compass [bearingDeg]. */
    private fun offsetPoint(lat: Double, lon: Double, bearingDeg: Double, distM: Double): Pair<Double, Double> {
        val rad = Math.toRadians(bearingDeg)
        val dLat = distM * Math.cos(rad) / 111_320.0
        val dLon = distM * Math.sin(rad) / (111_320.0 * Math.cos(Math.toRadians(lat)).coerceAtLeast(0.01))
        return (lat + dLat) to (lon + dLon)
    }

    /**
     * Injects an 18 s multi-layer demo scenario with one alert of every major category, placed
     * around the car (or a Bellevue, WA fallback point) so it also shows on the radar and map.
     */
    fun triggerTestAlert() {
        val now = System.currentTimeMillis()
        val state = _hudState.value
        val baseLat = state.currentLatitude ?: TEST_FALLBACK_LAT
        val baseLon = state.currentLongitude ?: TEST_FALLBACK_LON
        val heading = if (state.headingValid) state.headingDegrees.toDouble() else 0.0

        fun at(relBearing: Double, meters: Double) =
            offsetPoint(baseLat, baseLon, heading + relBearing, meters)

        fun exact(meters: Double) = DistanceEstimate(
            meters = meters, minMeters = meters, maxMeters = meters,
            isExact = true, source = DirectionSource.EXACT_GPS
        )

        val (axonLat, axonLon) = at(0.0, 45.7)
        val simulatedAxon = DetectedThreat(
            id = "TEST:AXON_SIGNAL", macOrId = "DE:AD:BE:EF:00:01",
            displayName = "Axon Signal Sidearm (TEST)", vendor = "Axon Enterprise",
            category = ThreatCategory.MOBILE_PATROL_BLE, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.BLE, rawRssi = -48, smoothedRssi = -48.0, signalBars = 7,
            trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now,
            latitude = axonLat, longitude = axonLon, distanceMeters = 45.7, bearingDegrees = heading,
            matchEvidence = "TEST", spokenLabel = "Axon signal test",
            direction = DirectionEstimate(
                relative = RelativeDirection.AHEAD, source = DirectionSource.KINEMATIC_RF,
                confidence = 0.88f
            ),
            distanceEstimate = DistanceEstimate(
                meters = 45.7, minMeters = 30.0, maxMeters = 65.0,
                isExact = false, source = DirectionSource.KINEMATIC_RF
            )
        )

        // The public edition names samples by what they are: its store pictures and video show them,
        // and a maker's trademark does not belong there.
        val plain = Edition.GUIDES_NEW_USERS
        val (routerLat, routerLon) = at(90.0, 20.0)
        val simulatedRouter = DetectedThreat(
            id = "TEST:CRADLEPOINT", macOrId = "00:30:44:00:00:03",
            displayName = if (plain) "Patrol-car router (TEST)" else "Cradlepoint Mobile Router (TEST)",
            vendor = if (plain) "Mobile router" else "Cradlepoint",
            category = ThreatCategory.MOBILE_PATROL_ROUTER, confidence = ConfidenceLevel.MEDIUM,
            source = SignalSource.WIFI, rawRssi = -58, smoothedRssi = -58.0, signalBars = 5,
            trend = ApproachTrend.STEADY, firstSeenMs = now, lastSeenMs = now,
            latitude = routerLat, longitude = routerLon, distanceMeters = 20.0,
            matchEvidence = "TEST", spokenLabel = if (plain) "Patrol router test" else "Cradlepoint router test",
            direction = DirectionEstimate(
                relative = RelativeDirection.BESIDE, source = DirectionSource.KINEMATIC_RF,
                confidence = 0.7f
            ),
            distanceEstimate = DistanceEstimate(
                meters = 20.0, minMeters = 10.0, maxMeters = 30.0,
                isExact = false, source = DirectionSource.KINEMATIC_RF, coarse = true
            )
        )

        val (flockLat, flockLon) = at(35.0, 128.0)
        val simulatedFlock = DetectedThreat(
            id = "TEST:FLOCK_ALPR", macOrId = "B4:1E:52:00:00:02",
            displayName = if (plain) "Camera (TEST)" else "Flock Safety ALPR (TEST)",
            vendor = if (plain) "Plate reader" else "Flock Safety",
            category = ThreatCategory.FIXED_ALPR, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.WIFI, rawRssi = -60, smoothedRssi = -60.0, signalBars = 6,
            trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now,
            latitude = flockLat, longitude = flockLon, distanceMeters = 128.0,
            bearingDegrees = (heading + 35.0 + 360.0) % 360.0,
            matchEvidence = "TEST", spokenLabel = if (plain) "Plate camera test" else "Flock camera test",
            direction = DirectionEstimate(
                relative = RelativeDirection.AHEAD_RIGHT, source = DirectionSource.EXACT_GPS,
                relativeBearingDeg = 35.0, angularUncertaintyDeg = 8.0, confidence = 0.95f
            ),
            distanceEstimate = exact(128.0)
        )

        val (crowdOnLat, crowdOnLon) = at(8.0, 2092.0)
        val crowdOnRoute = DetectedThreat(
            id = "TEST:CROWD_ON_ROUTE", macOrId = "TEST:CROWD:ON",
            displayName = "Police Hiding · ${if (Edition.TRACKS_CARRIED_DEVICES) "I-405 N" else "US-50 E"} (TEST)", vendor = Edition.CROWD_LABEL,
            category = ThreatCategory.CROWD_POLICE, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.CROWD, rawRssi = -60, smoothedRssi = -60.0, signalBars = 6,
            trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now,
            latitude = crowdOnLat, longitude = crowdOnLon, distanceMeters = 2092.0,
            bearingDegrees = (heading + 8.0 + 360.0) % 360.0,
            subtype = "Police Hiding", matchEvidence = "${Edition.CROWD_LABEL} TEST", spokenLabel = "Police hiding ahead",
            direction = DirectionEstimate(
                relative = RelativeDirection.AHEAD, source = DirectionSource.EXACT_GPS,
                relativeBearingDeg = 8.0, angularUncertaintyDeg = 10.0, confidence = 0.9f
            ),
            distanceEstimate = exact(2092.0),
            routeRelevance = RouteRelevance.ON_ROUTE
        )

        val (crowdOffLat, crowdOffLon) = at(70.0, 3862.0)
        val crowdOffRoute = DetectedThreat(
            id = "TEST:CROWD_OFF_ROUTE", macOrId = "TEST:CROWD:OFF",
            displayName = "Police Visible · ${if (Edition.TRACKS_CARRIED_DEVICES) "NE 116th St" else "Main St"} (TEST)", vendor = Edition.CROWD_LABEL,
            category = ThreatCategory.CROWD_POLICE, confidence = ConfidenceLevel.MEDIUM,
            source = SignalSource.CROWD, rawRssi = -80, smoothedRssi = -80.0, signalBars = 3,
            trend = ApproachTrend.STEADY, firstSeenMs = now, lastSeenMs = now,
            latitude = crowdOffLat, longitude = crowdOffLon, distanceMeters = 3862.0,
            bearingDegrees = (heading + 70.0 + 360.0) % 360.0,
            isMuted = true, subtype = "Police Visible", matchEvidence = "${Edition.CROWD_LABEL} TEST",
            spokenLabel = "Police visible",
            direction = DirectionEstimate(
                relative = RelativeDirection.AHEAD_RIGHT, source = DirectionSource.EXACT_GPS,
                relativeBearingDeg = 70.0, angularUncertaintyDeg = 10.0, confidence = 0.8f
            ),
            distanceEstimate = exact(3862.0),
            routeRelevance = RouteRelevance.OFF_ROUTE_MUTED
        )

        val (airLat, airLon) = at(315.0, 5150.0)
        val aircraft = DetectedThreat(
            id = "TEST:AIRCRAFT_N306WS", macOrId = "ADSB:TESTN306WS",
            displayName = "${if (Edition.TRACKS_CARRIED_DEVICES) "WSP" else "State Patrol"} Cessna 206 (TEST)", vendor = if (Edition.TRACKS_CARRIED_DEVICES) "Washington State Patrol" else "State Patrol",
            category = ThreatCategory.POLICE_AIRCRAFT, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.ADSB, rawRssi = -70, smoothedRssi = -70.0, signalBars = 5,
            trend = ApproachTrend.STEADY, firstSeenMs = now, lastSeenMs = now,
            latitude = airLat, longitude = airLon, distanceMeters = 5150.0,
            bearingDegrees = (heading + 315.0) % 360.0,
            matchEvidence = "ADS-B TEST", spokenLabel = "Police aircraft test",
            direction = DirectionEstimate(
                relative = RelativeDirection.AHEAD_LEFT, source = DirectionSource.EXACT_GPS,
                relativeBearingDeg = 315.0, angularUncertaintyDeg = 10.0, confidence = 0.9f
            ),
            distanceEstimate = exact(5150.0),
            altitudeFeet = 2400, groundSpeedKnots = 105, registration = if (plain) "SAMPLE" else "N306WS",
            aircraftType = "C206", isOrbiting = true, trackDegrees = 140.0
        )

        val r8 = DetectedThreat(
            id = "TEST:R8_KA", macOrId = "R8:KA",
            displayName = "R8 Ka 34.712 GHz (TEST)", vendor = "Uniden R8",
            category = ThreatCategory.RADAR_BAND, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.UNIDEN_R8, rawRssi = -55, smoothedRssi = -55.0, signalBars = 6,
            trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now,
            matchEvidence = "R8 TEST", spokenLabel = "R8 Ka band test",
            direction = DirectionEstimate(
                relative = RelativeDirection.AHEAD, source = DirectionSource.UNIDEN_R8,
                angularUncertaintyDeg = 35.0, confidence = 0.95f
            )
        )

        testCrowdAlerts = listOf(crowdOnRoute, crowdOffRoute)
        testAircraftAlerts = listOf(aircraft)
        testAlertExpiryMs = now + TEST_ALERT_DURATION_MS

        val simulated = buildList {
            if (Edition.TRACKS_CARRIED_DEVICES) add(simulatedAxon) else areaActivity.showTest(now, TEST_ALERT_DURATION_MS)
            add(simulatedRouter)
            add(simulatedFlock)
            if (Edition.HAS_R8_BRIDGE) add(r8)
        }
        fusionEngine.injectSimulatedThreats(
            simulated,
            durationMs = TEST_ALERT_DURATION_MS, nowMs = now
        )
        refreshHudFromEngine(triggerAudio = true)

        testAlertCleanupJob?.cancel()
        testAlertCleanupJob = controllerScope.launch {
            delay(TEST_ALERT_DURATION_MS + 200L)
            testCrowdAlerts = emptyList()
            testAircraftAlerts = emptyList()
            refreshHudFromEngine(triggerAudio = true)
        }
    }

    private const val TEST_ALERT_DURATION_MS = 18_000L
    private const val TEST_FALLBACK_LAT = 47.6101
    private const val TEST_FALLBACK_LON = -122.2015

    internal fun updateHudState(transform: (SentinelHudState) -> SentinelHudState) {
        _hudState.update(transform)
    }

    /** Position used for lockouts: last fix if it is within the GPS grace period, else null. */
    private fun usablePosition(state: SentinelHudState, nowMs: Long = System.currentTimeMillis()): Pair<Double, Double>? {
        val lat = state.currentLatitude ?: return null
        val lng = state.currentLongitude ?: return null
        val ts = state.locationTimestampMs ?: return null
        return if (nowMs - ts <= LOCKOUT_GPS_GRACE_MS) lat to lng else null
    }

    /** Spots the phone learned by itself, plus the public map's cameras near the car when that is on. */
    private fun knownSitesWithMapCameras(state: SentinelHudState, pos: Pair<Double, Double>?): List<KnownSite> {
        val learned = latestKnownSites
        val map = latestCameraMap
        if (map == null || pos == null || !Edition.HAS_CAMERA_MAP || !state.settings.cameraMapEnabled) return learned
        val near = map.sitesNear(pos.first, pos.second, learned, radiusM = CAMERA_MAP_REACH_M)
        return if (near.isEmpty()) learned else learned + near
    }

    /** A little past the 800 m at which a remembered spot becomes an alert. */
    private const val CAMERA_MAP_REACH_M = 1_000.0

    internal fun evaluateNow(nowMs: Long = System.currentTimeMillis()): FusionSnapshot {
        val current = _hudState.value
        val pos = usablePosition(current, nowMs)
        val gpsFresh = GpsFreshness.isFresh(current.locationTimestampMs, nowMs)
        val snapshot = fusionEngine.evaluate(
            settings = current.settings,
            lockouts = latestLockouts,
            currentLat = pos?.first,
            currentLng = pos?.second,
            speedMph = current.speedMph,
            crowdAlerts = crowdAlertsForDisplay(nowMs),
            nowMs = nowMs,
            gpsFresh = gpsFresh,
            headingDegrees = current.headingDegrees,
            // A heading is only as good as its fix: once fixes stop it is not trusted for ahead / behind.
            headingValid = GpsFreshness.isHeadingUsable(current.headingValid, current.locationTimestampMs, nowMs),
            knownSites = knownSitesWithMapCameras(current, pos),
            r8Alerts = latestR8Alerts,
            aircraftAlerts = aircraftAlertsForDisplay(nowMs),
            fixedRouters = latestFixedRouters,
            retainedHeadingDegrees = retainedHeading(nowMs)
        )
        return if (Edition.SHOWS_PATROL_CAR_DETAILS) snapshot
        else PatrolCarPrivacy.withoutRangeWhenSlow(snapshot, current.speedMph, gpsFresh)
    }

    internal fun refreshHudFromEngine(triggerAudio: Boolean = false): FusionSnapshot {
        val snapshot = evaluateNow()
        _hudState.update {
            it.copy(
                activeThreats = snapshot.activeThreats,
                crowdAlerts = snapshot.crowdAlerts,
                aircraftAlerts = snapshot.aircraftAlerts,
                topThreat = snapshot.topThreat,
                quietRideActive = snapshot.quietRideActive
            )
        }
        if (triggerAudio) {
            activeService?.notifyAudioForTopThreat(snapshot.topAudibleThreat, _hudState.value.settings, snapshot.quietRideActive)
        }
        return snapshot
    }

    private const val TAG = "SentinelServiceCtrl"
    const val RF_CAPTURE_DIR = "rf_captures"
    const val GPS_FRESH_MS = GpsFreshness.FRESH_MS
    const val LOCKOUT_GPS_GRACE_MS = GpsFreshness.POSITION_GRACE_MS
    private const val KNOWN_SITE_REBUILD_MIN_INTERVAL_MS = 30_000L
    private const val LAST_HEADING_RETENTION_MS = 90_000L
    /** Ids of alerts parsed from real R8 frames ("TEST:" ids are the Test Alert demo). */
    private const val R8_LIVE_ID_PREFIX = "r8_"
}

class SentinelScanService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + loggingExceptionHandler(TAG))

    private lateinit var bleScanner: BleThreatScanner
    private lateinit var wifiScanner: WifiThreatScanner
    private lateinit var rttEngine: WifiRttRangingEngine
    private lateinit var r8Client: UnidenR8BleClient
    private lateinit var r8MuteSender: R8MuteSender
    private lateinit var locationTracker: LocationTracker
    private lateinit var audioEngine: SentinelAudioEngine
    @Volatile private var sabreTransport: AndroidSabreTransport? = null
    @Volatile private var sabreClient: SabreCrowdClient? = null
    /** Road the car is on (Android Geocoder), for the crowd same-road filter. */
    @Volatile private var roadResolver: CurrentRoadResolver? = null
    private val driveLogThrottle = DriveLogThrottle()
    /** R8 telemetry arrives at ~1 Hz and barely changes: log it on change (camera / GPS fix) or every 30 s. */
    private val r8TelemetryLogGate = com.sentinelr8.engine.diagnostics.R8TelemetryLogGate()
    private val driveLog: DriveLogWriter by lazy { DriveLogWriter(File(filesDir, DriveLogWriter.DIR_NAME)) }
    private val sightingAccumulator = SightingAccumulator()
    private val readinessAnnouncer = ReadinessAnnouncer()
    private val powerGovernor = PowerGovernor()
    private val powerAnnouncer = PowerAnnouncer()
    private val pacingAnnouncer = PacingAnnouncer()
    private val sceneAnnouncer = com.sentinelr8.engine.intelligence.SceneAnnouncer()
    private val r8HotspotAnnouncer = com.sentinelr8.engine.intelligence.OnceAnnouncer(30 * 60_000L, expiryMs = 20_000L)
    private val corroborationAnnouncer = com.sentinelr8.engine.intelligence.OnceAnnouncer(5 * 60_000L, expiryMs = 15_000L)
    private val recapTracker = com.sentinelr8.engine.intelligence.EncounterRecapTracker()
    private val carProjection by lazy {
        CarProjectionWatcher(this) { connected ->
            if (SentinelServiceController.hudState.value.androidAutoConnected != connected) {
                Log.i(TAG, "Android Auto " + if (connected) "connected" else "disconnected")
                SentinelServiceController.updateHudState { it.copy(androidAutoConnected = connected) }
            }
        }
    }
    private val driveHistory = DriveHistory(ioScope) { runCatching { com.sentinelr8.SentinelApp.repository }.getOrNull() }
    private val patrolSpotAnnouncer = com.sentinelr8.engine.intelligence.OnceAnnouncer(
        com.sentinelr8.engine.intelligence.PatrolSpotPhrase.REARM_MS, expiryMs = 30_000L
    )
    /** Threat ids already looked up in the sightings log this session (seen-before history). */
    private val seenLookups = java.util.Collections.synchronizedSet(HashSet<String>())
    /** "What is it?" line waiting for the voice, with the time it gives up. */
    @Volatile
    private var whatIsItPending: Pair<String, Long>? = null
    private var lastPowerReadMs = 0L
    /** What the ADS-B and crowd loops may do right now (set by the power governor on the tick thread). */
    @Volatile
    private var powerPlan: PowerPlan = PowerGovernor.plan(PowerLevel.NORMAL)
    private val parkedTimer = ParkedTimer()
    private val idleTimer = IdleTimer()

    private val areaAnnouncer = com.sentinelr8.engine.intelligence.OnceAnnouncer(rearmMs = 0L, expiryMs = 8_000L)

    /** A new "Police activity nearby" notice: said (or chimed) once, on the next tick. */
    internal fun onAreaNotice(nowMs: Long) = areaAnnouncer.onKey(nowMs, AreaActivityMonitor.PHRASE, nowMs)
    private val watchBuzz = WatchBuzzPolicy()
    private val carDisconnectStop = Runnable {
        val settings = SentinelServiceController.hudState.value.settings
        if (settings.autoStopOnCarDisconnect && !SentinelServiceController.carConnected) {
            autoStop("Car Bluetooth disconnected")
        }
    }

    /** Police aircraft over public ADS-B: polled every 30 s, re-projected every second. */
    private val adsbClient = AdsbAircraftClient(
        clock = System::currentTimeMillis,
        positionGridDeg = Edition.AIRCRAFT_POSITION_GRID_DEG,
        fallbackBaseUrl = if (Edition.HAS_AIRCRAFT_FALLBACK) AdsbAircraftClient.FALLBACK_BASE_URL else null
    )
    private val aircraftProjector = AircraftProjector()
    private val aircraftCatalog: PoliceAircraftCatalogLoader by lazy {
        PoliceAircraftCatalogLoader { assets.open(PoliceAircraftCatalog.ASSET_NAME).bufferedReader() }
    }
    /** Wakes the ADS-B loop early when its settings change (toggle on, radius, ceiling, key). */
    private val adsbWake = Channel<Unit>(Channel.CONFLATED)

    private val cameraMapUpdater: CameraMapUpdater by lazy {
        CameraMapUpdater(
            store = CameraMapStore(File(noBackupFilesDir, "camera-map")),
            http = com.sentinelr8.engine.aircraft.UrlConnectionAdsbHttp(
                readTimeoutMs = 70_000,
                totalTimeoutMs = 90_000L,
                maxBodyBytes = CameraMapUpdater.MAX_REPLY_BYTES
            ),
            userAgent = Edition.USER_AGENT
        )
    }
    @Volatile private var lastAdsbConfig: List<Any>? = null

    /** Packets are matched off the main thread; under a flood the oldest are dropped, never the UI. */
    private val observationChannel = Channel<RawSignalObservation>(
        capacity = 1024,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    /** Written on the main thread, read by the scan loops on background threads. */
    @Volatile private var scanningStarted = false
    @Volatile private var destroyed = false
    private var jobs = mutableListOf<Job>()
    private var wakeLock: PowerManager.WakeLock? = null
    /** Parked long enough that the wake lock was let go; it is taken again on driving off. */
    @Volatile private var restingParked = false
    private var screenReceiver: BroadcastReceiver? = null
    @Volatile private var lastNotificationKey: String? = null
    /** Orders notification posts and wake-lock renewals against [stopAllScanning]. */
    private val notificationLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    /**
     * False when the foreground service could only be started without its location type (a
     * background restart on Android 14+): the scanners run but no GPS fix will arrive.
     */
    @Volatile private var foregroundHasLocation = true
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    /** Floating mini-HUD over other apps; touched only on the main thread. */
    private var miniHud: FloatingMiniHudController? = null

    override fun onCreate() {
        super.onCreate()
        SentinelServiceController.activeService = this
        bleScanner = BleThreatScanner(this)
        wifiScanner = WifiThreatScanner(this)
        rttEngine = WifiRttRangingEngine(this)
        r8Client = UnidenR8BleClient(this)
        r8MuteSender = R8MuteSender(
            client = r8Client,
            scope = serviceScope,
            onLog = { note ->
                if (SentinelServiceController.hudState.value.settings.driveLogEnabled) {
                    driveLog.enqueue(DriveLogFormat.r8NoteLine(System.currentTimeMillis(), note))
                }
            },
            onStatus = { text -> SentinelServiceController.updateHudState { it.copy(r8MuteStatus = text) } }
        )
        locationTracker = LocationTracker(this)
        audioEngine = SentinelAudioEngine(this).also { engine ->
            engine.decisionListener = { decision, threat ->
                val st = SentinelServiceController.hudState.value
                if (st.settings.driveLogEnabled) {
                    driveLog.enqueue(
                        DriveLogFormat.alertLine(
                            System.currentTimeMillis(), decision, threat,
                            st.currentLatitude, st.currentLongitude, st.speedMph
                        )
                    )
                }
            }
        }
        SentinelServiceController.updateHudState {
            it.copy(wifiRttSupported = Edition.HAS_WIFI_RANGING && WifiRttRangingEngine.isSupported(this))
        }
        createNotificationChannel()
        startMiniHud()
    }

    /** The car reconnected: a stop waiting out the disconnect grace period is cancelled. */
    internal fun onCarConnected() {
        mainHandler.removeCallbacks(carDisconnectStop)
    }

    /** The car disconnected: stop after a grace period unless it reconnects (main thread). */
    internal fun onCarDisconnected() {
        mainHandler.post {
            if (destroyed || !scanningStarted) return@post
            if (!SentinelServiceController.hudState.value.settings.autoStopOnCarDisconnect) return@post
            mainHandler.removeCallbacks(carDisconnectStop)
            mainHandler.postDelayed(carDisconnectStop, CarBluetoothRules.DISCONNECT_GRACE_MS)
        }
    }

    /** Stops scanning for a car automation and says why in a notification that starts it again. */
    private fun autoStop(reason: String) {
        if (destroyed || !scanningStarted) return
        Log.i(TAG, "Auto stop: $reason")
        SentinelServiceController.stopScanning(this)
        AutoScanNotifier.postStopped(this, reason)
    }

    /** The newest R8 frame while the bridge exists, for picking the alert the R8 is sounding. */
    internal fun latestR8Frame() = if (::r8Client.isInitialized) r8Client.latestFrame()?.first else null

    /** Hands an R8 mute request to the sender while the bridge is running; otherwise drops it. */
    internal fun requestR8Mute(target: R8MuteTarget, trigger: R8MuteTrigger) {
        if (!::r8Client.isInitialized || !r8Client.isRunning.value) return
        r8MuteSender.request(target, trigger)
    }

    private fun startMiniHud() {
        val overlay = FloatingMiniHudController(this).also { miniHud = it }
        serviceScope.launch(Dispatchers.Main) {
            combine(SentinelServiceController.hudState, SentinelServiceController.appInForeground) { hud, fg -> hud to fg }
                .conflate()
                .collect { (hud, fg) ->
                    try {
                        overlay.update(hud, fg)
                    } catch (t: Throwable) {
                        Log.w(TAG, "Mini-HUD update failed", t)
                        overlay.detach()
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAllScanning()
                stopForeground(STOP_FOREGROUND_REMOVE)
                // stopSelf(startId), not stopSelf(): after a quick Stop then Start, the Start (a
                // startForegroundService call) may already be queued. stopSelf() would bring the
                // service down under it, and the system then crashes the app because that start
                // never reached startForeground. With the id, the queued Start keeps it running.
                stopSelf(startId)
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE, ACTION_LOCKOUT_TOP -> {
                if (intent.action == ACTION_TOGGLE_MUTE) {
                    SentinelServiceController.toggleMasterMute()
                } else {
                    SentinelServiceController.lockoutTopThreat()
                }
                if (!scanningStarted) {
                    // Woken only by a stale notification action: don't linger as a started service.
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                updateNotification(force = true)
                return START_STICKY
            }
            else -> {
                // ACTION_START, or a null intent when the system restarts a sticky service.
                // Android closed the app and brought the service back: nobody tapped. Where every
                // scan must begin with a tap, ask for one instead of scanning on. (Android's own
                // restart is not a startForegroundService() call, so stopping here is allowed.)
                if (intent == null && !Edition.STARTS_IN_BACKGROUND && !scanningStarted) {
                    Log.i(TAG, "Restarted by Android: waiting for a tap")
                    AutoScanNotifier.postStopped(this, "Android closed the app")
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                // startForeground must be attempted first: a service started with
                // startForegroundService() that stops without it crashes the process.
                val hadLocation = foregroundHasLocation
                val foregrounded = startForegroundCompat(buildNotification())
                if (!foregrounded || !hasFineLocation()) {
                    Log.w(TAG, "Cannot scan (foreground=$foregrounded, fineLocation=${hasFineLocation()}); stopping")
                    if (intent?.getBooleanExtra(EXTRA_AUTOMATIC, false) == true && !scanningStarted) {
                        AutoScanNotifier.postTapToStart(this, "Android did not let ${Edition.APP_NAME} start in the background.")
                    }
                    stopAllScanning()
                    if (foregrounded) stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                if (!scanningStarted) {
                    startAllScanning()
                } else if (!hadLocation && foregroundHasLocation) {
                    // A Start while running blind after a background restart got the location
                    // type back: restart fixes, as opening the app does.
                    restartLocationTracking()
                }
                updateLocationRestartWarning()
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        destroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        stopAllScanning()
        cancelLocationRestartWarning()
        com.sentinelr8.engine.diagnostics.DriveProbe.stop()
        com.sentinelr8.engine.diagnostics.ListenerRanger.stop()
        com.sentinelr8.engine.diagnostics.DevPins.alertSink = null
        if (::rttEngine.isInitialized) rttEngine.release()
        audioEngine.shutdown()
        serviceScope.cancel()
        miniHud?.detach()
        miniHud = null
        if (SentinelServiceController.activeService === this) {
            SentinelServiceController.activeService = null
        }
        super.onDestroy()
    }

    internal fun notifyAudioForTopThreat(topThreat: DetectedThreat?, settings: SentinelSettings, quietRideActive: Boolean) {
        audioEngine.onTopThreatUpdate(threat = topThreat, settings = settings, quietRideActive = quietRideActive)
    }

    /**
     * Called from the settings collector (an IO thread). The optional engines are started and
     * stopped on the main thread only, like Start and Stop themselves: a settings write landing
     * during Stop could otherwise restart the R8 link after it had been closed.
     */
    internal fun onSettingsChanged() {
        mainHandler.post {
            if (destroyed) return@post
            syncOptionalEngines()
            updateNotification()
        }
    }

    internal fun forgetAudioEncounter(threatId: String) {
        if (::audioEngine.isInitialized) audioEngine.forgetThreat(threatId)
    }

    /** Stops the drive log, deletes its files, and resumes logging if it is switched on. */
    internal suspend fun deleteDriveLogs(): Int {
        val removed = driveLog.deleteAll()
        mainHandler.post { if (!destroyed) syncOptionalEngines() }
        return removed
    }

    private fun syncOptionalEngines() {
        val settings = SentinelServiceController.hudState.value.settings
        // Development recorder (off unless built with -PdriveProbe=true). It is silent on the air
        // whenever an alert's own Wi-Fi tracks are active, so alerts behave as without it.
        if (com.sentinelr8.engine.diagnostics.DriveProbe.enabled) {
            if (scanningStarted) {
                com.sentinelr8.engine.diagnostics.DriveProbe.start(
                    this,
                    alertBusy = { SentinelServiceController.fusionEngine.activeWifiTrackMemberMacs().isNotEmpty() },
                    shown = { SentinelServiceController.hudState.value.activeThreats }
                )
            } else {
                com.sentinelr8.engine.diagnostics.DriveProbe.stop()
            }
        }
        // The experimental build (with the drive recorder): what the listening box in the car hears and the rules
        // match becomes an alert like any other, and timed replies are asked on the box's word. That asking takes
        // over the work of the app's own ranging below; the owner's "Wi-Fi ranging" setting switches either.
        val experimental = com.sentinelr8.engine.diagnostics.DevPins.enabled
        if (experimental) {
            com.sentinelr8.engine.diagnostics.DevPins.minAlertRssi = settings.minRssiThreshold
            com.sentinelr8.engine.diagnostics.DevPins.alertSink =
                if (scanningStarted) { obs -> observationChannel.trySend(obs) } else null
            if (scanningStarted && settings.wifiRttEnabled) {
                com.sentinelr8.engine.diagnostics.ListenerRanger.start(
                    context = this,
                    scans = { wifiScanner.latestScanResults.value },
                    alertMacs = { SentinelServiceController.fusionEngine.activeWifiTrackMemberMacs() },
                    onVelocity = { bssid, sample -> SentinelServiceController.fusionEngine.ingestRttVelocity(bssid, sample) }
                )
            } else {
                com.sentinelr8.engine.diagnostics.ListenerRanger.stop()
            }
        }
        if (::rttEngine.isInitialized) {
            if (scanningStarted && settings.wifiRttEnabled && !experimental) {
                rttEngine.start(
                    scope = serviceScope,
                    scanResultsFlow = wifiScanner.latestScanResults,
                    activeThreatBssidsProvider = {
                        SentinelServiceController.fusionEngine.activeWifiTrackMemberMacs()
                    },
                    onVelocity = { bssid, sample ->
                        SentinelServiceController.fusionEngine.ingestRttVelocity(bssid, sample)
                    }
                )
            } else {
                rttEngine.stop()
            }
        }

        if (::r8Client.isInitialized) {
            if (scanningStarted && settings.unidenR8Enabled) {
                r8Client.start(serviceScope)
                r8MuteSender.start()
            } else {
                r8MuteSender.stop()
                r8Client.stop()
                if (SentinelServiceController.latestR8Alerts.isNotEmpty()) {
                    SentinelServiceController.latestR8Alerts = emptyList()
                    SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
                }
                SentinelServiceController.updateHudState { it.copy(unidenR8Status = "Off") }
            }
        }

        if (scanningStarted && settings.driveLogEnabled) driveLog.start(serviceScope) else driveLog.stop()

        val adsbConfig = listOf(settings.adsbEnabled, settings.adsbRadiusMiles, settings.adsbMaxAltitudeFt, settings.adsbApiKey)
        if (scanningStarted) {
            if (!settings.adsbEnabled) {
                clearAircraft(AdsbAircraftClient.STATUS_OFF)
            } else if (adsbConfig != lastAdsbConfig) {
                adsbWake.trySend(Unit)
            }
        }
        lastAdsbConfig = adsbConfig
    }

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasAnyLocation(): Boolean = hasFineLocation() ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    private fun hasBluetoothScan(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED

    private fun startAllScanning() {
        scanningStarted = true
        readinessAnnouncer.onScanStarted(System.currentTimeMillis())
        parkedTimer.reset()
        idleTimer.reset()
        restingParked = false
        watchBuzz.reset()
        AutoScanNotifier.cancel(this)
        acquireWakeLock()
        if (Edition.GUIDES_NEW_USERS) ScanSessionWatch.onStarted(this, System.currentTimeMillis())
        registerScreenReceiver()

        if (Edition.HAS_RF_DIAGNOSTICS) {
            val recorder = SentinelServiceController.rawRecorder
            recorder.clear()
            bleScanner.rawSink = { recorder.add(it) }
            wifiScanner.rawSink = { recorder.add(it) }
        }
        val bleStarted = bleScanner.start { obs -> observationChannel.trySend(obs) }
        val wifiStarted = wifiScanner.start(serviceScope) { obs -> if (!com.sentinelr8.engine.diagnostics.DevPins.routerFeeds(obs.macOrId)) observationChannel.trySend(obs) }
        val resolver = CurrentRoadResolver.android(this, serviceScope).also { roadResolver = it }
        startLocationTracking()
        registerNetworkCallback()
        carProjection.start()
        // Bound the sightings table once per session (90 days and the newest 10,000 rows are kept).
        runCatching { com.sentinelr8.SentinelApp.repository }.getOrNull()?.let { repo ->
            ioScope.launch {
                runCatching { repo.pruneOldSightings() }
                    .onSuccess { if (it > 0) Log.i(TAG, "Pruned $it old sightings") }
                    .onFailure { Log.w(TAG, "Sightings prune failed", it) }
                runCatching { repo.pruneHistory() }.onFailure { Log.w(TAG, "History prune failed", it) }
            }
        }

        SentinelServiceController.updateHudState {
            it.copy(
                isScanning = true,
                bleActive = bleStarted,
                wifiActive = wifiStarted,
                wifiRttSupported = Edition.HAS_WIFI_RANGING && WifiRttRangingEngine.isSupported(this)
            )
        }
        syncOptionalEngines()

        // A SABRE plugin restart deferred while Sentinel was in the background runs when it is opened.
        jobs += serviceScope.launch {
            SentinelServiceController.appInForeground.collect { fg ->
                if (fg) {
                    runGuarded(SABRE_TAG, "Deferred plugin restart") { sabreClient?.onHostForeground() }
                    // The location foreground type can be granted again now that the app is visible.
                    if (!foregroundHasLocation) mainHandler.post { restoreLocationForeground() }
                }
            }
        }

        jobs += serviceScope.launch {
            resolver.currentRoad.collect { road ->
                SentinelServiceController.updateHudState { it.copy(currentRoadName = road) }
            }
        }

        jobs += serviceScope.launch {
            r8Client.voltage.collect { SentinelServiceController.r8VoltageReading = it }
        }

        jobs += serviceScope.launch {
            r8Client.status.collect { r8Status ->
                SentinelServiceController.updateHudState { it.copy(unidenR8Status = r8Status) }
            }
        }

        jobs += serviceScope.launch {
            r8Client.alerts.collect { r8Alerts ->
                SentinelServiceController.latestR8Alerts = r8Alerts
                runGuarded(TAG, "R8 alert update") {
                    val snapshot = SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
                    val settings = SentinelServiceController.hudState.value.settings
                    if (settings.r8HardwareMuteEnabled && settings.r8AutoMuteLockedOut) {
                        // Of all locked-out alerts, ask for the one the R8 is sounding (its priority
                        // slot): the mute policy accepts no other, and the first in the list may not be it.
                        val lockedOut = snapshot.activeThreats
                            .filter { it.source == SignalSource.UNIDEN_R8 && it.isLockedOut }
                        val targets = lockedOut.map {
                            R8MuteTarget(it.macOrId.substringAfter("R8:", "").uppercase(Locale.US), it.r8FrequencyGhz)
                        }
                        val pick = R8MutePolicy.priorityTargetIndex(targets, r8Client.latestFrame()?.first)
                        lockedOut.getOrNull(pick)
                            ?.let { SentinelServiceController.requestR8HardwareMute(it, R8MuteTrigger.LOCKOUT) }
                    }
                }
                // Every R8 frame is a new list (fresh timestamps), and each one costs a full engine
                // evaluation and HUD update. The flow keeps only the latest, so pausing here caps
                // that at four a second without ever showing stale alerts.
                delay(R8_REFRESH_MIN_INTERVAL_MS)
            }
        }

        // Protocol capture: every R8 notification, read and write, when the drive log is on.
        jobs += serviceScope.launch {
            r8Client.rawTraffic.collect { e ->
                runGuarded(TAG, "R8 drive log") {
                    if (!SentinelServiceController.hudState.value.settings.driveLogEnabled) return@runGuarded
                    if (e.channel == "telemetry" && !r8TelemetryLogGate.allow(e.bytes, e.timestampMs)) return@runGuarded
                    driveLog.enqueue(DriveLogFormat.r8RawLine(e.timestampMs, e.direction, e.channel, e.bytes))
                }
            }
        }

        jobs += serviceScope.launch {
            for (obs in observationChannel) {
                // One packet that trips the engine is dropped; the ones after it still alert.
                var outcome: ObservationOutcome? = null
                val state = SentinelServiceController.hudState.value
                runGuarded(TAG, "Observation ingest") {
                    // Where the car was when the packet was received (Wi-Fi scan results can be up to
                    // 45 s old on arrival). Without history, only stamp the current fix onto the RF
                    // sample when it was taken within a few seconds of the observation itself.
                    val past = SentinelServiceController.locationHistory.positionAt(obs.timestampMs)
                    val fixTs = state.locationTimestampMs
                    val ingestNow = System.currentTimeMillis()
                    val rfPositionFresh = past != null || (fixTs != null &&
                        kotlin.math.abs(obs.timestampMs - fixTs) <= RF_SAMPLE_POSITION_MAX_SKEW_MS)
                    outcome = SentinelServiceController.fusionEngine.ingest(
                        observation = obs,
                        settings = state.settings,
                        rules = SentinelServiceController.latestRules,
                        currentLat = past?.lat ?: state.currentLatitude,
                        currentLng = past?.lng ?: state.currentLongitude,
                        speedMph = past?.speedMph ?: state.speedMph,
                        headingDegrees = past?.headingDeg ?: state.headingDegrees,
                        headingValid = past?.headingValid
                            ?: GpsFreshness.isHeadingUsable(state.headingValid, fixTs, ingestNow),
                        rfPositionFresh = rfPositionFresh,
                        nowMs = ingestNow
                    )
                }
                if (state.settings.driveLogEnabled) {
                    runGuarded(TAG, "Drive log observation") { logDriveObservation(obs, state) }
                }
                if (outcome == ObservationOutcome.NEW_THREAT || outcome == ObservationOutcome.REACQUIRED ||
                    outcome == ObservationOutcome.BECAME_ALERTABLE
                ) {
                    refreshRequests.trySend(Unit)
                }
            }
        }

        // New threats refresh the HUD and audio immediately (at most 4x/s) instead of waiting for the tick.
        jobs += serviceScope.launch {
            for (unit in refreshRequests) {
                runGuarded(TAG, "New-threat refresh") { SentinelServiceController.refreshHudFromEngine(triggerAudio = true) }
                delay(250L)
            }
        }

        jobs += serviceScope.launch {
            SentinelServiceController.rules.collect { rules ->
                runGuarded(TAG, "Screen-off BLE filters") {
                    bleScanner.setScreenOffFilters(BleThreatScanner.buildScreenOffFilters(rules))
                }
            }
        }

        jobs += serviceScope.launch {
            var tick = 0L
            while (isActive && scanningStarted) {
                val now = System.currentTimeMillis()
                // Each part is guarded on its own: one layer that keeps failing (a malformed crowd
                // report, say) must not freeze the HUD, the audio and the sighting log with it.
                runGuarded(TAG, "Crowd re-projection") {
                    roadResolver?.expireIfStale(now)
                    reprojectCrowd(now)
                }
                runGuarded(TAG, "Aircraft re-projection") { reprojectAircraft(now) }
                runGuarded(TAG, "Scan tick") { scanTick(now) }
                runGuarded(TAG, "Notification update") { updateNotification() }

                if (tick % 30L == 0L) {
                    runGuarded(TAG, "Scan housekeeping") {
                        bleScanner.ensureRunning()
                        // Wi-Fi has no watchdog of its own: a start refused at session start (Wi-Fi
                        // service not ready, permission granted later) is retried here.
                        // start/stop belong to the main thread; re-checked there so a Stop that ran
                        // in between is never undone.
                        if (!wifiScanner.isScanning.value) mainHandler.post {
                            if (scanningStarted && !destroyed && !wifiScanner.isScanning.value &&
                                wifiScanner.start(serviceScope) { obs -> if (!com.sentinelr8.engine.diagnostics.DevPins.routerFeeds(obs.macOrId)) observationChannel.trySend(obs) }
                            ) {
                                SentinelServiceController.updateHudState { it.copy(wifiActive = true) }
                            }
                        }
                        SentinelServiceController.updateHudState { it.copy(batteryUnrestricted = isBatteryUnrestricted()) }
                        audioEngine.recheckVoice()
                    }
                }
                if (tick % 3_600L == 0L && !restingParked) runGuarded(TAG, "Wake lock renewal") { acquireWakeLock() }
                if (tick % 3L == 0L) runGuarded(TAG, "Phone checks") {
                    val bluetoothOff = isBluetoothOff()
                    val blocked = !androidx.core.app.NotificationManagerCompat.from(this@SentinelScanService).areNotificationsEnabled()
                    SentinelServiceController.updateHudState { it.copy(bluetoothOff = bluetoothOff, notificationsBlocked = blocked) }
                }
                tick++
                delay(1_000L)
            }
        }

        jobs += serviceScope.launch {
            while (isActive && scanningStarted) {
                delay(BLE_REFRESH_INTERVAL_MS)
                if (scanningStarted) runGuarded(TAG, "BLE scan refresh") { bleScanner.refreshScan() }
            }
        }

        startSabre()
        jobs += serviceScope.launch(Dispatchers.IO) { crowdLoop() }
        jobs += serviceScope.launch(Dispatchers.IO) { adsbLoop() }
        if (Edition.HAS_CAMERA_MAP) jobs += serviceScope.launch(Dispatchers.IO) { cameraMapLoop() }
    }

    /** One second of fusion: HUD state, audio, session stats and the sightings log. */
    private fun scanTick(now: Long) {
        val snapshot = SentinelServiceController.evaluateNow(now)
        val current = SentinelServiceController.hudState.value

        // A tick cannot be cancelled mid-run. Under the lock Stop takes to clear scanningStarted,
        // so a tick finishing after Stop never writes "scanning" and old threats over its reset.
        synchronized(notificationLock) {
            if (!scanningStarted) return
            SentinelServiceController.updateHudState {
            it.copy(
                isScanning = true,
                bleActive = bleScanner.isScanning.value,
                wifiActive = wifiScanner.isScanning.value,
                wifiThrottledDetected = wifiScanner.wifiThrottledDetected.value,
                wifiScanningOff = wifiScanner.wifiScanningOff.value,
                voiceMissing = audioEngine.voiceMissing,
                locationServicesEnabled = locationTracker.locationEnabled.value,
                bleScreenOffFilteredMode = bleScanner.filteredMode.value,
                activeThreats = snapshot.activeThreats,
                crowdAlerts = snapshot.crowdAlerts,
                aircraftAlerts = snapshot.aircraftAlerts,
                topThreat = snapshot.topThreat,
                quietRideActive = snapshot.quietRideActive,
                areaActivity = SentinelServiceController.areaActivity.isShowing(now),
                gpsStale = GpsFreshness.isStale(it.locationTimestampMs, now)
            )
            }
        }
        SentinelServiceController.updateScanCounters(
            ScanCounters(blePackets = bleScanner.packetCount, wifiScans = wifiScanner.scanCount.value)
        )
        runGuarded(TAG, "Session minute") { recordSessionMinute(now) }

        // Audio follows the best threat the R8 is not already announcing itself.
        runGuarded(TAG, "Audio update") {
            if (!scanningStarted) return@runGuarded
            audioEngine.projecting = SentinelServiceController.hudState.value.androidAutoConnected
            audioEngine.onTopThreatUpdate(snapshot.topAudibleThreat, current.settings, snapshot.quietRideActive, now)
            audioEngine.onActiveThreatIds(
                snapshot.activeThreats.mapTo(HashSet()) { it.id }, current.settings, snapshot.quietRideActive, now
            )
        }
        logSightings(sightingAccumulator.onTick(
            snapshot.activeThreats, now, current.currentLatitude, current.currentLongitude, current.speedMph
        ))

        runGuarded(TAG, "Area notice") {
            if (!scanningStarted) return@runGuarded
            val settings = current.settings
            val quiet = snapshot.quietRideActive || ThreatCategory.MOBILE_PATROL_BLE in settings.silencedCategories
            areaAnnouncer.tick(now) { phrase ->
                if (quiet) StatusSpeech.SILENCED
                else audioEngine.speakStatus(phrase, settings, chime = ThreatCategory.MOBILE_PATROL_BLE)
            }
        }

        // Optional watch buzz for strong patrol alerts (what the phone would also voice).
        runGuarded(TAG, "Watch buzz") {
            val top = snapshot.topAudibleThreat
            if (scanningStarted && watchBuzz.shouldBuzz(top, SentinelServiceController.hudState.value.settings, now)) {
                postWatchBuzz(top!!)
            }
        }

        // Optional auto stop after parking (never while the car's Bluetooth is connected).
        runGuarded(TAG, "Parked auto stop") {
            val st = SentinelServiceController.hudState.value
            val minutes = st.settings.autoStopParkedMinutes
            val carOn = st.settings.carDeviceAddress.isNotBlank() && SentinelServiceController.carConnected
            if (parkedTimer.onTick(st.speedMph, GpsFreshness.isFresh(st.locationTimestampMs, now), carOn, minutes, now)) {
                parkedTimer.reset()
                mainHandler.post { autoStop("Parked for $minutes minutes") }
            }
            if (idleTimer.onTick(st.speedMph, GpsFreshness.isFresh(st.locationTimestampMs, now), Edition.IDLE_STOP_MINUTES, now)) {
                idleTimer.reset()
                mainHandler.post { autoStop("Not driving for ${Edition.IDLE_STOP_MINUTES} minutes") }
            }
            // Parked with a live fix: the location updates themselves wake the phone every second or
            // so, so the CPU may sleep in between. Without a fix nothing would wake it, so it stays.
            val rest = GpsFreshness.isFresh(st.locationTimestampMs, now) && idleTimer.idleFor(Edition.PARKED_WAKE_LOCK_MINUTES, now)
            if (rest != restingParked) {
                restingParked = rest
                if (rest) releaseWakeLock() else acquireWakeLock()
            }
        }

        // Alert insights (each optional): scenes, officers on foot, earlier encounters.
        runGuarded(TAG, "Alert insights") {
            if (!scanningStarted) return@runGuarded
            val state = SentinelServiceController.hudState.value
            val settings = state.settings
            val threats = snapshot.activeThreats
            val scene = if (settings.sceneAlertsEnabled) AlertInsights.scene(threats) else null
            val onFoot = if (settings.onFootHintEnabled) AlertInsights.onFootIds(threats) else emptySet()
            if (state.scene != scene || state.onFootIds != onFoot) {
                SentinelServiceController.updateHudState { it.copy(scene = scene, onFootIds = onFoot) }
            }
            if (settings.sceneAlertsEnabled) {
                sceneAnnouncer.onScene(scene, now)
                sceneAnnouncer.tick { phrase ->
                    audioEngine.speakStatus(phrase, settings).also {
                        if (it == StatusSpeech.SPOKEN) Log.i(TAG, "Scene: \"$phrase\"")
                    }
                }
            }
            if (settings.seenBeforeEnabled) lookUpSeenBefore(threats)
            val spotAhead = if (settings.patrolSpotMemoryEnabled && GpsFreshness.isFresh(state.locationTimestampMs, now)) {
                com.sentinelr8.engine.intelligence.PatrolSpotLearner.ahead(
                    SentinelServiceController.latestPatrolSpots,
                    state.currentLatitude,
                    state.currentLongitude,
                    state.headingDegrees.toDouble().takeIf { state.headingValid }
                )
            } else {
                null
            }
            if (state.patrolSpotAhead?.spot != spotAhead?.spot ||
                (spotAhead != null && kotlin.math.abs((state.patrolSpotAhead?.meters ?: 0.0) - spotAhead.meters) > 25.0)
            ) {
                SentinelServiceController.updateHudState { it.copy(patrolSpotAhead = spotAhead) }
            }
            if (spotAhead != null) {
                patrolSpotAnnouncer.onKey(spotAhead.spot, com.sentinelr8.engine.intelligence.PatrolSpotPhrase.PHRASE, now)
            }
            patrolSpotAnnouncer.tick(now) { phrase ->
                audioEngine.speakStatus(phrase, settings).also {
                    if (it == StatusSpeech.SPOKEN) Log.i(TAG, "Patrol spot: \"$phrase\"")
                }
            }
            whatIsItPending?.let { (phrase, giveUpAt) ->
                if (now > giveUpAt) {
                    whatIsItPending = null
                } else if (audioEngine.speakStatus(phrase, settings) != StatusSpeech.BUSY) {
                    whatIsItPending = null
                }
            }
        }

        // Drive history (each optional): trip breadcrumb, R8 encounters, remembered police reports.
        runGuarded(TAG, "Drive history") {
            if (!scanningStarted) return@runGuarded
            val st = SentinelServiceController.hudState.value
            driveHistory.onTick(
                settings = st.settings,
                lat = st.currentLatitude,
                lng = st.currentLongitude,
                speedMph = st.speedMph,
                headingDeg = st.headingDegrees.takeIf { st.headingValid },
                gpsFresh = GpsFreshness.isFresh(st.locationTimestampMs, now),
                nowMs = now,
                activeThreats = snapshot.activeThreats,
                crowdAlerts = SentinelServiceController.latestCrowdAlerts
            )
        }

        // R8 history and encounter recaps (each optional).
        runGuarded(TAG, "R8 insights") {
            if (!scanningStarted) return@runGuarded
            val st = SentinelServiceController.hudState.value
            val settings = st.settings
            val hotspot = if (settings.r8HotspotMemoryEnabled && GpsFreshness.isFresh(st.locationTimestampMs, now)) {
                com.sentinelr8.engine.intelligence.R8HotspotIndex.ahead(
                    SentinelServiceController.latestR8Hotspots,
                    st.currentLatitude,
                    st.currentLongitude,
                    st.headingDegrees.toDouble().takeIf { st.headingValid }
                )
            } else {
                null
            }
            if (st.r8HotspotAhead?.hotspot != hotspot?.hotspot ||
                (hotspot != null && kotlin.math.abs((st.r8HotspotAhead?.meters ?: 0.0) - hotspot.meters) > 25.0)
            ) {
                SentinelServiceController.updateHudState { it.copy(r8HotspotAhead = hotspot) }
            }
            if (hotspot != null) {
                val band = com.sentinelr8.engine.trip.TripSummaries.bandLabel(hotspot.hotspot.band)
                r8HotspotAnnouncer.onKey(hotspot.hotspot, band.replaceFirstChar { it.uppercase() } + " history ahead.", now)
            }
            r8HotspotAnnouncer.tick(now) { phrase -> audioEngine.speakStatus(phrase, settings) }

            if (settings.r8CorroborationEnabled) {
                snapshot.activeThreats.firstOrNull { it.source == SignalSource.UNIDEN_R8 && it.enforcementCorroborated }?.let {
                    corroborationAnnouncer.onKey(it.id, com.sentinelr8.engine.intelligence.EnforcementCorroboration.phrase(it), now)
                }
            }
            corroborationAnnouncer.tick(now) { phrase ->
                audioEngine.speakStatus(phrase, settings).also {
                    if (it == StatusSpeech.SPOKEN) Log.i(TAG, "Corroboration: \"$phrase\"")
                }
            }

            val recaps = recapTracker.update(snapshot.activeThreats, now)
            val shown = st.lastRecap
            val recap = if (!settings.encounterRecapEnabled) null else recaps.lastOrNull()
                ?: shown?.takeIf { now - it.endedAtMs < com.sentinelr8.engine.intelligence.EncounterRecapTracker.SHOW_MS }
            val voltage = SentinelServiceController.latestR8Voltage(now).takeIf { settings.r8VoltageEnabled && settings.unidenR8Enabled }
            if (recap != shown || voltage != st.r8Voltage) {
                SentinelServiceController.updateHudState { it.copy(lastRecap = recap, r8Voltage = voltage) }
            }
        }

        // Pacing (optional): a unit that keeps up with the car is said once.
        runGuarded(TAG, "Pacing") {
            val settings = SentinelServiceController.hudState.value.settings
            if (!scanningStarted || !settings.pacingAlertsEnabled) return@runGuarded
            pacingAnnouncer.onThreats(snapshot.activeThreats, now)
            pacingAnnouncer.tick { phrase ->
                audioEngine.speakStatus(phrase, settings).also {
                    if (it == StatusSpeech.SPOKEN) Log.i(TAG, "Pacing: \"$phrase\"")
                }
            }
        }

        // Thermal / power governor (optional): turns scanning down when the phone is hot or the battery low.
        runGuarded(TAG, "Power governor") {
            if (!scanningStarted) return@runGuarded
            val settings = SentinelServiceController.hudState.value.settings
            if (!settings.powerGovernorEnabled) {
                if (powerGovernor.state != PowerState.NORMAL || powerPlan.level != PowerLevel.NORMAL) {
                    powerGovernor.reset()
                    powerAnnouncer.reset()
                    applyPowerState(PowerState.NORMAL, null)
                }
                return@runGuarded
            }
            if (now - lastPowerReadMs >= POWER_READ_INTERVAL_MS) {
                lastPowerReadMs = now
                val inputs = readPowerInputs()
                val before = powerGovernor.state
                val after = powerGovernor.update(inputs, now)
                if (after != before) {
                    Log.i(
                        TAG,
                        "Power governor: ${before.level}/${before.reason} -> ${after.level}/${after.reason} " +
                            "(thermal=${inputs.thermalStatus}, headroom=${inputs.headroom}, " +
                            "battery=${inputs.batteryPercent}%, charging=${inputs.charging}, saver=${inputs.powerSaveMode})"
                    )
                }
                applyPowerState(after, inputs.batteryPercent)
                powerAnnouncer.onState(after)
            }
            powerAnnouncer.tick { phrase ->
                audioEngine.speakStatus(phrase, settings).also {
                    if (it == StatusSpeech.SPOKEN) Log.i(TAG, "Power: \"$phrase\"")
                }
            }
        }

        // Spoken readiness check (optional): after the alert audio, so an alert always goes first.
        runGuarded(TAG, "Readiness check") {
            val state = SentinelServiceController.hudState.value
            if (!scanningStarted || !state.settings.readinessVoiceEnabled) return@runGuarded
            readinessAnnouncer.onTick(ReadinessCheck.evaluate(state, now), now) { phrase ->
                audioEngine.speakStatus(phrase, state.settings).also {
                    if (it == StatusSpeech.SPOKEN) Log.i(TAG, "Readiness: \"$phrase\"")
                }
            }
        }
    }

    /**
     * Polls adsb.lol (airplanes.live as fallback) around the car every 30 s while ADS-B is on, there
     * is a recent GPS fix and a network. Backoff on 429 / 5xx is decided by [AdsbAircraftClient].
     */
    private suspend fun adsbLoop() {
        var lastKey: String? = null
        while (serviceScope.isActive && scanningStarted) {
            try {
                val state = SentinelServiceController.hudState.value
                val settings = state.settings
                if (!settings.adsbEnabled) {
                    clearAircraft(AdsbAircraftClient.STATUS_OFF)
                    waitForAdsbWake(ADSB_DISABLED_RECHECK_MS)
                    continue
                }
                if (powerPlan.adsbPaused) {
                    setAdsbStatus(ADSB_STATUS_PAUSED_HOT)
                    waitForAdsbWake(ADSB_DISABLED_RECHECK_MS)
                    continue
                }
                val now = System.currentTimeMillis()
                val lat = state.currentLatitude
                val lng = state.currentLongitude
                val fixTs = state.locationTimestampMs
                if (lat == null || lng == null || fixTs == null || now - fixTs > ADSB_MAX_FIX_AGE_MS) {
                    setAdsbStatus(AdsbAircraftClient.STATUS_NO_GPS)
                    waitForAdsbWake(ADSB_NO_GPS_RETRY_MS)
                    continue
                }
                if (!isOnline()) {
                    setAdsbStatus(AdsbAircraftClient.STATUS_OFFLINE)
                    waitForAdsbWake(ADSB_OFFLINE_RETRY_MS)
                    continue
                }
                if (settings.adsbApiKey != lastKey) {
                    adsbClient.resetBackoff()
                    lastKey = settings.adsbApiKey
                }
                val catalog = aircraftCatalog.get()
                val result = adsbClient.poll(
                    lat = lat,
                    lon = lng,
                    radiusMiles = settings.adsbRadiusMiles,
                    maxAltitudeFt = settings.adsbMaxAltitudeFt,
                    apiKey = settings.adsbApiKey,
                    catalog = catalog,
                    nowMs = now
                )
                // A stop (and maybe a restart) while poll() was blocking: this loop's own job is
                // cancelled even if scanningStarted is true again for the new session.
                if (!scanningStarted || !currentCoroutineContext().isActive) break
                if (!SentinelServiceController.hudState.value.settings.adsbEnabled) continue
                if (result.ok) aircraftProjector.ingest(result.matched, System.currentTimeMillis())
                setAdsbStatus(result.status)
                val adsbDetails = result.matched.joinToString(" ") {
                    "${it.aircraft.hex}:${it.match.operator ?: it.aircraft.callsign ?: it.aircraft.type ?: "?"}:${it.aircraft.altBaroFt ?: "?"}ft:${it.match.kind}"
                }.ifEmpty { null }
                if (SentinelServiceController.hudState.value.settings.driveLogEnabled) {
                    driveLog.logAdsb(
                        nowMs = System.currentTimeMillis(),
                        status = result.status,
                        usableCount = result.usableCount,
                        matchedCount = result.matched.size,
                        endpoint = result.endpoint,
                        matchedDetails = adsbDetails,
                        lat = lat,
                        lon = lng
                    )
                }
                Log.i(ADSB_TAG, "poll: ${result.status} catalog=${catalog.size} usable=${result.usableCount}" +
                    " police=${result.matched.size}" +
                    result.matched.joinToString(prefix = if (result.matched.isEmpty()) "" else " [", postfix = if (result.matched.isEmpty()) "" else "]") {
                        "${it.aircraft.hex} ${it.match.operator ?: it.aircraft.callsign} ${it.aircraft.altBaroFt}ft ${it.match.kind}"
                    })
                if (result.ok) {
                    reprojectAircraft(System.currentTimeMillis())
                    SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
                }
                waitForAdsbWake(maxOf(AdsbAircraftClient.nextDelayMs(result), powerPlan.adsbMinIntervalMs))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One bad poll must not end ADS-B polling for the rest of the drive.
                Log.e(ADSB_TAG, "ADS-B polling iteration failed", e)
                delay(ADSB_OFFLINE_RETRY_MS)
            }
        }
    }

    private val sessionMeter = SessionMinuteMeter()

    /** Writes one compact session_stats row per minute of scanning (see [SessionMinuteMeter]). */
    private fun recordSessionMinute(nowMs: Long) {
        val hud = SentinelServiceController.hudState.value
        val road = roadResolver
        val minute = sessionMeter.tick(
            nowMs,
            SessionMinuteMeter.Totals(
                blePackets = SentinelServiceController.scanCounters.value.blePackets,
                wifiScans = SentinelServiceController.scanCounters.value.wifiScans,
                geocodeOk = road?.lookupsOk ?: 0,
                geocodeFailed = road?.lookupsFailed ?: 0
            )
        ) ?: return
        val screenOn = runCatching { (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive }.getOrNull()
        val stat = SessionStatEntity(
            minuteStartMs = minute.startMs,
            screenOn = screenOn,
            bleMode = when {
                !hud.bleActive -> "off"
                hud.bleScreenOffFilteredMode -> "screen-off-filtered"
                else -> "unfiltered"
            },
            blePackets = minute.delta.blePackets,
            wifiScans = minute.delta.wifiScans,
            wifiThrottled = hud.wifiThrottledDetected,
            sabreState = hud.crowdState.name,
            sabreStatus = hud.crowdStatus.take(80),
            adsbStatus = hud.adsbStatus.take(40),
            geocodeOk = minute.delta.geocodeOk,
            geocodeFailed = minute.delta.geocodeFailed,
            roadKnown = hud.currentRoadName != null,
            activeThreats = hud.activeThreats.size,
            speedMph = hud.speedMph
        )
        val repo = runCatching { com.sentinelr8.SentinelApp.repository }.getOrNull() ?: return
        ioScope.launch {
            runCatching { repo.logSessionStat(stat) }.onFailure { Log.w(TAG, "Failed to log session minute", it) }
        }
    }

    /** Looks each new radio up in the sightings log once per session (off the tick thread). */
    private fun lookUpSeenBefore(threats: List<DetectedThreat>) {
        val repo = runCatching { com.sentinelr8.SentinelApp.repository }.getOrNull() ?: return
        for (t in threats) {
            if (t.source != SignalSource.BLE && t.source != SignalSource.WIFI) continue
            if (!seenLookups.add(t.id)) continue
            ioScope.launch {
                val seen = runCatching { repo.seenBefore(t.macOrId, t.firstSeenMs - SEEN_BEFORE_EXCLUDE_MS) }
                    .onFailure { Log.w(TAG, "Seen-before lookup failed", it) }
                    .getOrNull() ?: return@launch
                if (!scanningStarted) return@launch
                SentinelServiceController.updateHudState { it.copy(seenBefore = it.seenBefore + (t.id to seen)) }
            }
        }
    }

    /** Reads out everything about [threatId] (or the top alert): the "What is it?" button. */
    fun speakWhatIsIt(threatId: String?) {
        val state = SentinelServiceController.hudState.value
        val all = state.activeThreats + state.crowdAlerts + state.aircraftAlerts
        val threat = threatId?.let { id -> all.firstOrNull { it.id == id } } ?: state.topThreat
        val phrase = AlertInsights.describe(
            threat = threat,
            isScanning = scanningStarted,
            nowMs = System.currentTimeMillis(),
            seen = threat?.let { state.seenBefore[it.id] },
            onFoot = threat != null && threat.id in state.onFootIds,
            scene = state.scene,
            currentLat = state.currentLatitude,
            currentLng = state.currentLongitude
        )
        Log.i(TAG, "What is it: \"$phrase\"")
        whatIsItPending = phrase to System.currentTimeMillis() + WHAT_IS_IT_WAIT_MS
    }

    /** One reading of heat, battery and Battery Saver. Each call is a few cheap binder calls. */
    private fun readPowerInputs(): PowerInputs {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // NaN when unsupported or polled too often; the governor ignores NaN.
            runCatching { pm?.getThermalHeadroom(POWER_HEADROOM_FORECAST_S) }.getOrNull()
        } else {
            null
        }
        return PowerInputs(
            thermalStatus = runCatching { pm?.currentThermalStatus }.getOrNull() ?: PowerManager.THERMAL_STATUS_NONE,
            headroom = headroom,
            batteryPercent = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }
                .getOrNull()?.takeIf { it in 0..100 },
            charging = runCatching { bm?.isCharging }.getOrNull() ?: true,
            powerSaveMode = runCatching { pm?.isPowerSaveMode }.getOrNull() == true
        )
    }

    /** Pushes the governor's plan to the radios and loops, and its state to the HUD. */
    private fun applyPowerState(state: PowerState, batteryPercent: Int?) {
        val plan = state.plan
        powerPlan = plan
        if (::bleScanner.isInitialized) bleScanner.setReducedPower(plan.bleBalanced)
        if (::wifiScanner.isInitialized) wifiScanner.minScanIntervalMs = plan.wifiMinIntervalMs
        val shownBattery = batteryPercent.takeIf { state.level != PowerLevel.NORMAL }
        val hud = SentinelServiceController.hudState.value
        if (hud.powerState != state || hud.batteryPercent != shownBattery) {
            SentinelServiceController.updateHudState { it.copy(powerState = state, batteryPercent = shownBattery) }
        }
    }

    /**
     * Keeps the public camera map for the area around the car while that feature is on: loads it
     * from the phone, and downloads a square that is missing or over a week old. See [CameraMapUpdater].
     */
    private suspend fun cameraMapLoop() {
        while (serviceScope.isActive && scanningStarted) {
            try {
                val state = SentinelServiceController.hudState.value
                if (!state.settings.cameraMapEnabled) {
                    if (SentinelServiceController.latestCameraMap != null) {
                        SentinelServiceController.latestCameraMap = null
                        cameraMapUpdater.reset()
                        SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
                    }
                    setCameraMapStatus("Off")
                    delay(CAMERA_MAP_IDLE_RECHECK_MS)
                    continue
                }
                // Any fix will do, however old: it only picks a square about 110 km across.
                val lat = state.currentLatitude
                val lng = state.currentLongitude
                if (lat == null || lng == null) {
                    setCameraMapStatus("Waiting for a position")
                    delay(CAMERA_MAP_IDLE_RECHECK_MS)
                    continue
                }
                val result = cameraMapUpdater.update(lat, lng, isOnline(), System.currentTimeMillis())
                if (!scanningStarted || !currentCoroutineContext().isActive) break
                if (!SentinelServiceController.hudState.value.settings.cameraMapEnabled) continue
                if (result.changed || SentinelServiceController.latestCameraMap !== result.map) {
                    SentinelServiceController.latestCameraMap = result.map
                    Log.i(CAMERA_MAP_TAG, "camera map: ${result.map.size} spots")
                    SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
                }
                setCameraMapStatus(result.status)
                delay(CAMERA_MAP_RECHECK_MS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One bad round must not end the camera map for the rest of the drive.
                Log.e(CAMERA_MAP_TAG, "camera map update failed", e)
                delay(CAMERA_MAP_RECHECK_MS)
            }
        }
    }

    private fun setCameraMapStatus(status: String) {
        if (SentinelServiceController.hudState.value.cameraMapStatus != status) {
            SentinelServiceController.updateHudState { it.copy(cameraMapStatus = status) }
        }
    }

    private suspend fun waitForAdsbWake(timeoutMs: Long) {
        withTimeoutOrNull(timeoutMs) { adsbWake.receive() }
    }

    private fun setAdsbStatus(status: String) {
        if (SentinelServiceController.hudState.value.adsbStatus != status) {
            SentinelServiceController.updateHudState { it.copy(adsbStatus = status) }
        }
    }

    /** Drops every cached aircraft (ADS-B turned off or scanning stopped). */
    private fun clearAircraft(status: String) {
        aircraftProjector.clear()
        val had = SentinelServiceController.latestAircraftAlerts.isNotEmpty()
        SentinelServiceController.latestAircraftAlerts = emptyList()
        if (had) SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
        val hud = SentinelServiceController.hudState.value
        if (hud.aircraftAlerts.isNotEmpty() || hud.adsbStatus != status) {
            SentinelServiceController.updateHudState { it.copy(aircraftAlerts = emptyList(), adsbStatus = status) }
        }
    }

    /** Re-projects cached aircraft from the current position and heading (distance, ahead/behind, bars). */
    private fun reprojectAircraft(nowMs: Long) {
        val state = SentinelServiceController.hudState.value
        if (!state.settings.adsbEnabled) {
            SentinelServiceController.latestAircraftAlerts = emptyList()
            return
        }
        val lat = state.currentLatitude ?: return
        val lng = state.currentLongitude ?: return
        // Past the grace period the car could be anywhere: keep the last projection without refining
        // it, but only while the aircraft positions behind it are still fresh (tunnel, garage).
        if (!GpsFreshness.isPositionUsable(state.locationTimestampMs, nowMs)) {
            SentinelServiceController.latestAircraftAlerts =
                expireUnprojectedAircraftAlerts(SentinelServiceController.latestAircraftAlerts, nowMs)
            return
        }
        SentinelServiceController.latestAircraftAlerts = aircraftProjector.project(
            carLat = lat,
            carLon = lng,
            headingDeg = state.headingDegrees,
            headingValid = GpsFreshness.isHeadingUsable(state.headingValid, state.locationTimestampMs, nowMs),
            radiusMiles = state.settings.adsbRadiusMiles,
            nowMs = nowMs
        )
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull() ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Crowd police reports come only from the user's SABRE plugin, over the open SABRE broadcasts. */
    private fun startSabre() {
        stopSabre()
        val transport = AndroidSabreTransport(this, callbackActivityClass = MainActivity::class.java.name)
        val client = SabreCrowdClient(
            transport = transport,
            hostPackage = packageName,
            pluginLabel = if (Edition.EXPECTS_CROWD_PLUGIN) null else "Plug-in",
            log = { Log.i(SABRE_TAG, it) },
            isHostInForeground = { SentinelServiceController.appInForeground.value }
        )
        runCatching { transport.register(client.responseActions, client::onBroadcast) }
            .onFailure { Log.w(SABRE_TAG, "Could not register SABRE reply receiver", it) }
        sabreTransport = transport
        sabreClient = client
    }

    private fun stopSabre() {
        sabreClient?.let { client -> runCatching { client.shutdown() } }
        sabreTransport?.unregister()
        sabreClient = null
        sabreTransport = null
    }

    private suspend fun crowdLoop() {
        var wasEnabled = true
        while (serviceScope.isActive && scanningStarted) {
            val client = sabreClient ?: break
            try {
                val state = SentinelServiceController.hudState.value
                if (!state.settings.crowdEnabled) {
                    if (wasEnabled) {
                        wasEnabled = false
                        client.shutdown()
                    }
                    if (SentinelServiceController.latestCrowdAlerts.isNotEmpty() || state.crowdState != CrowdLinkState.OFF) {
                        SentinelServiceController.latestCrowdAlerts = emptyList()
                        SentinelServiceController.updateHudState {
                            it.copy(crowdAlerts = emptyList(), crowdStatus = "Disabled", crowdState = CrowdLinkState.OFF)
                        }
                    }
                    delay(5_000L)
                    continue
                }
                wasEnabled = true

                val lat = state.currentLatitude
                val lng = state.currentLongitude
                val pollNow = System.currentTimeMillis()
                // No fix yet, or the last one is too old to ask the plugin about that spot.
                if (lat == null || lng == null || !GpsFreshness.isPositionUsable(state.locationTimestampMs, pollNow)) {
                    SentinelServiceController.updateHudState {
                        it.copy(crowdStatus = "Waiting for GPS", crowdState = CrowdLinkState.CONNECTING)
                    }
                    delay(4_000L)
                    continue
                }

                val result = client.poll(
                    latitude = lat,
                    longitude = lng,
                    vehicleHeadingDegrees = state.headingDegrees,
                    radiusMiles = state.settings.crowdRadiusMiles,
                    headingValid = GpsFreshness.isHeadingUsable(state.headingValid, state.locationTimestampMs, pollNow),
                    currentRoadName = state.currentRoadName,
                    sameRoadOnly = state.settings.crowdSameRoadOnly,
                    speedMph = state.speedMph,
                    lastHeadingDegrees = SentinelServiceController.retainedHeading(pollNow),
                    parkedQuietRadiusM = SentinelServiceController.crowdParkedQuietRadiusM(state.settings)
                )
                if (!scanningStarted || sabreClient !== client) break
                // Crowd alerts were switched off while the plugin was answering: drop the answer,
                // or the reports would be shown (and voiced) again until the next 30 s poll.
                if (!SentinelServiceController.hudState.value.settings.crowdEnabled) continue
                val onRouteAlerts = result.alerts.filter { it.routeRelevance == RouteRelevance.ON_ROUTE }
                val displayCrowdStatus = formatCrowdStatus(result.status, result.alerts.size, onRouteAlerts.size)
                SentinelServiceController.latestCrowdAlerts = result.alerts
                SentinelServiceController.updateHudState {
                    // crowdAlerts on the HUD come from refreshHudFromEngine below (mutes/lockouts applied).
                    it.copy(crowdStatus = displayCrowdStatus, crowdState = result.state)
                }
                Log.i(SABRE_TAG, "poll: ${result.state} \"$displayCrowdStatus\" police_in_radius=${result.alerts.size} on_route=${onRouteAlerts.size}" +
                    " road=\"${state.currentRoadName ?: "?"}\"" +
                    result.alerts.joinToString(prefix = if (result.alerts.isEmpty()) "" else " [", postfix = if (result.alerts.isEmpty()) "" else "]") {
                        "${it.displayName} ${it.distanceMeters?.toInt()}m ${it.trend} ${it.routeRelevance}"
                    })
                if (state.settings.driveLogEnabled) {
                    // " | " between items: report names contain spaces.
                    val onRouteSummary = onRouteAlerts.joinToString(" | ") { a ->
                        val dist = a.distanceMeters?.toInt()?.let { "${it}m" } ?: "?m"
                        val hdg = a.bearingDegrees?.toInt()?.let { "brg=$it" } ?: "brg=?"
                        "${a.id.takeLast(8)}:${a.displayName}:$hdg:$dist:${a.trend}"
                    }.ifEmpty { null }
                    driveLog.enqueue(
                        DriveLogFormat.crowdLine(
                            nowMs = System.currentTimeMillis(),
                            status = displayCrowdStatus,
                            alertCount = result.alerts.size,
                            lat = lat,
                            lon = lng,
                            road = state.currentRoadName,
                            headingDeg = if (GpsFreshness.isHeadingUsable(state.headingValid, state.locationTimestampMs, pollNow)) {
                                state.headingDegrees
                            } else {
                                SentinelServiceController.retainedHeading(pollNow)
                            },
                            speedMph = state.speedMph,
                            onRouteCount = onRouteAlerts.size,
                            onRouteDetails = onRouteSummary,
                            parked = SentinelServiceController.stationary.isParked
                        )
                    )
                }
                SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
                delay(
                    (if (result.state == CrowdLinkState.OK) CROWD_POLL_INTERVAL_MS else CROWD_RETRY_INTERVAL_MS) *
                        powerPlan.crowdIntervalFactor.coerceAtLeast(1)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One bad poll must not end crowd polling for the rest of the drive.
                Log.e(SABRE_TAG, "crowd polling iteration failed", e)
                delay(CROWD_RETRY_INTERVAL_MS)
            }
        }
    }

    /**
     * Re-projects the cached crowd reports from the current position, heading and road every tick,
     * so distance, ahead/behind and the same-road verdict never lag a 30 s poll.
     */
    private fun reprojectCrowd(nowMs: Long) {
        val client = sabreClient ?: return
        val state = SentinelServiceController.hudState.value
        if (!state.settings.crowdEnabled) return
        val lat = state.currentLatitude
        val lng = state.currentLongitude
        if (lat == null || lng == null || !GpsFreshness.isPositionUsable(state.locationTimestampMs, nowMs)) {
            // No usable position to re-project from: keep the last projection, but never past the
            // 2.5 min report retention, or a stale ON_ROUTE report would stay listed (and voiceable)
            // for as long as GPS is lost.
            val current = SentinelServiceController.latestCrowdAlerts
            val kept = expireUnprojectedCrowdAlerts(current, nowMs)
            if (kept.size != current.size) SentinelServiceController.latestCrowdAlerts = kept
            return
        }
        SentinelServiceController.latestCrowdAlerts = client.reproject(
            latitude = lat,
            longitude = lng,
            vehicleHeadingDegrees = state.headingDegrees,
            headingValid = GpsFreshness.isHeadingUsable(state.headingValid, state.locationTimestampMs, nowMs),
            radiusMiles = state.settings.crowdRadiusMiles,
            currentRoadName = state.currentRoadName,
            sameRoadOnly = state.settings.crowdSameRoadOnly,
            nowMs = nowMs,
            speedMph = state.speedMph,
            lastHeadingDegrees = SentinelServiceController.retainedHeading(nowMs),
            parkedQuietRadiusM = SentinelServiceController.crowdParkedQuietRadiusM(state.settings)
        )
    }

    private fun stopAllScanning() {
        val wasScanning = scanningStarted
        // Under the notification lock: no notification post or wake-lock renewal from a tick
        // that is still finishing can follow this point (see updateNotification).
        synchronized(notificationLock) { scanningStarted = false }
        readinessAnnouncer.reset()
        SentinelServiceController.stationary.reset()
        pacingAnnouncer.reset()
        sceneAnnouncer.reset()
        patrolSpotAnnouncer.reset()
        if (Edition.GUIDES_NEW_USERS) ScanSessionWatch.onStopped(this)
        areaAnnouncer.reset()
        SentinelServiceController.areaActivity.reset()
        r8HotspotAnnouncer.reset()
        corroborationAnnouncer.reset()
        recapTracker.reset()
        carProjection.stop()
        runCatching { driveHistory.stop(SentinelServiceController.hudState.value.settings, System.currentTimeMillis()) }
            .onFailure { Log.w(TAG, "Drive history stop failed", it) }
        seenLookups.clear()
        whatIsItPending = null
        SentinelServiceController.updateHudState {
            it.copy(
                areaActivity = false, seenBefore = emptyMap(), scene = null, onFootIds = emptySet(), patrolSpotAhead = null,
                r8HotspotAhead = null, lastRecap = null, r8Voltage = null
            )
        }
        powerGovernor.reset()
        powerAnnouncer.reset()
        lastPowerReadMs = 0L
        applyPowerState(PowerState.NORMAL, null)
        mainHandler.removeCallbacks(carDisconnectStop)
        jobs.forEach { it.cancel() }
        jobs.clear()
        roadResolver?.reset()
        roadResolver = null

        while (observationChannel.tryReceive().isSuccess) Unit
        if (::bleScanner.isInitialized) {
            bleScanner.rawSink = null
            bleScanner.stop()
        }
        if (::wifiScanner.isInitialized) {
            wifiScanner.rawSink = null
            wifiScanner.stop()
        }
        driveLog.stop()
        sessionMeter.reset()
        SentinelServiceController.lastValidHeadingDeg = null
        SentinelServiceController.lastValidHeadingMs = 0L
        stopSabre()
        com.sentinelr8.engine.diagnostics.DriveProbe.stop()
        com.sentinelr8.engine.diagnostics.ListenerRanger.stop()
        com.sentinelr8.engine.diagnostics.DevPins.alertSink = null
        if (::rttEngine.isInitialized) rttEngine.stop()
        if (::r8MuteSender.isInitialized) r8MuteSender.stop()
        if (::r8Client.isInitialized) r8Client.stop()
        if (::locationTracker.isInitialized) locationTracker.stop()
        unregisterNetworkCallback()
        unregisterScreenReceiver()
        releaseWakeLock()

        if (wasScanning) {
            val state = SentinelServiceController.hudState.value
            logSightings(sightingAccumulator.flushAll(System.currentTimeMillis(), state.currentLatitude, state.currentLongitude))
        }
        if (::audioEngine.isInitialized) audioEngine.onTopThreatUpdate(null, SentinelServiceController.hudState.value.settings, false)
        SentinelServiceController.fusionEngine.clear()
        SentinelServiceController.latestCrowdAlerts = emptyList()
        SentinelServiceController.latestR8Alerts = emptyList()
        SentinelServiceController.latestAircraftAlerts = emptyList()
        aircraftProjector.clear()
        lastAdsbConfig = null

        SentinelServiceController.updateHudState {
            it.copy(
                isScanning = false,
                bleActive = false,
                wifiActive = false,
                activeThreats = emptyList(),
                crowdAlerts = emptyList(),
                aircraftAlerts = emptyList(),
                adsbStatus = "Idle",
                topThreat = null,
                crowdStatus = "Idle",
                crowdState = CrowdLinkState.OFF,
                unidenR8Status = "Off",
                bleScreenOffFilteredMode = false,
                currentRoadName = null,
                gpsStale = false
            )
        }
    }

    /** Opt-in drive log: every Wi-Fi result, BLE throttled to one line per device per second. */
    private fun logDriveObservation(obs: RawSignalObservation, state: SentinelHudState) {
        if (obs.source == SignalSource.BLE && !driveLogThrottle.allow(obs.macOrId, obs.timestampMs)) return
        // Same "not police" names as the live engine: one shared cache entry, and the log agrees
        // with what actually alerted.
        val matched = SignatureMatcher.matchDetailed(
            obs, SentinelServiceController.latestRules, state.settings.civilianSsids
        )?.rule?.id
        driveLog.enqueue(
            DriveLogFormat.observationLine(obs, state.currentLatitude, state.currentLongitude, state.speedMph, matched)
        )
    }

    private fun logSightings(records: List<com.sentinelr8.domain.model.SightingRecord>) {
        if (records.isEmpty()) return
        val repo = runCatching { com.sentinelr8.SentinelApp.repository }.getOrNull() ?: return
        val hasFixedSiteCandidate = records.any {
            it.category == ThreatCategory.FIXED_ALPR || it.category == ThreatCategory.CUSTOM ||
                it.category == ThreatCategory.MOBILE_PATROL_ROUTER
        }
        ioScope.launch {
            runCatching { repo.logSightings(records) }.onFailure { batchError ->
                // Fall back to one row at a time so one bad row cannot lose the whole batch.
                Log.w(TAG, "Batch sighting insert failed; retrying row by row", batchError)
                for (r in records) {
                    runCatching { repo.logSighting(r) }.onFailure { Log.w(TAG, "Failed to log sighting", it) }
                }
            }
            if (hasFixedSiteCandidate) {
                SentinelServiceController.refreshKnownSites()
            }
        }
    }

    private fun startLocationTracking() {
        locationTracker.start { loc ->
            SentinelServiceController.onLocationUpdate(loc)
            // Only crowd filtering needs the road: no geocoder traffic while crowd alerts are off.
            // The first fix can be the last-known seed, hours old: never geocode a stale position.
            if (RoadLookupPolicy.wanted(SentinelServiceController.hudState.value) &&
                GpsFreshness.isFresh(loc.timestampMs, System.currentTimeMillis())
            ) {
                roadResolver?.onLocation(loc.latitude, loc.longitude, speedMph = loc.speedMph)
            }
        }
    }

    /**
     * The system restarted the service in the background and refused its location type, so the
     * scanners are running blind. Says so in a notification; opening the app fixes it
     * ([restoreLocationForeground]).
     */
    private fun updateLocationRestartWarning() {
        if (foregroundHasLocation || !scanningStarted) {
            cancelLocationRestartWarning()
            return
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val open = PendingIntent.getActivity(
            this, 4,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val warning = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("${Edition.APP_NAME} is scanning without GPS")
            .setContentText("Tap to open ${Edition.SHORT_NAME} and restore location, lockouts and crowd alerts.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(LOCATION_WARNING_NOTIFICATION_ID, warning) }
            .onFailure { Log.w(TAG, "Unable to post the location warning", it) }
    }

    private fun cancelLocationRestartWarning() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.cancel(LOCATION_WARNING_NOTIFICATION_ID) }
    }

    /** Main thread, app visible: re-enter the foreground with the location type and restart fixes. */
    private fun restoreLocationForeground() {
        if (destroyed || !scanningStarted || foregroundHasLocation) return
        if (!startForegroundCompat(buildNotification())) return
        if (foregroundHasLocation) restartLocationTracking()
        updateLocationRestartWarning()
    }

    private fun restartLocationTracking() {
        Log.i(TAG, "Location foreground type restored")
        locationTracker.stop()
        startLocationTracking()
        // The BLE stack decides once, when a scan starts, whether that scan may deliver results
        // (location access). A scan started while location was withheld stays empty: restart it.
        bleScanner.refreshScan()
    }

    /**
     * A network coming up (Wi-Fi to cellular on leaving the driveway, signal back after a dead
     * spot) wakes the ADS-B loop at once instead of leaving it to finish a retry delay.
     */
    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                adsbWake.trySend(Unit)
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
            .onSuccess { networkCallback = callback }
            .onFailure { Log.w(TAG, "Unable to watch the network", it) }
    }

    private fun unregisterNetworkCallback() {
        val callback = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { cm.unregisterNetworkCallback(callback) }
    }

    /**
     * Called on the main thread at start and hourly from the tick thread. Checked under the
     * notification lock so a tick that is still finishing after Stop cannot take the lock again
     * (it would keep the CPU awake for up to [WAKE_LOCK_TIMEOUT_MS] after scanning ended).
     */
    private fun acquireWakeLock() {
        synchronized(notificationLock) {
            if (!scanningStarted || destroyed) return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val lock = wakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "${Edition.TOKEN}:scan").also {
                it.setReferenceCounted(false)
                wakeLock = it
            }
            // Timed so a crashed process can never hold the CPU awake forever; renewed hourly by the tick.
            lock.acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        synchronized(notificationLock) {
            try {
                wakeLock?.takeIf { it.isHeld }?.release()
            } catch (t: Throwable) {
                Log.w(TAG, "Error releasing wake lock", t)
            }
        }
    }

    private fun isBluetoothOff(): Boolean {
        val manager = getSystemService(BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        return manager?.adapter?.let { !it.isEnabled } ?: false
    }

    private fun isBatteryUnrestricted(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> bleScanner.setScreenOn(false)
                    Intent.ACTION_SCREEN_ON -> bleScanner.setScreenOn(true)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiver = receiver
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        bleScanner.setScreenOn(pm?.isInteractive ?: true)
    }

    private fun unregisterScreenReceiver() {
        screenReceiver?.let { r ->
            try {
                unregisterReceiver(r)
            } catch (t: Throwable) {
                Log.w(TAG, "Error unregistering screen receiver", t)
            }
        }
        screenReceiver = null
    }

    /**
     * Tries LOCATION+CONNECTED_DEVICE, then each alone (LOCATION only in an edition without the R8
     * bridge, the one feature that is a connected device). Never calls the untyped overload: on API 34+
     * that uses every manifest type and throws again. Returns false if no variant is allowed.
     */
    private fun startForegroundCompat(notification: Notification): Boolean {
        // The notification posted here is built fresh: the next update must not be skipped as
        // "unchanged" because an older session last posted the same key.
        lastNotificationKey = null
        val location = hasAnyLocation()
        val bluetooth = Edition.HAS_R8_BRIDGE && hasBluetoothScan()
        val candidates = buildList {
            if (location && bluetooth) {
                add(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            }
            if (location) add(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            if (bluetooth) add(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        }
        for (type in candidates) {
            try {
                startForeground(NOTIFICATION_ID, notification, type)
                foregroundHasLocation = !location || (type and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) != 0
                return true
            } catch (t: Throwable) {
                // SecurityException (type prerequisites) or ForegroundServiceStartNotAllowedException.
                Log.w(TAG, "startForeground rejected for type=$type", t)
            }
        }
        return false
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "${Edition.APP_NAME} Active Scan",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live RF threat scanning status and quick mute controls"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Re-posts only when the visible content changed (it used to rebuild every second), and only
     * while scanning. The tick (a background thread) and settings changes call this; a post that
     * landed after Stop's stopForeground(REMOVE) would leave an ongoing "Armed" notification behind
     * with no service. [stopAllScanning] clears [scanningStarted] under the same lock, so once it
     * returns no post can follow.
     */
    private fun updateNotification(force: Boolean = false) {
        synchronized(notificationLock) {
            if (!scanningStarted || destroyed) return
            val content = notificationContent()
            val key = content.toString()
            if (!force && key == lastNotificationKey) return
            lastNotificationKey = key
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            try {
                manager.notify(NOTIFICATION_ID, buildNotification(content))
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to post notification", t)
            }
        }
    }

    private data class NotificationContent(
        val title: String,
        val subtitle: String,
        val muted: Boolean,
        val canLockout: Boolean,
        /** Live Update chip text (Android 16+, opt-in), null when the notification is not promoted. */
        val chip: String? = null
    )

    private fun notificationContent(): NotificationContent {
        val state = SentinelServiceController.hudState.value
        val top = state.topThreat
        val title = when {
            top != null -> ScanNotificationText.alertTitle(top)
            state.areaActivity -> AreaActivityMonitor.PHRASE
            else -> "${Edition.APP_NAME} · Armed"
        }
        val subtitle = if (top != null) {
            ScanNotificationText.alertSubtitle(top)
        } else {
            val radios = buildList {
                if (state.bleActive) add("BLE")
                if (state.wifiActive) add("Wi-Fi")
            }.joinToString("+").ifEmpty { "Standby" }
            val mutedTag = if (state.settings.masterMuted) " · MUTED" else ""
            "$radios active · ${(state.speedMph / 5).toInt() * 5} MPH$mutedTag"
        }
        val canLockout = top != null && ScanNotificationText.canLockOut(top)
        return NotificationContent(
            title, subtitle, state.settings.masterMuted, canLockout,
            chip = LiveUpdateChip.chipFor(top, state.settings)
        )
    }

    private fun buildNotification(content: NotificationContent = notificationContent()): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        fun servicePending(requestCode: Int, action: String): PendingIntent = PendingIntent.getService(
            this,
            requestCode,
            Intent(this, SentinelScanService::class.java).apply { this.action = action },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(content.title)
            .setContentText(content.subtitle)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Edition.SCAN_NOTIFICATION_CATEGORY)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentPending)
            .addAction(0, if (content.muted) "Unmute" else "Mute", servicePending(1, ACTION_TOGGLE_MUTE))
        if (content.canLockout) builder.addAction(0, "Lock out", servicePending(3, ACTION_LOCKOUT_TOP))
        builder.addAction(0, "Stop", servicePending(2, ACTION_STOP))
        val notification = builder.build()
        val chip = content.chip
        return if (chip != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            promoteToLiveUpdate(notification, chip)
        } else {
            notification
        }
    }

    /**
     * Android 16 Live Update: asks the system to promote the (ongoing, titled, plain-style) scan
     * notification, which puts [chip] in the status bar. The system decides: if the user turned
     * Live Updates off for Sentinel, it stays an ordinary notification.
     */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun promoteToLiveUpdate(notification: Notification, chip: String): Notification =
        runCatching {
            val builder = Notification.Builder.recoverBuilder(this, notification)
            // API 36 has no builder method for the request; it is this extra (what
            // NotificationCompat.Builder.setRequestPromotedOngoing writes on Android 16).
            builder.extras.putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
            builder.setShortCriticalText(chip).build()
        }.onFailure { Log.w(TAG, "Live Update promotion failed", it) }.getOrDefault(notification)

    /** Vibrating per-alert notification that Wear OS mirrors to the watch (opt-in). */
    private fun postWatchBuzz(threat: DetectedThreat) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.createNotificationChannel(
            NotificationChannel(WATCH_CHANNEL_ID, "${Edition.APP_NAME} watch buzz", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Strong patrol alerts, so a paired watch vibrates. No sound."
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
                setShowBadge(false)
            }
        )
        val open = PendingIntent.getActivity(
            this, 6,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, WATCH_CHANNEL_ID)
            .setContentTitle(threat.displayName)
            .setContentText(ScanNotificationText.alertSubtitle(threat))
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(WATCH_BUZZ_TIMEOUT_MS)
            .setCategory(Edition.SCAN_NOTIFICATION_CATEGORY)
            .build()
        runCatching { manager.notify(WATCH_BUZZ_NOTIFICATION_ID, notification) }
            .onFailure { Log.w(TAG, "Watch buzz failed", it) }
    }

    companion object {
        private const val TAG = "SentinelScanService"
        /** Outlives the service so the final sighting flush on stop is not cancelled with it. */
        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private const val CHANNEL_ID = "sentinel_r8_scan"
        private const val NOTIFICATION_ID = 8088
        private const val SABRE_TAG = "SentinelSabre"
        private const val ADSB_TAG = "SentinelAdsb"
        /** Don't send a position older than this to the aggregator (and don't burn quota on it). */
        private const val ADSB_MAX_FIX_AGE_MS = 120_000L
        private const val ADSB_NO_GPS_RETRY_MS = 5_000L
        private const val CAMERA_MAP_TAG = "CameraMap"
        private const val CAMERA_MAP_IDLE_RECHECK_MS = 5_000L
        private const val CAMERA_MAP_RECHECK_MS = 60_000L
        private const val ADSB_OFFLINE_RETRY_MS = 15_000L
        private const val ADSB_DISABLED_RECHECK_MS = 30_000L
        /** Each fetch makes the plugin query its sources, so poll gently. */
        private const val CROWD_POLL_INTERVAL_MS = 30_000L
        /** Retry sooner while waiting for the plugin (e.g. for the user to tap Allow). */
        private const val CROWD_RETRY_INTERVAL_MS = 15_000L
        private const val BLE_REFRESH_INTERVAL_MS = 25 * 60 * 1_000L
        /** Max |observation time - GPS fix time| for stamping the fix onto an RF sample used for 2D geometry. */
        private const val RF_SAMPLE_POSITION_MAX_SKEW_MS = 3_000L
        private const val WAKE_LOCK_TIMEOUT_MS = 2 * 60 * 60 * 1_000L
        private const val R8_REFRESH_MIN_INTERVAL_MS = 250L
        private const val LOCATION_WARNING_NOTIFICATION_ID = 8089
        private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
        private const val POWER_READ_INTERVAL_MS = 5_000L
        /** Sightings logged this close before an alert's first packet belong to the same encounter. */
        private const val SEEN_BEFORE_EXCLUDE_MS = 60_000L
        private const val WHAT_IS_IT_WAIT_MS = 8_000L
        private const val POWER_HEADROOM_FORECAST_S = 10
        private const val ADSB_STATUS_PAUSED_HOT = "ADS-B paused (phone hot)"
        private const val WATCH_CHANNEL_ID = "sentinel_r8_watch"
        private const val WATCH_BUZZ_NOTIFICATION_ID = 8091
        private const val WATCH_BUZZ_TIMEOUT_MS = 60_000L

        const val ACTION_START = "com.sentinelr8.action.START_SCAN"
        /** On [ACTION_START]: started by a car automation, not by the driver. */
        const val EXTRA_AUTOMATIC = "com.sentinelr8.extra.AUTOMATIC"
        const val ACTION_STOP = "com.sentinelr8.action.STOP_SCAN"
        const val ACTION_TOGGLE_MUTE = "com.sentinelr8.action.TOGGLE_MUTE"
        const val ACTION_LOCKOUT_TOP = "com.sentinelr8.action.LOCKOUT_TOP"

        internal fun formatCrowdStatus(rawStatus: String, totalAlerts: Int, onRouteCount: Int): String {
            if (totalAlerts <= 0 || !rawStatus.contains("Live")) return rawStatus
            return rawStatus.replace(Regex("""\b\d+\s+Police\b"""), "$onRouteCount/$totalAlerts On-Route")
        }
    }
}
