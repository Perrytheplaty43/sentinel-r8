package com.sentinelr8.data

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.engine.location.GeoMath
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Settings, lockouts, custom rules, turned-off built-in rules and the civilian Wi-Fi list in one
 * file (Setup > Backup). The ADS-B key and the car's Bluetooth address are never written.
 */
@Serializable
data class ProfileBackup(
    val format: String = FORMAT,
    val version: Int = 1,
    val exportedAtMs: Long,
    val settings: SentinelSettings,
    val lockouts: List<LockoutEntry> = emptyList(),
    val customRules: List<SignatureRule> = emptyList(),
    val disabledBuiltInRules: List<String> = emptyList()
) {
    companion object {
        const val FORMAT = "sentinel-r8-profile"
    }
}

data class ImportPlan(
    val newLockouts: List<LockoutEntry>,
    val rules: List<SignatureRule>,
    val disabledBuiltInRules: List<String>,
    val settings: SentinelSettings
)

/** Pure, unit tested. Importing adds to what is here; settings change only when asked to. */
object ProfileBackups {
    /** A lockout this close to one for the same device is the same lockout. */
    const val SAME_LOCKOUT_M = 25.0

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(backup: ProfileBackup): String = json.encodeToString(ProfileBackup.serializer(), sanitize(backup))

    /** Throws IllegalArgumentException for anything that is not a Sentinel profile. */
    fun decode(text: String): ProfileBackup {
        val backup = runCatching { json.decodeFromString(ProfileBackup.serializer(), text) }
            .getOrElse { throw IllegalArgumentException("Not a ${Edition.APP_NAME} profile file") }
        require(backup.format == ProfileBackup.FORMAT) { "Not a ${Edition.APP_NAME} profile file" }
        require(backup.version <= 1) { "Profile is from a newer version of ${Edition.APP_NAME}" }
        return sanitize(backup)
    }

    private fun sanitize(b: ProfileBackup) = b.copy(
        settings = b.settings.copy(carDeviceAddress = "", carDeviceName = "", adsbApiKey = ""),
        customRules = b.customRules.map { it.copy(isCustom = true) }
    )

    fun plan(
        backup: ProfileBackup,
        currentSettings: SentinelSettings,
        existingLockouts: List<LockoutEntry>,
        builtInRuleIds: Set<String>,
        replaceSettings: Boolean,
        /** False: custom rules in the file are left out. */
        acceptRules: Boolean = true,
        /** True: a file cannot switch on a feature that sends a position off this phone. */
        keepSharingChoices: Boolean = false
    ): ImportPlan {
        val added = mutableListOf<LockoutEntry>()
        for (l in backup.lockouts) {
            if (!l.latitude.isFinite() || !l.longitude.isFinite()) continue
            val dup = (existingLockouts + added).any {
                it.macOrId.equals(l.macOrId, ignoreCase = true) &&
                    GeoMath.distanceMeters(it.latitude, it.longitude, l.latitude, l.longitude) <= SAME_LOCKOUT_M
            }
            if (!dup) added += l.copy(id = 0)
        }
        val civilian = currentSettings.civilianSsids + backup.settings.civilianSsids
        val settings = if (replaceSettings) {
            // This phone's own pairing and key stay as they are.
            backup.settings.copy(
                carDeviceAddress = currentSettings.carDeviceAddress,
                carDeviceName = currentSettings.carDeviceName,
                adsbApiKey = currentSettings.adsbApiKey,
                civilianSsids = civilian
            ).let {
                if (!keepSharingChoices) it
                else it.copy(
                    crowdEnabled = currentSettings.crowdEnabled,
                    adsbEnabled = currentSettings.adsbEnabled,
                    cameraMapEnabled = currentSettings.cameraMapEnabled
                )
            }
        } else {
            currentSettings.copy(civilianSsids = civilian)
        }
        return ImportPlan(
            newLockouts = added,
            rules = if (acceptRules) backup.customRules.filter { it.id !in builtInRuleIds } else emptyList(),
            disabledBuiltInRules = backup.disabledBuiltInRules.filter { it in builtInRuleIds },
            settings = settings
        )
    }
}
