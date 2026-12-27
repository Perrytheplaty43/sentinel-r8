package com.sentinelr8.engine.location

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.Random
import kotlin.math.hypot
import kotlin.math.log10

/**
 * A made-up street, to see what the asking plan does while the car drives past many routers at once: how many
 * of them it asks both before and after the car is nearest, which is what a timed place needs
 * ([TimedFix]). Every number of the street is a guess of roughly the right size; what counts is one set of
 * rules against another on the same street.
 */
class AskPlanStreetTest {
    private class Router(val address: String, val along: Double, val across: Double, val bias: Double, val answers: Boolean, val channel: AskPlan.Channel) {
        val got = ArrayList<Double>()
        var nextHearMs = 0L
    }

    private class Outcome(var routers: Int = 0, var asked: Int = 0, var answers: Int = 0, var whole: Int = 0, var half: Int = 0)

    /** One drive down a street of a mile with a router every [everyM] of road on average. A request and its answer take [requestMs]. */
    private fun drive(rules: AskPlan.Rules, seed: Long, speedMps: Double = 11.0, everyM: Double = 10.0, requestMs: Long = 550L): Outcome {
        val rnd = Random(seed)
        val length = 1_600.0
        val ch = listOf(AskPlan.channelOf("1")!!, AskPlan.channelOf("6")!!, AskPlan.channelOf("11")!!, AskPlan.channelOf("44/80")!!)
        val routers = (0 until (length / everyM).toInt()).map { i ->
            Router(
                String.format(Locale.US, "00:11:22:%02X:%02X:50", i / 256, i % 256), rnd.nextDouble() * length,
                (12.0 + rnd.nextDouble() * 28.0) * (if (rnd.nextBoolean()) 1 else -1), rnd.nextGaussian() * 5.0, rnd.nextDouble() < 0.8, ch[rnd.nextInt(ch.size)]
            )
        }
        val plan = AskPlan(rules)
        val out = Outcome(routers = routers.size)
        fun level(r: Router, x: Double) = -38.0 - 28.0 * log10(hypot(r.along - x, r.across)) + r.bias
        var t = 1_000L
        var nextAsk = t
        var pending: Router? = null
        var pendingOk = false
        var pendingAt = 0L
        val asked = HashSet<String>()
        val byAddress = routers.associateBy { it.address }
        while (true) {
            val x = -100.0 + speedMps * (t - 1_000L) / 1000.0
            if (x > length + 100.0) break
            // The receiver hears every router in reach about every 0.7 s.
            for (r in routers) {
                if (t < r.nextHearMs) continue
                r.nextHearMs = t + 500L + rnd.nextInt(400)
                val l = level(r, x) + rnd.nextGaussian() * 3.0
                if (l >= -92.0) plan.onHearing(r.address, r.channel, l.toInt(), t, matched = false)
            }
            pending?.let { r ->
                if (t >= pendingAt) {
                    plan.onAnswer(r.address, pendingOk, t)
                    if (pendingOk) { r.got += x; out.answers++ }
                    pending = null
                }
            }
            if (pending == null && t >= nextAsk) {
                val target = plan.next(t, askAll = true).firstOrNull()
                if (target != null) {
                    val r = byAddress.getValue(target.address)
                    plan.onAsked(listOf(r.address), t)
                    asked += r.address
                    out.asked++
                    val l = level(r, x)
                    pendingOk = r.answers && rnd.nextDouble() < (if (l >= -75.0) 0.92 else 0.6)
                    pending = r
                    pendingAt = t + requestMs - 50L
                    nextAsk = t + requestMs
                } else nextAsk = t + 100L
            }
            t += 50L
        }
        for (r in routers) {
            if (r.got.size < 5) continue
            val before = r.got.count { it < r.along }
            val after = r.got.size - before
            val near = kotlin.math.abs(r.across)
            val riseIn = hypot(r.along - r.got.first(), r.across) - near
            val riseOut = hypot(r.along - r.got.last(), r.across) - near
            if (before >= 2 && after >= 2 && riseIn >= 10.0 && riseOut >= 10.0) out.whole++ else out.half++
        }
        return out
    }

    private fun sum(rules: AskPlan.Rules, speedMps: Double = 11.0, everyM: Double = 10.0): Outcome {
        val all = Outcome()
        for (seed in 1L..6L) drive(rules, seed, speedMps, everyM).let { all.routers += it.routers; all.asked += it.asked; all.answers += it.answers; all.whole += it.whole; all.half += it.half }
        return all
    }

    /**
     * Counted on 26 December 2026, before any drive with timed replies, over six made-up miles: at 24 mph the
     * plan follows 27 routers through their whole pass (4 to 5 a mile), at 15 mph 66, at 33 mph 11. Two routers
     * followed in place of three, and letting a router go once the car is past it, gave up to half as many
     * again at 24 mph and fewer at 15 mph: within what a made-up street can say, so the rules were left alone.
     * The number of requests a second is what limits it, far more than which routers are picked.
     */
    @Test
    fun onAStreetOfRouters_someAreFollowedThroughTheirWholePass() {
        val slow = sum(AskPlan.Rules(), 7.0)
        val town = sum(AskPlan.Rules(), 11.0)
        val fast = sum(AskPlan.Rules(), 15.0)
        println("STREET 15 mph: ${slow.whole} whole, ${slow.half} in part; 24 mph: ${town.whole} whole, ${town.half} in part; 33 mph: ${fast.whole} whole, ${fast.half} in part")
        println("STREET 24 mph: ${town.answers} answers to ${town.asked} requests, ${town.routers} routers")
        assertTrue("whole passes at 24 mph: ${town.whole}", town.whole >= 15)
        assertTrue("more at 15 mph (${slow.whole}) than at 33 mph (${fast.whole})", slow.whole > fast.whole)
    }
}
