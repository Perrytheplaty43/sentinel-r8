package com.sentinelr8.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
enum class ThreatCategory {
    MOBILE_PATROL_BLE,
    MOBILE_PATROL_ROUTER,
    FIXED_ALPR,
    CROWD_POLICE,
    RADAR_BAND,
    /** Known or heuristically identified law-enforcement aircraft, from public ADS-B data. */
    POLICE_AIRCRAFT,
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

/** When the floating mini-HUD overlay pops out over other apps. */
@Serializable
enum class OverlayMode { OFF, ALERTS_ONLY, ALWAYS_WHILE_SCANNING }

/** Dash display night mode: off, from sunset to sunrise at the car's position, or always (to try it by day). */
@Serializable
enum class NightMode { OFF, AUTO, ALWAYS }

/** How much a callout says: "Axon ahead, about 150 feet" / "Axon ahead" / "Axon". */
@Serializable
enum class VoiceVerbosity { FULL, BRIEF, NAME_ONLY }

@Serializable
enum class SignalSource {
    BLE,
    WIFI,
    CROWD,
    LOCAL_MAP,
    UNIDEN_R8,
    /** Public ADS-B aggregator (adsb.lol / airplanes.live). */
    ADSB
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

/**
 * Whether a crowd report lies on the car's route (same road, same direction of travel, ahead).
 * Off-route reports stay on the HUD and map (dimmed) but never become the top threat or play audio.
 */
@Serializable
enum class RouteRelevance { ON_ROUTE, OFF_ROUTE_MUTED, NOT_APPLICABLE }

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
            if (miles >= 0.25) String.format(java.util.Locale.US, "%.1f mi", miles)
            else "${((feet / 10.0).toInt().coerceAtLeast(1) * 10)} ft"
        } else {
            if (miles >= 0.5) String.format(java.util.Locale.US, "~%.1f mi", miles)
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
    val passed: Boolean = false,
    /** Crowd reports only: route filter verdict. NOT_APPLICABLE for RF / map / R8 entries. */
    val routeRelevance: RouteRelevance = RouteRelevance.NOT_APPLICABLE,
    /** Aircraft only (null otherwise): barometric altitude in feet. */
    val altitudeFeet: Int? = null,
    /** Aircraft only: ground speed in knots. */
    val groundSpeedKnots: Int? = null,
    /** Aircraft only: tail number, e.g. "N305DK". */
    val registration: String? = null,
    /** Aircraft only: ICAO type designator, e.g. "B407". */
    val aircraftType: String? = null,
    /** Aircraft only: circling (>= 180 degrees of turn within 3 minutes, low and slow). */
    val isOrbiting: Boolean = false,
    /** Aircraft only: course over ground in degrees true, when the feed reports one. */
    val trackDegrees: Double? = null,
    /**
     * Listed on the HUD and logged, but never voiced and never the top alert: a generic fleet /
     * fire / EMS router identified by its SSID, with no patrol BLE corroborating it.
     */
    val hudOnly: Boolean = false,
    /** Our speed when [peakRssi] was received (RF tracks), for the sighting log. */
    val peakSpeedMph: Float? = null,
    /** Radios of this device merged into the track (a dual-band router is 2). */
    val radioCount: Int = 1,
    /** A router learned as mounted near here (seen at this spot on separate occasions): the HUD offers a lockout. */
    val likelyFixed: Boolean = false,
    /** A fire apparatus / ambulance router (by its SSID): own icon, voiced only when enabled. */
    val emergencyServices: Boolean = false,
    /**
     * Uniden R8 alerts only: the detector's own mute state for this alert, from the alert frame
     * (1 not muted, 2 muted, 3 mute memory, 4 auto-mute memory, 5 blocked, 6 Quiet Ride). Null when
     * the frame format carries no mute field. See [com.sentinelr8.engine.r8.R8MuteCodes].
     */
    val r8MuteCode: Int? = null,
    /** Uniden R8 alerts only: the alert's frequency in GHz (null for laser or when not reported). */
    val r8FrequencyGhz: Double? = null,
    /** How long this unit has been travelling with us (pacing detection, opt-in), or null. */
    val pacingForMs: Long? = null,
    /** An R8 Ka/laser alert and a live patrol radio together (R8 + patrol corroboration, opt-in). */
    val enforcementCorroborated: Boolean = false,
    /** RSSI over the last few minutes, (time, dBm) at most one point per 2 s (alert detail sheet). */
    val signalHistory: List<Pair<Long, Int>> = emptyList(),
    /**
     * Distance was taken out, and signal strength in dBm must not be shown in its place.
     * See [com.sentinelr8.engine.intelligence.PatrolCarPrivacy].
     */
    val rangeHidden: Boolean = false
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
    val matchEvidence: String? = null,
    /** Relative direction class when logged (AHEAD, BESIDE, ...). */
    val directionClass: String? = null,
    /** A pass (peak then drop) had been detected when logged. */
    val passed: Boolean? = null,
    /** The driver's own verdict from encounter review ([UserLabel] name), or null. */
    val userLabel: String? = null,
    /** Signal over the encounter, [com.sentinelr8.engine.intelligence.RssiTrace] encoded, or null. */
    val rssiTrace: String? = null
)

/** Encounter review verdicts (stored by name on the sighting). */
enum class UserLabel { POLICE, NOT_POLICE, WRONG_DIRECTION }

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
    /**
     * Experimental, off by default: tapping Mute on an R8 alert also sends the R8 its one Mute
     * command. Sentinel only ever mutes: it has no unmute command and never touches an alert the
     * R8 already muted itself (manual, mute memory, auto-mute, Quiet Ride).
     */
    val r8HardwareMuteEnabled: Boolean = false,
    /** With [r8HardwareMuteEnabled]: switching Master Mute on also mutes the R8's current alert (once). */
    val r8MuteWithMasterMute: Boolean = false,
    /** With [r8HardwareMuteEnabled]: R8 alerts inside a Sentinel lockout are muted on the R8 (never Laser). */
    val r8AutoMuteLockedOut: Boolean = false,
    /** Opt-in: append every raw BLE/Wi-Fi observation (+ crowd/SABRE status) to a local CSV drive log. */
    val driveLogEnabled: Boolean = false,
    /**
     * Mute crowd police reports that are not on the car's road and direction of travel (opposite
     * carriageway, cross streets, parallel roads, behind). They stay visible, dimmed.
     */
    val crowdSameRoadOnly: Boolean = true,
    /** Parked: crowd reports farther than ~400 m stay on the HUD and map but are never voiced or beeped. */
    val crowdParkedQuiet: Boolean = true,
    /** Police aircraft alerts from public ADS-B data (needs internet and a GPS fix). */
    val adsbEnabled: Boolean = true,
    /** Search radius around the car, [ADSB_RADIUS_RANGE]. */
    val adsbRadiusMiles: Double = 15.0,
    /** Aircraft above this barometric altitude are ignored, [ADSB_MAX_ALTITUDE_RANGE]. */
    val adsbMaxAltitudeFt: Int = 8000,
    /**
     * Optional adsb.lol API key (keyless use is ~500 requests/day, about 4 hours of driving).
     * Kept in a separate prefs file excluded from backup, and never serialized or exported.
     */
    @Transient val adsbApiKey: String = "",
    /** Floating mini-HUD over other apps while the Sentinel UI is in the background. */
    val overlayMode: OverlayMode = OverlayMode.ALERTS_ONLY,
    /** Last dragged position of the mini-HUD, in screen pixels. */
    val overlayX: Int = 24,
    val overlayY: Int = 220,
    /** Voice fire / EMS vehicle routers (by default they are listed on the HUD only). */
    val voiceEmergencyRouters: Boolean = false,
    /** Router SSIDs the user marked "not police" (bus / fleet), stored normalized. Never alert. */
    val civilianSsids: Set<String> = emptySet(),
    /** Spoken readiness check after START ("Sentinel ready" / what is missing), then once per part that comes up. */
    val readinessVoiceEnabled: Boolean = false,
    /** HUD card listing what is not working yet while scanning (GPS, R8, crowd, aircraft, scanners). */
    val readinessCardEnabled: Boolean = false,
    /** The car's Bluetooth device (head unit) picked in Setup, for the car automations below. */
    val carDeviceAddress: String = "",
    val carDeviceName: String = "",
    /** Start scanning when the phone connects to [carDeviceAddress]. */
    val autoStartOnCarConnect: Boolean = false,
    /** Stop scanning 2 minutes after [carDeviceAddress] disconnects (unless it reconnects). */
    val autoStopOnCarDisconnect: Boolean = false,
    /** Stop scanning after this many minutes parked (GPS below 3 mph); 0 = off. */
    val autoStopParkedMinutes: Int = 0,
    /** Android 16+: show the live alert as a status-bar chip (promoted scan notification). */
    val liveUpdateChipEnabled: Boolean = false,
    /** Vibrating notification for strong patrol alerts, mirrored to a paired Wear OS watch. */
    val watchBuzzEnabled: Boolean = false,
    /** Turn scanning down when the phone runs hot or the battery runs low (see PowerGovernor). */
    val powerGovernorEnabled: Boolean = false,
    /** Shift the HUD a few pixels every minute against OLED burn-in. */
    val burnInShiftEnabled: Boolean = false,
    val nightMode: NightMode = NightMode.OFF,
    /** Full screen brightness while a strong alert is live (by day; at night it lifts the night dimming). */
    val alertBrightnessBoost: Boolean = false,
    /** Flag (and say once) a patrol radio that keeps up with the car for minutes. */
    val pacingAlertsEnabled: Boolean = false,
    /** Alert cards show earlier encounters with the same radio, from the sightings log. */
    val seenBeforeEnabled: Boolean = false,
    /** Flag (and say once) several units together: a traffic stop or a crash scene. */
    val sceneAlertsEnabled: Boolean = false,
    /** Flag worn devices heard with no car equipment around: maybe an officer on foot. */
    val onFootHintEnabled: Boolean = false,
    /** HUD button that reads out everything about the top alert. */
    val whatIsItButtonEnabled: Boolean = false,
    /** Warn when approaching a place where police were seen on several different days. */
    val patrolSpotMemoryEnabled: Boolean = false,
    /** Trip recorder: GPS breadcrumb per scanning session and a trip summary in Logs. */
    val tripRecorderEnabled: Boolean = false,
    /** Remember R8 alerts and warn before places where Ka or laser keeps going off. */
    val r8HotspotMemoryEnabled: Boolean = false,
    /** "Ka with patrol signal": R8 Ka or laser while a patrol radio is live. */
    val r8CorroborationEnabled: Boolean = false,
    /** Experimental: car voltage from R8 telemetry, only when the R8 sends it as text. */
    val r8VoltageEnabled: Boolean = false,
    /** A "LAST: ..." card when a patrol encounter ends: closest distance, how long, when. */
    val encounterRecapEnabled: Boolean = false,
    /** While Android Auto is connected: no floating overlay, full callout wording. */
    val androidAutoModeEnabled: Boolean = false,
    /** Keep police reports SABRE delivered on this phone (history map, trip summary). */
    val crowdReportMemoryEnabled: Boolean = false,
    /** TTS voice name; empty = the system's US English voice. */
    val ttsVoiceName: String = "",
    val speechRate: Float = 1.12f,
    val voiceVerbosity: VoiceVerbosity = VoiceVerbosity.FULL,
    /** Spoken distances in meters / kilometers. */
    val spokenMetric: Boolean = false,
    /** Alert types shown on the HUD but never sounded. */
    val silencedCategories: Set<ThreatCategory> = emptySet(),
    /**
     * Sound for police aircraft. Off unless the driver switches it on: a plane stays in range for
     * an hour, so it is shown and not sounded. Its own key, so [silencedCategories] as stored on
     * the phone is left as it is.
     */
    val aircraftSoundEnabled: Boolean = false,
    /** Plate-reader cameras from the public map of their positions (OpenStreetMap data). */
    val cameraMapEnabled: Boolean = false,
    /** Sound for cameras that come from the public map. Without it they are shown only. */
    val cameraMapSoundEnabled: Boolean = false
) {
    /** True when alerts of [category] are shown and never sounded (Setup > Voice, "Sound for"). */
    fun isSoundOff(category: ThreatCategory): Boolean =
        category in silencedCategories || (category == ThreatCategory.POLICE_AIRCRAFT && !aircraftSoundEnabled)

    companion object {
        val ADSB_RADIUS_RANGE = 5.0..25.0
        val ADSB_MAX_ALTITUDE_RANGE = 2000..15000
    }
}

/** Live scanner counters, kept out of [SentinelHudState] so they don't recompose the whole HUD every second. */
data class ScanCounters(val blePackets: Long = 0, val wifiScans: Long = 0)

data class SentinelHudState(
    val isScanning: Boolean = false,
    /** Thermal / power governor level (NORMAL when the governor is off). */
    val powerState: com.sentinelr8.engine.power.PowerState = com.sentinelr8.engine.power.PowerState.NORMAL,
    val batteryPercent: Int? = null,
    /** Earlier encounters, by threat id (seen-before history, opt-in). */
    val seenBefore: Map<String, com.sentinelr8.engine.intelligence.SeenBefore> = emptyMap(),
    /** Several units together right now (scene alerts, opt-in). */
    val scene: com.sentinelr8.engine.intelligence.SceneInfo? = null,
    /** "Police activity nearby" is showing (editions that do not track carried devices). */
    val areaActivity: Boolean = false,
    /** Threat ids that may be an officer on foot (opt-in). */
    val onFootIds: Set<String> = emptySet(),
    /** Nearest R8 Ka/laser hotspot ahead (R8 hotspot memory, opt-in). */
    val r8HotspotAhead: com.sentinelr8.engine.intelligence.R8HotspotAhead? = null,
    /** The last finished patrol encounter (encounter recap, opt-in), shown for a minute and a half. */
    val lastRecap: com.sentinelr8.engine.intelligence.EncounterRecap? = null,
    /** Car voltage read from R8 telemetry (experimental), or null. */
    val r8Voltage: Double? = null,
    /** Android Auto is connected (Android Auto mode, opt-in). */
    val androidAutoConnected: Boolean = false,
    /** Nearest recurring patrol spot ahead (patrol spot memory, opt-in). */
    val patrolSpotAhead: com.sentinelr8.engine.intelligence.PatrolSpotAhead? = null,
    val bleActive: Boolean = false,
    val wifiActive: Boolean = false,
    val wifiThrottledDetected: Boolean = false,
    /** Wi-Fi and the system's "Wi-Fi scanning" are both off: no Wi-Fi detection at all. */
    val wifiScanningOff: Boolean = false,
    val bluetoothOff: Boolean = false,
    /** The ongoing notification, with its Stop button, is hidden. */
    val notificationsBlocked: Boolean = false,
    /** The phone has no English voice installed: alerts have tones only. */
    val voiceMissing: Boolean = false,
    val speedMph: Float = 0f,
    val headingDegrees: Float = 0f,
    /** False when heading is meaningless (stopped / crawling or no bearing yet). */
    val headingValid: Boolean = false,
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    /** Wall-clock time of the last accepted location fix, or null if none yet. */
    val locationTimestampMs: Long? = null,
    /**
     * There was a GPS fix but none for the last 10 s (tunnel, garage): speed, heading and
     * distances on screen are from the last fix. False before the first fix.
     */
    val gpsStale: Boolean = false,
    /** System Location toggle state; BLE/Wi-Fi scans return nothing when it is off. */
    val locationServicesEnabled: Boolean = true,
    val bleScreenOffFilteredMode: Boolean = false,
    val batteryUnrestricted: Boolean = true,
    /** Lockout requested while no GPS fix was available; it is saved at the next fix. */
    val pendingLockoutCount: Int = 0,
    /** Lockout suggestions waiting in the Logs tab (repeat stationary sightings). */
    val lockoutSuggestionCount: Int = 0,
    val quietRideActive: Boolean = false,
    val activeThreats: List<DetectedThreat> = emptyList(),
    val crowdAlerts: List<DetectedThreat> = emptyList(),
    val topThreat: DetectedThreat? = null,
    val settings: SentinelSettings = SentinelSettings(),
    val crowdStatus: String = "Idle",
    /** Link to the user's SABRE crowd-alert plugin. */
    val crowdState: CrowdLinkState = CrowdLinkState.OFF,
    val unidenR8Status: String = "Off",
    /** Outcome of the last R8 hardware mute request ("R8 muted", "Not sent: ..."), cleared after a few seconds. */
    val r8MuteStatus: String? = null,
    val wifiRttSupported: Boolean = false,
    /** Road the car is on, from reverse geocoding (null when unknown, offline or stale). */
    val currentRoadName: String? = null,
    /** Police aircraft from ADS-B, re-projected from the car's position every second. */
    val aircraftAlerts: List<DetectedThreat> = emptyList(),
    /** e.g. "ADS-B OK", "ADS-B 429", "ADS-B Offline", "ADS-B Off". */
    val adsbStatus: String = "Idle",
    /** One sentence on the public camera map: how many spots are stored, how old, or why none. */
    val cameraMapStatus: String = "Loads when scanning starts."
)
