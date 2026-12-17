package com.sentinelr8.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThreatCategory {
    MOBILE_PATROL_BLE,
    MOBILE_PATROL_ROUTER,
    FIXED_ALPR,
    CROWD_POLICE,
    RADAR_BAND,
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
    CROWD,
    LOCAL_MAP,
    UNIDEN_R8
}

/** State of the link to an installed SABRE crowd-alert plugin. */
enum class CrowdLinkState {
    /** Crowd alerts turned off in Sentinel R8. */
    OFF,
    /** On, but no GPS fix or no answer yet. */
    CONNECTING,
    /** No `app.sabre.*` plugin is installed. */
    NO_PLUGIN,
    /** The plugin did not answer the handshake: it has not allowed Sentinel R8 as a host (yet). */
    AWAITING_APPROVAL,
    /** Last fetch answered. */
    OK,
    /** Plugin answered with an error, or stopped answering. */
    ERROR
}

@Serializable
enum class RelativeDirection { AHEAD, AHEAD_LEFT, AHEAD_RIGHT, BESIDE, BEHIND, PACING, UNKNOWN }

@Serializable
enum class DirectionSource { EXACT_GPS, KINEMATIC_RF, UNIDEN_R8, DUAL_NODE_ARRAY, NONE }

@Serializable
data class DirectionEstimate(
    val relative: RelativeDirection = RelativeDirection.UNKNOWN,
    val source: DirectionSource = DirectionSource.NONE,
    val relativeBearingDeg: Double? = null,
    val compassBearingDeg: Double? = null,
    val angularUncertaintyDeg: Double = 180.0,
    val confidence: Float = 0f,
    val isFastClosing: Boolean = false
) {
    val hasExactBearing: Boolean get() = relativeBearingDeg != null && angularUncertaintyDeg <= 15.0
    val hasSectorArc: Boolean get() = relative != RelativeDirection.UNKNOWN && !hasExactBearing
    companion object { val NONE = DirectionEstimate() }
}

@Serializable
data class DistanceEstimate(
    val meters: Double,
    val minMeters: Double,
    val maxMeters: Double,
    val isExact: Boolean,
    val source: DirectionSource,
    /**
     * True for RSSI-only Wi-Fi estimates with no TX-power or RTT calibration: path loss through
     * cars and walls makes a single figure (e.g. "~150 ft" from -88 dBm) misleading, so the HUD
     * shows a band instead.
     */
    val coarse: Boolean = false
) {
    /** Coarse band for [coarse] estimates. */
    val band: RangeBand
        get() = when {
            meters < NEAR_BAND_MAX_M -> RangeBand.NEAR
            meters < MID_BAND_MAX_M -> RangeBand.MID
            else -> RangeBand.FAR
        }

    fun formatDisplay(): String {
        val feet = meters * 3.28084
        val miles = meters / 1609.34
        if (coarse && !isExact) return band.label
        return if (isExact) {
            if (miles >= 0.25) "%.1f mi".format(miles)
            else "${((feet / 10.0).toInt().coerceAtLeast(1) * 10)} ft"
        } else {
            if (miles >= 0.5) "~%.1f mi".format(miles)
            else if (feet < 100.0) "~${((feet / 25.0).toInt().coerceAtLeast(1) * 25)} ft"
            else "~${((feet / 50.0).toInt().coerceAtLeast(1) * 50)} ft"
        }
    }

    companion object {
        /** ~100 ft. */
        const val NEAR_BAND_MAX_M = 30.0
        /** ~300 ft. */
        const val MID_BAND_MAX_M = 90.0
    }
}

enum class RangeBand(val label: String, val spoken: String?) {
    NEAR("NEAR", "close"),
    MID("100–300 ft", "within 300 feet"),
    FAR("FAR", null)
}

data class RawSignalObservation(
    val macOrId: String,
    val nameOrSsid: String?,
    val rssi: Int,
    val source: SignalSource,
    val serviceUuids: List<String> = emptyList(),
    val manufacturerIds: List<Int> = emptyList(),
    val frequencyMhz: Int? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    /**
     * True when the BLE stack reports a random (non-public) device address. OUI prefixes are
     * meaningless for random addresses, so the matcher skips OUI evidence for them.
     */
    val isRandomAddress: Boolean = false,
    val txPowerDbm: Int? = null,
    val phyType: Int? = null,
    val timestampNanos: Long? = null
)

/** How a signature rule matched an observation, strongest first. */
enum class MatchEvidence(val strength: Int, val shortLabel: String) {
    MANUFACTURER_ID(60, "MFG"),
    SERVICE_UUID(60, "UUID"),
    OUI_36(50, "OUI-36"),
    OUI_28(40, "OUI-28"),
    OUI_24(30, "OUI"),
    NAME(10, "NAME")
}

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
    val enabled: Boolean = true,
    /** Short label for TTS (e.g. "Patrol video"); falls back to [label] with punctuation removed. */
    val spokenLabel: String? = null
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
    val subtype: String? = null,
    /** Strongest raw RSSI seen during the current encounter. */
    val peakRssi: Int = rawRssi,
    val peakLatitude: Double? = latitude,
    val peakLongitude: Double? = longitude,
    /** Device name / SSID actually observed over the air (null when hidden or nameless). */
    val observedName: String? = null,
    val ruleId: String? = null,
    /** Human-readable match evidence, e.g. "OUI 00:30:44" or "NAME 'Axon-Body-4'". */
    val matchEvidence: String? = null,
    /** Short spoken label for TTS callouts (no slashes / punctuation). */
    val spokenLabel: String? = null,
    val direction: DirectionEstimate = DirectionEstimate.NONE,
    val distanceEstimate: DistanceEstimate? = null,
    /** How long the radio has been silent (now - last sample). 0 for crowd/map/R8 entries. */
    val silentForMs: Long = 0L,
    /**
     * RSSI peaked and has since fallen well below the peak while we kept moving: we have passed the
     * emitter (or it passed us). Drives the "passing" callout for MEDIUM routers with no direction.
     */
    val passed: Boolean = false
) {
    /** RF track not heard for a while: the HUD fades it and shows "last heard Ns". */
    val isStale: Boolean get() = silentForMs >= STALE_DISPLAY_MS

    companion object {
        const val STALE_DISPLAY_MS = 8_000L
    }
}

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
    val timestampMs: Long = System.currentTimeMillis(),
    val observedName: String? = null,
    val ruleId: String? = null,
    val matchEvidence: String? = null
)

@Serializable
data class SentinelSettings(
    val audioMode: AudioMode = AudioMode.VOICE_AND_TONES,
    val quietRideEnabled: Boolean = true,
    val quietRideMph: Int = 15,
    val crowdEnabled: Boolean = true,
    val crowdRadiusMiles: Double = 3.0,
    val minRssiThreshold: Int = -98,
    val lockoutRadiusMeters: Double = 150.0,
    val masterMuted: Boolean = false,
    /** Route alerts through car audio (navigation usage) or keep them on the phone speaker (alarm usage). */
    val alertsViaCarAudio: Boolean = true,
    /** Reduced-motion / night HUD: no radar sweep or pulsing, dimmer palette. */
    val reducedMotionHud: Boolean = false,
    /** Relative alert gain (0.0..1.0) applied to both synthesized tones and TTS voice callouts. */
    val alertVolume: Float = 0.85f,
    val wifiRttEnabled: Boolean = false,
    val unidenR8Enabled: Boolean = false,
    /** Opt-in: append every raw BLE/Wi-Fi observation (+ crowd/SABRE status) to a local CSV drive log. */
    val driveLogEnabled: Boolean = false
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
    /** False when heading is meaningless (stopped / crawling or no bearing yet). */
    val headingValid: Boolean = false,
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    /** Wall-clock time of the last accepted location fix, or null if none yet. */
    val locationTimestampMs: Long? = null,
    /** System Location toggle state; BLE/Wi-Fi scans return nothing when it is off. */
    val locationServicesEnabled: Boolean = true,
    val bleScreenOffFilteredMode: Boolean = false,
    val batteryUnrestricted: Boolean = true,
    /** Lockout requested while no GPS fix was available; it is saved at the next fix. */
    val pendingLockoutCount: Int = 0,
    val quietRideActive: Boolean = false,
    val activeThreats: List<DetectedThreat> = emptyList(),
    val crowdAlerts: List<DetectedThreat> = emptyList(),
    val topThreat: DetectedThreat? = null,
    val settings: SentinelSettings = SentinelSettings(),
    val crowdStatus: String = "Idle",
    /** Link to the user's SABRE crowd-alert plugin. */
    val crowdState: CrowdLinkState = CrowdLinkState.OFF,
    val unidenR8Status: String = "Off",
    val wifiRttSupported: Boolean = false
)
