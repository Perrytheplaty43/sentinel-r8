package com.sentinelr8

import com.sentinelr8.domain.model.SentinelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayEditionTest {
    @Test
    fun playHasItsOwnIdentityAndNoR8Bridge() {
        assertEquals("com.harkway.app", BuildConfig.APPLICATION_ID)
        assertEquals("Harkway", Edition.APP_NAME)
        assertTrue("store title limit", Edition.APP_NAME.length <= 30)
        assertFalse(Edition.HAS_R8_BRIDGE)
        assertFalse(Edition.sanitize(SentinelSettings(unidenR8Enabled = true)).unidenR8Enabled)
    }

    @Test
    fun policyDecisionsForGooglePlay() {
        assertFalse(Edition.STARTS_IN_BACKGROUND)
        assertFalse(Edition.TRACKS_CARRIED_DEVICES)
        assertFalse(Edition.HAS_RF_DIAGNOSTICS)
        assertFalse(Edition.HAS_LIVE_UPDATE_CHIP)
        assertFalse(Edition.ASKS_ALL_PERMISSIONS_AT_START)
        assertFalse(Edition.CROWD_ON_BY_DEFAULT)
        assertTrue(Edition.HAS_FIRST_RUN)
        assertEquals(30, Edition.IDLE_STOP_MINUTES)
        assertTrue(Edition.GUIDES_NEW_USERS)
        assertEquals(5, Edition.PARKED_WAKE_LOCK_MINUTES)
        assertTrue(Edition.PRIVACY_POLICY_URL.startsWith("https://"))
    }

    /** "Approximate" on the Data safety form means an area of at least 3 km2. */
    @Test
    fun aircraftFeedsGetAnApproximatePosition() {
        val grid = Edition.AIRCRAFT_POSITION_GRID_DEG
        val kmLat = grid * 111.2
        for (latitude in listOf(25.0, 49.0, 71.0)) {
            assertTrue(kmLat * kmLat * Math.cos(Math.toRadians(latitude)) >= 3.0)
        }
        val url = com.sentinelr8.engine.aircraft.AdsbAircraftClient.buildUrl("https://x", 47.61234, -122.33456, 13, grid)
        assertEquals("https://x/v2/point/47.61/-122.34/13", url)
        assertEquals("https://x/v2/point/47.61/-122.34/13",
            com.sentinelr8.engine.aircraft.AdsbAircraftClient.buildUrl("https://x", 47.6001, -122.3301, 13, grid))
    }
}
