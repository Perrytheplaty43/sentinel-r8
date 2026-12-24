package com.sentinelr8

import com.sentinelr8.domain.model.SentinelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EditionTest {

    private val everythingOn = SentinelSettings(
        unidenR8Enabled = true, r8HardwareMuteEnabled = true, r8MuteWithMasterMute = true,
        r8AutoMuteLockedOut = true, r8HotspotMemoryEnabled = true, r8CorroborationEnabled = true,
        r8VoltageEnabled = true
    )

    @Test
    fun anEditionWithEveryCapabilityNeverTouchesSettings() {
        assertSame(everythingOn, Edition.sanitize(everythingOn, hasR8Bridge = true))
    }

    @Test
    fun withoutTheBridgeNoR8SettingSurvives() {
        val s = Edition.sanitize(everythingOn, hasR8Bridge = false)
        assertEquals(SentinelSettings(), s)
    }

    @Test
    fun userAgentNamesTheAppItsVersionAndItsId() {
        assertEquals(
            "${Edition.TOKEN}/${BuildConfig.VERSION_NAME} (Android; ${BuildConfig.APPLICATION_ID})",
            Edition.USER_AGENT
        )
        assertTrue("header-safe", Edition.USER_AGENT.all { it.code in 32..126 })
    }

    @Test
    fun controlActionsAreTrustedOnlyThroughTheUnexportedEntry() {
        assertTrue(ControlEntry.isTrustedClass("com.sentinelr8.ControlEntry"))
        assertFalse(ControlEntry.isTrustedClass("com.sentinelr8.MainActivity"))
        assertFalse(ControlEntry.isTrustedClass(null))
    }

    @Test
    fun missingCapabilitiesSwitchTheirSettingsOff() {
        val on = SentinelSettings(
            driveLogEnabled = true, liveUpdateChipEnabled = true, onFootHintEnabled = true,
            seenBeforeEnabled = true, wifiRttEnabled = true, cameraMapEnabled = true, cameraMapSoundEnabled = true
        )
        assertSame(on, Edition.sanitize(on, hasR8Bridge = true))
        val off = Edition.sanitize(
            on, hasR8Bridge = true, hasRfDiagnostics = false, hasLiveUpdateChip = false, tracksCarriedDevices = false,
            hasSeenBefore = false, hasWifiRanging = false, hasCameraMap = false
        )
        assertEquals(SentinelSettings(), off)
    }
}
