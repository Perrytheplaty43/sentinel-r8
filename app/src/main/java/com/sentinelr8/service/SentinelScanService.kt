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
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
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
import com.sentinelr8.engine.aircraft.AircraftProjector
import com.sentinelr8.engine.aircraft.PoliceAircraftCatalog
import com.sentinelr8.engine.aircraft.PoliceAircraftCatalogLoader
import com.sentinelr8.engine.audio.SentinelAudioEngine
import com.sentinelr8.engine.crowd.AndroidSabreTransport
import com.sentinelr8.engine.crowd.SabreCrowdClient
import com.sentinelr8.engine.intelligence.FusionSnapshot
import com.sentinelr8.engine.intelligence.KnownSite
import com.sentinelr8.engine.intelligence.KnownSiteIndex
import com.sentinelr8.engine.intelligence.FixedRouterLearner
import com.sentinelr8.engine.intelligence.FixedRouterSpot
import com.sentinelr8.engine.intelligence.ObservationOutcome
import com.sentinelr8.engine.intelligence.SightingAccumulator
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import com.sentinelr8.engine.location.CurrentRoadResolver
import com.sentinelr8.engine.location.GeoMath
import com.sentinelr8.engine.location.GpsFreshness
import com.sentinelr8.engine.location.LocationHistory
import com.sentinelr8.engine.location.LocationTracker
import com.sentinelr8.engine.location.LocationUpdate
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

    /** Last ~20 s of every raw BLE packet and Wi-Fi result, for "Capture Nearby Raw RF". */
    internal val rawRecorder = RawRfRecorder()

    @Volatile internal var latestLockouts: List<LockoutEntry> = emptyList()
    @Volatile internal var latestCrowdAlerts: List<DetectedThreat> = emptyList()
    @Volatile internal var latestR8Alerts: List<DetectedThreat> = emptyList()
    /** ADS-B police aircraft, re-projected from the car's position on every 1 s tick. */
    @Volatile internal var latestAircraftAlerts: List<DetectedThreat> = emptyList()
    @Volatile internal var latestKnownSites: List<KnownSite> = emptyList()
    @Volatile internal var latestFixedRouters: List<FixedRouterSpot> = emptyList()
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
                refreshHudFromEngine()
            }
        }
        // Rebuilds asked for by logged sightings: one at a time, and at most one per interval,
        // however many sightings were logged meanwhile (each rebuild is three table scans).
        controllerScope.launch {
            for (request in knownSiteRequests) {
                rebuildKnownSites(repo)
                refreshHudFromEngine()
                delay(KNOWN_SITE_REBUILD_MIN_INTERVAL_MS)
            }
        }
        controllerScope.launch {
            repo.observeEffectiveRules().collect { rules ->
                _rules.value = rules
                // Known sites are re-validated against the rules: a disabled or edited rule must not
                // keep projecting sites it logged earlier.
                rebuildKnownSites(repo)
                refreshHudFromEngine()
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
            latestFixedRouters = FixedRouterLearner.learn(repo.getRouterSightings())
        }.onFailure {
            Log.w(TAG, "Failed to learn fixed routers", it)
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
        // One-way: switching Master Mute ON may mute the R8's current alert; switching it off sends nothing.
        if (target && _hudState.value.settings.r8MuteWithMasterMute) {
            _hudState.value.activeThreats.firstOrNull { isLiveR8Alert(it) }
                ?.let { requestR8HardwareMute(it, R8MuteTrigger.MASTER_MUTE) }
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
     * [muteKey] is [ThreatFusionEngine.muteKey]: the radio's id, or band plus frequency for an R8 alert.
     */
    fun muteThreatTemporarily(muteKey: String) {
        val r8 = liveR8Alert(muteKey)
        fusionEngine.muteThreatTemporarily(muteKey)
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
        } else {
            { l -> l.macOrId.equals(mac, ignoreCase = true) }
        }

        val here = usablePosition(state)
        val existing = latestLockouts.filter { l ->
            sameEmitter(l) && (here == null ||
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
                if (pendingLockouts.none { lockoutKey(it).equals(mac, true) }) pendingLockouts += threat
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
        // Crowd/map/R8 entries have no radio of their own here, and aircraft move: a GPS lockout means nothing.
        if (top.source == SignalSource.CROWD ||
            top.source == SignalSource.LOCAL_MAP ||
            top.source == SignalSource.UNIDEN_R8 ||
            top.source == SignalSource.ADSB
        ) return null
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
        val updated = repo?.updateSettings(transform) ?: transform(_hudState.value.settings)
        _hudState.update { it.copy(settings = updated) }
        refreshHudFromEngine()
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

    internal fun onLocationUpdate(loc: LocationUpdate) {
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

        val (routerLat, routerLon) = at(90.0, 20.0)
        val simulatedRouter = DetectedThreat(
            id = "TEST:CRADLEPOINT", macOrId = "00:30:44:00:00:03",
            displayName = "Cradlepoint Mobile Router (TEST)", vendor = "Cradlepoint",
            category = ThreatCategory.MOBILE_PATROL_ROUTER, confidence = ConfidenceLevel.MEDIUM,
            source = SignalSource.WIFI, rawRssi = -58, smoothedRssi = -58.0, signalBars = 5,
            trend = ApproachTrend.STEADY, firstSeenMs = now, lastSeenMs = now,
            latitude = routerLat, longitude = routerLon, distanceMeters = 20.0,
            matchEvidence = "TEST", spokenLabel = "Cradlepoint router test",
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
            displayName = "Flock Safety ALPR (TEST)", vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.WIFI, rawRssi = -60, smoothedRssi = -60.0, signalBars = 6,
            trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now,
            latitude = flockLat, longitude = flockLon, distanceMeters = 128.0,
            bearingDegrees = (heading + 35.0 + 360.0) % 360.0,
            matchEvidence = "TEST", spokenLabel = "Flock camera test",
            direction = DirectionEstimate(
                relative = RelativeDirection.AHEAD_RIGHT, source = DirectionSource.EXACT_GPS,
                relativeBearingDeg = 35.0, angularUncertaintyDeg = 8.0, confidence = 0.95f
            ),
            distanceEstimate = exact(128.0)
        )

        val (crowdOnLat, crowdOnLon) = at(8.0, 2092.0)
        val crowdOnRoute = DetectedThreat(
            id = "TEST:CROWD_ON_ROUTE", macOrId = "TEST:CROWD:ON",
            displayName = "Police Hiding · I-405 N (TEST)", vendor = "SABRE",
            category = ThreatCategory.CROWD_POLICE, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.CROWD, rawRssi = -60, smoothedRssi = -60.0, signalBars = 6,
            trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now,
            latitude = crowdOnLat, longitude = crowdOnLon, distanceMeters = 2092.0,
            bearingDegrees = (heading + 8.0 + 360.0) % 360.0,
            subtype = "Police Hiding", matchEvidence = "SABRE TEST", spokenLabel = "Police hiding ahead",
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
            displayName = "Police Visible · NE 116th St (TEST)", vendor = "SABRE",
            category = ThreatCategory.CROWD_POLICE, confidence = ConfidenceLevel.MEDIUM,
            source = SignalSource.CROWD, rawRssi = -80, smoothedRssi = -80.0, signalBars = 3,
            trend = ApproachTrend.STEADY, firstSeenMs = now, lastSeenMs = now,
            latitude = crowdOffLat, longitude = crowdOffLon, distanceMeters = 3862.0,
            bearingDegrees = (heading + 70.0 + 360.0) % 360.0,
            isMuted = true, subtype = "Police Visible", matchEvidence = "SABRE TEST",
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
            displayName = "WSP Cessna 206 (TEST)", vendor = "Washington State Patrol",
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
            altitudeFeet = 2400, groundSpeedKnots = 105, registration = "N306WS",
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

        fusionEngine.injectSimulatedThreats(
            listOf(simulatedAxon, simulatedRouter, simulatedFlock, r8),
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

    internal fun evaluateNow(nowMs: Long = System.currentTimeMillis()): FusionSnapshot {
        val current = _hudState.value
        val pos = usablePosition(current, nowMs)
        val gpsFresh = GpsFreshness.isFresh(current.locationTimestampMs, nowMs)
        return fusionEngine.evaluate(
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
            knownSites = latestKnownSites,
            r8Alerts = latestR8Alerts,
            aircraftAlerts = aircraftAlertsForDisplay(nowMs),
            fixedRouters = latestFixedRouters
        )
    }

    internal fun refreshHudFromEngine(triggerAudio: Boolean = false): FusionSnapshot {
        val snapshot = evaluateNow()
        _hudState.update {
            it.copy(
                activeThreats = snapshot.activeThreats,
                crowdAlerts = crowdAlertsForDisplay(),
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

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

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
    private val driveLog: DriveLogWriter by lazy { DriveLogWriter(File(filesDir, DriveLogWriter.DIR_NAME)) }
    private val sightingAccumulator = SightingAccumulator()

    /** Police aircraft over public ADS-B: polled every 30 s, re-projected every second. */
    private val adsbClient = AdsbAircraftClient(clock = System::currentTimeMillis)
    private val aircraftProjector = AircraftProjector()
    private val aircraftCatalog: PoliceAircraftCatalogLoader by lazy {
        PoliceAircraftCatalogLoader { assets.open(PoliceAircraftCatalog.ASSET_NAME).bufferedReader() }
    }
    /** Wakes the ADS-B loop early when its settings change (toggle on, radius, ceiling, key). */
    private val adsbWake = Channel<Unit>(Channel.CONFLATED)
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
    private var screenReceiver: BroadcastReceiver? = null
    @Volatile private var lastNotificationKey: String? = null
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
        audioEngine = SentinelAudioEngine(this)
        SentinelServiceController.updateHudState {
            it.copy(wifiRttSupported = WifiRttRangingEngine.isSupported(this))
        }
        createNotificationChannel()
        startMiniHud()
    }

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
        if (::rttEngine.isInitialized) {
            if (scanningStarted && settings.wifiRttEnabled) {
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
        acquireWakeLock()
        registerScreenReceiver()

        val recorder = SentinelServiceController.rawRecorder
        recorder.clear()
        bleScanner.rawSink = { recorder.add(it) }
        wifiScanner.rawSink = { recorder.add(it) }
        val bleStarted = bleScanner.start { obs -> observationChannel.trySend(obs) }
        val wifiStarted = wifiScanner.start(serviceScope) { obs -> observationChannel.trySend(obs) }
        val resolver = CurrentRoadResolver.android(this, serviceScope).also { roadResolver = it }
        startLocationTracking()
        registerNetworkCallback()
        // Bound the sightings table once per session (90 days and the newest 10,000 rows are kept).
        runCatching { com.sentinelr8.SentinelApp.repository }.getOrNull()?.let { repo ->
            ioScope.launch {
                runCatching { repo.pruneOldSightings() }
                    .onSuccess { if (it > 0) Log.i(TAG, "Pruned $it old sightings") }
                    .onFailure { Log.w(TAG, "Sightings prune failed", it) }
            }
        }

        SentinelServiceController.updateHudState {
            it.copy(
                isScanning = true,
                bleActive = bleStarted,
                wifiActive = wifiStarted,
                wifiRttSupported = WifiRttRangingEngine.isSupported(this)
            )
        }
        syncOptionalEngines()

        // A SABRE plugin restart deferred while Sentinel was in the background runs when it is opened.
        jobs += serviceScope.launch {
            SentinelServiceController.appInForeground.collect { fg ->
                if (fg) {
                    sabreClient?.onHostForeground()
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
            r8Client.status.collect { r8Status ->
                SentinelServiceController.updateHudState { it.copy(unidenR8Status = r8Status) }
            }
        }

        jobs += serviceScope.launch {
            r8Client.alerts.collect { r8Alerts ->
                SentinelServiceController.latestR8Alerts = r8Alerts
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
                // Every R8 frame is a new list (fresh timestamps), and each one costs a full engine
                // evaluation and HUD update. The flow keeps only the latest, so pausing here caps
                // that at four a second without ever showing stale alerts.
                delay(R8_REFRESH_MIN_INTERVAL_MS)
            }
        }

        // Protocol capture: every R8 notification, read and write, when the drive log is on.
        jobs += serviceScope.launch {
            r8Client.rawTraffic.collect { e ->
                if (!SentinelServiceController.hudState.value.settings.driveLogEnabled) return@collect
                if (e.channel == "telemetry" && !driveLogThrottle.allow("R8:telemetry", e.timestampMs)) return@collect
                driveLog.enqueue(DriveLogFormat.r8RawLine(e.timestampMs, e.direction, e.channel, e.bytes))
            }
        }

        jobs += serviceScope.launch {
            for (obs in observationChannel) {
                val state = SentinelServiceController.hudState.value
                // Where the car was when the packet was received (Wi-Fi scan results can be up to
                // 45 s old on arrival). Without history, only stamp the current fix onto the RF
                // sample when it was taken within a few seconds of the observation itself.
                val past = SentinelServiceController.locationHistory.positionAt(obs.timestampMs)
                val fixTs = state.locationTimestampMs
                val ingestNow = System.currentTimeMillis()
                val rfPositionFresh = past != null || (fixTs != null &&
                    kotlin.math.abs(obs.timestampMs - fixTs) <= RF_SAMPLE_POSITION_MAX_SKEW_MS)
                val outcome = SentinelServiceController.fusionEngine.ingest(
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
                if (state.settings.driveLogEnabled) logDriveObservation(obs, state)
                if (outcome == ObservationOutcome.NEW_THREAT || outcome == ObservationOutcome.REACQUIRED) {
                    refreshRequests.trySend(Unit)
                }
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
                roadResolver?.expireIfStale(now)
                reprojectCrowd(now)
                reprojectAircraft(now)
                val snapshot = SentinelServiceController.evaluateNow(now)
                val current = SentinelServiceController.hudState.value

                SentinelServiceController.updateHudState {
                    it.copy(
                        isScanning = true,
                        bleActive = bleScanner.isScanning.value,
                        wifiActive = wifiScanner.isScanning.value,
                        wifiThrottledDetected = wifiScanner.wifiThrottledDetected.value,
                        locationServicesEnabled = locationTracker.locationEnabled.value,
                        bleScreenOffFilteredMode = bleScanner.filteredMode.value,
                        activeThreats = snapshot.activeThreats,
                        crowdAlerts = SentinelServiceController.crowdAlertsForDisplay(now),
                        aircraftAlerts = snapshot.aircraftAlerts,
                        topThreat = snapshot.topThreat,
                        quietRideActive = snapshot.quietRideActive,
                        gpsStale = GpsFreshness.isStale(it.locationTimestampMs, now)
                    )
                }
                SentinelServiceController.updateScanCounters(
                    ScanCounters(blePackets = bleScanner.packetCount, wifiScans = wifiScanner.scanCount.value)
                )
                recordSessionMinute(now)

                // Audio follows the best threat the R8 is not already announcing itself.
                audioEngine.onTopThreatUpdate(snapshot.topAudibleThreat, current.settings, snapshot.quietRideActive, now)
                audioEngine.onActiveThreatIds(
                    snapshot.activeThreats.mapTo(HashSet()) { it.id }, current.settings, snapshot.quietRideActive, now
                )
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

        startSabre()
        jobs += serviceScope.launch(Dispatchers.IO) { crowdLoop() }
        jobs += serviceScope.launch(Dispatchers.IO) { adsbLoop() }
    }

    /**
     * Polls adsb.lol (airplanes.live as fallback) around the car every 30 s while ADS-B is on, there
     * is a recent GPS fix and a network. Backoff on 429 / 5xx is decided by [AdsbAircraftClient].
     */
    private suspend fun adsbLoop() {
        var lastKey: String? = null
        while (serviceScope.isActive && scanningStarted) {
            val state = SentinelServiceController.hudState.value
            val settings = state.settings
            if (!settings.adsbEnabled) {
                clearAircraft(AdsbAircraftClient.STATUS_OFF)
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
            if (!scanningStarted) break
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
            waitForAdsbWake(AdsbAircraftClient.nextDelayMs(result))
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
        // Past the grace period the car could be anywhere: keep the last projection, don't refine it.
        if (!GpsFreshness.isPositionUsable(state.locationTimestampMs, nowMs)) return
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
                lastHeadingDegrees = SentinelServiceController.retainedHeading(pollNow)
            )
            if (!scanningStarted || sabreClient !== client) break
            val onRouteAlerts = result.alerts.filter { it.routeRelevance == RouteRelevance.ON_ROUTE }
            val displayCrowdStatus = formatCrowdStatus(result.status, result.alerts.size, onRouteAlerts.size)
            SentinelServiceController.latestCrowdAlerts = result.alerts
            SentinelServiceController.updateHudState {
                it.copy(crowdAlerts = result.alerts, crowdStatus = displayCrowdStatus, crowdState = result.state)
            }
            Log.i(SABRE_TAG, "poll: ${result.state} \"$displayCrowdStatus\" police_in_radius=${result.alerts.size} on_route=${onRouteAlerts.size}" +
                " road=\"${state.currentRoadName ?: "?"}\"" +
                result.alerts.joinToString(prefix = if (result.alerts.isEmpty()) "" else " [", postfix = if (result.alerts.isEmpty()) "" else "]") {
                    "${it.displayName} ${it.distanceMeters?.toInt()}m ${it.trend} ${it.routeRelevance}"
                })
            if (state.settings.driveLogEnabled) {
                val onRouteSummary = onRouteAlerts.joinToString(" ") { a ->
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
                        onRouteDetails = onRouteSummary
                    )
                )
            }
            SentinelServiceController.refreshHudFromEngine(triggerAudio = false)
            delay(if (result.state == CrowdLinkState.OK) CROWD_POLL_INTERVAL_MS else CROWD_RETRY_INTERVAL_MS)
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
        val lat = state.currentLatitude ?: return
        val lng = state.currentLongitude ?: return
        if (!GpsFreshness.isPositionUsable(state.locationTimestampMs, nowMs)) return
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
            lastHeadingDegrees = SentinelServiceController.retainedHeading(nowMs)
        )
    }

    private fun stopAllScanning() {
        val wasScanning = scanningStarted
        scanningStarted = false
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
            for (r in records) {
                runCatching { repo.logSighting(r) }.onFailure { Log.w(TAG, "Failed to log sighting", it) }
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
            if (SentinelServiceController.hudState.value.settings.crowdEnabled) {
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
            .setContentTitle("Sentinel R8 restarted without GPS")
            .setContentText("Tap to open Sentinel and restore location, lockouts and crowd alerts.")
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
        if (foregroundHasLocation) {
            Log.i(TAG, "Location foreground type restored")
            locationTracker.stop()
            startLocationTracking()
        }
        updateLocationRestartWarning()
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
        val title = if (top != null) ScanNotificationText.alertTitle(top) else "Sentinel R8 · Armed"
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
        val canLockout = top != null &&
            top.source != SignalSource.CROWD &&
            top.source != SignalSource.LOCAL_MAP &&
            top.source != SignalSource.UNIDEN_R8 &&
            top.source != SignalSource.ADSB
        return NotificationContent(title, subtitle, state.settings.masterMuted, canLockout)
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
        private const val SABRE_TAG = "SentinelSabre"
        private const val ADSB_TAG = "SentinelAdsb"
        /** Don't send a position older than this to the aggregator (and don't burn quota on it). */
        private const val ADSB_MAX_FIX_AGE_MS = 120_000L
        private const val ADSB_NO_GPS_RETRY_MS = 5_000L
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

        const val ACTION_START = "com.sentinelr8.action.START_SCAN"
        const val ACTION_STOP = "com.sentinelr8.action.STOP_SCAN"
        const val ACTION_TOGGLE_MUTE = "com.sentinelr8.action.TOGGLE_MUTE"
        const val ACTION_LOCKOUT_TOP = "com.sentinelr8.action.LOCKOUT_TOP"

        internal fun formatCrowdStatus(rawStatus: String, totalAlerts: Int, onRouteCount: Int): String {
            if (totalAlerts <= 0 || !rawStatus.contains("Live")) return rawStatus
            return rawStatus.replace(Regex("""\b\d+\s+Police\b"""), "$onRouteCount/$totalAlerts On-Route")
        }
    }
}
