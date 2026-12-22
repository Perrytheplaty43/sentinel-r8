package com.sentinelr8

import com.sentinelr8.domain.model.SentinelSettings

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
     * Turns off what this edition does not have. Applied wherever settings enter the app (load,
     * update, profile import), so a hidden feature cannot come back through a backup file.
     * Returns the same instance in the lab build: stored values there never change.
     */
    fun sanitize(settings: SentinelSettings): SentinelSettings = sanitize(settings, hasR8Bridge = HAS_R8_BRIDGE)

    internal fun sanitize(settings: SentinelSettings, hasR8Bridge: Boolean): SentinelSettings {
        var s = settings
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
