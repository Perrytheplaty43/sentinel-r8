package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.log10

class SideGuessTest {

    /** Made-up ground: metres east and north of a made-up point. */
    private fun at(e: Double, n: Double): DoubleArray {
        val a = SourcePlacer.moved(40.0, -100.0, 90.0, e)
        return SourcePlacer.moved(a[0], a[1], 0.0, n)
    }

    /**
     * The car drives east to a corner at the made-up point and then north if [turns], straight
     * on if not, with a hearing every 15 m. The source stands [se] east and [sn] north of the
     * corner, and its level falls by 25 dB for each tenfold of distance.
     */
    private fun pass(se: Double, sn: Double, turns: Boolean): List<SideGuess.Look> {
        val out = ArrayList<SideGuess.Look>()
        fun hear(e: Double, n: Double, heading: Double) {
            val d = hypot(e - se, n - sn).coerceAtLeast(5.0)
            val p = at(e, n)
            out += SideGuess.Look(p[0], p[1], heading, (-35.0 - 25.0 * log10(d)).toInt())
        }
        var e = -150.0
        while (e <= 0.0) { hear(e, 0.0, 90.0); e += 15.0 }
        var k = 15.0
        while (k <= 150.0) { if (turns) hear(0.0, k, 0.0) else hear(k, 0.0, 90.0); k += 15.0 }
        return out
    }

    @Test
    fun aBendInThePathGivesTheSide() {
        // South of the road the car drives east on: on its right.
        val right = SideGuess.of(pass(-45.0, -25.0, turns = true))
        assertNotNull(right)
        assertEquals(1, right!!.side)
        assertTrue("share ${right.share}", right.share >= 0.75)
        assertTrue("about 25 m off the path: ${right.offRoadM}", right.offRoadM in 12.0..40.0)
        // The mirror image, north of the road: on its left.
        val left = SideGuess.of(pass(-45.0, 25.0, turns = true))
        assertNotNull(left)
        assertEquals(-1, left!!.side)
        assertTrue("share ${left.share}", left.share >= 0.75)
    }

    @Test
    fun aStraightPassCannotTellTheSides() {
        val g = SideGuess.of(pass(-45.0, -25.0, turns = false))
        assertNotNull(g)
        assertTrue("neither side has most of the places that fit: ${g!!.share}", g.share < 0.75)
        assertTrue("but the distance off the road is still there: ${g.offRoadM}", g.offRoadM in 12.0..40.0)
    }

    @Test
    fun tooLittleToGoOnGivesNoGuess() {
        assertNull("four hearings", SideGuess.of(pass(-45.0, -25.0, turns = true).take(4)))
        assertNull("a level that hardly changes", SideGuess.of(pass(-45.0, -25.0, turns = true).map { SideGuess.Look(it.lat, it.lon, it.headingDeg, -70) }))
        assertNull("no direction of travel", SideGuess.of(pass(-45.0, -25.0, turns = true).map { SideGuess.Look(it.lat, it.lon, null, it.rssi) }))
    }
}
