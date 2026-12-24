package com.sentinelr8

import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.engine.audio.SentinelAudioEngine
import com.sentinelr8.engine.intelligence.AlertInsights
import com.sentinelr8.ui.hud.ThreatDetailText
import com.sentinelr8.ui.onboarding.SharingText
import com.sentinelr8.ui.settings.Licenses
import java.io.File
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
        assertFalse(Edition.HAS_SEEN_BEFORE)
        assertFalse(Edition.SHOWS_PATROL_CAR_DETAILS)
        assertFalse(Edition.HAS_CUSTOM_RULES)
        assertFalse(Edition.HAS_WIFI_RANGING)
        assertFalse(Edition.HAS_CAMERA_MAP)
        assertFalse(Edition.HAS_AIRCRAFT_FALLBACK)
        assertTrue(Edition.ASKS_BEFORE_SHARING)
        assertTrue(Edition.SPEAKS_OFFLINE_ONLY)
        val s = Edition.sanitize(SentinelSettings(seenBeforeEnabled = true, wifiRttEnabled = true))
        assertFalse(s.seenBeforeEnabled || s.wifiRttEnabled)
    }

    /** Names of other people's devices must be in a file that both backup rule files leave out. */
    @Test
    fun deviceNamesAreLeftOutOfAndroidsBackup() {
        val exclude = "<exclude domain=\"sharedpref\" path=\"${SentinelRepository.deviceNamePrefsFile()}.xml\" />"
        assertEquals(1, File("src/main/res/xml/backup_rules.xml").readText().split(exclude).size - 1)
        assertEquals("cloud and transfer", 2, File("src/main/res/xml/data_extraction_rules.xml").readText().split(exclude).size - 1)
    }

    /** An alert may say what was heard in a car, never that a person is there. */
    @Test
    fun noAlertTextMentionsAnOfficer() {
        val names = listOf(null, "Axon Body 4", "AB3-X1Y2Z3", "Signal Sidearm", "Fleet 3")
        val threats = Edition.builtInRules.flatMap { rule ->
            names.map { name ->
                DetectedThreat(
                    id = "${rule.id}:$name", macOrId = "00:25:DF:12:34:56", displayName = rule.label, vendor = rule.vendor,
                    category = rule.category, confidence = ConfidenceLevel.HIGH, source = SignalSource.BLE, rawRssi = -60,
                    smoothedRssi = -60.0, signalBars = 5, trend = ApproachTrend.STEADY, firstSeenMs = 0L, lastSeenMs = 60_000L, ruleId = rule.id,
                    observedName = name, spokenLabel = rule.spokenLabel
                )
            }
        }
        assertTrue(threats.isNotEmpty())
        assertTrue(AlertInsights.onFootIds(threats).isEmpty())
        val state = SentinelHudState(isScanning = true, settings = Edition.sanitize(SentinelSettings()))
        val said = threats.flatMap { t ->
            ThreatDetailText.rows(t, state, 60_000L).filter { it.first != "Heard as" }.map { "${it.first} ${it.second}" } +
                AlertInsights.describe(t, isScanning = true, nowMs = 60_000L) + SentinelAudioEngine.buildSpokenCallout(t) + t.displayName
        } + listOfNotNull(AlertInsights.scene(threats)?.let(AlertInsights::sceneSentence))
        val people = Regex("(?i)officer|on foot|body|worn|sidearm")
        said.forEach { assertFalse(it, people.containsMatchIn(it)) }
    }

    @Test
    fun onlyTheServicesInUseAreNamedAndCreditedInPlay() {
        assertFalse("airplanes.live" in Licenses.DATA.joinToString { it.title + it.text + it.links })
        assertTrue("address service" in SharingText.CROWD && "precise location" in SharingText.CROWD)
        assertTrue("background" in SharingText.LOCATION && "saved on this phone" in SharingText.LOCATION)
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
