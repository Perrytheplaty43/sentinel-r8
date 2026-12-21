package com.sentinelr8.engine.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RttVelocityMathTest {

    @Test
    fun leastSquaresClosingVelocityCancelsConstantBias() {
        // Closing at 20 m/s with a constant +7 m one-sided turnaround bias.
        val pts = (0..4).map { i -> RttRangePoint(200.0 + 7.0 - 20.0 * (i * 2.0), 10_000L + i * 2_000L) }
        val v = RttVelocityMath.closingVelocity(pts, isTrue80211mc = true, wallNowMs = 99L)
        assertNotNull(v)
        assertEquals(20.0, v!!.closingVelocityMps, 1e-6)
        assertEquals(99L, v.timestampMs)
    }

    @Test
    fun regressionSuppressesRangeJitterComparedToTwoPointDifference() {
        // Pacing target (true v = 0) with +/-3 m non-mc jitter. The old two-point difference over 2 s
        // reports up to 3 m/s; the 5-point fit must stay under the 2.5 m/s direction threshold.
        val jitter = doubleArrayOf(3.0, -3.0, 3.0, -3.0, 3.0)
        val pts = jitter.mapIndexed { i, j -> RttRangePoint(50.0 + j, 1_000L + i * 2_000L) }
        val v = RttVelocityMath.closingVelocity(pts, isTrue80211mc = false, wallNowMs = 1L)!!
        assertTrue("v=${v.closingVelocityMps}", abs(v.closingVelocityMps) < 1.0)
    }

    @Test
    fun nonMcNeedsThreePointsAndAllNeedMinimumSpan() {
        val two = listOf(RttRangePoint(50.0, 0L), RttRangePoint(40.0, 2_000L))
        assertNull(RttVelocityMath.closingVelocity(two, isTrue80211mc = false, wallNowMs = 0L))
        assertNotNull(RttVelocityMath.closingVelocity(two, isTrue80211mc = true, wallNowMs = 0L))
        val tooClose = listOf(RttRangePoint(50.0, 0L), RttRangePoint(49.0, 500L))
        assertNull(RttVelocityMath.closingVelocity(tooClose, isTrue80211mc = true, wallNowMs = 0L))
    }

    @Test
    fun outOfOrderPointsGiveTheSameVelocityAsOrderedOnes() {
        // Receding at 5 m/s; the newest point arrives first in the list (arrival-time stamped).
        val ordered = (0..3).map { i -> RttRangePoint(40.0 + 5.0 * (i * 2.0), 1_000L + i * 2_000L) }
        val shuffled = listOf(ordered[3], ordered[0], ordered[2], ordered[1])
        val a = RttVelocityMath.closingVelocity(ordered, isTrue80211mc = false, wallNowMs = 5L)!!
        val b = RttVelocityMath.closingVelocity(shuffled, isTrue80211mc = false, wallNowMs = 5L)!!
        assertEquals(-5.0, a.closingVelocityMps, 1e-9)
        assertEquals(a.closingVelocityMps, b.closingVelocityMps, 1e-9)
        assertEquals(70.0, b.rawDistanceMeters, 1e-9)
    }

    @Test
    fun pointsOutsideTheWindowAreIgnored() {
        // A range from 30 s ago must not anchor the slope.
        val pts = listOf(RttRangePoint(500.0, 0L), RttRangePoint(50.0, 30_000L), RttRangePoint(48.0, 32_000L))
        val v = RttVelocityMath.closingVelocity(pts, isTrue80211mc = true, wallNowMs = 0L)!!
        assertEquals(1.0, v.closingVelocityMps, 1e-9)
    }

    @Test
    fun rejectsPhysicallyImplausibleVelocity() {
        val pts = listOf(RttRangePoint(400.0, 0L), RttRangePoint(10.0, 2_000L))
        assertNull(RttVelocityMath.closingVelocity(pts, isTrue80211mc = true, wallNowMs = 0L))
    }
}
