package com.sentinelr8.engine.r8

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class R8PriorityTargetTest {

    private val now = 100_000L
    private fun frame(text: String) =
        UnidenR8PacketParser.parseFrame(text.toByteArray(StandardCharsets.US_ASCII), nowMs = now)

    private val k1 = R8MuteTarget("K", 24.150)
    private val k2 = R8MuteTarget("K", 24.125)

    @Test
    fun picksTheAlertTheR8IsSounding() {
        // Both are locked out; the R8 is sounding 24.125. Trying only the first target used to be
        // skipped as "sounding a different alert", so the lockout never muted the R8.
        val f = frame("1,00,K,5,40,24.1250,F,1&1,01,K,2,20,24.1500,R,1&0&0")
        assertEquals(1, R8MutePolicy.priorityTargetIndex(listOf(k1, k2), f))
        assertEquals(0, R8MutePolicy.priorityTargetIndex(listOf(k2, k1), f))

        val picked = listOf(k1, k2)[R8MutePolicy.priorityTargetIndex(listOf(k1, k2), f)]
        val decision = R8MutePolicy.decide(picked, R8MuteTrigger.MANUAL_TAP, f, 100L, now, null, emptySet())
        assertTrue("The picked target is one the policy accepts", decision is R8MuteDecision.Send)
    }

    @Test
    fun fallsBackToTheFirstTargetWhenTheFrameSaysNothingUseful() {
        assertEquals(0, R8MutePolicy.priorityTargetIndex(listOf(k1, k2), null))
        val other = frame("1,00,KA,5,40,34.7000,F,1&0&0&0")
        assertEquals(0, R8MutePolicy.priorityTargetIndex(listOf(k1, k2), other))
        assertEquals(-1, R8MutePolicy.priorityTargetIndex(emptyList(), other))
    }
}
