package com.sentinelr8.data

import android.content.Context
import android.content.SharedPreferences
import com.sentinelr8.data.db.CustomSignatureEntity
import com.sentinelr8.data.db.LockoutEntity
import com.sentinelr8.data.db.RuleOverrideEntity
import com.sentinelr8.data.db.SentinelDatabase
import com.sentinelr8.data.db.SightingEntity
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.LockoutEntry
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
import kotlinx.coroutines.flow.map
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

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val settingsFlow = MutableStateFlow(run {
        migrateLegacyPrefs()
        loadSettings()
    })

    fun observeLockouts(): Flow<List<LockoutEntry>> =
        database.lockoutDao().observeAll().map { entities -> entities.map { it.toDomain() } }

    fun observeSightings(): Flow<List<SightingRecord>> =
        database.sightingDao().observeAll().map { entities -> entities.map { it.toDomain() } }

    fun observeSightingCount(): Flow<Int> = database.sightingDao().observeCount()

    /** User-created signatures only. */
    fun observeCustomSignatures(): Flow<List<SignatureRule>> =
        database.customSignatureDao().observeAll().map { entities -> entities.map { it.toDomain() } }

    /** Built-in rule id -> enabled override. Missing ids use the catalog default (enabled). */
    fun observeRuleOverrides(): Flow<Map<String, Boolean>> =
        database.ruleOverrideDao().observeAll().map { list -> list.associate { it.ruleId to it.enabled } }

    /** Built-in catalog (with enable overrides applied) followed by user rules. */
    fun observeEffectiveRules(): Flow<List<SignatureRule>> =
        combine(observeCustomSignatures(), observeRuleOverrides()) { custom, overrides ->
            mergeRules(DefaultSignatureCatalog.defaultRules, overrides, custom)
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

    suspend fun clearSightings() {
        database.sightingDao().clearAll()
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
        dao.deleteOlderThan(stat.minuteStartMs - com.sentinelr8.data.db.SessionStatDao.RETENTION_MS)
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
            val next = transform(settingsFlow.value)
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
    suspend fun writeExportFile(asJson: Boolean): File = withContext(Dispatchers.IO) {
        val dir = File(appContext.cacheDir, EXPORT_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "sentinel-sightings-$stamp.${if (asJson) "json" else "csv"}")
        // Page by page: the whole history never has to fit in memory as one String.
        val dao = database.sightingDao()
        file.bufferedWriter().use { out ->
            out.write(if (asJson) "[" else CSV_HEADER + "\n")
            var offset = 0
            var first = true
            while (true) {
                val page = dao.getPage(EXPORT_PAGE_ROWS, offset).map { it.toDomain() }
                if (page.isEmpty()) break
                for (r in page) {
                    if (asJson) {
                        if (!first) out.write(",")
                        out.write(json.encodeToString(r))
                    } else {
                        out.write(csvRow(r))
                    }
                    first = false
                }
                offset += page.size
                if (page.size < EXPORT_PAGE_ROWS) break
            }
            if (asJson) out.write("]")
        }
        file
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
            crowdEnabled = prefs.getBoolean(KEY_CROWD_ENABLED, true),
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
            adsbEnabled = prefs.getBoolean(KEY_ADSB_ENABLED, true),
            adsbRadiusMiles = clampAdsbRadius(prefs.getFloat(KEY_ADSB_RADIUS_MILES, 15.0f).toDouble()),
            adsbMaxAltitudeFt = clampAdsbMaxAltitude(prefs.getInt(KEY_ADSB_MAX_ALTITUDE_FT, 8000)),
            adsbApiKey = secretPrefs.getString(KEY_ADSB_API_KEY, "").orEmpty().trim(),
            overlayMode = runCatching { OverlayMode.valueOf(prefs.getString(KEY_OVERLAY_MODE, null).orEmpty()) }
                .getOrDefault(OverlayMode.ALERTS_ONLY),
            overlayX = prefs.getInt(KEY_OVERLAY_X, 24),
            overlayY = prefs.getInt(KEY_OVERLAY_Y, 220),
            voiceEmergencyRouters = prefs.getBoolean(KEY_VOICE_EMERGENCY_ROUTERS, false),
            civilianSsids = prefs.getStringSet(KEY_CIVILIAN_SSIDS, null)?.toSet().orEmpty()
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
            .putBoolean(KEY_ADSB_ENABLED, settings.adsbEnabled)
            .putFloat(KEY_ADSB_RADIUS_MILES, clampAdsbRadius(settings.adsbRadiusMiles).toFloat())
            .putInt(KEY_ADSB_MAX_ALTITUDE_FT, clampAdsbMaxAltitude(settings.adsbMaxAltitudeFt))
            .putString(KEY_OVERLAY_MODE, settings.overlayMode.name)
            .putInt(KEY_OVERLAY_X, settings.overlayX)
            .putInt(KEY_OVERLAY_Y, settings.overlayY)
            .putBoolean(KEY_VOICE_EMERGENCY_ROUTERS, settings.voiceEmergencyRouters)
            .putStringSet(KEY_CIVILIAN_SSIDS, settings.civilianSsids.toSet())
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
        passed = passed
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
        passed = passed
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

    companion object {
        private const val PREFS_NAME = "sentinel_r8_prefs"
        private const val KEY_AUDIO_MODE = "audio_mode"
        private const val KEY_QUIET_RIDE_ENABLED = "quiet_ride_enabled"
        private const val KEY_QUIET_RIDE_MPH = "quiet_ride_mph"
        private const val KEY_CROWD_ENABLED = "crowd_sabre_enabled"
        private const val KEY_CROWD_RADIUS_MILES = "crowd_radius_miles"
        private const val LEGACY_KEY_WAZE_RADIUS_MILES = "waze_radius_miles"
        private const val LEGACY_KEY_WAZE_ENABLED = "waze_enabled"
        private const val KEY_VOICE_EMERGENCY_ROUTERS = "voice_emergency_routers"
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
        private const val KEY_ADSB_ENABLED = "adsb_enabled"
        private const val KEY_ADSB_RADIUS_MILES = "adsb_radius_miles"
        private const val KEY_ADSB_MAX_ALTITUDE_FT = "adsb_max_altitude_ft"
        private const val KEY_OVERLAY_MODE = "overlay_mode"
        private const val KEY_OVERLAY_X = "overlay_x"
        private const val KEY_OVERLAY_Y = "overlay_y"
        /** Must match the excluded file in res/xml/backup_rules.xml and data_extraction_rules.xml. */
        const val SECRET_PREFS_NAME = "sentinel_r8_secrets"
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
                else -> t.toIntOrNull()
            }
        }

        private fun splitCsv(raw: String): List<String> =
            raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        const val CSV_HEADER =
            "id,timestampMs,macOrId,label,vendor,category,confidence,source,peakRssi,latitude,longitude,speedMph,observedName,ruleId,matchEvidence"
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
                sb.append(csvCell(r.matchEvidence.orEmpty())).append('\n')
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
