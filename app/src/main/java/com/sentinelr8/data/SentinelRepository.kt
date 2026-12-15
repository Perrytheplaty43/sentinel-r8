package com.sentinelr8.data

import android.content.Context
import android.content.SharedPreferences
import com.sentinelr8.data.db.CustomSignatureEntity
import com.sentinelr8.data.db.LockoutEntity
import com.sentinelr8.data.db.SentinelDatabase
import com.sentinelr8.data.db.SightingEntity
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SentinelRepository(context: Context) {

    private val database: SentinelDatabase = SentinelDatabase.getInstance(context)
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val settingsFlow = MutableStateFlow(loadSettings())

    fun observeLockouts(): Flow<List<LockoutEntry>> =
        database.lockoutDao().observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    fun observeSightings(): Flow<List<SightingRecord>> =
        database.sightingDao().observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    fun observeCustomSignatures(): Flow<List<SignatureRule>> =
        database.customSignatureDao().observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    fun observeSettings(): StateFlow<SentinelSettings> = settingsFlow.asStateFlow()

    suspend fun addLockout(entry: LockoutEntry): Long {
        return database.lockoutDao().insert(entry.toEntity())
    }

    suspend fun deleteLockout(id: Long) {
        database.lockoutDao().deleteById(id)
    }

    suspend fun logSighting(record: SightingRecord): Long {
        return database.sightingDao().insert(record.toEntity())
    }

    suspend fun clearSightings() {
        database.sightingDao().clearAll()
    }

    suspend fun saveCustomSignature(rule: SignatureRule) {
        database.customSignatureDao().upsert(rule.toEntity())
    }

    suspend fun deleteCustomSignature(id: String) {
        database.customSignatureDao().deleteById(id)
    }

    fun updateSettings(transform: (SentinelSettings) -> SentinelSettings): SentinelSettings {
        val updated = synchronized(settingsFlow) {
            val next = transform(settingsFlow.value)
            saveSettings(next)
            settingsFlow.value = next
            next
        }
        return updated
    }

    suspend fun exportSightingsCsv(): String {
        val records = database.sightingDao().getAllSnapshot().map { it.toDomain() }
        val sb = StringBuilder()
        sb.appendLine("id,timestampMs,macOrId,label,vendor,category,confidence,source,peakRssi,latitude,longitude,speedMph")
        for (r in records) {
            sb.append(r.id).append(',')
            sb.append(r.timestampMs).append(',')
            sb.append(csvEscape(r.macOrId)).append(',')
            sb.append(csvEscape(r.label)).append(',')
            sb.append(csvEscape(r.vendor)).append(',')
            sb.append(r.category.name).append(',')
            sb.append(r.confidence.name).append(',')
            sb.append(r.source.name).append(',')
            sb.append(r.peakRssi).append(',')
            sb.append(r.latitude?.toString().orEmpty()).append(',')
            sb.append(r.longitude?.toString().orEmpty()).append(',')
            sb.append(r.speedMph).append('\n')
        }
        return sb.toString()
    }

    suspend fun exportSightingsJson(): String {
        val records = database.sightingDao().getAllSnapshot().map { it.toDomain() }
        return json.encodeToString(records)
    }

    private fun loadSettings(): SentinelSettings {
        val audioModeName = prefs.getString(KEY_AUDIO_MODE, AudioMode.VOICE_AND_TONES.name)
        val audioMode = runCatching { AudioMode.valueOf(audioModeName.orEmpty()) }
            .getOrDefault(AudioMode.VOICE_AND_TONES)

        return SentinelSettings(
            audioMode = audioMode,
            quietRideEnabled = prefs.getBoolean(KEY_QUIET_RIDE_ENABLED, true),
            quietRideMph = prefs.getInt(KEY_QUIET_RIDE_MPH, 15),
            wazeEnabled = prefs.getBoolean(KEY_WAZE_ENABLED, true),
            wazeRadiusMiles = prefs.getFloat(KEY_WAZE_RADIUS_MILES, 3.0f).toDouble(),
            minRssiThreshold = prefs.getInt(KEY_MIN_RSSI_THRESHOLD, -98),
            lockoutRadiusMeters = prefs.getFloat(KEY_LOCKOUT_RADIUS_METERS, 150.0f).toDouble(),
            masterMuted = prefs.getBoolean(KEY_MASTER_MUTED, false)
        )
    }

    private fun saveSettings(settings: SentinelSettings) {
        prefs.edit()
            .putString(KEY_AUDIO_MODE, settings.audioMode.name)
            .putBoolean(KEY_QUIET_RIDE_ENABLED, settings.quietRideEnabled)
            .putInt(KEY_QUIET_RIDE_MPH, settings.quietRideMph)
            .putBoolean(KEY_WAZE_ENABLED, settings.wazeEnabled)
            .putFloat(KEY_WAZE_RADIUS_MILES, settings.wazeRadiusMiles.toFloat())
            .putInt(KEY_MIN_RSSI_THRESHOLD, settings.minRssiThreshold)
            .putFloat(KEY_LOCKOUT_RADIUS_METERS, settings.lockoutRadiusMeters.toFloat())
            .putBoolean(KEY_MASTER_MUTED, settings.masterMuted)
            .apply()
    }

    private fun csvEscape(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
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
        source = runCatching { SignalSource.valueOf(source) }.getOrDefault(SignalSource.BLE),
        peakRssi = peakRssi,
        latitude = latitude,
        longitude = longitude,
        speedMph = speedMph,
        timestampMs = timestampMs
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
        timestampMs = timestampMs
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
        bleManufacturerIds = splitCsv(bleManufacturerIdsCsv).mapNotNull { it.toIntOrNull() },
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
        enabled = enabled
    )

    private fun splitCsv(raw: String): List<String> =
        raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        private const val PREFS_NAME = "sentinel_r8_prefs"
        private const val KEY_AUDIO_MODE = "audio_mode"
        private const val KEY_QUIET_RIDE_ENABLED = "quiet_ride_enabled"
        private const val KEY_QUIET_RIDE_MPH = "quiet_ride_mph"
        private const val KEY_WAZE_ENABLED = "waze_enabled"
        private const val KEY_WAZE_RADIUS_MILES = "waze_radius_miles"
        private const val KEY_MIN_RSSI_THRESHOLD = "min_rssi_threshold"
        private const val KEY_LOCKOUT_RADIUS_METERS = "lockout_radius_meters"
        private const val KEY_MASTER_MUTED = "master_muted"
    }
}
