package com.sentinelr8.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.sentinelr8.MainActivity
import com.sentinelr8.SentinelApp
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.engine.audio.SentinelAudioEngine
import com.sentinelr8.engine.crowd.WazeCrowdClient
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import com.sentinelr8.engine.location.LocationTracker
import com.sentinelr8.engine.scanner.BleThreatScanner
import com.sentinelr8.engine.scanner.WifiThreatScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object SentinelServiceController {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _hudState = MutableStateFlow(SentinelHudState())
    val hudState: StateFlow<SentinelHudState> = _hudState.asStateFlow()

    internal val fusionEngine = ThreatFusionEngine()
    internal var latestLockouts: List<LockoutEntry> = emptyList()
    internal var latestRules: List<SignatureRule> = DefaultSignatureCatalog.defaultRules
    internal var latestWazeAlerts: List<DetectedThreat> = emptyList()

    @Volatile
    internal var activeService: SentinelScanService? = null

    private var testAlertCleanupJob: Job? = null

    fun startScanning(context: Context) {
        val intent = Intent(context, SentinelScanService::class.java).apply {
            action = SentinelScanService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopScanning(context: Context) {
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
        updateSettings { it.copy(masterMuted = !it.masterMuted) }
    }

    fun muteThreatTemporarily(macOrId: String) {
        fusionEngine.muteThreatTemporarily(macOrId)
        refreshHudFromEngine()
    }

    fun lockoutThreat(threat: DetectedThreat) {
        val state = _hudState.value
        val entry = LockoutEntry(
            macOrId = threat.macOrId.uppercase(Locale.US),
            label = threat.displayName,
            latitude = threat.latitude ?: state.currentLatitude ?: 0.0,
            longitude = threat.longitude ?: state.currentLongitude ?: 0.0,
            radiusMeters = state.settings.lockoutRadiusMeters
        )
        latestLockouts = latestLockouts + entry
        refreshHudFromEngine()

        controllerScope.launch {
            runCatching { SentinelApp.repository.addLockout(entry) }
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
        val updated = transform(_hudState.value.settings)
        _hudState.update { it.copy(settings = updated) }
        refreshHudFromEngine()

        controllerScope.launch {
            runCatching { SentinelApp.repository.updateSettings(transform) }
                .onFailure { Log.w(TAG, "Failed to persist settings", it) }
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
            isLockedOut = false,
            isMuted = false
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
            isLockedOut = false,
            isMuted = false
        )

        fusionEngine.injectSimulatedThreats(
            threats = listOf(simulatedAxon, simulatedFlock),
            durationMs = 8_000L,
            nowMs = now
        )
        refreshHudFromEngine(triggerAudio = true)

        testAlertCleanupJob?.cancel()
        testAlertCleanupJob = controllerScope.launch {
            delay(8_200L)
            refreshHudFromEngine(triggerAudio = false)
        }
    }

    internal fun updateHudState(transform: (SentinelHudState) -> SentinelHudState) {
        _hudState.update(transform)
    }

    internal fun refreshHudFromEngine(triggerAudio: Boolean = false) {
        val current = _hudState.value
        val snapshot = fusionEngine.evaluate(
            settings = current.settings,
            lockouts = latestLockouts,
            currentLat = current.currentLatitude,
            currentLng = current.currentLongitude,
            speedMph = current.speedMph,
            wazeAlerts = latestWazeAlerts
        )
        _hudState.update {
            it.copy(
                activeThreats = snapshot.activeThreats,
                wazeAlerts = latestWazeAlerts,
                topThreat = snapshot.topThreat,
                quietRideActive = snapshot.quietRideActive
            )
        }
        if (triggerAudio) {
            activeService?.notifyAudioForTopThreat(
                snapshot.topThreat,
                current.settings,
                snapshot.quietRideActive
            )
        }
    }

    private const val TAG = "SentinelServiceCtrl"
}

class SentinelScanService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var bleScanner: BleThreatScanner
    private lateinit var wifiScanner: WifiThreatScanner
    private lateinit var locationTracker: LocationTracker
    private lateinit var audioEngine: SentinelAudioEngine
    private val wazeClient = WazeCrowdClient()

    private val lastSightingLoggedMs = ConcurrentHashMap<String, Long>()
    private var scanningStarted = false
    private var tickJob: Job? = null
    private var wazeJob: Job? = null
    private var bleRefreshJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        SentinelServiceController.activeService = this

        bleScanner = BleThreatScanner(this)
        wifiScanner = WifiThreatScanner(this)
        locationTracker = LocationTracker(this)
        audioEngine = SentinelAudioEngine(this)

        createNotificationChannel()
        observeRepositoryState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAllScanning()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                SentinelServiceController.toggleMasterMute()
                updateNotification()
                return START_STICKY
            }
            else -> {
                startForegroundCompat(buildNotification())
                if (!scanningStarted) {
                    startAllScanning()
                }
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

    internal fun notifyAudioForTopThreat(
        topThreat: DetectedThreat?,
        settings: SentinelSettings,
        quietRideActive: Boolean
    ) {
        audioEngine.onTopThreatUpdate(
            threat = topThreat,
            settings = settings,
            quietRideActive = quietRideActive
        )
    }

    private fun observeRepositoryState() {
        val repo = runCatching { SentinelApp.repository }.getOrNull() ?: return

        serviceScope.launch {
            repo.observeSettings().collect { settings ->
                SentinelServiceController.updateHudState { it.copy(settings = settings) }
                SentinelServiceController.refreshHudFromEngine()
                updateNotification()
            }
        }

        serviceScope.launch {
            repo.observeLockouts().collect { lockouts ->
                SentinelServiceController.latestLockouts = lockouts
                SentinelServiceController.refreshHudFromEngine()
            }
        }

        serviceScope.launch {
            repo.observeCustomSignatures().collect { customRules ->
                val merged = LinkedHashMap<String, SignatureRule>()
                for (rule in DefaultSignatureCatalog.defaultRules) {
                    merged[rule.id] = rule
                }
                for (custom in customRules) {
                    merged[custom.id] = custom
                }
                SentinelServiceController.latestRules = merged.values.toList()
            }
        }
    }

    private fun startAllScanning() {
        scanningStarted = true
        val bleStarted = bleScanner.start { obs ->
            handleObservation(obs)
        }
        val wifiStarted = wifiScanner.start(serviceScope) { obs ->
            handleObservation(obs)
        }
        locationTracker.start { loc ->
            SentinelServiceController.updateHudState { state ->
                state.copy(
                    speedMph = loc.speedMph,
                    headingDegrees = loc.bearingDegrees,
                    currentLatitude = loc.latitude,
                    currentLongitude = loc.longitude
                )
            }
        }

        SentinelServiceController.updateHudState {
            it.copy(
                isScanning = true,
                bleActive = bleStarted,
                wifiActive = wifiStarted
            )
        }

        // Periodic 1s tick for stale expiry, Geiger audio pulse, telemetry counts, and notification refresh
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive && scanningStarted) {
                val current = SentinelServiceController.hudState.value
                val snapshot = SentinelServiceController.fusionEngine.evaluate(
                    settings = current.settings,
                    lockouts = SentinelServiceController.latestLockouts,
                    currentLat = current.currentLatitude,
                    currentLng = current.currentLongitude,
                    speedMph = current.speedMph,
                    wazeAlerts = SentinelServiceController.latestWazeAlerts
                )

                SentinelServiceController.updateHudState {
                    it.copy(
                        isScanning = true,
                        bleActive = bleScanner.isScanning.value,
                        wifiActive = wifiScanner.isScanning.value,
                        wifiThrottledDetected = wifiScanner.wifiThrottledDetected.value,
                        blePacketsCount = bleScanner.packetCount.value,
                        wifiScansCount = wifiScanner.scanCount.value,
                        activeThreats = snapshot.activeThreats,
                        wazeAlerts = SentinelServiceController.latestWazeAlerts,
                        topThreat = snapshot.topThreat,
                        quietRideActive = snapshot.quietRideActive
                    )
                }

                audioEngine.onTopThreatUpdate(
                    threat = snapshot.topThreat,
                    settings = current.settings,
                    quietRideActive = snapshot.quietRideActive
                )

                updateNotification()
                delay(1_000L)
            }
        }

        // Periodic 25-min BLE scan refresh to prevent Android's 30-min opportunistic downgrade
        bleRefreshJob?.cancel()
        bleRefreshJob = serviceScope.launch {
            while (isActive && scanningStarted) {
                delay(BLE_REFRESH_INTERVAL_MS)
                if (scanningStarted) {
                    bleScanner.refreshScan()
                }
            }
        }

        // Optional Waze crowd police polling loop
        wazeJob?.cancel()
        wazeJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive && scanningStarted) {
                val state = SentinelServiceController.hudState.value
                if (!state.settings.wazeEnabled) {
                    if (SentinelServiceController.latestWazeAlerts.isNotEmpty() || state.wazeStatus != "Disabled") {
                        SentinelServiceController.latestWazeAlerts = emptyList()
                        SentinelServiceController.updateHudState {
                            it.copy(wazeAlerts = emptyList(), wazeStatus = "Disabled")
                        }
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
                    radiusMiles = state.settings.wazeRadiusMiles
                )

                SentinelServiceController.latestWazeAlerts = result.alerts
                SentinelServiceController.updateHudState {
                    it.copy(
                        wazeAlerts = result.alerts,
                        wazeStatus = result.status
                    )
                }
                SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
                delay(WAZE_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopAllScanning() {
        scanningStarted = false
        tickJob?.cancel()
        tickJob = null
        wazeJob?.cancel()
        wazeJob = null
        bleRefreshJob?.cancel()
        bleRefreshJob = null

        bleScanner.stop()
        wifiScanner.stop()
        locationTracker.stop()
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
                wazeStatus = "Idle"
            )
        }
    }

    private fun handleObservation(obs: com.sentinelr8.domain.model.RawSignalObservation) {
        val current = SentinelServiceController.hudState.value
        val snapshot = SentinelServiceController.fusionEngine.processObservation(
            observation = obs,
            settings = current.settings,
            rules = SentinelServiceController.latestRules,
            lockouts = SentinelServiceController.latestLockouts,
            currentLat = current.currentLatitude,
            currentLng = current.currentLongitude,
            speedMph = current.speedMph,
            wazeAlerts = SentinelServiceController.latestWazeAlerts
        )

        SentinelServiceController.updateHudState {
            it.copy(
                blePacketsCount = bleScanner.packetCount.value,
                wifiScansCount = wifiScanner.scanCount.value,
                wifiThrottledDetected = wifiScanner.wifiThrottledDetected.value,
                activeThreats = snapshot.activeThreats,
                topThreat = snapshot.topThreat,
                quietRideActive = snapshot.quietRideActive
            )
        }

        // Persist sightings with 60s per-device debounce
        val now = System.currentTimeMillis()
        for (threat in snapshot.activeThreats) {
            if (threat.isLockedOut || threat.id.startsWith("TEST:")) continue
            val lastLogged = lastSightingLoggedMs[threat.macOrId] ?: 0L
            if (now - lastLogged >= SIGHTING_LOG_COOLDOWN_MS) {
                lastSightingLoggedMs[threat.macOrId] = now
                val record = SightingRecord(
                    macOrId = threat.macOrId,
                    label = threat.displayName,
                    vendor = threat.vendor,
                    category = threat.category,
                    confidence = threat.confidence,
                    source = threat.source,
                    peakRssi = threat.rawRssi,
                    latitude = threat.latitude ?: current.currentLatitude,
                    longitude = threat.longitude ?: current.currentLongitude,
                    speedMph = current.speedMph,
                    timestampMs = now
                )
                serviceScope.launch(Dispatchers.IO) {
                    runCatching { SentinelApp.repository.logSighting(record) }
                        .onFailure { Log.w(TAG, "Failed to log sighting", it) }
                }
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } catch (se: SecurityException) {
                Log.w(TAG, "Combined FGS type rejected, falling back to LOCATION", se)
                try {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                    )
                } catch (se2: SecurityException) {
                    Log.w(TAG, "LOCATION FGS type rejected, falling back to default", se2)
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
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

    private fun updateNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val state = SentinelServiceController.hudState.value
        val top = state.topThreat

        val title = if (top != null) {
            "ALERT: ${top.displayName} (${top.confidence.name})"
        } else {
            "Sentinel R8 · Armed"
        }

        val subtitle = if (top != null) {
            "Bars ${top.signalBars}/8 · ${top.rawRssi} dBm · ${top.trend.name}"
        } else {
            val radios = buildList {
                if (state.bleActive) add("BLE")
                if (state.wifiActive) add("Wi-Fi")
            }.joinToString("+").ifEmpty { "Standby" }
            val mutedTag = if (state.settings.masterMuted) " · MUTED" else ""
            "$radios active · ${state.speedMph.toInt()} MPH$mutedTag"
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteIntent = Intent(this, SentinelScanService::class.java).apply {
            action = ACTION_TOGGLE_MUTE
        }
        val mutePending = PendingIntent.getService(
            this,
            1,
            muteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val muteLabel = if (state.settings.masterMuted) "Unmute" else "Mute"

        val stopIntent = Intent(this, SentinelScanService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(contentPending)
            .addAction(0, muteLabel, mutePending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val TAG = "SentinelScanService"
        private const val CHANNEL_ID = "sentinel_r8_scan"
        private const val NOTIFICATION_ID = 8088
        private const val WAZE_POLL_INTERVAL_MS = 20_000L
        private const val SIGHTING_LOG_COOLDOWN_MS = 60_000L
        private const val BLE_REFRESH_INTERVAL_MS = 25 * 60 * 1_000L

        const val ACTION_START = "com.sentinelr8.action.START_SCAN"
        const val ACTION_STOP = "com.sentinelr8.action.STOP_SCAN"
        const val ACTION_TOGGLE_MUTE = "com.sentinelr8.action.TOGGLE_MUTE"
    }
}
