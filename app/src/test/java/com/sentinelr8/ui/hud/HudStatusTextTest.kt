package com.sentinelr8.ui.hud

import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.domain.model.CrowdLinkState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun crowdChipNeverLooksHealthyUnlessThePluginAnswers() {
        assertEquals(PillState("SABRE OFF", PillLevel.OFF), HudStatusText.crowdChip(enabled = false, state = CrowdLinkState.OK))
        assertEquals(PillState("SABRE", PillLevel.OFF), HudStatusText.crowdChip(true, CrowdLinkState.OFF))
        assertEquals(PillState("SABRE OK", PillLevel.OK), HudStatusText.crowdChip(true, CrowdLinkState.OK))
        assertEquals(PillState("NO SABRE", PillLevel.ERROR), HudStatusText.crowdChip(true, CrowdLinkState.NO_PLUGIN))
        assertEquals(PillState("SABRE ?", PillLevel.PENDING), HudStatusText.crowdChip(true, CrowdLinkState.AWAITING_APPROVAL))
        assertEquals(PillState("SABRE !", PillLevel.PENDING), HudStatusText.crowdChip(true, CrowdLinkState.ERROR))
        assertEquals(PillLevel.PENDING, HudStatusText.crowdChip(true, CrowdLinkState.CONNECTING).level)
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
}
