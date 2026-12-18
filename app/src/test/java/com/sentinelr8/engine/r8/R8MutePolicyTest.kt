package com.sentinelr8.engine.r8

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class R8MutePolicyTest {

    private val now = 100_000L
    private val k = R8MuteTarget("K", 24.150)

    private fun frame(text: String) =
        UnidenR8PacketParser.parseFrame(text.toByteArray(StandardCharsets.US_ASCII), nowMs = now)

    private fun decide(
        text: String?,
        target: R8MuteTarget = k,
        trigger: R8MuteTrigger = R8MuteTrigger.MANUAL_TAP,
        ageMs: Long = 100L,
        lastSendMs: Long? = null,
        sent: Set<String> = emptySet()
    ) = R8MutePolicy.decide(target, trigger, text?.let { frame(it) }, ageMs, now, lastSendMs, sent)

    private fun assertSkip(reason: R8MuteSkip, decision: R8MuteDecision) =
        assertEquals(R8MuteDecision.Skip(reason), decision)

    @Test
    fun sendsForAFreshUnmutedSingleAlert() {
        val d = decide("1,00,K,5,40,24.1480,F,1&0&0&0")
        assertTrue(d is R8MuteDecision.Send)
        assertEquals("K@24.15", (d as R8MuteDecision.Send).encounterKey)
    }

    @Test
    fun neverTouchesAnAlertTheR8AlreadyMuted() {
        for (code in 2..6) {
            assertSkip(R8MuteSkip.ALREADY_MUTED_BY_R8, decide("1,00,K,5,40,24.1500,F,$code&0&0&0"))
        }
        // Any other active slot muted by the R8 also blocks: the command could act on it.
        assertSkip(
            R8MuteSkip.ALREADY_MUTED_BY_R8,
            decide("1,00,K,5,40,24.1500,F,1&1,01,K,2,20,24.1250,R,6&0&0")
        )
    }

    @Test
    fun unknownMuteStateNeverSends() {
        assertSkip(R8MuteSkip.MUTE_STATE_UNKNOWN, decide("1,00,K,5,40,24.1500,F,9&0&0&0"))
        assertSkip(R8MuteSkip.MUTE_STATE_UNKNOWN, decide("1,00,K,5,40,24.1500,F,?&0&0&0"))
    }

    @Test
    fun staleMissingOrLegacyFramesNeverSend() {
        assertSkip(R8MuteSkip.NO_LIVE_FRAME, decide(null))
        assertSkip(R8MuteSkip.NO_LIVE_FRAME, decide("1,00,K,5,40,24.1500,F,1&0&0&0", ageMs = R8MutePolicy.MAX_FRAME_AGE_MS + 1))
        assertSkip(R8MuteSkip.NO_LIVE_FRAME, decide("1,00,K,5,40,24.1500,F,1&0&0&0", ageMs = -5))
        assertSkip(R8MuteSkip.NO_LIVE_FRAME, decide("1,00,KA,3,33"))
        assertSkip(R8MuteSkip.LEGACY_FRAME_FORMAT, decide("K,24.150,F,6"))
    }

    @Test
    fun aLateTapNeverMutesTheNextAlert() {
        // The tapped K ended and a Ka took its place.
        assertSkip(R8MuteSkip.TARGET_NOT_ACTIVE, decide("1,00,KA,6,50,34.7000,F,1&0&0&0"))
        assertSkip(R8MuteSkip.TARGET_NOT_ACTIVE, decide("0&0&0&0"))
        // Same band, different emitter.
        assertSkip(R8MuteSkip.TARGET_NOT_ACTIVE, decide("1,00,K,5,40,24.2000,F,1&0&0&0"))
        // The tapped K is still there but the R8 is sounding another K first.
        assertSkip(
            R8MuteSkip.TARGET_NOT_PRIORITY,
            decide("1,00,K,5,40,24.1000,F,1&1,01,K,3,30,24.1500,R,1&0&0")
        )
    }

    @Test
    fun anotherBandAlertingBlocksTheMute() {
        assertSkip(
            R8MuteSkip.OTHER_BAND_ACTIVE,
            decide("1,00,K,5,40,24.1500,F,1&1,01,KA,2,20,34.7000,R,1&0&0")
        )
    }

    @Test
    fun laserOnlyOnAManualTap() {
        val laser = R8MuteTarget("LASER", null)
        val text = "1,00,LASER,8,0,3,F,1&0&0&0"
        assertTrue(decide(text, target = laser) is R8MuteDecision.Send)
        assertSkip(R8MuteSkip.LASER_NOT_AUTO_MUTED, decide(text, target = laser, trigger = R8MuteTrigger.LOCKOUT))
        assertSkip(R8MuteSkip.LASER_NOT_AUTO_MUTED, decide(text, target = laser, trigger = R8MuteTrigger.MASTER_MUTE))
    }

    @Test
    fun oncePerAlertAndRateLimited() {
        val text = "1,00,K,5,40,24.1500,F,1&0&0&0"
        assertSkip(R8MuteSkip.ALREADY_SENT, decide(text, sent = setOf("K@24.15")))
        assertSkip(R8MuteSkip.RATE_LIMITED, decide(text, lastSendMs = now - 1_000L))
        assertTrue(decide(text, lastSendMs = now - R8MutePolicy.MIN_SEND_INTERVAL_MS) is R8MuteDecision.Send)
    }

    @Test
    fun confirmationNeedsTheSameAlertMutedOrTheExactReport() {
        val sent = frame("1,00,K,5,40,24.1500,F,1&0&0&0").slots.single()
        assertTrue(R8MutePolicy.confirmsMute(frame("1,00,K,5,40,24.1520,F,2&0&0&0"), sent))
        assertFalse(R8MutePolicy.confirmsMute(frame("1,00,K,5,40,24.1500,F,1&0&0&0"), sent))
        assertFalse(R8MutePolicy.confirmsMute(frame("1,00,KA,5,40,34.7000,F,2&0&0&0"), sent))
        assertTrue(R8Commands.isMuteConfirmation("RDrptMUTE:1=1"))
        assertTrue(R8Commands.isMuteConfirmation("RDrptMUTE:1=1\u0000"))
        assertFalse(R8Commands.isMuteConfirmation("RDrptMUTE:0=1"))
        assertFalse(R8Commands.isMuteConfirmation("RDrespNAK"))
    }

    @Test
    fun lockoutKeysUseFrequencyButKeepLegacyBandWideEntries() {
        assertEquals("R8:K@24.150", R8LockoutKey.forAlert("R8:K", 24.15))
        assertEquals("R8:LASER", R8LockoutKey.forAlert("R8:LASER", null))
        assertTrue(R8LockoutKey.matches("R8:K@24.150", "R8:K", 24.148))
        assertFalse(R8LockoutKey.matches("R8:K@24.150", "R8:K", 24.200))
        assertFalse(R8LockoutKey.matches("R8:K@24.150", "R8:KA", 24.150))
        assertFalse(R8LockoutKey.matches("R8:K@24.150", "R8:K", null))
        assertTrue(R8LockoutKey.matches("R8:K", "R8:K", 24.200)) // pre-existing band-wide lockout
    }
}
