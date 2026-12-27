package com.sentinelr8.engine.location

import com.sentinelr8.engine.location.TimedFix.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.hypot

class TimedFixTest {
    private val t0 = 1_000_000L

    /** What a router adds to every reading on the phone these tests are written for: some two miles. */
    private val extra = 3_000.0

    /**
     * The car drives [path] (metres east and north at a time in seconds), and every [everyMs] it is given a
     * timed reading of a source at [source] (which may move with time): the true distance, the router's
     * extra length and some scatter.
     */
    private fun drive(
        fix: TimedFix, path: (Double) -> DoubleArray, source: (Double) -> DoubleArray, seconds: Double,
        everyMs: Long = 400L, extraM: Double = extra, noise: Double = 4.0, speed: Double = 15.0, reach: Double = 120.0, seed: Long = 7L
    ) {
        val rnd = Random(seed)
        var t = 0L
        while (t <= seconds * 1000) {
            val s = t / 1000.0
            val car = path(s)
            val src = source(s)
            val d = hypot(src[0] - car[0], src[1] - car[1])
            if (d <= reach) fix.add(TimedFix.Range(t0 + t, car[0], car[1], d + extraM + rnd.nextGaussian() * noise, speed))
            t += everyMs
        }
    }

    private fun straight(speed: Double = 15.0): (Double) -> DoubleArray = { s -> doubleArrayOf(speed * s, 0.0) }

    @Test
    fun aStandingSourceThatWasPassed_getsItsPlace_itsDistanceOffTheRoad_andItsRoutersExtraLength() {
        val fix = TimedFix()
        drive(fix, straight(), { doubleArrayOf(150.0, -30.0) }, seconds = 16.0)
        val r = fix.result(t0 + 16_000L)!!
        assertEquals(Kind.STANDING, r.kind)
        val p = r.place!!
        assertTrue("along ${p.east}", abs(p.east - 150.0) <= 8.0)
        assertTrue("across ${p.north}", abs(abs(p.north) - 30.0) <= 12.0)
        assertTrue("the router's extra length ${p.extraM}", abs(p.extraM - extra) <= 12.0)
        // A straight road cannot say which side.
        assertFalse(p.sideKnown)
        assertEquals(p.north, -p.otherNorth, 0.01)
        // The car is at 240 m by now: the true distance, the extra length taken out.
        assertTrue("distance ${r.distanceM}", abs(r.distanceM - hypot(90.0, 30.0)) <= 15.0)
    }

    @Test
    fun theSizeOfTheExtraLength_makesNoDifferenceToThePlace() {
        val none = TimedFix()
        val long = TimedFix()
        drive(none, straight(), { doubleArrayOf(150.0, -30.0) }, seconds = 16.0, extraM = 0.0)
        drive(long, straight(), { doubleArrayOf(150.0, -30.0) }, seconds = 16.0, extraM = 3_271.0)
        val a = none.result(t0 + 16_000L)!!.place!!
        val b = long.result(t0 + 16_000L)!!.place!!
        assertEquals(a.east, b.east, 1.0)
        assertEquals(abs(a.north), abs(b.north), 1.0)
        assertEquals(3_271.0, b.extraM - a.extraM, 1.0)
    }

    @Test
    fun beforeThePass_thereIsNoPlaceAndNoDistance_butHowFastItComesNearer() {
        val fix = TimedFix()
        // Readings stop 40 m short of the source: they have only ever fallen.
        drive(fix, straight(), { doubleArrayOf(200.0, 12.0) }, seconds = 10.5)
        val r = fix.result(t0 + 10_500L)!!
        assertNull(r.place)
        assertTrue(r.distanceM.isNaN())
        assertTrue("${r.kind}", r.kind == Kind.UNSURE)
        assertTrue("closing ${r.closingMps}", abs(r.closingMps!! - 15.0) <= 3.0)
    }

    @Test
    fun whereThePathBends_theSideIsKnown() {
        val fix = TimedFix()
        // East for 8 s, then north: an L. The source lies inside the corner, to the left of both legs.
        val path: (Double) -> DoubleArray = { s -> if (s <= 8.0) doubleArrayOf(15.0 * s, 0.0) else doubleArrayOf(120.0, 15.0 * (s - 8.0)) }
        drive(fix, path, { doubleArrayOf(100.0, 25.0) }, seconds = 14.0, reach = 200.0)
        val r = fix.result(t0 + 14_000L)!!
        assertEquals(Kind.STANDING, r.kind)
        val p = r.place!!
        assertTrue("the mirrored place fits as well", p.sideKnown)
        assertTrue("east ${p.east} north ${p.north}", abs(p.east - 100.0) <= 12.0 && abs(p.north - 25.0) <= 12.0)
    }

    @Test
    fun aSourceComingTheOtherWay_isCalledOncoming_andStaysSoAsItPasses() {
        val fix = TimedFix()
        // It drives towards the car at 15 m/s on the same road: the gap closes at 30.
        val src: (Double) -> DoubleArray = { s -> doubleArrayOf(240.0 - 15.0 * s, 4.0) }
        drive(fix, straight(), src, seconds = 7.0)
        val r = fix.result(t0 + 7_000L)!!
        assertEquals(Kind.ONCOMING, r.kind)
        assertTrue("closing ${r.closingMps}", abs(r.closingMps!! - 30.0) <= 6.0)
        assertNull(r.place)
        // They meet at 8 s. Two seconds later the gap is opening again, and it is still the one that came towards the car.
        val both = TimedFix()
        drive(both, straight(), src, seconds = 10.0)
        assertEquals(Kind.ONCOMING, both.result(t0 + 10_000L)!!.kind)
    }

    @Test
    fun aSourceDrivingAlong_isCalledWithYou() {
        val fix = TimedFix()
        drive(fix, straight(), { s -> doubleArrayOf(15.0 * s + 25.0, 3.0) }, seconds = 20.0)
        assertEquals(Kind.WITH_YOU, fix.result(t0 + 20_000L)!!.kind)
    }

    @Test
    fun aSourceTheCarSlowlyCatchesUpWith_isCalledWithYou_andTheSpeedIsHowFastItIsCaught() {
        val fix = TimedFix()
        // 29 m/s on a motorway, and a vehicle ahead doing 27: the gap shrinks from 80 m by 2 m every second.
        drive(fix, straight(29.0), { s -> doubleArrayOf(27.0 * s + 80.0, 3.0) }, seconds = 16.0, speed = 29.0, noise = 2.0)
        val r = fix.result(t0 + 16_000L)!!
        assertEquals(Kind.WITH_YOU, r.kind)
        assertTrue("closing ${r.closingMps}", abs(r.closingMps!! - 2.0) <= 1.5)
    }

    @Test
    fun oneWildReading_doesNotMakeASourceComeTowardsYou_norSpoilAPlace() {
        // The first reply reads 120 m long, as one did on the road; the rest are a plain pass of a standing source.
        val fix = TimedFix()
        val rnd = Random(3L)
        var t = 0L
        var wrong = 0
        while (t <= 16_000L) {
            val x = 15.0 * t / 1000.0
            val d = hypot(150.0 - x, 20.0)
            if (d <= 120.0) {
                val wild = if (fix.result(t0 + t) == null) 120.0 else if (t == 9_600L) -110.0 else 0.0
                fix.add(TimedFix.Range(t0 + t, x, 0.0, d + extra + wild + rnd.nextGaussian() * 3.0, 15.0))
                if (fix.result(t0 + t)!!.kind == Kind.ONCOMING) wrong++
            }
            t += 400L
        }
        assertEquals(0, wrong)
        val r = fix.result(t0 + 16_000L)!!
        assertEquals(Kind.STANDING, r.kind)
        assertTrue("along ${r.place!!.east}", abs(r.place!!.east - 150.0) <= 8.0)
    }

    @Test
    fun readingsThatScatterWidely_sayNothing() {
        // A router whose replies jump by 30 m from one to the next, as some did on the road: no word is better than a wrong one.
        var said = 0
        val which = HashMap<Kind, Int>()
        for (seed in 1L..40L) {
            val fix = TimedFix()
            val rnd = Random(seed)
            var t = 0L
            while (t <= 16_000L) {
                val x = 12.0 * t / 1000.0
                val d = hypot(100.0 - x, 15.0)
                if (d <= 110.0) {
                    fix.add(TimedFix.Range(t0 + t, x, 0.0, d + extra + rnd.nextGaussian() * 30.0, 12.0))
                    val k = fix.result(t0 + t)!!.kind
                    if (k != Kind.UNSURE && k != Kind.TOO_FEW) { said++; which[k] = (which[k] ?: 0) + 1 }
                }
                t += 500L
            }
        }
        assertEquals("$which", 0, said)
    }

    @Test
    fun aStandingSourceFarOffTheRoad_heardOverALongStretch_isNotCalledWithYou() {
        val fix = TimedFix()
        // 150 m off the road and answering over a quarter of a mile of driving.
        drive(fix, straight(), { doubleArrayOf(200.0, 150.0) }, seconds = 26.0, everyMs = 600L, reach = 260.0)
        var t = 0L
        var wrong = 0
        val again = TimedFix()
        val rnd = Random(11L)
        while (t <= 26_000L) {
            val x = 15.0 * t / 1000.0
            again.add(TimedFix.Range(t0 + t, x, 0.0, hypot(200.0 - x, 150.0) + extra + rnd.nextGaussian() * 4.0, 15.0))
            if (again.result(t0 + t)!!.kind == Kind.WITH_YOU) wrong++
            t += 600L
        }
        assertEquals(0, wrong)
        assertTrue(fix.result(t0 + 26_000L)!!.kind != Kind.WITH_YOU)
    }

    @Test
    fun aStandingSource_isNotCalledOncomingOrWithYou() {
        // Many sources at many places, looked at after every new reading.
        var wrong = 0
        var looks = 0
        val which = HashMap<Kind, Int>()
        for (k in 0 until 40) {
            val fix = TimedFix()
            val along = 60.0 + 9.0 * k
            val across = (k % 7) * 14.0 - 40.0
            val rnd = Random(100L + k)
            var t = 0L
            while (t <= 30_000L) {
                val x = 15.0 * t / 1000.0
                val d = hypot(along - x, across)
                if (d <= 130.0) {
                    fix.add(TimedFix.Range(t0 + t, x, 0.0, d + extra + rnd.nextGaussian() * 5.0, 15.0))
                    val kind = fix.result(t0 + t)!!.kind
                    looks++
                    if (kind == Kind.ONCOMING || kind == Kind.WITH_YOU) { wrong++; which[kind] = (which[kind] ?: 0) + 1 }
                }
                t += 400L
            }
        }
        assertTrue("$wrong of $looks $which", wrong <= looks / 200)
    }

    @Test
    fun aStandingSourceStillAhead_isAlmostNeverGivenAPlace_andAGivenPlaceIsNear() {
        // Many drives past sources at many places, looked at after every reading, with scatter of 5 m.
        var early = 0
        var looksAhead = 0
        var far = 0
        var places = 0
        for (k in 0 until 60) {
            val fix = TimedFix()
            val along = 150.0 + 7.0 * k
            val across = (k % 9) * 9.0 - 36.0
            val rnd = Random(500L + k)
            var t = 0L
            while (t <= 40_000L) {
                val x = 15.0 * t / 1000.0
                val d = hypot(along - x, across)
                if (d <= 130.0) {
                    fix.add(TimedFix.Range(t0 + t, x, 0.0, d + extra + rnd.nextGaussian() * 5.0, 15.0))
                    val r = fix.result(t0 + t)!!
                    if (along - x > 25.0) {
                        looksAhead++
                        if (r.place != null) early++
                    }
                    r.place?.let { places++; if (abs(it.east - along) > 20.0) far++ }
                }
                t += 400L
            }
        }
        assertTrue("a place while still ahead: $early of $looksAhead", early <= looksAhead / 100)
        assertTrue("places given: $places", places >= 300)
        assertTrue("more than 20 m out along the road: $far of $places", far <= places / 20)
    }

    @Test
    fun brakingHardTowardsAStandingSource_isNotCalledOncoming() {
        // From 25 m/s down to 3 m/s in five seconds, straight at a source that stands 200 m up the road.
        var wrong = 0
        for (seed in 1L..30L) {
            val fix = TimedFix()
            val rnd = Random(seed)
            var x = 0.0
            var t = 0L
            while (t <= 6_000L) {
                val v = (25.0 - 4.4 * t / 1000.0).coerceAtLeast(3.0)
                fix.add(TimedFix.Range(t0 + t, x, 0.0, 200.0 - x + extra + rnd.nextGaussian() * 2.5, v))
                if (fix.result(t0 + t)!!.kind == Kind.ONCOMING) wrong++
                x += v * 0.4
                t += 400L
            }
        }
        assertEquals(0, wrong)
    }

    @Test
    fun aSourceFarToTheSide_isNotCalledWithYou() {
        val fix = TimedFix()
        // 75 m off the road: its distance changes little while the car drives by, and it still stands.
        drive(fix, straight(), { doubleArrayOf(120.0, 75.0) }, seconds = 16.0, reach = 110.0)
        val kind = fix.result(t0 + 16_000L)!!.kind
        assertTrue("$kind", kind == Kind.STANDING || kind == Kind.UNSURE)
    }

    @Test
    fun aSourceThatCrossesFast_isNotGivenAStandingPlace() {
        val fix = TimedFix()
        // Crosses the road ahead of the car, left to right, at 25 m/s: the gap closes faster than the car drives.
        drive(fix, straight(8.0), { s -> doubleArrayOf(90.0, 150.0 - 25.0 * s) }, seconds = 9.0, speed = 8.0)
        val r = fix.result(t0 + 9_000L)!!
        assertEquals(Kind.ONCOMING, r.kind)
        assertNull(r.place)
    }

    @Test
    fun twoReadings_areTooFew() {
        val fix = TimedFix()
        fix.add(TimedFix.Range(t0, 0.0, 0.0, 3_080.0, 15.0))
        fix.add(TimedFix.Range(t0 + 600L, 9.0, 0.0, 3_071.5, 15.0))
        val r = fix.result(t0 + 700L)!!
        assertEquals(Kind.TOO_FEW, r.kind)
        assertEquals(2, r.n)
        assertEquals(t0 + 600L, r.latestAtMs)
        assertTrue(r.distanceM.isNaN())
        assertNull(r.closingMps)
    }

    @Test
    fun oldReadingsAreDropped_andNonsenseIsRefused() {
        val fix = TimedFix()
        fix.add(TimedFix.Range(t0, 0.0, 0.0, 3_080.0, 15.0))
        fix.add(TimedFix.Range(t0 + 100L, 0.0, 0.0, -80.0, 15.0))
        fix.add(TimedFix.Range(t0 + 200L, 0.0, 0.0, 9_000.0, 15.0))
        fix.add(TimedFix.Range(t0 + 300L, Double.NaN, 0.0, 3_050.0, 15.0))
        assertEquals(1, fix.result(t0 + 400L)!!.n)
        assertNotNull(fix.result(t0 + 24_000L))
        assertNull(fix.result(t0 + 26_000L))
    }

    @Test
    fun aStandstill_givesNoPlace() {
        val fix = TimedFix()
        for (i in 0 until 12) fix.add(TimedFix.Range(t0 + i * 500L, 0.0, 0.0, 3_042.0 + (i % 3 - 1), 0.0))
        val r = fix.result(t0 + 6_000L)!!
        // One circle, however often it is measured, is one circle.
        assertNull(r.place)
        assertTrue(r.distanceM.isNaN())
        assertEquals(Kind.UNSURE, r.kind)
    }
}
