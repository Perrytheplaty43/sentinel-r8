package com.sentinelr8.ui.hud

import com.sentinelr8.data.SentinelRepository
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
    fun wazeChipNeverLooksHealthyWhileFailing() {
        assertEquals(PillState("WAZE", PillLevel.OFF), HudStatusText.wazeChip(enabled = false, blocked = true, error = true))
        assertEquals(PillState("WAZE 403", PillLevel.ERROR), HudStatusText.wazeChip(true, blocked = true, error = true))
        assertEquals(PillState("WAZE !", PillLevel.PENDING), HudStatusText.wazeChip(true, blocked = false, error = true))
        assertEquals(PillState("WAZE", PillLevel.OK), HudStatusText.wazeChip(true, blocked = false, error = false))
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
