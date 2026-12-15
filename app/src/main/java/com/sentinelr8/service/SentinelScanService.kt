package com.sentinelr8.service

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
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.sentinelr8.MainActivity
import com.sentinelr8.data.LockoutSuggestion
import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.engine.audio.SentinelAudioEngine
import com.sentinelr8.engine.crowd.WazeCrowdClient
import com.sentinelr8.engine.intelligence.FusionSnapshot
import com.sentinelr8.engine.intelligence.ObservationOutcome
import com.sentinelr8.engine.intelligence.SightingAccumulator
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import com.sentinelr8.engine.location.GeoMath
import com.sentinelr8.engine.location.LocationTracker
import com.sentinelr8.engine.location.LocationUpdate
import com.sentinelr8.engine.scanner.BleThreatScanner
import com.sentinelr8.engine.scanner.WifiThreatScanner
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

enum class LockoutResult { SAVED, PENDING_GPS, REMOVED }

/**
 * App-wide controller. Bound to the repository at process start ([bind]) so settings, rules and
 * lockouts are correct before the service ever runs; the repository is the single source of truth.
 */
object SentinelServiceController {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _hudState = MutableStateFlow(SentinelHudState())
    val hudState: StateFlow<SentinelHudState> = _hudState.asStateFlow()

    private val _rules = MutableStateFlow(DefaultSignatureCatalog.defaultRules)
    val rules: StateFlow<List<SignatureRule>> = _rules.asStateFlow()

    internal val fusionEngine = ThreatFusionEngine()

    @Volatile internal var latestLockouts: List<LockoutEntry> = emptyList()
    @Volatile internal var latestWazeAlerts: List<DetectedThreat> = emptyList()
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
                refreshHudFromEngine()
            }
        }
        controllerScope.launch {
            repo.observeEffectiveRules().collect { rules -> _rules.value = rules }
        }
    }

    fun startScanning(context: Context) {
        val intent = Intent(context, SentinelScanService::class.java).apply {
            action = SentinelScanService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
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

    fun toggleMasterMute() {
        val target = !_hudState.value.settings.masterMuted
        updateSettings { it.copy(masterMuted = target) }
    }

    /** Tap once to mute for 5 minutes; tap again to unmute. */
    fun toggleThreatMute(macOrId: String) {
        if (fusionEngine.isMuted(macOrId)) fusionEngine.unmuteThreat(macOrId) else fusionEngine.muteThreatTemporarily(macOrId)
        refreshHudFromEngine()
    }

    /**
     * Toggles a lockout: removes it when the threat is already locked out here, otherwise saves
     * one at the threat's peak position. Without any GPS fix the lockout is queued and saved at
     * the next fix instead of being stored at 0,0.
     */
    fun lockoutThreat(threat: DetectedThreat): LockoutResult {
        val state = _hudState.value
        val radius = state.settings.lockoutRadiusMeters
        val mac = threat.macOrId.uppercase(Locale.US)

        val here = usablePosition(state)
        val existing = latestLockouts.filter { l ->
            l.macOrId.equals(mac, ignoreCase = true) && (here == null ||
                GeoMath.distanceMeters(here.first, here.second, l.latitude, l.longitude) <= l.radiusMeters)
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
                if (pendingLockouts.none { it.macOrId.equals(mac, true) }) pendingLockouts += threat
                _hudState.update { it.copy(pendingLockoutCount = pendingLockouts.size) }
            }
            return LockoutResult.PENDING_GPS
        }
        saveLockout(mac, threat.displayName, lat, lng, radius)
        return LockoutResult.SAVED
    }

    fun lockoutTopThreat(): LockoutResult? {
        val top = _hudState.value.topThreat ?: return null
        if (top.source == SignalSource.WAZE) return null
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

    fun toggleWaze(enabled: Boolean) {
        updateSettings { it.copy(wazeEnabled = enabled) }
        if (!enabled) {
            latestWazeAlerts = emptyList()
            _hudState.update { it.copy(wazeAlerts = emptyList(), wazeStatus = "Disabled") }
            refreshHudFromEngine()
        }
    }

    fun updateSettings(transform: (SentinelSettings) -> SentinelSettings) {
        val repo = repository
        val updated = repo?.updateSettings(transform) ?: transform(_hudState.value.settings)
        _hudState.update { it.copy(settings = updated) }
        refreshHudFromEngine()
    }

    internal fun onLocationUpdate(loc: LocationUpdate) {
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
                    saveLockout(t.macOrId.uppercase(Locale.US), t.displayName, loc.latitude, loc.longitude,
                        _hudState.value.settings.lockoutRadiusMeters)
                }
            }
        }
    }

    fun triggerTestAlert() {
        val now = System.currentTimeMillis()
        val state = _hudState.value
        val simulatedAxon = DetectedThreat(
            id = "TEST:AXON_SIGNAL",
            macOrId = "DE:AD:BE:EF:00:01",
            displayName = "Axon Signal Sidearm (TEST)",
            vendor = "Axon Enterprise",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            confidence = ConfidenceLevel.HIGH,
            source = SignalSource.BLE,
            rawRssi = -48,
            smoothedRssi = -48.0,
            signalBars = 7,
            trend = ApproachTrend.APPROACHING,
            firstSeenMs = now,
            lastSeenMs = now,
            latitude = state.currentLatitude,
            longitude = state.currentLongitude,
            matchEvidence = "TEST",
            spokenLabel = "Axon signal test"
        )
        val simulatedFlock = DetectedThreat(
            id = "TEST:FLOCK_ALPR",
            macOrId = "B4:1E:52:00:00:02",
            displayName = "Flock Safety ALPR (TEST)",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            confidence = ConfidenceLevel.MEDIUM,
            source = SignalSource.WIFI,
            rawRssi = -71,
            smoothedRssi = -71.0,
            signalBars = 4,
            trend = ApproachTrend.STEADY,
            firstSeenMs = now,
            lastSeenMs = now,
            latitude = state.currentLatitude,
            longitude = state.currentLongitude,
            matchEvidence = "TEST",
            spokenLabel = "Flock camera test"
        )

        fusionEngine.injectSimulatedThreats(listOf(simulatedAxon, simulatedFlock), durationMs = 8_000L, nowMs = now)
        refreshHudFromEngine(triggerAudio = true)

        testAlertCleanupJob?.cancel()
        testAlertCleanupJob = controllerScope.launch {
            delay(8_200L)
            refreshHudFromEngine(triggerAudio = true)
        }
    }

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

    internal fun evaluateNow(nowMs: Long = System.currentTimeMillis()): FusionSnapshot {
        val current = _hudState.value
        val pos = usablePosition(current, nowMs)
        val gpsFresh = current.locationTimestampMs?.let { nowMs - it <= GPS_FRESH_MS } ?: false
        return fusionEngine.evaluate(
            settings = current.settings,
            lockouts = latestLockouts,
            currentLat = pos?.first,
            currentLng = pos?.second,
            speedMph = current.speedMph,
            wazeAlerts = latestWazeAlerts,
            nowMs = nowMs,
            gpsFresh = gpsFresh
        )
    }

    internal fun refreshHudFromEngine(triggerAudio: Boolean = false): FusionSnapshot {
        val snapshot = evaluateNow()
        _hudState.update {
            it.copy(
                activeThreats = snapshot.activeThreats,
                wazeAlerts = latestWazeAlerts,
                topThreat = snapshot.topThreat,
                quietRideActive = snapshot.quietRideActive
            )
        }
        if (triggerAudio) {
            activeService?.notifyAudioForTopThreat(snapshot.topThreat, _hudState.value.settings, snapshot.quietRideActive)
        }
        return snapshot
    }

    private const val TAG = "SentinelServiceCtrl"
    const val GPS_FRESH_MS = 10_000L
    const val LOCKOUT_GPS_GRACE_MS = 120_000L
}

class SentinelScanService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var bleScanner: BleThreatScanner
    private lateinit var wifiScanner: WifiThreatScanner
    private lateinit var locationTracker: LocationTracker
    private lateinit var audioEngine: SentinelAudioEngine
    private val wazeClient = WazeCrowdClient()
    private val sightingAccumulator = SightingAccumulator()

    /** Packets are matched off the main thread; under a flood the oldest are dropped, never the UI. */
    private val observationChannel = Channel<RawSignalObservation>(
        capacity = 1024,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    private var scanningStarted = false
    private var jobs = mutableListOf<Job>()
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var lastNotificationKey: String? = null

    override fun onCreate() {
        super.onCreate()
        SentinelServiceController.activeService = this
        bleScanner = BleThreatScanner(this)
        wifiScanner = WifiThreatScanner(this)
        locationTracker = LocationTracker(this)
        audioEngine = SentinelAudioEngine(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAllScanning()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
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
                // startForeground must be attempted first: a service started with
                // startForegroundService() that stops without it crashes the process.
                val foregrounded = startForegroundCompat(buildNotification())
                if (!foregrounded || !hasFineLocation()) {
                    Log.w(TAG, "Cannot scan (foreground=$foregrounded, fineLocation=${hasFineLocation()}); stopping")
                    stopAllScanning()
                    if (foregrounded) stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!scanningStarted) startAllScanning()
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopAllScanning()
        audioEngine.shutdown()
        serviceScope.cancel()
        if (SentinelServiceController.activeService === this) {
            SentinelServiceController.activeService = null
        }
        super.onDestroy()
    }

    internal fun notifyAudioForTopThreat(topThreat: DetectedThreat?, settings: SentinelSettings, quietRideActive: Boolean) {
        audioEngine.onTopThreatUpdate(threat = topThreat, settings = settings, quietRideActive = quietRideActive)
    }

    internal fun onSettingsChanged() {
        updateNotification()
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
        acquireWakeLock()
        registerScreenReceiver()

        val bleStarted = bleScanner.start { obs -> observationChannel.trySend(obs) }
        val wifiStarted = wifiScanner.start(serviceScope) { obs -> observationChannel.trySend(obs) }
        locationTracker.start { loc -> SentinelServiceController.onLocationUpdate(loc) }

        SentinelServiceController.updateHudState {
            it.copy(isScanning = true, bleActive = bleStarted, wifiActive = wifiStarted)
        }

        jobs += serviceScope.launch {
            for (obs in observationChannel) {
                val state = SentinelServiceController.hudState.value
                val outcome = SentinelServiceController.fusionEngine.ingest(
                    observation = obs,
                    settings = state.settings,
                    rules = SentinelServiceController.latestRules,
                    currentLat = state.currentLatitude,
                    currentLng = state.currentLongitude
                )
                if (outcome == ObservationOutcome.NEW_THREAT) refreshRequests.trySend(Unit)
            }
        }

        // New threats refresh the HUD and audio immediately (at most 4x/s) instead of waiting for the tick.
        jobs += serviceScope.launch {
            for (unit in refreshRequests) {
                SentinelServiceController.refreshHudFromEngine(triggerAudio = true)
                delay(250L)
            }
        }

        jobs += serviceScope.launch {
            SentinelServiceController.rules.collect { rules ->
                bleScanner.setScreenOffFilters(BleThreatScanner.buildScreenOffFilters(rules))
            }
        }

        jobs += serviceScope.launch {
            var tick = 0L
            while (isActive && scanningStarted) {
                val now = System.currentTimeMillis()
                val snapshot = SentinelServiceController.evaluateNow(now)
                val current = SentinelServiceController.hudState.value

                SentinelServiceController.updateHudState {
                    it.copy(
                        isScanning = true,
                        bleActive = bleScanner.isScanning.value,
                        wifiActive = wifiScanner.isScanning.value,
                        wifiThrottledDetected = wifiScanner.wifiThrottledDetected.value,
                        blePacketsCount = bleScanner.packetCount,
                        wifiScansCount = wifiScanner.scanCount.value,
                        locationServicesEnabled = locationTracker.locationEnabled.value,
                        bleScreenOffFilteredMode = bleScanner.filteredMode.value,
                        activeThreats = snapshot.activeThreats,
                        wazeAlerts = SentinelServiceController.latestWazeAlerts,
                        topThreat = snapshot.topThreat,
                        quietRideActive = snapshot.quietRideActive
                    )
                }

                audioEngine.onTopThreatUpdate(snapshot.topThreat, current.settings, snapshot.quietRideActive, now)
                logSightings(sightingAccumulator.onTick(
                    snapshot.activeThreats, now, current.currentLatitude, current.currentLongitude, current.speedMph
                ))
                updateNotification()

                if (tick % 30L == 0L) {
                    bleScanner.ensureRunning()
                    SentinelServiceController.updateHudState { it.copy(batteryUnrestricted = isBatteryUnrestricted()) }
                }
                if (tick % 3_600L == 0L) acquireWakeLock()
                tick++
                delay(1_000L)
            }
        }

        jobs += serviceScope.launch {
            while (isActive && scanningStarted) {
                delay(BLE_REFRESH_INTERVAL_MS)
                if (scanningStarted) bleScanner.refreshScan()
            }
        }

        jobs += serviceScope.launch(Dispatchers.IO) { wazeLoop() }
    }

    private suspend fun wazeLoop() {
        while (serviceScope.isActive && scanningStarted) {
            val state = SentinelServiceController.hudState.value
            if (!state.settings.wazeEnabled) {
                if (SentinelServiceController.latestWazeAlerts.isNotEmpty() || state.wazeStatus != "Disabled") {
                    SentinelServiceController.latestWazeAlerts = emptyList()
                    SentinelServiceController.updateHudState { it.copy(wazeAlerts = emptyList(), wazeStatus = "Disabled") }
                }
                delay(5_000L)
                continue
            }

            val lat = state.currentLatitude
            val lng = state.currentLongitude
            if (lat == null || lng == null) {
                SentinelServiceController.updateHudState { it.copy(wazeStatus = "Waiting for GPS") }
                delay(4_000L)
                continue
            }

            val result = wazeClient.pollPoliceAlerts(
                latitude = lat,
                longitude = lng,
                vehicleHeadingDegrees = state.headingDegrees,
                radiusMiles = state.settings.wazeRadiusMiles,
                headingValid = state.headingValid
            )
            SentinelServiceController.latestWazeAlerts = result.alerts
            SentinelServiceController.updateHudState { it.copy(wazeAlerts = result.alerts, wazeStatus = result.status) }
            SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
            delay(WAZE_POLL_INTERVAL_MS)
        }
    }

    private fun stopAllScanning() {
        val wasScanning = scanningStarted
        scanningStarted = false
        jobs.forEach { it.cancel() }
        jobs.clear()

        while (observationChannel.tryReceive().isSuccess) Unit
        if (::bleScanner.isInitialized) bleScanner.stop()
        if (::wifiScanner.isInitialized) wifiScanner.stop()
        if (::locationTracker.isInitialized) locationTracker.stop()
        unregisterScreenReceiver()
        releaseWakeLock()

        if (wasScanning) {
            val state = SentinelServiceController.hudState.value
            logSightings(sightingAccumulator.flushAll(System.currentTimeMillis(), state.currentLatitude, state.currentLongitude))
        }
        if (::audioEngine.isInitialized) audioEngine.onTopThreatUpdate(null, SentinelServiceController.hudState.value.settings, false)
        SentinelServiceController.fusionEngine.clear()
        SentinelServiceController.latestWazeAlerts = emptyList()

        SentinelServiceController.updateHudState {
            it.copy(
                isScanning = false,
                bleActive = false,
                wifiActive = false,
                activeThreats = emptyList(),
                wazeAlerts = emptyList(),
                topThreat = null,
                wazeStatus = "Idle",
                bleScreenOffFilteredMode = false
            )
        }
    }

    private fun logSightings(records: List<com.sentinelr8.domain.model.SightingRecord>) {
        if (records.isEmpty()) return
        val repo = runCatching { com.sentinelr8.SentinelApp.repository }.getOrNull() ?: return
        ioScope.launch {
            for (r in records) {
                runCatching { repo.logSighting(r) }.onFailure { Log.w(TAG, "Failed to log sighting", it) }
            }
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val lock = wakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SentinelR8:scan").also {
            it.setReferenceCounted(false)
            wakeLock = it
        }
        // Timed so a crashed process can never hold the CPU awake forever; renewed hourly by the tick.
        lock.acquire(WAKE_LOCK_TIMEOUT_MS)
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (t: Throwable) {
            Log.w(TAG, "Error releasing wake lock", t)
        }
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
     * Tries LOCATION+CONNECTED_DEVICE, then each alone. Never calls the untyped overload: on API 34+
     * that uses every manifest type and throws again. Returns false if no variant is allowed.
     */
    private fun startForegroundCompat(notification: Notification): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return try {
                startForeground(NOTIFICATION_ID, notification)
                true
            } catch (t: Throwable) {
                Log.w(TAG, "startForeground failed", t)
                false
            }
        }
        val location = hasAnyLocation()
        val bluetooth = hasBluetoothScan()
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
            "Sentinel R8 Active Scan",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live RF threat scanning status and quick mute controls"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    /** Re-posts only when the visible content changed (it used to rebuild every second). */
    private fun updateNotification(force: Boolean = false) {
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

    private data class NotificationContent(
        val title: String,
        val subtitle: String,
        val muted: Boolean,
        val canLockout: Boolean
    )

    private fun notificationContent(): NotificationContent {
        val state = SentinelServiceController.hudState.value
        val top = state.topThreat
        val title = if (top != null) "ALERT: ${top.displayName} (${top.confidence.name})" else "Sentinel R8 · Armed"
        val subtitle = if (top != null) {
            "Bars ${top.signalBars}/8 · ${top.rawRssi} dBm · ${top.trend.name}"
        } else {
            val radios = buildList {
                if (state.bleActive) add("BLE")
                if (state.wifiActive) add("Wi-Fi")
            }.joinToString("+").ifEmpty { "Standby" }
            val mutedTag = if (state.settings.masterMuted) " · MUTED" else ""
            "$radios active · ${(state.speedMph / 5).toInt() * 5} MPH$mutedTag"
        }
        return NotificationContent(title, subtitle, state.settings.masterMuted, top != null && top.source != SignalSource.WAZE)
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
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentPending)
            .addAction(0, if (content.muted) "Unmute" else "Mute", servicePending(1, ACTION_TOGGLE_MUTE))
        if (content.canLockout) builder.addAction(0, "Lock out", servicePending(3, ACTION_LOCKOUT_TOP))
        builder.addAction(0, "Stop", servicePending(2, ACTION_STOP))
        return builder.build()
    }

    companion object {
        private const val TAG = "SentinelScanService"
        /** Outlives the service so the final sighting flush on stop is not cancelled with it. */
        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private const val CHANNEL_ID = "sentinel_r8_scan"
        private const val NOTIFICATION_ID = 8088
        private const val WAZE_POLL_INTERVAL_MS = 20_000L
        private const val BLE_REFRESH_INTERVAL_MS = 25 * 60 * 1_000L
        private const val WAKE_LOCK_TIMEOUT_MS = 2 * 60 * 60 * 1_000L

        const val ACTION_START = "com.sentinelr8.action.START_SCAN"
        const val ACTION_STOP = "com.sentinelr8.action.STOP_SCAN"
        const val ACTION_TOGGLE_MUTE = "com.sentinelr8.action.TOGGLE_MUTE"
        const val ACTION_LOCKOUT_TOP = "com.sentinelr8.action.LOCKOUT_TOP"
    }
}
