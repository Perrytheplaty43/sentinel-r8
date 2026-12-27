package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskPlanTest {
    private val t0 = 500_000L
    private val ch6 = AskPlan.channelOf("6")!!
    private val ch44 = AskPlan.channelOf("44/80")!!

    private fun address(n: Int, last: Int = 0) = "AA:BB:CC:%02X:%02X:%02X".format(n / 256, n % 256, last)

    @Test
    fun channelsAsTheBoxWritesThem() {
        assertEquals(AskPlan.Channel(6, 2437, 20, 0), AskPlan.channelOf("6"))
        assertEquals(AskPlan.Channel(1, 2412, 40, 2422), AskPlan.channelOf("1l"))
        assertEquals(AskPlan.Channel(6, 2437, 40, 2427), AskPlan.channelOf("6u"))
        assertEquals(AskPlan.Channel(36, 5180, 40, 5190), AskPlan.channelOf("36l"))
        assertEquals(AskPlan.Channel(153, 5765, 40, 5755), AskPlan.channelOf("153u"))
        assertEquals(AskPlan.Channel(44, 5220, 80, 5210), AskPlan.channelOf("44/80"))
        assertEquals(AskPlan.Channel(36, 5180, 80, 5210), AskPlan.channelOf("36/80"))
        assertEquals(AskPlan.Channel(157, 5785, 80, 5775), AskPlan.channelOf("157/80"))
        assertEquals(AskPlan.Channel(149, 5745, 80, 5775), AskPlan.channelOf("149/80"))
        assertEquals(AskPlan.Channel(100, 5500, 160, 5570), AskPlan.channelOf("100/160"))
        assertEquals(AskPlan.Channel(40, 5200, 40, 5190), AskPlan.channelOf("40/40"))
        assertNull(AskPlan.channelOf("x"))
        assertNull(AskPlan.channelOf("0"))
        assertNull(AskPlan.channelOf("6/80"))
        assertNull(AskPlan.channelOf("200"))
    }

    @Test
    fun channelsFromAPhonesScan() {
        assertEquals(AskPlan.Channel(11, 2462, 20, 0), AskPlan.channelOf(2462, 20, 2462))
        assertEquals(AskPlan.Channel(44, 5220, 80, 5210), AskPlan.channelOf(5220, 80, 5210))
        assertNull(AskPlan.channelOf(5955, 80, 5985))
    }

    @Test
    fun radarChannelsAreHeardAndNeverAsked() {
        assertTrue(AskPlan.askable(ch6))
        assertTrue(AskPlan.askable(ch44))
        assertTrue(AskPlan.askable(AskPlan.channelOf("157/80")!!))
        assertFalse(AskPlan.askable(AskPlan.channelOf("100/160")!!))
        assertFalse(AskPlan.askable(AskPlan.channelOf("52")!!))
        val plan = AskPlan()
        plan.onHearing(address(1), AskPlan.channelOf("116/80")!!, -60, t0, matched = true)
        assertTrue(plan.next(t0 + 100, askAll = true).isEmpty())
    }

    @Test
    fun onlyMatchedSources_unlessTheTestSwitchIsOn() {
        val plan = AskPlan()
        plan.onHearing(address(1), ch6, -60, t0, matched = false)
        assertTrue(plan.next(t0 + 100, askAll = false).isEmpty())
        assertEquals(listOf(address(1)), plan.next(t0 + 100, askAll = true).map { it.address })
        plan.onHearing(address(2), ch6, -75, t0, matched = true)
        assertEquals(listOf(address(2)), plan.next(t0 + 100, askAll = false).map { it.address })
        // With the switch on, a matched source in reach still has the air to itself, though it is the weaker.
        repeat(4) { i ->
            val now = t0 + 100 + 300L * i
            plan.onHearing(address(1), ch6, -60, now, matched = false)
            plan.onHearing(address(2), ch6, -75, now, matched = true)
            assertEquals(listOf(address(2)), plan.next(now, askAll = true).map { it.address })
            plan.onAsked(listOf(address(2)), now)
            plan.onAnswer(address(2), true, now + 200)
        }
    }

    @Test
    fun oneSourceARequest_andTheFollowedOnesInTurn() {
        val plan = AskPlan()
        val asked = ArrayList<String>()
        // Five sources the rules match in reach, all of them answering: the three strongest are followed, each asked alone, in turn.
        repeat(9) { i ->
            val now = t0 + 300L * i
            for (k in 1..5) plan.onHearing(address(k), ch6, -60 - 3 * k, now, matched = true)
            val got = plan.next(now, askAll = false)
            assertEquals(1, got.size)
            asked += got[0].address
            plan.onAsked(listOf(got[0].address), now)
            plan.onAnswer(got[0].address, true, now + 200)
        }
        assertEquals(setOf(address(1), address(2), address(3)), asked.toSet())
        for (k in 1..3) assertEquals(3, asked.count { it == address(k) })
    }

    @Test
    fun tooWeakOrTooOld_isNotAsked() {
        val plan = AskPlan()
        plan.onHearing(address(1), ch6, -85, t0, matched = true)
        assertTrue(plan.next(t0 + 100, false).isEmpty())
        plan.onHearing(address(1), ch6, -84, t0 + 200, matched = true)
        assertEquals(1, plan.next(t0 + 300, false).size)
        assertTrue(plan.next(t0 + 200 + 1_600, false).isEmpty())
    }

    @Test
    fun aPhonesScanResult_countsForLonger() {
        val plan = AskPlan()
        plan.onHearing(address(1), ch6, -70, t0, matched = true, holdMs = 8_000L)
        assertEquals(1, plan.next(t0 + 6_000, false).size)
        assertTrue(plan.next(t0 + 9_000, false).isEmpty())
    }

    @Test
    fun aSourceThatDoesNotAnswer_isLeftAlone_untilItIsClearlyStronger() {
        val plan = AskPlan()
        fun hear(rssi: Int, at: Long) = plan.onHearing(address(1), ch6, rssi, at, matched = true)
        hear(-80, t0)
        repeat(2) { i ->
            val now = t0 + 300L * (i + 1)
            hear(-80, now)
            assertEquals(1, plan.next(now, false).size)
            plan.onAsked(listOf(address(1)), now)
            plan.onAnswer(address(1), false, now + 100)
        }
        hear(-79, t0 + 1_000)
        assertTrue(plan.next(t0 + 1_000, false).isEmpty())
        // Four decibels up: asked again at once.
        hear(-76, t0 + 1_300)
        assertEquals(1, plan.next(t0 + 1_300, false).size)
        // Or when the wait is over.
        hear(-80, t0 + 3_400)
        assertEquals(1, plan.next(t0 + 3_400, false).size)
    }

    @Test
    fun theSameNetwork_isNotAskedTwiceInAFifthOfASecond() {
        val plan = AskPlan()
        plan.onHearing(address(1), ch6, -60, t0, matched = true)
        plan.onAsked(listOf(address(1)), t0 + 50)
        assertTrue(plan.next(t0 + 150, false).isEmpty())
        assertEquals(1, plan.next(t0 + 260, false).size)
    }

    @Test
    fun aSourceThatAnswers_isFollowedAheadOfAStrongerNewOne() {
        val plan = AskPlan(AskPlan.Rules(maxTargets = 1, followed = 1))
        plan.onHearing(address(1), ch6, -78, t0, matched = false)
        plan.onHearing(address(2), ch6, -60, t0, matched = false)
        plan.onAsked(listOf(address(1)), t0)
        plan.onAnswer(address(1), true, t0 + 100)
        plan.onHearing(address(1), ch6, -78, t0 + 400, matched = false)
        plan.onHearing(address(2), ch6, -60, t0 + 400, matched = false)
        assertEquals(listOf(address(1)), plan.next(t0 + 500, askAll = true).map { it.address })
        assertEquals(1L, plan.asked)
        assertEquals(1L, plan.answered)
    }

    @Test
    fun ofOneBox_oneNetworkOnly() {
        val plan = AskPlan(AskPlan.Rules(maxTargets = 3))
        for (i in 0..2) plan.onHearing(address(1, i), ch6, -60 - i, t0, matched = true)
        plan.onHearing(address(1, 9), ch44, -70, t0, matched = true)
        plan.onHearing(address(2), ch6, -75, t0, matched = true)
        assertEquals(listOf(address(1, 0), address(2)), plan.next(t0 + 100, false).map { it.address })
    }

    @Test
    fun withTwoNetworksOfABoxAllowed_theyAreOnDifferentBands() {
        val plan = AskPlan(AskPlan.Rules(maxTargets = 3, perBox = 2))
        // One box: three networks at 2.4 GHz and one at 5 GHz. Addresses of one box differ in the last digit.
        for (i in 0..2) plan.onHearing(address(1, i), ch6, -60 - i, t0, matched = true)
        plan.onHearing(address(1, 9), ch44, -70, t0, matched = true)
        plan.onHearing(address(2), ch6, -75, t0, matched = true)
        val got = plan.next(t0 + 100, false)
        assertEquals(3, got.size)
        assertEquals(setOf(address(1, 0), address(1, 9), address(2)), got.map { it.address }.toSet())
    }

    @Test
    fun aDoubleWidthChannelAt24Ghz_isAskedOnItsMainHalfAlone() {
        assertEquals(AskPlan.Channel(6, 2_437, 20, 0), AskPlan.asAsked(AskPlan.channelOf("6u")!!))
        assertEquals(AskPlan.Channel(11, 2_462, 20, 0), AskPlan.asAsked(AskPlan.channelOf(2_462, 40, 2_452)!!))
        assertEquals(ch6, AskPlan.asAsked(ch6))
        // At 5 GHz a wide block is asked as it is.
        assertEquals(AskPlan.channelOf("36l")!!, AskPlan.asAsked(AskPlan.channelOf("36l")!!))
        assertEquals(ch44, AskPlan.asAsked(ch44))
    }

    /** Nine requests with three ordinary sources in reach, of which only the second ever answers: who was asked. */
    private fun nineRequests(rules: AskPlan.Rules): List<String> {
        val plan = AskPlan(rules)
        val asked = ArrayList<String>()
        repeat(9) { i ->
            val now = t0 + 600L * i
            for (k in 1..3) plan.onHearing(address(k), ch6, -60 - 3 * k, now, matched = false)
            val got = plan.next(now, askAll = true).single()
            asked += got.address
            plan.onAsked(listOf(got.address), now)
            plan.onAnswer(got.address, got.address == address(2), now + 500)
        }
        return asked
    }

    @Test
    fun inTheTest_aSourceThatHasJustAnswered_isAskedAlone() {
        // The strongest is asked first and says nothing; the second answers, and from then on it has every request.
        val asked = nineRequests(AskPlan.Rules())
        assertEquals(address(1), asked[0])
        assertEquals(8, asked.count { it == address(2) })
        // As the rules stood on the first drive it was asked in turn with the two that never answer.
        assertEquals(4, nineRequests(AskPlan.Rules(stay = false, missesAfterAnswer = 2)).count { it == address(2) })
    }

    @Test
    fun aSourceThatHasJustAnswered_isAllowedMoreRequestsWithNoAnswer() {
        val plan = AskPlan()
        fun hear(at: Long) {
            plan.onHearing(address(1), ch6, -70, at, matched = false)
            plan.onHearing(address(2), ch6, -72, at, matched = false)
        }
        hear(t0)
        plan.onAsked(listOf(address(1)), t0)
        plan.onAnswer(address(1), true, t0 + 500)
        // Four requests in a row with no answer before it is left alone; one that never answered gets two.
        var now = t0 + 600
        repeat(4) { i ->
            hear(now)
            assertEquals("request ${i + 1}", listOf(address(1)), plan.next(now, askAll = true).map { it.address })
            plan.onAsked(listOf(address(1)), now)
            plan.onAnswer(address(1), false, now + 500)
            now += 600
        }
        hear(now)
        assertEquals(listOf(address(2)), plan.next(now, askAll = true).map { it.address })
    }

    @Test
    fun aMatchedSource_hasEveryRequest_whateverElseHasJustAnswered() {
        val plan = AskPlan()
        plan.onHearing(address(1), ch6, -60, t0, matched = false)
        plan.onAsked(listOf(address(1)), t0)
        plan.onAnswer(address(1), true, t0 + 500)
        plan.onHearing(address(1), ch6, -60, t0 + 600, matched = false)
        plan.onHearing(address(2), ch6, -80, t0 + 600, matched = true)
        assertEquals(listOf(address(2)), plan.next(t0 + 700, askAll = true).map { it.address })
    }

    @Test
    fun aRequestThatFailedWhole_countsAgainstEachOfItsNetworks() {
        val plan = AskPlan()
        plan.onHearing(address(1), ch6, -70, t0, matched = true)
        repeat(2) { i ->
            plan.onAsked(listOf(address(1)), t0 + 300L * i)
            plan.onFailed(listOf(address(1)), t0 + 300L * i + 50)
        }
        plan.onHearing(address(1), ch6, -70, t0 + 700, matched = true)
        assertTrue(plan.next(t0 + 800, false).isEmpty())
    }

    @Test
    fun onlyChannelsAPhoneMaySendOnFreely_areAsked_andAWideBlockIsNarrowedToStayInsideThem() {
        // 2.4 GHz above channel 11 and 5 GHz above channel 165 are heard and never asked.
        for (spec in listOf("12", "13", "14", "169", "173", "177")) assertFalse(spec, AskPlan.askable(AskPlan.channelOf(spec)!!))
        for (spec in listOf("1", "11", "36", "48", "149", "165")) assertTrue(spec, AskPlan.askable(AskPlan.channelOf(spec)!!))
        // A 160 MHz block on channels 36 to 64 reaches into the channels shared with weather radar: the half of it
        // around the main channel is asked.
        val wide = AskPlan.channelOf("36/160")!!
        assertTrue(AskPlan.askable(wide))
        assertEquals(AskPlan.Channel(36, 5_180, 80, 5_210), AskPlan.asAsked(wide))
        assertEquals(AskPlan.channelOf("44/80"), AskPlan.asAsked(AskPlan.channelOf("44/160")!!))
        assertEquals(AskPlan.channelOf("149/80"), AskPlan.asAsked(AskPlan.channelOf("149/160")!!))
        // A block that reaches past the top of the band is asked on its main channel alone.
        assertEquals(AskPlan.Channel(165, 5_825, 20, 0), AskPlan.asAsked(AskPlan.channelOf("165/80")!!))
        // Blocks that lie inside are asked as they are.
        for (spec in listOf("36/80", "44/80", "157/80", "36l", "157/40", "44", "6")) {
            assertEquals(spec, AskPlan.channelOf(spec), AskPlan.asAsked(AskPlan.channelOf(spec)!!))
        }
    }
}
