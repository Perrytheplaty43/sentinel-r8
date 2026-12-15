package com.sentinelr8.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThreatCategory {
    MOBILE_PATROL_BLE,
    MOBILE_PATROL_ROUTER,
    FIXED_ALPR,
    CROWD_POLICE,
    CUSTOM
}

@Serializable
enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW
}

@Serializable
enum class ApproachTrend {
    APPROACHING,
    STEADY,
    RECEDING
}

@Serializable
enum class AudioMode {
    VOICE_AND_TONES,
    TONES_ONLY,
    VISUAL_ONLY
}

@Serializable
enum class SignalSource {
    BLE,
    WIFI,
    WAZE
}

data class RawSignalObservation(
    val macOrId: String,
    val nameOrSsid: String?,
    val rssi: Int,
    val source: SignalSource,
    val serviceUuids: List<String> = emptyList(),
    val manufacturerIds: List<Int> = emptyList(),
    val frequencyMhz: Int? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Serializable
data class SignatureRule(
    val id: String,
    val label: String,
    val vendor: String,
    val category: ThreatCategory,
    val baseConfidence: ConfidenceLevel,
    val ouiPrefixes: List<String> = emptyList(),
    val ssidOrNameRegex: String? = null,
    val bleServiceUuids: List<String> = emptyList(),
    val bleManufacturerIds: List<Int> = emptyList(),
    val allowedSources: Set<SignalSource> = setOf(SignalSource.BLE, SignalSource.WIFI),
    val isCustom: Boolean = false,
    val enabled: Boolean = true
)

data class DetectedThreat(
    val id: String,
    val macOrId: String,
    val displayName: String,
    val vendor: String,
    val category: ThreatCategory,
    val confidence: ConfidenceLevel,
    val source: SignalSource,
    val rawRssi: Int,
    val smoothedRssi: Double,
    val signalBars: Int,
    val trend: ApproachTrend,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val distanceMeters: Double? = null,
    val bearingDegrees: Double? = null,
    val isLockedOut: Boolean = false,
    val isMuted: Boolean = false,
    val subtype: String? = null
)

@Serializable
data class LockoutEntry(
    val id: Long = 0,
    val macOrId: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 150.0,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class SightingRecord(
    val id: Long = 0,
    val macOrId: String,
    val label: String,
    val vendor: String,
    val category: ThreatCategory,
    val confidence: ConfidenceLevel,
    val source: SignalSource,
    val peakRssi: Int,
    val latitude: Double?,
    val longitude: Double?,
    val speedMph: Float,
    val timestampMs: Long = System.currentTimeMillis()
)

@Serializable
data class SentinelSettings(
    val audioMode: AudioMode = AudioMode.VOICE_AND_TONES,
    val quietRideEnabled: Boolean = true,
    val quietRideMph: Int = 15,
    val wazeEnabled: Boolean = true,
    val wazeRadiusMiles: Double = 3.0,
    val minRssiThreshold: Int = -98,
    val lockoutRadiusMeters: Double = 150.0,
    val masterMuted: Boolean = false
)

data class SentinelHudState(
    val isScanning: Boolean = false,
    val bleActive: Boolean = false,
    val wifiActive: Boolean = false,
    val wifiThrottledDetected: Boolean = false,
    val blePacketsCount: Long = 0,
    val wifiScansCount: Long = 0,
    val speedMph: Float = 0f,
    val headingDegrees: Float = 0f,
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    val quietRideActive: Boolean = false,
    val activeThreats: List<DetectedThreat> = emptyList(),
    val wazeAlerts: List<DetectedThreat> = emptyList(),
    val topThreat: DetectedThreat? = null,
    val settings: SentinelSettings = SentinelSettings(),
    val wazeStatus: String = "Idle"
)
