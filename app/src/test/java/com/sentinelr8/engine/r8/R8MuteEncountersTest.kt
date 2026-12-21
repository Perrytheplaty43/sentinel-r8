package com.sentinelr8.engine.r8

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/** At most one Mute per R8 alert, and the last-moment re-check before the write leaves the phone. */
class R8MuteEncountersTest {

    private fun frame(text: String) =
        UnidenR8PacketParser.parseFrame(text.toByteArray(StandardCharsets.US_ASCII), nowMs = 1_000L)

    private fun slot(text: String) = frame(text).slots.first()

    @Test
    fun aDriftingAlertStaysTheSameEncounterAcrossTheRoundingBoundary() {
        val enc = R8MuteEncounters()
        enc.record(slot("1,00,K,5,40,24.1549,F,1&0&0&0"))
        // 24.1549 -> "K@24.15", 24.1551 -> "K@24.16": the old string key let this be muted twice.
        val drifted = frame("1,00,K,5,40,24.1551,F,1&0&0&0")
        enc.onFrame(drifted, 1_000L)
        assertTrue(enc.contains(drifted.slots.single(), 1_000L))
        // Follows the drift further than the tolerance from the first reading.
        enc.onFrame(frame("1,00,K,5,40,24.1650,F,1&0&0&0"), 1_200L)
        enc.onFrame(frame("1,00,K,5,40,24.1780,F,1&0&0&0"), 1_400L)
        assertTrue(enc.contains(slot("1,00,K,5,40,24.1780,F,1&0&0&0"), 1_400L))
    }

    @Test
    fun aOneFrameDropoutIsStillTheSameAlert() {
        val enc = R8MuteEncounters(graceMs = 3_000L)
        val k = slot("1,00,K,5,40,24.1500,F,1&0&0&0")
        enc.record(k)
        enc.onFrame(frame("0&0&0&0"), 10_000L)
        enc.onFrame(frame("1,00,K,5,40,24.1500,F,1&0&0&0"), 10_500L)
        assertTrue(enc.contains(k, 10_500L))
        assertEquals(1, enc.size())
    }

    @Test
    fun anAlertThatEndedMayBeMutedAgainAsANewEncounter() {
        val enc = R8MuteEncounters(graceMs = 3_000L)
        val k = slot("1,00,K,5,40,24.1500,F,1&0&0&0")
        enc.record(k)
        enc.onFrame(frame("0&0&0&0"), 10_000L)
        // No frame since: the entry no longer blocks once the grace period is over.
        assertTrue(enc.contains(k, 12_000L))
        assertFalse(enc.contains(k, 13_500L))
        // The next frame showing it again starts a new encounter and drops the old entry.
        enc.onFrame(frame("1,00,K,5,40,24.1500,F,1&0&0&0"), 60_000L)
        assertEquals(0, enc.size())
    }

    @Test
    fun otherAlertsAndLegacyFramesDoNotMatch() {
        val enc = R8MuteEncounters()
        enc.record(slot("1,00,K,5,40,24.1500,F,1&0&0&0"))
        assertFalse(enc.contains(slot("1,00,KA,5,40,34.7000,F,1&0&0&0"), 0L))
        assertFalse(enc.contains(slot("1,00,K,5,40,24.2000,F,1&0&0&0"), 0L))
        // A legacy frame carries no slots: it must not end the encounter.
        enc.onFrame(UnidenR8PacketParser.parseFrame("K,24.150,F,6".toByteArray(StandardCharsets.US_ASCII)), 0L)
        enc.onFrame(UnidenR8PacketParser.parseFrame("K,24.150,F,6".toByteArray(StandardCharsets.US_ASCII)), 99_000L)
        assertEquals(1, enc.size())
        enc.clear()
        assertEquals(0, enc.size())
    }

    @Test
    fun policyHonoursTheEncounterCheck() {
        val text = "1,00,K,5,40,24.1551,F,1&0&0&0"
        val d = R8MutePolicy.decide(
            R8MuteTarget("K", 24.155), R8MuteTrigger.LOCKOUT, frame(text), 100L, 100_000L, null, emptySet(),
            alreadySent = { true }
        )
        assertEquals(R8MuteDecision.Skip(R8MuteSkip.ALREADY_SENT), d)
    }

    // ---- stillValidAtWrite ----

    private val k = R8MuteTarget("K", 24.150)

    private fun sendDecision(f: UnidenR8PacketParser.R8Frame): R8MuteDecision.Send =
        R8MutePolicy.decide(k, R8MuteTrigger.MANUAL_TAP, f, 100L, 100_000L, null, emptySet()) as R8MuteDecision.Send

    @Test
    fun writeGoesOutWhileNothingChanged() {
        val f = frame("1,00,K,5,40,24.1500,F,1&0&0&0")
        val d = sendDecision(f)
        assertTrue(R8MutePolicy.stillValidAtWrite(k, R8MuteTrigger.MANUAL_TAP, d, f, f))
        // A newer frame of the same alert (strength and a little drift changed).
        val newer = frame("1,00,K,7,50,24.1520,F,1&0&0&0")
        assertTrue(R8MutePolicy.stillValidAtWrite(k, R8MuteTrigger.MANUAL_TAP, d, f, newer))
    }

    @Test
    fun writeIsDroppedWhenTheR8MovedOn() {
        val f = frame("1,00,K,5,40,24.1500,F,1&0&0&0")
        val d = sendDecision(f)
        val t = R8MuteTrigger.MANUAL_TAP
        // Link gone.
        assertFalse(R8MutePolicy.stillValidAtWrite(k, t, d, f, null))
        // The alert ended.
        assertFalse(R8MutePolicy.stillValidAtWrite(k, t, d, f, frame("0&0&0&0")))
        // A different alert took priority.
        assertFalse(R8MutePolicy.stillValidAtWrite(k, t, d, f, frame("1,00,K,6,40,24.1000,F,1&1,01,K,5,40,24.1500,F,1&0&0")))
        // Another band joined.
        assertFalse(R8MutePolicy.stillValidAtWrite(k, t, d, f, frame("1,00,K,5,40,24.1500,F,1&1,01,KA,3,30,34.7000,R,1&0&0")))
        // The R8 muted it on its own.
        assertFalse(R8MutePolicy.stillValidAtWrite(k, t, d, f, frame("1,00,K,5,40,24.1500,F,2&0&0&0")))
    }

    // ---- confirmation and parser robustness ----

    @Test
    fun confirmationMayShareANotificationWithOtherResponses() {
        assertTrue(R8Commands.isMuteConfirmation("RDrespACK\r\nRDrptMUTE:1=1"))
        assertTrue(R8Commands.isMuteConfirmation("RDrptMUTE:1=1\r\n"))
        assertFalse(R8Commands.isMuteConfirmation("RDrespACK\r\nRDrptMUTE:1=0"))
        assertFalse(R8Commands.isMuteConfirmation("XRDrptMUTE:1=1"))
        assertFalse(R8Commands.isMuteConfirmation(""))
    }

    @Test
    fun nonFiniteFrequenciesNeverReachAlertIds() {
        val slotFrame = frame("1,00,K,5,40,Infinity,F,1&0&0&0")
        assertTrue(slotFrame.isValid)
        assertNull(slotFrame.slots.single().frequencyGhz)
        assertEquals("r8_K_0", slotFrame.alerts.single().id)
        assertNull(slotFrame.alerts.single().r8FrequencyGhz)

        val legacy = UnidenR8PacketParser.parseText("K,Infinity,F,4")
        assertEquals("r8_K_0", legacy.single().id)
        assertNull(legacy.single().r8FrequencyGhz)
        assertEquals("r8_KA_0", UnidenR8PacketParser.parseText("KA,NaN,F,4").single().id)
    }

    @Test
    fun forgettingARefusedWriteUndoesOnlyThatRecord() {
        val enc = R8MuteEncounters()
        val ka = slot("1,00,K,5,40,24.1500,F,1&0&0&0")
        val x = slot("1,00,X,5,40,10.5250,F,1&0&0&0")
        enc.record(x)
        val token = enc.record(ka)
        enc.forget(token)
        assertFalse("Nothing reached the R8: the alert has not had its one send", enc.contains(ka, 1_000L))
        assertTrue("Other alerts' records stay", enc.contains(x, 1_000L))
    }
}
