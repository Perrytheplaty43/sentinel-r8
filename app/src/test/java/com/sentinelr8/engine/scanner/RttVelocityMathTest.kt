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
    fun rejectsPhysicallyImplausibleVelocity() {
        val pts = listOf(RttRangePoint(400.0, 0L), RttRangePoint(10.0, 2_000L))
        assertNull(RttVelocityMath.closingVelocity(pts, isTrue80211mc = true, wallNowMs = 0L))
    }
}
