package com.sentinelr8.data

import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.VoiceVerbosity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileBackupTest {
    private val mine = SentinelSettings(
        carDeviceAddress = "AA:BB:CC:DD:EE:FF", carDeviceName = "My car", civilianSsids = setOf("HOME"),
        pacingAlertsEnabled = true, adsbApiKey = "secret"
    )
    private val lockout = LockoutEntry(id = 7, macOrId = "00:30:44:00:00:01", label = "Shop", latitude = 10.0, longitude = 20.0, createdAtMs = 1)
    private val rule = SignatureRule(
        id = "my_rule", label = "Mine", vendor = "v", category = ThreatCategory.CUSTOM, baseConfidence = ConfidenceLevel.MEDIUM,
        ouiPrefixes = listOf("AA:BB:CC"), isCustom = true
    )

    @Test
    fun exportLeavesOutPairingAndKeyAndRoundTrips() {
        val text = ProfileBackups.encode(ProfileBackup(exportedAtMs = 1, settings = mine, lockouts = listOf(lockout), customRules = listOf(rule)))
        assertFalse(text.contains("AA:BB:CC:DD:EE:FF"))
        assertFalse(text.contains("secret"))
        assertFalse(text.contains("My car"))
        val back = ProfileBackups.decode(text)
        assertEquals(listOf(lockout), back.lockouts)
        assertTrue(back.settings.pacingAlertsEnabled)
    }

    @Test
    fun importAddsWithoutTouchingSettingsUnlessAsked() {
        val other = SentinelSettings(civilianSsids = setOf("WORK"), voiceVerbosity = VoiceVerbosity.BRIEF)
        val backup = ProfileBackup(
            exportedAtMs = 1, settings = other,
            lockouts = listOf(lockout, lockout.copy(id = 8, latitude = 10.0001), lockout.copy(macOrId = "OTHER")),
            customRules = listOf(rule, rule.copy(id = "builtin")), disabledBuiltInRules = listOf("builtin", "gone")
        )
        val plan = ProfileBackups.plan(backup, mine, listOf(lockout), setOf("builtin"), replaceSettings = false)
        assertEquals("Same device within 25 m is a duplicate", listOf("OTHER"), plan.newLockouts.map { it.macOrId })
        assertEquals(0L, plan.newLockouts.single().id)
        assertEquals(listOf("my_rule"), plan.rules.map { it.id })
        assertEquals(listOf("builtin"), plan.disabledBuiltInRules)
        assertEquals(mine.copy(civilianSsids = setOf("HOME", "WORK")), plan.settings)

        val replaced = ProfileBackups.plan(backup, mine, emptyList(), setOf("builtin"), replaceSettings = true).settings
        assertEquals(VoiceVerbosity.BRIEF, replaced.voiceVerbosity)
        assertEquals("AA:BB:CC:DD:EE:FF", replaced.carDeviceAddress)
        assertEquals("secret", replaced.adsbApiKey)
    }

    @Test
    fun aFileCanNeitherSwitchSharingOnNorBringRulesWhereThatIsNotAllowed() {
        val here = mine.copy(crowdEnabled = false, adsbEnabled = false)
        val backup = ProfileBackup(
            exportedAtMs = 1, customRules = listOf(rule),
            settings = SentinelSettings(crowdEnabled = true, adsbEnabled = true, voiceVerbosity = VoiceVerbosity.BRIEF)
        )
        val plan = ProfileBackups.plan(
            backup, here, emptyList(), emptySet(), replaceSettings = true, acceptRules = false, keepSharingChoices = true
        )
        assertFalse(plan.settings.crowdEnabled)
        assertFalse(plan.settings.adsbEnabled)
        assertEquals("The rest is replaced", VoiceVerbosity.BRIEF, plan.settings.voiceVerbosity)
        assertTrue(plan.rules.isEmpty())
        assertTrue(ProfileBackups.plan(backup, here, emptyList(), emptySet(), replaceSettings = true).settings.crowdEnabled)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOtherFiles() {
        ProfileBackups.decode("{\"hello\": 1}")
    }
}
