package com.sentinelr8

import androidx.core.app.NotificationCompat
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.engine.intelligence.CarriedDevices
import com.sentinelr8.engine.intelligence.PatrolCarPrivacy

/**
 * What this build is and what it may do: the one place that reads [BuildConfig]. Code asks for a
 * capability ("is there an R8 bridge?"), never for a flavor name.
 *
 *  - **lab** (`com.sentinelr8`): the developer's own build, every feature, behaviour unchanged.
 *  - **play** (Google Play): see docs/play-launch for why each capability is off there.
 */
object Edition {
    /** Full name; the same value as `@string/app_name`. */
    const val APP_NAME: String = BuildConfig.APP_NAME
    /** Name used in running text and speech. */
    const val SHORT_NAME: String = BuildConfig.APP_SHORT_NAME

    /** "SentinelR8", "Harkway": the name without spaces (User-Agent, wake lock tag). */
    val TOKEN: String = APP_NAME.replace(" ", "")
    /** "sentinel-r8", "harkway": prefix of file names offered to the user. */
    val FILE_PREFIX: String = APP_NAME.lowercase(java.util.Locale.US).replace(' ', '-')
    /** Names the app, its version and its Play id to tile and aircraft-feed servers. */
    val USER_AGENT: String = "$TOKEN/${BuildConfig.VERSION_NAME} (Android; ${BuildConfig.APPLICATION_ID})"

    private const val PLAY = BuildConfig.PLAY_EDITION

    /** Uniden R8 Bluetooth bridge, its settings, history and foreground-service type. */
    const val HAS_R8_BRIDGE: Boolean = !PLAY

    /**
     * Scanning may be started without the driver touching the phone (car Bluetooth). Google Play
     * accepts a location service only as the continuation of a tap, so there the car connecting
     * posts a notification to tap instead.
     */
    const val STARTS_IN_BACKGROUND: Boolean = !PLAY

    /** Safety notice, data disclosure and permissions are walked through before the first scan. */
    const val HAS_FIRST_RUN: Boolean = PLAY

    /** Permissions of optional features are asked for up front, not when the feature is turned on. */
    const val ASKS_ALL_PERMISSIONS_AT_START: Boolean = !PLAY

    /** Radios a person may be carrying become tracks like any other. See [CarriedDevices]. */
    const val TRACKS_CARRIED_DEVICES: Boolean = !PLAY

    /** Raw RF capture and the drive log: records of every radio nearby, for signature research. */
    const val HAS_RF_DIAGNOSTICS: Boolean = !PLAY

    /** Status-bar chip for a live alert. Android's guidance for promoted notifications rules out alerts. */
    const val HAS_LIVE_UPDATE_CHIP: Boolean = !PLAY

    /** Crowd reports before the driver has chosen (a stored choice always wins). */
    const val CROWD_ON_BY_DEFAULT: Boolean = !PLAY

    /** Position sent to the aircraft feeds, rounded to this many degrees. 0.03 is at least 3 km² up to 71° north. */
    val AIRCRAFT_POSITION_GRID_DEG: Double = if (PLAY) 0.03 else 0.01

    /** Notification category of the ongoing scan. The app does not navigate; the lab value is historical. */
    val SCAN_NOTIFICATION_CATEGORY: String =
        if (PLAY) NotificationCompat.CATEGORY_SERVICE else NotificationCompat.CATEGORY_NAVIGATION

    /** Scanning always ends after this long without driving; 0 = only when the driver asked for it. */
    val IDLE_STOP_MINUTES: Int = if (PLAY) 30 else 0

    /**
     * Stadia Maps tiles with this build's key instead of the OpenStreetMap server, whose tile policy
     * is not meant for an app with many users.
     */
    const val USES_STADIA_TILES: Boolean = PLAY
    const val STADIA_API_KEY: String = BuildConfig.STADIA_API_KEY

    /** Crowd reports on the HUD pill, and the plugin in running text. */
    val CROWD_LABEL: String = if (PLAY) "CROWD" else "SABRE"
    val CROWD_PLUGIN: String = if (PLAY) "crowd plug-in" else "SABRE"
    /** Package looked for first among crowd plugins; empty = none is preferred. */
    const val PREFERRED_CROWD_PLUGIN: String = BuildConfig.PREFERRED_CROWD_PLUGIN
    /** Not having a crowd plugin is an error only where one is expected. */
    const val EXPECTS_CROWD_PLUGIN: Boolean = !PLAY

    /**
     * Written for people who did not build the app: explains an empty screen, a stock phone's scan
     * limits, what is switched off, and how to keep the phone from ending a scan.
     */
    const val GUIDES_NEW_USERS: Boolean = PLAY

    /** The scan lets the CPU sleep after this long parked with a live GPS fix; 0 = never. */
    val PARKED_WAKE_LOCK_MINUTES: Int = if (PLAY) 5 else 0

    /**
     * Anything that sends a position off the phone is switched on only behind a text that says so:
     * a dialog before crowd reports, a dialog before a later location prompt, and a settings import
     * that leaves this phone's own choices alone. Road names are looked up only when they are used.
     */
    const val ASKS_BEFORE_SHARING: Boolean = PLAY

    /** "Seen 3x before": tells the driver when the same radio was heard on earlier days. */
    const val HAS_SEEN_BEFORE: Boolean = !PLAY

    /**
     * A patrol car's full radio address, and how far away it is even at walking pace. Without this
     * nobody can pick out one car again or walk up to it. See [PatrolCarPrivacy].
     */
    const val SHOWS_PATROL_CAR_DETAILS: Boolean = !PLAY

    /** Signatures written or imported by the user, which can match any device at all. */
    const val HAS_CUSTOM_RULES: Boolean = !PLAY

    /** Wi-Fi ranging (RTT), the one feature that needs NEARBY_WIFI_DEVICES. */
    const val HAS_WIFI_RANGING: Boolean = !PLAY

    /**
     * Plate-reader cameras from the public map of their positions. The positions are fetched from the
     * public Overpass service, which is run for people and for apps with few users; a build with many
     * users needs the same data served from its own host first. See docs/next-feature/HANDOFF.md.
     */
    const val HAS_CAMERA_MAP: Boolean = !PLAY

    /** airplanes.live when adsb.lol does not answer. Its terms do not clearly allow a public app. */
    const val HAS_AIRCRAFT_FALLBACK: Boolean = !PLAY

    /** Names of other people's devices (the car, "not police" Wi-Fi) may be in Android's own backup. */
    const val BACKS_UP_DEVICE_NAMES: Boolean = !PLAY

    /** Alerts are spoken only by a voice on the phone: a network voice would send them to its maker. */
    const val SPEAKS_OFFLINE_ONLY: Boolean = PLAY

    /** Privacy policy page; empty when the edition has none. */
    const val PRIVACY_POLICY_URL: String = BuildConfig.PRIVACY_POLICY_URL

    /** The built-in signatures, labelled for what this edition can show. */
    val builtInRules: List<SignatureRule> =
        if (TRACKS_CARRIED_DEVICES) DefaultSignatureCatalog.defaultRules
        else CarriedDevices.inCarLabels(DefaultSignatureCatalog.defaultRules)

    /**
     * Turns off what this edition does not have. Applied wherever settings enter the app (load,
     * update, profile import), so a hidden feature cannot come back through a backup file.
     * Returns the same instance in the lab build: stored values there never change.
     */
    fun sanitize(settings: SentinelSettings): SentinelSettings = sanitize(
        settings,
        hasR8Bridge = HAS_R8_BRIDGE,
        hasRfDiagnostics = HAS_RF_DIAGNOSTICS,
        hasLiveUpdateChip = HAS_LIVE_UPDATE_CHIP,
        tracksCarriedDevices = TRACKS_CARRIED_DEVICES,
        hasSeenBefore = HAS_SEEN_BEFORE,
        hasWifiRanging = HAS_WIFI_RANGING,
        hasCameraMap = HAS_CAMERA_MAP
    )

    internal fun sanitize(
        settings: SentinelSettings,
        hasR8Bridge: Boolean,
        hasRfDiagnostics: Boolean = true,
        hasLiveUpdateChip: Boolean = true,
        tracksCarriedDevices: Boolean = true,
        hasSeenBefore: Boolean = true,
        hasWifiRanging: Boolean = true,
        hasCameraMap: Boolean = true
    ): SentinelSettings {
        var s = settings
        if (!hasRfDiagnostics) s = s.copy(driveLogEnabled = false)
        if (!hasLiveUpdateChip) s = s.copy(liveUpdateChipEnabled = false)
        if (!tracksCarriedDevices) s = s.copy(onFootHintEnabled = false)
        if (!hasSeenBefore) s = s.copy(seenBeforeEnabled = false)
        if (!hasWifiRanging) s = s.copy(wifiRttEnabled = false)
        if (!hasCameraMap && (s.cameraMapEnabled || s.cameraMapSoundEnabled)) {
            s = s.copy(cameraMapEnabled = false, cameraMapSoundEnabled = false)
        }
        if (!hasR8Bridge) {
            s = s.copy(
                unidenR8Enabled = false,
                r8HardwareMuteEnabled = false,
                r8MuteWithMasterMute = false,
                r8AutoMuteLockedOut = false,
                r8HotspotMemoryEnabled = false,
                r8CorroborationEnabled = false,
                r8VoltageEnabled = false
            )
        }
        return s
    }
}
