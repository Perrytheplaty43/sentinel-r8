package com.sentinelr8.data

import com.sentinelr8.Edition
import android.content.Context
import android.content.SharedPreferences
import com.sentinelr8.data.db.CustomSignatureEntity
import com.sentinelr8.data.db.LockoutEntity
import com.sentinelr8.data.db.RuleOverrideEntity
import com.sentinelr8.data.db.SentinelDatabase
import com.sentinelr8.data.db.SightingEntity
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.NightMode
import com.sentinelr8.domain.model.OverlayMode
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SentinelRepository(context: Context) {

    private val appContext = context.applicationContext
    private val database: SentinelDatabase = SentinelDatabase.getInstance(appContext)
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    /** Secrets (the optional ADS-B API key): a separate file excluded from cloud backup and device transfer. */
    private val secretPrefs: SharedPreferences =
        appContext.getSharedPreferences(SECRET_PREFS_NAME, Context.MODE_PRIVATE)
    /** Holds the car's Bluetooth name and address and the "not police" Wi-Fi names. */
    private val deviceNamePrefs: SharedPreferences =
        if (deviceNamePrefsFile() == SECRET_PREFS_NAME) secretPrefs else prefs

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /** One export at a time: each export clears the export folder, which would delete the other's file. */
    private val exportMutex = Mutex()

    private val settingsFlow = MutableStateFlow(run {
        migrateLegacyPrefs()
        Edition.sanitize(loadSettings())
    })

    fun observeLockouts(): Flow<List<LockoutEntry>> =
        database.lockoutDao().observeAll().map { entities -> entities.map { it.toDomain() } }

    fun observeSightings(): Flow<List<SightingRecord>> =
        database.sightingDao().observeAll().map { entities -> entities.map { it.toDomain() } }

    fun observeSightingCount(): Flow<Int> = database.sightingDao().observeCount()

    /** User-created signatures only; none in an edition without them, whatever the database holds. */
    fun observeCustomSignatures(): Flow<List<SignatureRule>> =
        if (!Edition.HAS_CUSTOM_RULES) flowOf(emptyList())
        else database.customSignatureDao().observeAll().map { entities -> entities.map { it.toDomain() } }

    /** Built-in rule id -> enabled override. Missing ids use the catalog default (enabled). */
    fun observeRuleOverrides(): Flow<Map<String, Boolean>> =
        database.ruleOverrideDao().observeAll().map { list -> list.associate { it.ruleId to it.enabled } }

    /** Built-in catalog (with enable overrides applied) followed by user rules. */
    fun observeEffectiveRules(): Flow<List<SignatureRule>> =
        combine(observeCustomSignatures(), observeRuleOverrides()) { custom, overrides ->
            mergeRules(Edition.builtInRules, overrides, custom)
        }

    fun observeSettings(): StateFlow<SentinelSettings> = settingsFlow.asStateFlow()

    fun currentSettings(): SentinelSettings = settingsFlow.value

    suspend fun addLockout(entry: LockoutEntry): Long =
        database.lockoutDao().insert(entry.toEntity())

    suspend fun deleteLockout(id: Long) {
        database.lockoutDao().deleteById(id)
    }

    suspend fun logSighting(record: SightingRecord): Long =
        database.sightingDao().insert(record.toEntity())

    suspend fun logSightings(records: List<SightingRecord>) {
        if (records.isEmpty()) return
        database.sightingDao().insertAll(records.map { it.toEntity() })
    }

    /** Earlier encounters with one radio, from before [beforeMs]; null when never seen. */
    suspend fun seenBefore(mac: String, beforeMs: Long): com.sentinelr8.engine.intelligence.SeenBefore? =
        com.sentinelr8.engine.intelligence.AlertInsights.summarize(
            database.sightingDao().visitsOf(mac, beforeMs).map { Triple(it.timestampMs, it.latitude, it.longitude) }
        )

    suspend fun clearSightings() {
        database.sightingDao().clearAll()
    }

    /**
     * Everything stored here that says where the driver has been: sightings, trips, remembered
     * reports, session statistics, lockouts and leftover export files. Settings and rules stay.
     */
    suspend fun deleteAllLocationData() = withContext(Dispatchers.IO) {
        val all = Long.MAX_VALUE
        database.sightingDao().clearAll()
        database.tripDao().deleteAllPoints()
        database.tripDao().deleteTripsBefore(all)
        database.crowdReportDao().deleteBefore(all)
        database.r8AlertDao().deleteBefore(all)
        database.sessionStatDao().deleteOlderThan(all)
        observeLockouts().first().forEach { database.lockoutDao().deleteById(it.id) }
        File(appContext.cacheDir, EXPORT_DIR).listFiles()?.forEach { it.delete() }
        Unit
    }

    /**
     * Bounds the sightings table: drops rows older than 90 days that are also outside the newest
     * 10,000 (see [com.sentinelr8.data.db.SightingDao.PRUNE_SQL]). Returns the rows deleted.
     */
    suspend fun pruneOldSightings(nowMs: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        database.sightingDao().pruneOld(
            cutoffMs = nowMs - com.sentinelr8.data.db.SightingDao.RETENTION_MS,
            keepRows = com.sentinelr8.data.db.SightingDao.RETENTION_MIN_ROWS
        )
    }

    suspend fun getKnownFixedSightings(): List<SightingRecord> = withContext(Dispatchers.IO) {
        database.sightingDao().getGeolocatedFixedCandidates().map { it.toDomain() }
    }

    /** Writes one per-minute session row and drops rows past the retention window. */
    suspend fun logSessionStat(stat: com.sentinelr8.data.db.SessionStatEntity) = withContext(Dispatchers.IO) {
        val dao = database.sessionStatDao()
        dao.insert(stat)
        // A row stamped by a clock that was set ahead must not prune the real history: retention
        // counts back from whichever is earlier, the row's minute or the current time.
        val reference = minOf(stat.minuteStartMs, System.currentTimeMillis())
        dao.deleteOlderThan(reference - com.sentinelr8.data.db.SessionStatDao.RETENTION_MS)
    }

    suspend fun getLearnerSightings(): List<SightingRecord> = withContext(Dispatchers.IO) {
        database.sightingDao().getGeolocatedSightings().map { it.toDomain() }
    }

    suspend fun getRouterSightings(): List<SightingRecord> = withContext(Dispatchers.IO) {
        database.sightingDao().getGeolocatedRouterSightings().map { it.toDomain() }
    }

    suspend fun saveCustomSignature(rule: SignatureRule) {
        require(rule.id !in DefaultSignatureCatalog.defaultRuleIds) {
            "Built-in rules are toggled with setBuiltInRuleEnabled, not copied"
        }
        database.customSignatureDao().upsert(rule.copy(isCustom = true).toEntity())
    }

    suspend fun deleteCustomSignature(id: String) {
        database.customSignatureDao().deleteById(id)
    }

    suspend fun setBuiltInRuleEnabled(ruleId: String, enabled: Boolean) {
        if (enabled) {
            database.ruleOverrideDao().delete(ruleId)
        } else {
            database.ruleOverrideDao().upsert(RuleOverrideEntity(ruleId = ruleId, enabled = false))
        }
    }

    /**
     * Applies [transform] to the persisted settings (single source of truth) and returns the result.
     * Callers must pass absolute values (e.g. `copy(masterMuted = true)`), never toggles of a copy.
     */
    fun updateSettings(transform: (SentinelSettings) -> SentinelSettings): SentinelSettings =
        synchronized(settingsFlow) {
            val next = Edition.sanitize(transform(settingsFlow.value))
            if (next != settingsFlow.value) {
                saveSettings(next)
                settingsFlow.value = next
            }
            next
        }

    suspend fun suggestLockouts(
        existingLockouts: List<LockoutEntry>,
        radiusMeters: Double,
        lookbackDays: Int = 30
    ): List<LockoutSuggestion> = withContext(Dispatchers.IO) {
        val since = System.currentTimeMillis() - lookbackDays * 86_400_000L
        val records = database.sightingDao().getSlowSightingsSince(10f, since).map { it.toDomain() }
        LockoutSuggester.suggest(records, existingLockouts, radiusMeters)
    }

    suspend fun exportSightingsCsv(): String {
        val records = database.sightingDao().getAllSnapshot().map { it.toDomain() }
        return buildCsv(records)
    }

    suspend fun exportSightingsJson(): String {
        val records = database.sightingDao().getAllSnapshot().map { it.toDomain() }
        return json.encodeToString(records)
    }

    /**
     * Writes an export to app cache (shared via FileProvider), so arbitrarily large logs never go
     * through an Intent extra (which crashes with TransactionTooLargeException past ~500 KB).
     */
    suspend fun writeExportFile(asJson: Boolean): File = exportMutex.withLock {
        withContext(Dispatchers.IO) {
            val dir = File(appContext.cacheDir, EXPORT_DIR).apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(dir, "${Edition.SHORT_NAME.lowercase(Locale.US)}-sightings-$stamp.${if (asJson) "json" else "csv"}")
            // Page by page: the whole history never has to fit in memory as one String. Keyset
            // pages, because the scanner keeps logging (and may prune) while an export runs: OFFSET
            // pages shifted under those writes and exported rows twice or not at all.
            val dao = database.sightingDao()
            try {
                file.bufferedWriter().use { out ->
                    out.write(if (asJson) "[" else CSV_HEADER + "\n")
                    var beforeTs = Long.MAX_VALUE
                    var beforeId = Long.MAX_VALUE
                    var first = true
                    while (true) {
                        val page = dao.getPageBefore(beforeTs, beforeId, EXPORT_PAGE_ROWS)
                        if (page.isEmpty()) break
                        for (entity in page) {
                            val r = entity.toDomain()
                            if (asJson) {
                                if (!first) out.write(",")
                                out.write(json.encodeToString(r))
                            } else {
                                out.write(csvRow(r))
                            }
                            first = false
                        }
                        val last = page.last()
                        beforeTs = last.timestampMs
                        beforeId = last.id
                        if (page.size < EXPORT_PAGE_ROWS) break
                    }
                    if (asJson) out.write("]")
                }
            } catch (t: Throwable) {
                // Never leave a truncated export behind that a later share could pick up.
                file.delete()
                throw t
            }
            file
        }
    }

    /**
     * One-time prefs upgrades, keyed by [KEY_SETTINGS_VERSION]:
     *  v2: builds before Dec 15 2026 persisted the then-default -92 dBm sensitivity. The default is
     *      now -98 dBm (OUI-only router hits are filtered by SSID instead of by a strict floor), so an
     *      untouched -92 is moved to -98. A value the user picked deliberately (anything else) stays.
     */
    private fun migrateLegacyPrefs() {
        // The Waze source was removed: carry its radius over once, then drop both dead keys.
        if (prefs.contains(LEGACY_KEY_WAZE_RADIUS_MILES) || prefs.contains(LEGACY_KEY_WAZE_ENABLED)) {
            val editor = prefs.edit()
            if (!prefs.contains(KEY_CROWD_RADIUS_MILES) && prefs.contains(LEGACY_KEY_WAZE_RADIUS_MILES)) {
                editor.putFloat(KEY_CROWD_RADIUS_MILES, prefs.getFloat(LEGACY_KEY_WAZE_RADIUS_MILES, 3.0f))
            }
            editor.remove(LEGACY_KEY_WAZE_RADIUS_MILES).remove(LEGACY_KEY_WAZE_ENABLED).apply()
        }
        // Device names saved before they moved out of the backed-up file.
        if (deviceNamePrefs !== prefs && DEVICE_NAME_KEYS.any(prefs::contains)) {
            val moved = deviceNamePrefs.edit()
            prefs.getStringSet(KEY_CIVILIAN_SSIDS, null)?.let { moved.putStringSet(KEY_CIVILIAN_SSIDS, it.toSet()) }
            prefs.getString(KEY_CAR_DEVICE_ADDRESS, null)?.let { moved.putString(KEY_CAR_DEVICE_ADDRESS, it) }
            prefs.getString(KEY_CAR_DEVICE_NAME, null)?.let { moved.putString(KEY_CAR_DEVICE_NAME, it) }
            // Written for certain before the old copies go.
            if (moved.commit()) prefs.edit().apply { DEVICE_NAME_KEYS.forEach { remove(it) } }.apply()
        }
        val version = prefs.getInt(KEY_SETTINGS_VERSION, 1)
        if (version >= CURRENT_SETTINGS_VERSION) return
        val stored = if (prefs.contains(KEY_MIN_RSSI_THRESHOLD)) prefs.getInt(KEY_MIN_RSSI_THRESHOLD, -98) else null
        val editor = prefs.edit()
        migratedMinRssi(version, stored)?.let { editor.putInt(KEY_MIN_RSSI_THRESHOLD, it) }
        editor.putInt(KEY_SETTINGS_VERSION, CURRENT_SETTINGS_VERSION).apply()
    }

    private fun loadSettings(): SentinelSettings {
        val audioModeName = prefs.getString(KEY_AUDIO_MODE, AudioMode.VOICE_AND_TONES.name)
        val audioMode = runCatching { AudioMode.valueOf(audioModeName.orEmpty()) }
            .getOrDefault(AudioMode.VOICE_AND_TONES)

        return SentinelSettings(
            audioMode = audioMode,
            quietRideEnabled = prefs.getBoolean(KEY_QUIET_RIDE_ENABLED, true),
            quietRideMph = prefs.getInt(KEY_QUIET_RIDE_MPH, 15),
            // A new key: the old Waze toggle meant a different (now removed) source, so SABRE starts on.
            crowdEnabled = prefs.getBoolean(KEY_CROWD_ENABLED, Edition.CROWD_ON_BY_DEFAULT),
            crowdRadiusMiles = prefs.getFloat(KEY_CROWD_RADIUS_MILES, 3.0f).toDouble(),
            minRssiThreshold = prefs.getInt(KEY_MIN_RSSI_THRESHOLD, -98),
            lockoutRadiusMeters = prefs.getFloat(KEY_LOCKOUT_RADIUS_METERS, 150.0f).toDouble(),
            masterMuted = prefs.getBoolean(KEY_MASTER_MUTED, false),
            alertsViaCarAudio = prefs.getBoolean(KEY_ALERTS_VIA_CAR_AUDIO, true),
            reducedMotionHud = prefs.getBoolean(KEY_REDUCED_MOTION_HUD, false),
            alertVolume = prefs.getFloat(KEY_ALERT_VOLUME, 0.85f).coerceIn(0f, 1f),
            wifiRttEnabled = prefs.getBoolean(KEY_WIFI_RTT_ENABLED, false),
            unidenR8Enabled = prefs.getBoolean(KEY_UNIDEN_R8_ENABLED, false),
            r8HardwareMuteEnabled = prefs.getBoolean(KEY_R8_HARDWARE_MUTE, false),
            r8MuteWithMasterMute = prefs.getBoolean(KEY_R8_MUTE_WITH_MASTER, false),
            r8AutoMuteLockedOut = prefs.getBoolean(KEY_R8_AUTO_MUTE_LOCKED_OUT, false),
            driveLogEnabled = prefs.getBoolean(KEY_DRIVE_LOG_ENABLED, false),
            crowdSameRoadOnly = prefs.getBoolean(KEY_CROWD_SAME_ROAD_ONLY, true),
            crowdParkedQuiet = prefs.getBoolean(KEY_CROWD_PARKED_QUIET, true),
            adsbEnabled = prefs.getBoolean(KEY_ADSB_ENABLED, true),
            adsbRadiusMiles = clampAdsbRadius(prefs.getFloat(KEY_ADSB_RADIUS_MILES, 15.0f).toDouble()),
            adsbMaxAltitudeFt = clampAdsbMaxAltitude(prefs.getInt(KEY_ADSB_MAX_ALTITUDE_FT, 8000)),
            adsbApiKey = secretPrefs.getString(KEY_ADSB_API_KEY, "").orEmpty().trim(),
            overlayMode = runCatching { OverlayMode.valueOf(prefs.getString(KEY_OVERLAY_MODE, null).orEmpty()) }
                .getOrDefault(OverlayMode.ALERTS_ONLY),
            overlayX = prefs.getInt(KEY_OVERLAY_X, 24),
            overlayY = prefs.getInt(KEY_OVERLAY_Y, 220),
            voiceEmergencyRouters = prefs.getBoolean(KEY_VOICE_EMERGENCY_ROUTERS, false),
            civilianSsids = deviceNamePrefs.getStringSet(KEY_CIVILIAN_SSIDS, null)?.toSet().orEmpty(),
            readinessVoiceEnabled = prefs.getBoolean(KEY_READINESS_VOICE, false),
            readinessCardEnabled = prefs.getBoolean(KEY_READINESS_CARD, false),
            carDeviceAddress = deviceNamePrefs.getString(KEY_CAR_DEVICE_ADDRESS, "").orEmpty(),
            carDeviceName = deviceNamePrefs.getString(KEY_CAR_DEVICE_NAME, "").orEmpty(),
            autoStartOnCarConnect = prefs.getBoolean(KEY_AUTO_START_CAR, false),
            autoStopOnCarDisconnect = prefs.getBoolean(KEY_AUTO_STOP_CAR, false),
            autoStopParkedMinutes = prefs.getInt(KEY_AUTO_STOP_PARKED_MIN, 0).coerceIn(0, 120),
            liveUpdateChipEnabled = prefs.getBoolean(KEY_LIVE_UPDATE_CHIP, false),
            watchBuzzEnabled = prefs.getBoolean(KEY_WATCH_BUZZ, false),
            powerGovernorEnabled = prefs.getBoolean(KEY_POWER_GOVERNOR, false),
            burnInShiftEnabled = prefs.getBoolean(KEY_BURN_IN_SHIFT, false),
            nightMode = runCatching { NightMode.valueOf(prefs.getString(KEY_NIGHT_MODE, null).orEmpty()) }
                .getOrDefault(NightMode.OFF),
            alertBrightnessBoost = prefs.getBoolean(KEY_ALERT_BOOST, false),
            pacingAlertsEnabled = prefs.getBoolean(KEY_PACING, false),
            seenBeforeEnabled = prefs.getBoolean(KEY_SEEN_BEFORE, false),
            sceneAlertsEnabled = prefs.getBoolean(KEY_SCENE, false),
            onFootHintEnabled = prefs.getBoolean(KEY_ON_FOOT, false),
            whatIsItButtonEnabled = prefs.getBoolean(KEY_WHAT_IS_IT, false),
            patrolSpotMemoryEnabled = prefs.getBoolean(KEY_PATROL_SPOTS, false),
            tripRecorderEnabled = prefs.getBoolean(KEY_TRIP_RECORDER, false),
            r8HotspotMemoryEnabled = prefs.getBoolean(KEY_R8_HOTSPOTS, false),
            r8CorroborationEnabled = prefs.getBoolean(KEY_R8_CORROBORATION, false),
            r8VoltageEnabled = prefs.getBoolean(KEY_R8_VOLTAGE, false),
            encounterRecapEnabled = prefs.getBoolean(KEY_ENCOUNTER_RECAP, false),
            androidAutoModeEnabled = prefs.getBoolean(KEY_ANDROID_AUTO, false),
            crowdReportMemoryEnabled = prefs.getBoolean(KEY_CROWD_MEMORY, false),
            spokenMetric = prefs.getBoolean(KEY_SPOKEN_METRIC, false),
            ttsVoiceName = prefs.getString(KEY_TTS_VOICE, null).orEmpty(),
            speechRate = prefs.getFloat(KEY_SPEECH_RATE, 1.12f).takeIf { it.isFinite() && it in 0.5f..2.5f } ?: 1.12f,
            voiceVerbosity = prefs.getString(KEY_VOICE_VERBOSITY, null)
                ?.let { v -> runCatching { com.sentinelr8.domain.model.VoiceVerbosity.valueOf(v) }.getOrNull() }
                ?: com.sentinelr8.domain.model.VoiceVerbosity.FULL,
            silencedCategories = prefs.getStringSet(KEY_SILENCED_CATEGORIES, null).orEmpty()
                .mapNotNull { c -> runCatching { ThreatCategory.valueOf(c) }.getOrNull() }.toSet(),
            aircraftSoundEnabled = prefs.getBoolean(KEY_AIRCRAFT_SOUND, false),
            cameraMapEnabled = prefs.getBoolean(KEY_CAMERA_MAP, false),
            cameraMapSoundEnabled = prefs.getBoolean(KEY_CAMERA_MAP_SOUND, false)
        )
    }

    private fun saveSettings(settings: SentinelSettings) {
        prefs.edit()
            .putString(KEY_AUDIO_MODE, settings.audioMode.name)
            .putBoolean(KEY_QUIET_RIDE_ENABLED, settings.quietRideEnabled)
            .putInt(KEY_QUIET_RIDE_MPH, settings.quietRideMph)
            .putBoolean(KEY_CROWD_ENABLED, settings.crowdEnabled)
            .putFloat(KEY_CROWD_RADIUS_MILES, settings.crowdRadiusMiles.toFloat())
            .putInt(KEY_MIN_RSSI_THRESHOLD, settings.minRssiThreshold)
            .putFloat(KEY_LOCKOUT_RADIUS_METERS, settings.lockoutRadiusMeters.toFloat())
            .putBoolean(KEY_MASTER_MUTED, settings.masterMuted)
            .putBoolean(KEY_ALERTS_VIA_CAR_AUDIO, settings.alertsViaCarAudio)
            .putBoolean(KEY_REDUCED_MOTION_HUD, settings.reducedMotionHud)
            .putFloat(KEY_ALERT_VOLUME, settings.alertVolume.coerceIn(0f, 1f))
            .putBoolean(KEY_WIFI_RTT_ENABLED, settings.wifiRttEnabled)
            .putBoolean(KEY_UNIDEN_R8_ENABLED, settings.unidenR8Enabled)
            .putBoolean(KEY_R8_HARDWARE_MUTE, settings.r8HardwareMuteEnabled)
            .putBoolean(KEY_R8_MUTE_WITH_MASTER, settings.r8MuteWithMasterMute)
            .putBoolean(KEY_R8_AUTO_MUTE_LOCKED_OUT, settings.r8AutoMuteLockedOut)
            .putBoolean(KEY_DRIVE_LOG_ENABLED, settings.driveLogEnabled)
            .putBoolean(KEY_CROWD_SAME_ROAD_ONLY, settings.crowdSameRoadOnly)
            .putBoolean(KEY_CROWD_PARKED_QUIET, settings.crowdParkedQuiet)
            .putBoolean(KEY_ADSB_ENABLED, settings.adsbEnabled)
            .putFloat(KEY_ADSB_RADIUS_MILES, clampAdsbRadius(settings.adsbRadiusMiles).toFloat())
            .putInt(KEY_ADSB_MAX_ALTITUDE_FT, clampAdsbMaxAltitude(settings.adsbMaxAltitudeFt))
            .putString(KEY_OVERLAY_MODE, settings.overlayMode.name)
            .putInt(KEY_OVERLAY_X, settings.overlayX)
            .putInt(KEY_OVERLAY_Y, settings.overlayY)
            .putBoolean(KEY_VOICE_EMERGENCY_ROUTERS, settings.voiceEmergencyRouters)
            .putBoolean(KEY_READINESS_VOICE, settings.readinessVoiceEnabled)
            .putBoolean(KEY_READINESS_CARD, settings.readinessCardEnabled)
            .putBoolean(KEY_AUTO_START_CAR, settings.autoStartOnCarConnect)
            .putBoolean(KEY_AUTO_STOP_CAR, settings.autoStopOnCarDisconnect)
            .putInt(KEY_AUTO_STOP_PARKED_MIN, settings.autoStopParkedMinutes.coerceIn(0, 120))
            .putBoolean(KEY_LIVE_UPDATE_CHIP, settings.liveUpdateChipEnabled)
            .putBoolean(KEY_WATCH_BUZZ, settings.watchBuzzEnabled)
            .putBoolean(KEY_POWER_GOVERNOR, settings.powerGovernorEnabled)
            .putBoolean(KEY_BURN_IN_SHIFT, settings.burnInShiftEnabled)
            .putString(KEY_NIGHT_MODE, settings.nightMode.name)
            .putBoolean(KEY_ALERT_BOOST, settings.alertBrightnessBoost)
            .putBoolean(KEY_PACING, settings.pacingAlertsEnabled)
            .putBoolean(KEY_SEEN_BEFORE, settings.seenBeforeEnabled)
            .putBoolean(KEY_SCENE, settings.sceneAlertsEnabled)
            .putBoolean(KEY_ON_FOOT, settings.onFootHintEnabled)
            .putBoolean(KEY_WHAT_IS_IT, settings.whatIsItButtonEnabled)
            .putBoolean(KEY_PATROL_SPOTS, settings.patrolSpotMemoryEnabled)
            .putBoolean(KEY_TRIP_RECORDER, settings.tripRecorderEnabled)
            .putBoolean(KEY_R8_HOTSPOTS, settings.r8HotspotMemoryEnabled)
            .putBoolean(KEY_R8_CORROBORATION, settings.r8CorroborationEnabled)
            .putBoolean(KEY_R8_VOLTAGE, settings.r8VoltageEnabled)
            .putBoolean(KEY_ENCOUNTER_RECAP, settings.encounterRecapEnabled)
            .putBoolean(KEY_ANDROID_AUTO, settings.androidAutoModeEnabled)
            .putBoolean(KEY_CROWD_MEMORY, settings.crowdReportMemoryEnabled)
            .putBoolean(KEY_SPOKEN_METRIC, settings.spokenMetric)
            .putString(KEY_TTS_VOICE, settings.ttsVoiceName)
            .putFloat(KEY_SPEECH_RATE, settings.speechRate)
            .putString(KEY_VOICE_VERBOSITY, settings.voiceVerbosity.name)
            .putStringSet(KEY_SILENCED_CATEGORIES, settings.silencedCategories.map { it.name }.toSet())
            .putBoolean(KEY_AIRCRAFT_SOUND, settings.aircraftSoundEnabled)
            .putBoolean(KEY_CAMERA_MAP, settings.cameraMapEnabled)
            .putBoolean(KEY_CAMERA_MAP_SOUND, settings.cameraMapSoundEnabled)
            .apply()
        deviceNamePrefs.edit()
            .putStringSet(KEY_CIVILIAN_SSIDS, settings.civilianSsids.toSet())
            .putString(KEY_CAR_DEVICE_ADDRESS, settings.carDeviceAddress)
            .putString(KEY_CAR_DEVICE_NAME, settings.carDeviceName)
            .apply()
        val key = settings.adsbApiKey.trim()
        if (key != secretPrefs.getString(KEY_ADSB_API_KEY, "").orEmpty()) {
            secretPrefs.edit().apply { if (key.isEmpty()) remove(KEY_ADSB_API_KEY) else putString(KEY_ADSB_API_KEY, key) }.apply()
        }
    }

    private fun LockoutEntity.toDomain() = LockoutEntry(
        id = id,
        macOrId = macOrId,
        label = label,
        latitude = latitude,
        longitude = longitude,
        radiusMeters = radiusMeters,
        createdAtMs = createdAtMs
    )

    private fun LockoutEntry.toEntity() = LockoutEntity(
        id = id,
        macOrId = macOrId,
        label = label,
        latitude = latitude,
        longitude = longitude,
        radiusMeters = radiusMeters,
        createdAtMs = createdAtMs
    )

    private fun SightingEntity.toDomain() = SightingRecord(
        id = id,
        macOrId = macOrId,
        label = label,
        vendor = vendor,
        category = runCatching { ThreatCategory.valueOf(category) }.getOrDefault(ThreatCategory.CUSTOM),
        confidence = runCatching { ConfidenceLevel.valueOf(confidence) }.getOrDefault(ConfidenceLevel.LOW),
        source = if (source == LEGACY_SOURCE_WAZE) SignalSource.CROWD
            else runCatching { SignalSource.valueOf(source) }.getOrDefault(SignalSource.BLE),
        peakRssi = peakRssi,
        latitude = latitude,
        longitude = longitude,
        speedMph = speedMph,
        timestampMs = timestampMs,
        observedName = observedName,
        ruleId = ruleId,
        matchEvidence = matchEvidence,
        directionClass = directionClass,
        passed = passed,
        userLabel = userLabel,
        rssiTrace = rssiTrace
    )

    private fun SightingRecord.toEntity() = SightingEntity(
        id = id,
        macOrId = macOrId,
        label = label,
        vendor = vendor,
        category = category.name,
        confidence = confidence.name,
        source = source.name,
        peakRssi = peakRssi,
        latitude = latitude,
        longitude = longitude,
        speedMph = speedMph,
        timestampMs = timestampMs,
        observedName = observedName,
        ruleId = ruleId,
        matchEvidence = matchEvidence,
        directionClass = directionClass,
        passed = passed,
        userLabel = userLabel,
        rssiTrace = rssiTrace
    )

    private fun CustomSignatureEntity.toDomain() = SignatureRule(
        id = id,
        label = label,
        vendor = vendor,
        category = runCatching { ThreatCategory.valueOf(category) }.getOrDefault(ThreatCategory.CUSTOM),
        baseConfidence = runCatching { ConfidenceLevel.valueOf(baseConfidence) }.getOrDefault(ConfidenceLevel.MEDIUM),
        ouiPrefixes = splitCsv(ouiPrefixesCsv),
        ssidOrNameRegex = ssidOrNameRegex?.takeIf { it.isNotBlank() },
        bleServiceUuids = splitCsv(bleServiceUuidsCsv),
        bleManufacturerIds = splitCsv(bleManufacturerIdsCsv).mapNotNull { parseIntFlexible(it) },
        allowedSources = splitCsv(allowedSourcesCsv)
            .mapNotNull { runCatching { SignalSource.valueOf(it) }.getOrNull() }
            .filter { it == SignalSource.BLE || it == SignalSource.WIFI }
            .toSet()
            .ifEmpty { setOf(SignalSource.BLE, SignalSource.WIFI) },
        isCustom = true,
        enabled = enabled
    )

    private fun SignatureRule.toEntity() = CustomSignatureEntity(
        id = id,
        label = label,
        vendor = vendor,
        category = category.name,
        baseConfidence = baseConfidence.name,
        ouiPrefixesCsv = ouiPrefixes.joinToString(","),
        ssidOrNameRegex = ssidOrNameRegex?.takeIf { it.isNotBlank() },
        bleServiceUuidsCsv = bleServiceUuids.joinToString(","),
        bleManufacturerIdsCsv = bleManufacturerIds.joinToString(","),
        enabled = enabled,
        allowedSourcesCsv = allowedSources
            .filter { it == SignalSource.BLE || it == SignalSource.WIFI }
            .joinToString(",") { it.name }
    )


    // ------------------------------------------------------------ trips (trip recorder, opt-in)

    suspend fun startTrip(startMs: Long): Long = withContext(Dispatchers.IO) {
        val dao = database.tripDao()
        val id = dao.insertTrip(com.sentinelr8.data.db.TripEntity(startMs = startMs))
        // A trip a crash left open is closed at its last point.
        dao.closeAbandoned(exceptId = id)
        id
    }

    suspend fun addTrackPoints(tripId: Long, points: List<com.sentinelr8.engine.trip.TrackPoint>) = withContext(Dispatchers.IO) {
        if (points.isEmpty()) return@withContext
        database.tripDao().insertPoints(points.map {
            com.sentinelr8.data.db.TrackPointEntity(
                tripId = tripId, timestampMs = it.timestampMs, latitude = it.latitude, longitude = it.longitude,
                speedMph = it.speedMph, headingDeg = it.headingDeg
            )
        })
    }

    suspend fun finishTrip(id: Long, endMs: Long, distanceMeters: Double, maxSpeedMph: Float, pointCount: Int) =
        withContext(Dispatchers.IO) { database.tripDao().finishTrip(id, endMs, distanceMeters, maxSpeedMph, pointCount) }

    fun observeTrips(limit: Int = 60): Flow<List<com.sentinelr8.data.db.TripEntity>> = database.tripDao().observeRecent(limit)

    suspend fun trackOf(tripId: Long): List<com.sentinelr8.engine.trip.TrackPoint> = withContext(Dispatchers.IO) {
        database.tripDao().pointsOf(tripId).map { it.toPoint() }
    }

    suspend fun trackPointsNear(lat: Double, lng: Double, radiusMeters: Double): List<com.sentinelr8.engine.trip.TrackPoint> =
        withContext(Dispatchers.IO) {
            val dLat = radiusMeters / 111_195.0
            val dLng = dLat / kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.05)
            database.tripDao().pointsIn(lat - dLat, lat + dLat, lng - dLng, lng + dLng).map { it.toPoint() }
        }

    private fun com.sentinelr8.data.db.TrackPointEntity.toPoint() =
        com.sentinelr8.engine.trip.TrackPoint(timestampMs, latitude, longitude, speedMph, headingDeg)

    suspend fun tripSummary(trip: com.sentinelr8.data.db.TripEntity, nowMs: Long = System.currentTimeMillis()):
        com.sentinelr8.engine.trip.TripSummary = withContext(Dispatchers.IO) {
        val end = trip.endMs ?: nowMs
        val sightings = database.sightingDao().between(trip.startMs, end).map { it.toDomain() }
        val r8 = database.r8AlertDao().between(trip.startMs, end).map { it.band to it.corroborated }
        val reports = database.crowdReportDao().between(trip.startMs, end)
            .count { (it.closestMeters ?: Double.MAX_VALUE) <= REPORT_PASSED_M }
        val throttled = database.sessionStatDao().throttledMinutes(trip.startMs, end)
        com.sentinelr8.engine.trip.TripSummaries.build(trip.startMs, end, trip.distanceMeters, sightings, r8, reports, throttled)
    }

    /** Trips, R8 history and remembered reports past their retention. Once per session. */
    suspend fun pruneHistory(nowMs: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val trips = database.tripDao()
        val tripCutoff = nowMs - com.sentinelr8.data.db.TripDao.RETENTION_MS
        trips.deletePointsOfTripsBefore(tripCutoff)
        trips.deleteTripsBefore(tripCutoff)
        database.r8AlertDao().deleteBefore(nowMs - com.sentinelr8.data.db.R8AlertDao.RETENTION_MS)
        database.crowdReportDao().deleteBefore(nowMs - com.sentinelr8.data.db.CrowdReportDao.RETENTION_MS)
    }

    // ------------------------------------------------------------ R8 history

    suspend fun addR8Encounters(list: List<com.sentinelr8.engine.r8.R8Encounter>) = withContext(Dispatchers.IO) {
        list.forEach {
            database.r8AlertDao().insert(
                com.sentinelr8.data.db.R8AlertEntity(
                    startMs = it.startMs, endMs = it.endMs, band = it.band, frequencyGhz = it.frequencyGhz,
                    peakBars = it.peakBars, latitude = it.latitude, longitude = it.longitude, headingDeg = it.headingDeg,
                    speedMph = it.speedMph, corroborated = it.corroborated
                )
            )
        }
    }

    suspend fun r8Encounters(sinceMs: Long): List<com.sentinelr8.engine.r8.R8Encounter> = withContext(Dispatchers.IO) {
        database.r8AlertDao().since(sinceMs).map {
            com.sentinelr8.engine.r8.R8Encounter(
                it.startMs, it.endMs, it.band, it.frequencyGhz, it.peakBars, it.latitude, it.longitude, it.headingDeg,
                it.speedMph, it.corroborated
            )
        }
    }

    // ------------------------------------------------------------ SABRE report memory (opt-in)

    /** Keeps each delivered report once, with how close the car came to it. */
    suspend fun rememberCrowdReports(alerts: List<DetectedThreat>, nowMs: Long) = withContext(Dispatchers.IO) {
        val dao = database.crowdReportDao()
        for (a in alerts) {
            if (a.id.startsWith("TEST:")) continue
            val lat = a.latitude ?: continue
            val lng = a.longitude ?: continue
            if (!lat.isFinite() || !lng.isFinite()) continue
            val old = dao.get(a.macOrId)
            val dist = a.distanceMeters?.takeIf { it.isFinite() && it >= 0 }
            dao.upsert(
                com.sentinelr8.data.db.CrowdReportEntity(
                    id = a.macOrId,
                    subtype = a.subtype,
                    latitude = lat,
                    longitude = lng,
                    firstSeenMs = old?.firstSeenMs ?: nowMs,
                    lastSeenMs = nowMs,
                    closestMeters = listOfNotNull(old?.closestMeters, dist).minOrNull()
                )
            )
        }
    }

    // ------------------------------------------------------------ encounter review

    suspend fun setUserLabel(sightingId: Long, label: com.sentinelr8.domain.model.UserLabel?) = withContext(Dispatchers.IO) {
        database.sightingDao().setUserLabel(sightingId, label?.name)
    }

    suspend fun labelCounts(ruleId: String): Map<String, Int> = withContext(Dispatchers.IO) {
        database.sightingDao().labelCounts(ruleId).associate { it.label to it.n }
    }

    // ------------------------------------------------------------ history map

    suspend fun heatPoints(): List<com.sentinelr8.engine.intelligence.HeatPoint> = withContext(Dispatchers.IO) {
        val out = mutableListOf<com.sentinelr8.engine.intelligence.HeatPoint>()
        database.sightingDao().getGeolocatedSightings().forEach { e ->
            val kind = when (e.category) {
                ThreatCategory.MOBILE_PATROL_BLE.name, ThreatCategory.MOBILE_PATROL_ROUTER.name ->
                    com.sentinelr8.engine.intelligence.HeatKind.PATROL
                ThreatCategory.FIXED_ALPR.name -> com.sentinelr8.engine.intelligence.HeatKind.ALPR
                else -> null
            } ?: return@forEach
            // A user's "not police" verdict keeps a sighting off the history map.
            if (e.userLabel == com.sentinelr8.domain.model.UserLabel.NOT_POLICE.name) return@forEach
            out += com.sentinelr8.engine.intelligence.HeatPoint(e.latitude!!, e.longitude!!, e.timestampMs, kind)
        }
        database.r8AlertDao().since(0L).forEach { a ->
            if (!com.sentinelr8.engine.r8.R8EncounterTracker.isEnforcementBand(a.band)) return@forEach
            val lat = a.latitude ?: return@forEach
            val lng = a.longitude ?: return@forEach
            out += com.sentinelr8.engine.intelligence.HeatPoint(lat, lng, a.startMs, com.sentinelr8.engine.intelligence.HeatKind.R8)
        }
        database.crowdReportDao().between(0L, Long.MAX_VALUE).forEach { r ->
            out += com.sentinelr8.engine.intelligence.HeatPoint(r.latitude, r.longitude, r.firstSeenMs, com.sentinelr8.engine.intelligence.HeatKind.REPORT)
        }
        out
    }

    // ------------------------------------------------------------ profile backup

    suspend fun exportProfile(nowMs: Long = System.currentTimeMillis()): String = withContext(Dispatchers.IO) {
        ProfileBackups.encode(
            ProfileBackup(
                exportedAtMs = nowMs,
                settings = currentSettings(),
                lockouts = database.lockoutDao().observeAll().first().map { it.toDomain() },
                customRules = database.customSignatureDao().observeAll().first().map { it.toDomain() },
                disabledBuiltInRules = database.ruleOverrideDao().observeAll().first().filter { !it.enabled }.map { it.ruleId }
            )
        )
    }

    /** Returns how many lockouts and rules were added. */
    suspend fun importProfile(text: String, replaceSettings: Boolean): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val backup = ProfileBackups.decode(text)
        val plan = ProfileBackups.plan(
            backup = backup,
            currentSettings = currentSettings(),
            existingLockouts = database.lockoutDao().observeAll().first().map { it.toDomain() },
            builtInRuleIds = DefaultSignatureCatalog.defaultRuleIds.toSet(),
            replaceSettings = replaceSettings,
            acceptRules = Edition.HAS_CUSTOM_RULES,
            keepSharingChoices = Edition.ASKS_BEFORE_SHARING
        )
        plan.newLockouts.forEach { addLockout(it) }
        plan.rules.forEach { saveCustomSignature(it) }
        plan.disabledBuiltInRules.forEach { setBuiltInRuleEnabled(it, false) }
        updateSettings { plan.settings }
        plan.newLockouts.size to plan.rules.size
    }

    companion object {
        /** A remembered report the car came this close to counts as passed in a trip summary. */
        const val REPORT_PASSED_M = 800.0

        private const val PREFS_NAME = "sentinel_r8_prefs"
        private const val KEY_AUDIO_MODE = "audio_mode"
        private const val KEY_QUIET_RIDE_ENABLED = "quiet_ride_enabled"
        private const val KEY_QUIET_RIDE_MPH = "quiet_ride_mph"
        private const val KEY_CROWD_ENABLED = "crowd_sabre_enabled"
        private const val KEY_CROWD_RADIUS_MILES = "crowd_radius_miles"
        private const val LEGACY_KEY_WAZE_RADIUS_MILES = "waze_radius_miles"
        private const val LEGACY_KEY_WAZE_ENABLED = "waze_enabled"
        private const val KEY_VOICE_EMERGENCY_ROUTERS = "voice_emergency_routers"
        private const val KEY_READINESS_VOICE = "readiness_voice"
        private const val KEY_READINESS_CARD = "readiness_card"
        private const val KEY_CAR_DEVICE_ADDRESS = "car_device_address"
        private const val KEY_CAR_DEVICE_NAME = "car_device_name"
        private const val KEY_AUTO_START_CAR = "auto_start_car_connect"
        private const val KEY_AUTO_STOP_CAR = "auto_stop_car_disconnect"
        private const val KEY_AUTO_STOP_PARKED_MIN = "auto_stop_parked_minutes"
        private const val KEY_LIVE_UPDATE_CHIP = "live_update_chip"
        private const val KEY_WATCH_BUZZ = "watch_buzz"
        private const val KEY_POWER_GOVERNOR = "power_governor"
        private const val KEY_BURN_IN_SHIFT = "burn_in_shift"
        private const val KEY_NIGHT_MODE = "night_mode"
        private const val KEY_ALERT_BOOST = "alert_brightness_boost"
        private const val KEY_PACING = "pacing_alerts"
        private const val KEY_SEEN_BEFORE = "seen_before"
        private const val KEY_SCENE = "scene_alerts"
        private const val KEY_ON_FOOT = "on_foot_hint"
        private const val KEY_WHAT_IS_IT = "what_is_it_button"
        private const val KEY_PATROL_SPOTS = "patrol_spot_memory"
        private const val KEY_TRIP_RECORDER = "trip_recorder"
        private const val KEY_R8_HOTSPOTS = "r8_hotspot_memory"
        private const val KEY_R8_CORROBORATION = "r8_corroboration"
        private const val KEY_R8_VOLTAGE = "r8_voltage"
        private const val KEY_ENCOUNTER_RECAP = "encounter_recap"
        private const val KEY_ANDROID_AUTO = "android_auto_mode"
        private const val KEY_CROWD_MEMORY = "crowd_report_memory"
        private const val KEY_SPOKEN_METRIC = "spoken_metric"
        private const val KEY_TTS_VOICE = "tts_voice"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_VOICE_VERBOSITY = "voice_verbosity"
        private const val KEY_SILENCED_CATEGORIES = "silenced_categories"
        private const val KEY_CIVILIAN_SSIDS = "civilian_ssids"
        /** Sightings stored before crowd alerts moved to SABRE carry this source name. */
        private const val LEGACY_SOURCE_WAZE = "WAZE"
        private const val KEY_MIN_RSSI_THRESHOLD = "min_rssi_threshold"
        private const val KEY_LOCKOUT_RADIUS_METERS = "lockout_radius_meters"
        private const val KEY_MASTER_MUTED = "master_muted"
        private const val KEY_ALERTS_VIA_CAR_AUDIO = "alerts_via_car_audio"
        private const val KEY_REDUCED_MOTION_HUD = "reduced_motion_hud"
        private const val KEY_ALERT_VOLUME = "alert_volume"
        private const val KEY_WIFI_RTT_ENABLED = "wifi_rtt_enabled"
        private const val KEY_UNIDEN_R8_ENABLED = "uniden_r8_enabled"
        private const val KEY_R8_HARDWARE_MUTE = "r8_hardware_mute_enabled"
        private const val KEY_R8_MUTE_WITH_MASTER = "r8_mute_with_master_mute"
        private const val KEY_R8_AUTO_MUTE_LOCKED_OUT = "r8_auto_mute_locked_out"
        private const val KEY_DRIVE_LOG_ENABLED = "drive_log_enabled"
        private const val KEY_CROWD_SAME_ROAD_ONLY = "crowd_same_road_only"
        private const val KEY_CROWD_PARKED_QUIET = "crowd_parked_quiet"
        private const val KEY_ADSB_ENABLED = "adsb_enabled"
        private const val KEY_AIRCRAFT_SOUND = "aircraft_sound_enabled"
        private const val KEY_CAMERA_MAP = "camera_map_enabled"
        private const val KEY_CAMERA_MAP_SOUND = "camera_map_sound_enabled"
        private const val KEY_ADSB_RADIUS_MILES = "adsb_radius_miles"
        private const val KEY_ADSB_MAX_ALTITUDE_FT = "adsb_max_altitude_ft"
        private const val KEY_OVERLAY_MODE = "overlay_mode"
        private const val KEY_OVERLAY_X = "overlay_x"
        private const val KEY_OVERLAY_Y = "overlay_y"
        /** Must match the excluded file in res/xml/backup_rules.xml and data_extraction_rules.xml. */
        const val SECRET_PREFS_NAME = "sentinel_r8_secrets"
        private val DEVICE_NAME_KEYS = listOf(KEY_CIVILIAN_SSIDS, KEY_CAR_DEVICE_ADDRESS, KEY_CAR_DEVICE_NAME)

        /** File for names of other people's devices: next to the secrets where the backup must not have them. */
        fun deviceNamePrefsFile(backedUp: Boolean = Edition.BACKS_UP_DEVICE_NAMES): String =
            if (backedUp) PREFS_NAME else SECRET_PREFS_NAME
        private const val KEY_ADSB_API_KEY = "adsb_api_key"
        private const val KEY_SETTINGS_VERSION = "settings_version"
        const val CURRENT_SETTINGS_VERSION = 2
        const val LEGACY_DEFAULT_MIN_RSSI = -92
        const val DEFAULT_MIN_RSSI = -98

        /** Returns the min-RSSI value to write during migration from [fromVersion], or null to keep it. */
        fun migratedMinRssi(fromVersion: Int, storedMinRssi: Int?): Int? =
            if (fromVersion < 2 && storedMinRssi == LEGACY_DEFAULT_MIN_RSSI) DEFAULT_MIN_RSSI else null
        const val EXPORT_DIR = "exports"

        fun clampAdsbRadius(miles: Double): Double =
            if (miles.isNaN()) 15.0 else miles.coerceIn(SentinelSettings.ADSB_RADIUS_RANGE)

        fun clampAdsbMaxAltitude(feet: Int): Int = feet.coerceIn(SentinelSettings.ADSB_MAX_ALTITUDE_RANGE)

        fun mergeRules(
            builtIns: List<SignatureRule>,
            overrides: Map<String, Boolean>,
            custom: List<SignatureRule>
        ): List<SignatureRule> {
            val builtInIds = builtIns.map { it.id }.toSet()
            val merged = builtIns.map { rule ->
                overrides[rule.id]?.let { rule.copy(enabled = it) } ?: rule
            }
            return merged + custom.filter { it.id !in builtInIds }
        }

        /** Accepts "4941", "0x1355" or "1355h"-style manufacturer IDs. */
        fun parseIntFlexible(raw: String): Int? {
            val t = raw.trim()
            return when {
                t.startsWith("0x", ignoreCase = true) -> t.substring(2).toIntOrNull(16)
                t.length > 1 && t.endsWith("h", ignoreCase = true) -> t.dropLast(1).toIntOrNull(16)
                else -> t.toIntOrNull()
            }
        }

        private fun splitCsv(raw: String): List<String> =
            raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        const val CSV_HEADER =
            "id,timestampMs,macOrId,label,vendor,category,confidence,source,peakRssi,latitude,longitude,speedMph,observedName,ruleId,matchEvidence,directionClass,passed"
        private const val EXPORT_PAGE_ROWS = 2_000

        fun buildCsv(records: List<SightingRecord>): String {
            val sb = StringBuilder()
            sb.appendLine(CSV_HEADER)
            for (r in records) sb.append(csvRow(r))
            return sb.toString()
        }

        /** One CSV line for [r], newline included. */
        fun csvRow(r: SightingRecord): String {
            val sb = StringBuilder()
            run {
                sb.append(r.id).append(',')
                sb.append(r.timestampMs).append(',')
                sb.append(csvCell(r.macOrId)).append(',')
                sb.append(csvCell(r.label)).append(',')
                sb.append(csvCell(r.vendor)).append(',')
                sb.append(r.category.name).append(',')
                sb.append(r.confidence.name).append(',')
                sb.append(r.source.name).append(',')
                sb.append(r.peakRssi).append(',')
                sb.append(r.latitude?.toString().orEmpty()).append(',')
                sb.append(r.longitude?.toString().orEmpty()).append(',')
                sb.append(r.speedMph).append(',')
                sb.append(csvCell(r.observedName.orEmpty())).append(',')
                sb.append(csvCell(r.ruleId.orEmpty())).append(',')
                sb.append(csvCell(r.matchEvidence.orEmpty())).append(',')
                sb.append(csvCell(r.directionClass.orEmpty())).append(',')
                sb.append(r.passed?.toString().orEmpty()).append('\n')
            }
            return sb.toString()
        }

        /**
         * Escapes a text cell. Over-the-air names are attacker-controlled (anyone can name a
         * hotspot "=HYPERLINK(...)"), so cells starting with a formula trigger are prefixed with '.
         */
        fun csvCell(value: String): String {
            val guarded = if (value.isNotEmpty() && value[0] in FORMULA_TRIGGERS) "'$value" else value
            return if (guarded.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
                "\"${guarded.replace("\"", "\"\"")}\""
            } else {
                guarded
            }
        }

        private val FORMULA_TRIGGERS = charArrayOf('=', '+', '-', '@', '\t', '\r')
    }
}
