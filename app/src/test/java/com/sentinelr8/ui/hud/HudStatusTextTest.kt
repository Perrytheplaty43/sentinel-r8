package com.sentinelr8.ui.hud

import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.domain.model.CrowdLinkState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HudStatusTextTest {

    @Test
    fun r8PillReflectsBridgeState() {
        assertEquals(PillState("R8 OFF", PillLevel.OFF), HudStatusText.r8Pill(enabled = false, status = "Off"))
        assertEquals(PillLevel.OFF, HudStatusText.r8Pill(enabled = true, status = "Off").level)
        assertEquals(PillState("R8 LINKED", PillLevel.OK), HudStatusText.r8Pill(true, "Connected (R8-1234)"))
        assertEquals(PillState("R8 SEARCHING", PillLevel.PENDING), HudStatusText.r8Pill(true, "Connecting R8@12..."))
        assertEquals(PillState("R8 SEARCHING", PillLevel.PENDING), HudStatusText.r8Pill(true, "Discovering R8..."))
        assertEquals(PillState("R8 NOT PAIRED", PillLevel.ERROR), HudStatusText.r8Pill(true, "Pair your Uniden R8 in Android Bluetooth settings"))
        assertEquals(PillState("R8 BT OFF", PillLevel.ERROR), HudStatusText.r8Pill(true, "Bluetooth off"))
        assertEquals(PillState("R8 ERROR", PillLevel.ERROR), HudStatusText.r8Pill(true, "R8 discovery failed"))
    }

    @Test
    fun r8PillCoversEveryBridgeStatus() {
        assertEquals(PillState("R8 SEARCHING", PillLevel.PENDING), HudStatusText.r8Pill(true, "Reconnecting R8..."))
        assertEquals(PillState("R8 SEARCHING", PillLevel.PENDING), HudStatusText.r8Pill(true, "Negotiating R8 link..."))
        assertEquals(PillState("R8 NO PERMISSION", PillLevel.ERROR), HudStatusText.r8Pill(true, "Bluetooth permission needed"))
        assertEquals(PillState("R8 ERROR", PillLevel.ERROR), HudStatusText.r8Pill(true, "R8 connect error"))
        assertEquals(
            "The device answers but has no R8 service: never shown as merely searching",
            PillState("R8 ERROR", PillLevel.ERROR), HudStatusText.r8Pill(true, "R8 service not found - retrying")
        )
        assertEquals(
            "A Bluetooth name containing \"live\" must not read as linked while connecting",
            PillState("R8 SEARCHING", PillLevel.PENDING), HudStatusText.r8Pill(true, "Connecting R8@Olive...")
        )
        assertEquals(
            "A Bluetooth name containing \"error\" must not read as an error while connecting",
            PillState("R8 SEARCHING", PillLevel.PENDING), HudStatusText.r8Pill(true, "Connecting R8-error...")
        )
        assertEquals(PillState("R8 OFF", PillLevel.OFF), HudStatusText.r8Pill(true, "Idle"))
    }

    @Test
    fun compactCountFitsTheHeartbeatPill() {
        assertEquals("0", HudStatusText.compactCount(-5))
        assertEquals("999", HudStatusText.compactCount(999))
        assertEquals("1.0k", HudStatusText.compactCount(1_000))
        assertEquals("Truncated, never rounded up to a 5-character 10.0k", "9.9k", HudStatusText.compactCount(9_999))
        assertEquals("10k", HudStatusText.compactCount(10_000))
        assertEquals("999k", HudStatusText.compactCount(999_999))
        assertEquals("A cumulative BLE packet count past a million stays short", "1.4M", HudStatusText.compactCount(1_440_000))
        assertEquals("12M", HudStatusText.compactCount(12_345_678))
        for (n in listOf(0L, 7L, 1_234L, 54_321L, 999_999L, 9_999_999L, 99_999_999L)) {
            assertTrue("$n -> ${HudStatusText.compactCount(n)}", HudStatusText.compactCount(n).length <= 4)
        }
    }

    @Test
    fun speedAndHeadingNeverCrashOnBadValues() {
        assertEquals("0", HudStatusText.speedLabel(0f))
        assertEquals("63", HudStatusText.speedLabel(62.6f))
        assertEquals("0", HudStatusText.speedLabel(-1f))
        assertEquals("—", HudStatusText.speedLabel(Float.NaN))
        assertEquals("—", HudStatusText.speedLabel(Float.POSITIVE_INFINITY))

        assertEquals("N", HudStatusText.cardinal(0f))
        assertEquals("N", HudStatusText.cardinal(359f))
        assertEquals("NE", HudStatusText.cardinal(44f))
        assertEquals("E", HudStatusText.cardinal(90f))
        assertEquals("W", HudStatusText.cardinal(-90f))
        assertEquals("S", HudStatusText.cardinal(540f))
        assertEquals("—", HudStatusText.cardinal(Float.NaN))
    }

    @Test
    fun exactDistanceLabelMatchesTheOtherExactDistances() {
        assertEquals("320 ft", HudStatusText.exactDistanceLabel(100.0))
        assertTrue(HudStatusText.exactDistanceLabel(1_931.0)!!.endsWith(" mi"))
        assertNull(HudStatusText.exactDistanceLabel(null))
        assertNull(HudStatusText.exactDistanceLabel(Double.NaN))
        assertNull(HudStatusText.exactDistanceLabel(-1.0))
    }

    @Test
    fun feedKeysAreUniqueEvenWhenIdsRepeat() {
        // One learned camera MAC with two site clusters in range projects two LOCAL_MAP entries
        // with the same id; LazyColumn throws on a repeated key.
        val keys = HudStatusText.uniqueKeys(listOf("LOCAL_MAP:AA", "WIFI:BB", "LOCAL_MAP:AA", "LOCAL_MAP:AA#1"))
        assertEquals(4, keys.toSet().size)
        assertEquals("Unique ids are kept as they are", listOf("LOCAL_MAP:AA", "WIFI:BB"), keys.take(2))
        assertEquals(listOf("a", "b"), HudStatusText.uniqueKeys(listOf("a", "b")))
        assertEquals(emptyList<String>(), HudStatusText.uniqueKeys(emptyList()))
    }

    @Test
    fun crowdChipNeverLooksHealthyUnlessThePluginAnswers() {
        fun chip(on: Boolean, state: CrowdLinkState) = HudStatusText.crowdChip(on, state, label = "SABRE", pluginExpected = true)
        assertEquals(PillState("SABRE OFF", PillLevel.OFF), chip(false, CrowdLinkState.OK))
        assertEquals(PillState("SABRE", PillLevel.OFF), chip(true, CrowdLinkState.OFF))
        assertEquals(PillState("SABRE OK", PillLevel.OK), chip(true, CrowdLinkState.OK))
        assertEquals(PillState("NO SABRE", PillLevel.ERROR), chip(true, CrowdLinkState.NO_PLUGIN))
        assertEquals(PillState("SABRE ?", PillLevel.PENDING), chip(true, CrowdLinkState.AWAITING_APPROVAL))
        assertEquals(PillState("SABRE !", PillLevel.PENDING), chip(true, CrowdLinkState.ERROR))
        assertEquals(PillLevel.PENDING, chip(true, CrowdLinkState.CONNECTING).level)
        // Where no plugin is expected, not having one is not an error.
        assertEquals(PillState("NO PLUG-IN", PillLevel.OFF),
            HudStatusText.crowdChip(true, CrowdLinkState.NO_PLUGIN, label = "CROWD", pluginExpected = false))
    }

    @Test
    fun lastHeardLabel() {
        assertEquals("LAST HEARD 12s", HudStatusText.lastHeard(12_400L))
    }

    @Test
    fun legacyMinusNinetyTwoThresholdMigratesToMinusNinetyEight() {
        assertEquals(-98, SentinelRepository.migratedMinRssi(fromVersion = 1, storedMinRssi = -92))
        assertNull("A value the user chose stays", SentinelRepository.migratedMinRssi(1, -85))
        assertNull("Nothing stored: the -98 default applies", SentinelRepository.migratedMinRssi(1, null))
        assertNull("Already migrated: a deliberate -92 stays", SentinelRepository.migratedMinRssi(2, -92))
    }

    @Test
    fun airPillIsOneShortLine() {
        assertEquals(PillState("AIR OFF", PillLevel.OFF), HudStatusText.airPill(false, "ADS-B OK"))
        assertEquals(PillState("AIR OFF", PillLevel.OFF), HudStatusText.airPill(true, "ADS-B Off"))
        assertEquals(PillState("AIR", PillLevel.OFF), HudStatusText.airPill(true, "Idle"))
        assertEquals(PillState("AIR OK", PillLevel.OK), HudStatusText.airPill(true, "ADS-B OK"))
        assertEquals(PillState("AIR OK", PillLevel.OK), HudStatusText.airPill(true, "ADS-B OK (alt)"))
        assertEquals(PillState("AIR 429", PillLevel.PENDING), HudStatusText.airPill(true, "ADS-B 429"))
        assertEquals(PillState("AIR KEY", PillLevel.ERROR), HudStatusText.airPill(true, "ADS-B Key rejected"))
        assertEquals(PillState("AIR OFFLINE", PillLevel.ERROR), HudStatusText.airPill(true, "ADS-B Offline"))
        assertEquals(PillState("AIR NO GPS", PillLevel.PENDING), HudStatusText.airPill(true, "ADS-B No GPS"))
        assertEquals(PillState("AIR 503", PillLevel.ERROR), HudStatusText.airPill(true, "ADS-B 503"))
    }

    @Test
    fun aircraftAndRoadLabels() {
        assertEquals("2,400 ft", HudStatusText.altitudeLabel(2400))
        assertNull(HudStatusText.altitudeLabel(null))
        assertEquals("N123WP \u00b7 C206", HudStatusText.aircraftIdLabel("N123WP", "C206"))
        assertEquals("N123WP", HudStatusText.aircraftIdLabel("N123WP", null))
        assertNull(HudStatusText.aircraftIdLabel(null, " "))
        assertEquals("ON: I-405 N", HudStatusText.roadLabel(" I-405 N "))
        assertNull(HudStatusText.roadLabel(null))
        assertNull(HudStatusText.roadLabel("  "))
    }

    @Test
    fun theMuteHintSaysHowLongTheMuteLasts() {
        fun muted(category: com.sentinelr8.domain.model.ThreatCategory, id: String) = com.sentinelr8.domain.model.DetectedThreat(
            id = id, macOrId = id, displayName = "x", vendor = "v", category = category,
            confidence = com.sentinelr8.domain.model.ConfidenceLevel.HIGH, source = com.sentinelr8.domain.model.SignalSource.ADSB,
            rawRssi = -60, smoothedRssi = -60.0, signalBars = 4, trend = com.sentinelr8.domain.model.ApproachTrend.STEADY,
            firstSeenMs = 0, lastSeenMs = 0, isMuted = true
        )
        val plane = muted(com.sentinelr8.domain.model.ThreatCategory.POLICE_AIRCRAFT, "a")
        val router = muted(com.sentinelr8.domain.model.ThreatCategory.MOBILE_PATROL_ROUTER, "b")
        org.junit.Assert.assertEquals("MUTED UNTIL IT LEAVES • TAP AGAIN TO UNMUTE", HudStatusText.muteHint(listOf(plane)))
        org.junit.Assert.assertEquals("MUTED 5 MIN • TAP AGAIN TO UNMUTE", HudStatusText.muteHint(listOf(router)))
        org.junit.Assert.assertEquals("MUTED • TAP AGAIN TO UNMUTE", HudStatusText.muteHint(listOf(plane, router)))
    }
}
