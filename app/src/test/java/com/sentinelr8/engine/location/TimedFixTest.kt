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

    /**
     * The car drives [path] (metres east and north at each tenth of a second), and every [everyMs] it is given a
     * timed distance to a source at [source] (which may move with time), with a fixed extra length and some noise.
     */
    private fun drive(
        fix: TimedFix, path: (Double) -> DoubleArray, source: (Double) -> DoubleArray, seconds: Double,
        everyMs: Long = 600L, bias: Double = 0.0, noise: Double = 2.0, speed: Double = 15.0, reach: Double = 160.0, seed: Long = 7L
    ) {
        val rnd = Random(seed)
        var t = 0L
        while (t <= seconds * 1000) {
            val s = t / 1000.0
            val car = path(s)
            val src = source(s)
            val d = hypot(src[0] - car[0], src[1] - car[1])
            if (d <= reach) fix.add(TimedFix.Range(t0 + t, car[0], car[1], d + bias + rnd.nextGaussian() * noise, 2.0, speed))
            t += everyMs
        }
    }

    private fun straight(speed: Double = 15.0): (Double) -> DoubleArray = { s -> doubleArrayOf(speed * s, 0.0) }

    @Test
    fun aStandingSourceOffTheRoad_getsAPlaceAndItsDistanceOffTheRoad() {
        val fix = TimedFix()
        drive(fix, straight(), { doubleArrayOf(150.0, -30.0) }, seconds = 16.0, bias = 12.0)
        val r = fix.result(t0 + 16_000L)!!
        assertEquals(Kind.STANDING, r.kind)
        val p = r.place!!
        assertTrue("along ${p.east}", abs(p.east - 150.0) <= 8.0)
        assertTrue("across ${p.north}", abs(abs(p.north) - 30.0) <= 10.0)
        assertTrue("the router's own extra length ${p.biasM}", abs(p.biasM - 12.0) <= 10.0)
        // A straight road cannot say which side.
        assertFalse(p.sideKnown)
        assertEquals(p.north, -p.otherNorth, 0.01)
    }

    @Test
    fun onTheApproachOnly_thePlaceAlongTheRoadIsStillClose() {
        val fix = TimedFix()
        // Stops giving distances 40 m short of the source: only the approach is known.
        drive(fix, straight(), { doubleArrayOf(200.0, 12.0) }, seconds = 10.5, noise = 1.5)
        val r = fix.result(t0 + 10_500L)!!
        assertEquals(Kind.STANDING, r.kind)
        assertTrue("along ${r.place!!.east}", abs(r.place!!.east - 200.0) <= 25.0)
    }

    @Test
    fun whereThePathBends_theSideIsKnown() {
        val fix = TimedFix()
        // East for 8 s, then north: an L. The source lies inside the corner, to the left of the first leg.
        val path: (Double) -> DoubleArray = { s -> if (s <= 8.0) doubleArrayOf(15.0 * s, 0.0) else doubleArrayOf(120.0, 15.0 * (s - 8.0)) }
        drive(fix, path, { doubleArrayOf(80.0, 45.0) }, seconds = 14.0)
        val r = fix.result(t0 + 14_000L)!!
        assertEquals(Kind.STANDING, r.kind)
        val p = r.place!!
        assertTrue(p.sideKnown)
        assertTrue("east ${p.east} north ${p.north}", abs(p.east - 80.0) <= 12.0 && abs(p.north - 45.0) <= 12.0)
    }

    @Test
    fun aSourceComingTheOtherWay_isCalledOncoming() {
        val fix = TimedFix()
        // It drives towards the car at 15 m/s on the same road: the distance shrinks at 30.
        drive(fix, straight(), { s -> doubleArrayOf(300.0 - 15.0 * s, 4.0) }, seconds = 8.0, everyMs = 500L)
        val r = fix.result(t0 + 8_000L)!!
        assertEquals(Kind.ONCOMING, r.kind)
        assertTrue("closing ${r.closingMps}", abs(r.closingMps!! - 30.0) <= 6.0)
        assertNull(r.place)
    }

    @Test
    fun aSourceDrivingAlong_isCalledWithYou() {
        val fix = TimedFix()
        drive(fix, straight(), { s -> doubleArrayOf(15.0 * s + 25.0, 3.0) }, seconds = 10.0)
        assertEquals(Kind.WITH_YOU, fix.result(t0 + 10_000L)!!.kind)
    }

    @Test
    fun aStandingSource_isNeverCalledOncomingOrWithYou() {
        // Many sources at many places and noises, looked at after every new distance.
        var wrong = 0
        var looks = 0
        for (k in 0 until 40) {
            val fix = TimedFix()
            val along = 60.0 + 9.0 * k
            val across = (k % 7) * 14.0 - 40.0
            val rnd = Random(100L + k)
            var t = 0L
            while (t <= 30_000L) {
                val x = 15.0 * t / 1000.0
                val d = hypot(along - x, across)
                if (d <= 160.0) {
                    fix.add(TimedFix.Range(t0 + t, x, 0.0, d + 8.0 + rnd.nextGaussian() * 3.0, 3.0, 15.0))
                    val kind = fix.result(t0 + t)!!.kind
                    looks++
                    if (kind == Kind.ONCOMING || kind == Kind.WITH_YOU || kind == Kind.MOVING) wrong++
                }
                t += 500L
            }
        }
        assertTrue("$wrong of $looks", wrong <= looks / 100)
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
                fix.add(TimedFix.Range(t0 + t, x, 0.0, 200.0 - x + rnd.nextGaussian() * 2.5, 2.5, v))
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
        drive(fix, straight(), { doubleArrayOf(60.0, 75.0) }, seconds = 8.0, reach = 110.0)
        val kind = fix.result(t0 + 8_000L)!!.kind
        assertTrue("$kind", kind == Kind.STANDING || kind == Kind.UNSURE)
    }

    @Test
    fun aSourceThatMovesAnyOldWay_fitsNoStandingPlace() {
        val fix = TimedFix()
        // Crosses the road ahead of the car, left to right, at 12 m/s.
        drive(fix, straight(8.0), { s -> doubleArrayOf(90.0, 70.0 - 12.0 * s) }, seconds = 11.0, everyMs = 500L, speed = 8.0)
        val kind = fix.result(t0 + 11_000L)!!.kind
        assertTrue("$kind", kind != Kind.STANDING)
    }

    @Test
    fun twoDistances_areTooFew_butTheNewestIsThere() {
        val fix = TimedFix()
        fix.add(TimedFix.Range(t0, 0.0, 0.0, 80.0, 2.0, 15.0))
        fix.add(TimedFix.Range(t0 + 600L, 9.0, 0.0, 71.5, 2.0, 15.0))
        val r = fix.result(t0 + 700L)!!
        assertEquals(Kind.TOO_FEW, r.kind)
        assertEquals(71.5, r.latestM, 0.001)
        assertEquals(2, r.n)
        assertNull(r.closingMps)
    }

    @Test
    fun oldDistancesAreDropped_andNonsenseIsRefused() {
        val fix = TimedFix()
        fix.add(TimedFix.Range(t0, 0.0, 0.0, 80.0, 2.0, 15.0))
        fix.add(TimedFix.Range(t0 + 100L, 0.0, 0.0, -80.0, 2.0, 15.0))
        fix.add(TimedFix.Range(t0 + 200L, 0.0, 0.0, 9_000.0, 2.0, 15.0))
        fix.add(TimedFix.Range(t0 + 300L, Double.NaN, 0.0, 50.0, 2.0, 15.0))
        assertEquals(1, fix.result(t0 + 400L)!!.n)
        assertNotNull(fix.result(t0 + 24_000L))
        assertNull(fix.result(t0 + 26_000L))
    }

    @Test
    fun aStandstill_givesNoPlace() {
        val fix = TimedFix()
        for (i in 0 until 12) fix.add(TimedFix.Range(t0 + i * 500L, 0.0, 0.0, 42.0 + (i % 3 - 1), 2.0, 0.0))
        val r = fix.result(t0 + 6_000L)!!
        // One circle, however often it is measured, is one circle.
        assertNull(r.place)
        assertEquals(42.0, r.latestM, 1.5)
        assertTrue(r.kind == Kind.UNSURE || r.kind == Kind.TOO_FEW)
    }
}
