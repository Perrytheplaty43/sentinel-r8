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
}
