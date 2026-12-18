package com.sentinelr8.engine.r8

import com.sentinelr8.domain.model.RelativeDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/** The `&`-slot alert format documented from R8 / R8w captures (the only one carrying mute state). */
class R8SlotFrameParserTest {

    private fun parse(text: String) =
        UnidenR8PacketParser.parseFrame(text.toByteArray(StandardCharsets.US_ASCII), nowMs = 1_000L)

    @Test
    fun parsesDocumentedSingleAlertFrame() {
        val frame = parse("1,00,KA,3,33,33.7850,R,1&0&0&0")
        assertTrue(frame.isValid)
        assertTrue(frame.isSlotFormat)
        assertEquals(1, frame.slots.size)
        val slot = frame.slots.single()
        assertEquals(0, slot.index)
        assertEquals("KA", slot.band)
        assertEquals(3, slot.strength)
        assertEquals(33.785, slot.frequencyGhz!!, 1e-9)
        assertEquals(RelativeDirection.BEHIND, slot.direction)
        assertEquals(R8MuteCodes.NOT_MUTED, slot.muteCode)

        val alert = frame.alerts.single()
        assertEquals("r8_KA_33.785", alert.id)
        assertEquals("R8:KA", alert.macOrId)
        assertEquals("R8 Ka 33.785 GHz", alert.displayName)
        assertEquals(3, alert.signalBars)
        assertEquals(R8MuteCodes.NOT_MUTED, alert.r8MuteCode)
        assertEquals(33.785, alert.r8FrequencyGhz!!, 1e-9)
    }

    @Test
    fun readsTheR8sOwnMuteCode() {
        val muted = parse("1,00,KA,1,31,35.2000,F,2&0&0&0")
        assertEquals(R8MuteCodes.MUTED, muted.slots.single().muteCode)
        assertEquals(R8MuteCodes.MUTED, muted.alerts.single().r8MuteCode)
        assertEquals(R8MuteCodes.QUIET_RIDE, parse("1,00,K,2,20,24.1500,F,6&0&0&0").slots.single().muteCode)
        // Out of range or unreadable: unknown, never "not muted".
        assertNull(parse("1,00,K,2,20,24.1500,F,9&0&0&0").slots.single().muteCode)
        assertNull(parse("1,00,K,2,20,24.1500,F,x&0&0&0").slots.single().muteCode)
    }

    @Test
    fun allClearIsValidAndEmpty() {
        val frame = parse("0&0&0&0")
        assertTrue(frame.isValid)
        assertTrue(frame.isSlotFormat)
        assertTrue(frame.slots.isEmpty())
        assertTrue(frame.alerts.isEmpty())
    }

    @Test
    fun keepsSlotOrderForMultipleAlerts() {
        val frame = parse("1,00,K,5,40,24.1480,F,1&1,01,KA,2,20,34.7000,R,1&0&0")
        assertEquals(listOf("K", "KA"), frame.slots.map { it.band })
        assertEquals(listOf(0, 1), frame.slots.map { it.index })
        assertEquals(2, frame.alerts.size)
    }

    @Test
    fun laserHasNoFrequency() {
        val frame = parse("1,00,LASER,8,0,3,F,1&0&0&0")
        val slot = frame.slots.single()
        assertEquals("LASER", slot.band)
        assertNull(slot.frequencyGhz)
        assertEquals("r8_LASER_0", frame.alerts.single().id)
        assertNull(frame.alerts.single().r8FrequencyGhz)
    }

    @Test
    fun fragmentsAreInvalidAndNeverClearAlerts() {
        val full = "1,00,KA,3,33,33.7850,R,1&0&0&0"
        // Split at the default 20-byte ATT payload.
        assertFalse(parse(full.substring(0, 20)).isValid)
        assertFalse(parse(full.substring(20)).isValid)
        assertFalse(parse("1,00,KA,3,33&0&0&0").isValid)
        assertFalse(parse("&0&0&0").isValid)
    }

    @Test
    fun inactiveRecordIsNotAnAlert() {
        val frame = parse("0,00,KA,3,33,33.7850,R,1&0&0&0")
        assertTrue(frame.isValid)
        assertTrue(frame.slots.isEmpty())
    }

    @Test
    fun legacyFormatsAreNotSlotFormat() {
        val legacy = parse("KA,34.712,F,6")
        assertTrue(legacy.isValid)
        assertFalse(legacy.isSlotFormat)
        assertTrue(legacy.slots.isEmpty())
        assertNull(legacy.alerts.single().r8MuteCode)
        val binary = UnidenR8PacketParser.parseFrame(byteArrayOf(0x04, 0x00, 0x00, 'S'.code.toByte(), 0x0C))
        assertFalse(binary.isSlotFormat)
    }
}
