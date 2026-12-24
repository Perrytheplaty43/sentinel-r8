package com.sentinelr8

import com.sentinelr8.domain.model.SentinelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class LabEditionTest {
    /** The build installed on the developer's phone: changing any of these orphans it. */
    @Test
    fun labKeepsTheInstalledIdentityAndEveryFeature() {
        assertEquals("com.sentinelr8", BuildConfig.APPLICATION_ID)
        assertEquals("Sentinel R8", Edition.APP_NAME)
        assertEquals("Sentinel", Edition.SHORT_NAME)
        assertEquals("sentinel-r8", Edition.FILE_PREFIX)
        assertTrue(Edition.HAS_R8_BRIDGE)
        val s = SentinelSettings(unidenR8Enabled = true, seenBeforeEnabled = true, wifiRttEnabled = true)
        assertSame(s, Edition.sanitize(s))
    }

    @Test
    fun labKeepsEveryBehaviour() {
        assertTrue(Edition.STARTS_IN_BACKGROUND)
        assertTrue(Edition.TRACKS_CARRIED_DEVICES)
        assertTrue(Edition.HAS_RF_DIAGNOSTICS)
        assertTrue(Edition.HAS_LIVE_UPDATE_CHIP)
        assertTrue(Edition.ASKS_ALL_PERMISSIONS_AT_START)
        assertTrue(Edition.CROWD_ON_BY_DEFAULT)
        assertFalse(Edition.HAS_FIRST_RUN)
        assertEquals(0, Edition.IDLE_STOP_MINUTES)
        assertFalse(Edition.GUIDES_NEW_USERS)
        assertEquals(0, Edition.PARKED_WAKE_LOCK_MINUTES)
        assertTrue(Edition.HAS_SEEN_BEFORE)
        assertTrue(Edition.SHOWS_PATROL_CAR_DETAILS)
        assertTrue(Edition.HAS_CUSTOM_RULES)
        assertTrue(Edition.HAS_WIFI_RANGING)
        assertTrue(Edition.HAS_CAMERA_MAP)
        assertTrue(Edition.HAS_AIRCRAFT_FALLBACK)
        assertFalse(Edition.ASKS_BEFORE_SHARING)
        assertFalse(Edition.SPEAKS_OFFLINE_ONLY)
        // The stored car and Wi-Fi names stay where the installed build reads them.
        assertEquals("sentinel_r8_prefs", com.sentinelr8.data.SentinelRepository.deviceNamePrefsFile())
        assertFalse(Edition.USES_STADIA_TILES)
        assertEquals("app.sabre.wzsabre", Edition.PREFERRED_CROWD_PLUGIN)
        assertEquals(0.01, Edition.AIRCRAFT_POSITION_GRID_DEG, 0.0)
        assertEquals("navigation", Edition.SCAN_NOTIFICATION_CATEGORY)
        assertSame(com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRules, Edition.builtInRules)
    }
}
