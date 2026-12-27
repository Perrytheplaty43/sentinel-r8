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
 *
 * How often a router answers is no longer a guess. Before the first drive this street took 6 requests in 10 as
 * answered and promised 4 to 5 routers a mile followed through their whole pass; the drive (26 December 2026)
 * gave 2 in 10 and one router in five miles. The street now answers as the drive did: a quarter of the routers
 * never, a quarter well, the rest now and then; half as often on the move as standing, and less the faster.
 */
class AskPlanStreetTest {
    private class Router(val address: String, val along: Double, val across: Double, val bias: Double, val answers: Double, val channel: AskPlan.Channel) {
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
                (12.0 + rnd.nextDouble() * 28.0) * (if (rnd.nextBoolean()) 1 else -1), rnd.nextGaussian() * 5.0,
                // Standing still: a quarter never answer, a quarter nearly always, the rest one time in three.
                rnd.nextDouble().let { if (it < 0.25) 0.0 else if (it < 0.5) 0.9 else 0.35 }, ch[rnd.nextInt(ch.size)]
            )
        }
        // On the move a request is answered about half as often as standing (52 in 100 standing; 29, 23 and 18 in 100 with rising speed).
        val moving = if (speedMps < 6.7) 0.56 else if (speedMps < 11.2) 0.44 else 0.35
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
                    pendingOk = rnd.nextDouble() < r.answers * moving * (if (l >= -75.0) 1.0 else 0.5)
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

    private val asOnTheFirstDrive = AskPlan.Rules(stay = false, missesAfterAnswer = 2)

    /**
     * Counted on 27 December 2026 over six made-up miles that answer as the first drive did. With the rules of
     * that drive (three sources asked in turn) no router is followed through its whole pass at 15, 24 or 33
     * mph; on the road it was one in five miles. Staying with the one that has just answered gives 5, 5 and 2:
     * about one a mile, still few. Also tried and left out, because it gave no more (2 to 4): asking sources
     * whose level is still rising first, and letting a source go once it is past its best. What a made-up
     * street can say is the direction, not the number.
     */
    @Test
    fun onAStreetThatAnswersAsTheRoadDid_stayingWithTheOneThatAnswers_followsMoreRoutersThroughTheirPass() {
        val before = listOf(7.0, 11.0, 15.0).map { sum(asOnTheFirstDrive, it) }
        val now = listOf(7.0, 11.0, 15.0).map { sum(AskPlan.Rules(), it) }
        println("STREET in turn, 15/24/33 mph: whole ${before.map { it.whole }}, in part ${before.map { it.half }}, answers ${before.map { it.answers }} of ${before.map { it.asked }}")
        println("STREET staying, 15/24/33 mph: whole ${now.map { it.whole }}, in part ${now.map { it.half }}, answers ${now.map { it.answers }} of ${now.map { it.asked }}")
        assertTrue("answered share at 24 mph as on the road: ${before[1].answers} of ${before[1].asked}", before[1].answers.toDouble() / before[1].asked in 0.10..0.30)
        assertTrue("whole passes at 24 mph: ${now[1].whole} against ${before[1].whole}", now[1].whole >= before[1].whole + 3)
        assertTrue("whole passes at all three speeds: ${now.sumOf { it.whole }} against ${before.sumOf { it.whole }}", now.sumOf { it.whole } >= before.sumOf { it.whole } + 8)
    }
}
