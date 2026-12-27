package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class EndsGuessTest {
    private val a = "00:11:22:33:44:50"
    private val key = SourcePlacer.boxKey(a)

    /** The rear receiver hears the network twice a second at [level] from [fromMs] to [toMs]. */
    private fun EndsGuess.rear(address: String, level: Int, fromMs: Long, toMs: Long) {
        var t = fromMs
        while (t <= toMs) { onRouter(address, level, t); t += 500L }
    }

    @Test
    fun aSourceThePhoneHearsAsWellAsTheRearReceiverIsAheadAndOneItHearsFarWorseIsBehind() {
        val ends = EndsGuess()
        ends.rear(a, -70, 0L, 10_000L)
        val c = ends.onPhone(a, -70, 5_000L)!!
        assertEquals(0.0, c.diffDb, 0.01)
        assertEquals(key, c.key)
        assertEquals("the readings within three quarters of a second: 4.5, 5.0 and 5.5 s", 3, c.routerReadings)
        assertTrue("level with the rear receiver: ahead", ends.guess(key, 6_000L)!!.ahead)

        val other = EndsGuess()
        other.rear(a, -70, 0L, 10_000L)
        assertEquals(-8.0, other.onPhone(a, -78, 5_000L)!!.diffDb, 0.01)
        assertFalse("8 dB under the rear receiver: behind", other.guess(key, 6_000L)!!.ahead)
    }

    @Test
    fun withoutAReadingOfTheRearReceiverInThatMomentThereIsNoGuess() {
        val ends = EndsGuess()
        assertNull("never heard by the rear receiver", ends.onPhone(a, -70, 5_000L))
        ends.rear(a, -70, 0L, 2_000L)
        assertNull("heard, but three seconds before the phone's hearing", ends.onPhone(a, -70, 5_000L))
        assertNull(ends.guess(key, 6_000L))
        assertNull("an address that is none", ends.onPhone("nonsense", -70, 1_000L))
    }

    @Test
    fun aHearingOfThePhoneThatArrivesFourSecondsLateStillFindsTheReadingsOfItsMoment() {
        val ends = EndsGuess()
        // The rear receiver's readings rise as the car closes in; the phone's hearing of 3.0 s arrives when they have reached 7.0 s.
        var t = 0L
        while (t <= 7_000L) { ends.onRouter(a, -80 + (t / 500L).toInt(), t); t += 500L }
        val c = ends.onPhone(a, -76, 3_000L)!!
        assertEquals("the level of 2.5 to 3.5 s, not the newest", -74.0, c.routerDb, 0.01)
        assertEquals(-2.0, c.diffDb, 0.01)
    }

    @Test
    fun theGuessRestsOnTheNewestHearingAndItsNeighbourAndGoesWhenTheyAreOld() {
        val ends = EndsGuess()
        ends.rear(a, -70, 0L, 10_000L)
        ends.onPhone(a, -72, 4_000L)      // -2: ahead
        ends.onPhone(a, -80, 8_000L)      // -10: behind
        val g = ends.guess(key, 9_000L)!!
        assertEquals("two hearings four seconds apart count together", 2, g.hearings)
        assertEquals(-6.0, g.diffDb, 0.01)
        assertFalse("on average 6 dB under: behind", g.ahead)
        assertEquals(8_000L, g.lastAtMs)

        // The car has passed the source meanwhile; the phone hears it again eight seconds later, 1 dB under.
        ends.rear(a, -70, 10_500L, 20_000L)
        ends.onPhone(a, -71, 16_000L)
        val after = ends.guess(key, 17_000L)!!
        assertEquals("the hearings of eight and twelve seconds before were made from another place and no longer count", 1, after.hearings)
        assertTrue(after.ahead)
        assertEquals("shown for twenty seconds, with its age", 16_000L, ends.guess(key, 35_000L)!!.lastAtMs)
        assertNull("nothing newer than 20 s", ends.guess(key, 37_000L))
    }

    @Test
    fun twoNetworksOfOneBoxAreEachSetBesideTheirOwnReadingsAndCountForTheSameBox() {
        val ends = EndsGuess()
        val second = "02:11:22:33:44:51"       // the same box on its other band
        assertEquals(key, SourcePlacer.boxKey(second))
        ends.rear(a, -60, 0L, 10_000L)
        ends.rear(second, -75, 0L, 10_000L)
        assertEquals(-1.0, ends.onPhone(a, -61, 5_000L)!!.diffDb, 0.01)
        assertEquals("against its own network's level, not the other's", -1.0, ends.onPhone(second, -76, 5_200L)!!.diffDb, 0.01)
        assertEquals(2, ends.guess(key, 6_000L)!!.hearings)
    }

    @Test
    fun theCheckSaysNothingUntilThirtyOfEachKindAreJudgedAndThenSetsTheCutHalfWayBetweenThem() {
        val ends = EndsGuess()
        ends.rear(a, -70, 0L, 10_000L)
        ends.onPhone(a, -71, 5_000L)      // 1 dB under the rear receiver
        repeat(29) { ends.onJudged(2.0, ahead = true) }
        repeat(35) { ends.onJudged(-2.0, ahead = false) }
        var c = ends.check()
        assertEquals(EndsGuess.Standing.UNCHECKED, c.standing)
        assertEquals(29, c.ahead)
        assertEquals(35, c.behind)
        assertEquals("until it is checked here, the cut measured in the first car", -3.5, c.cutDb, 0.001)
        assertTrue("1 dB under is above that cut: ahead", ends.guess(key, 6_000L)!!.ahead)

        ends.onJudged(2.0, ahead = true)
        c = ends.check()
        assertEquals(EndsGuess.Standing.WORKS, c.standing)
        assertEquals(4.0, c.gapDb, 0.001)
        assertEquals("half way between +2 and -2", 0.0, c.cutDb, 0.001)
        assertFalse("1 dB under is below the cut measured in this car: behind", ends.guess(key, 6_000L)!!.ahead)
    }

    @Test
    fun whenAheadAndBehindReadAlikeNoGuessIsGivenUntilNewHearingsSayOtherwise() {
        val ends = EndsGuess()
        ends.rear(a, -70, 0L, 10_000L)
        ends.onPhone(a, -71, 5_000L)
        repeat(50) { ends.onJudged(-3.0, ahead = true); ends.onJudged(-3.5, ahead = false) }
        assertEquals(EndsGuess.Standing.ALIKE, ends.check().standing)
        assertNull("half a dB apart is no difference: no guess", ends.guess(key, 6_000L))
        // 2.5 dB apart is still too little to be of use.
        val weak = EndsGuess()
        repeat(50) { weak.onJudged(-1.0, ahead = true); weak.onJudged(-3.5, ahead = false) }
        assertEquals(EndsGuess.Standing.ALIKE, weak.check().standing)

        // A long stop forgets the readings, not what was learnt about the car.
        ends.clear()
        assertEquals(EndsGuess.Standing.ALIKE, ends.check().standing)

        // The rear receiver is moved to the very back: the new hearings push the old ones out.
        repeat(150) { ends.onJudged(-0.5, ahead = true); ends.onJudged(-5.0, ahead = false) }
        val c = ends.check()
        assertEquals(EndsGuess.Standing.WORKS, c.standing)
        assertEquals(150, c.ahead)
        assertEquals(-2.75, c.cutDb, 0.001)
        ends.rear(a, -70, 20_000L, 30_000L)
        ends.onPhone(a, -71, 25_000L)
        assertNotNull(ends.guess(key, 26_000L))

        ends.clearCheck()
        assertEquals(EndsGuess.Standing.UNCHECKED, ends.check().standing)
        assertEquals(0, ends.check().ahead)
    }

    @Test
    fun thousandsOfNetworksDoNoHarm() {
        val ends = EndsGuess(EndsGuess.Config(maxAddresses = 500))
        fun address(i: Int) = String.format("00:11:%02X:%02X:%02X:00", i / 65536, i / 256 % 256, i % 256)
        for (i in 0 until 20_000) {
            ends.onRouter(address(i), -90 + i % 40, i * 10L)
            if (i % 7 == 0) ends.onPhone(address(i), -80, i * 10L)
        }
        // The newest is still there and still gives a guess.
        ends.onRouter(a, -60, 200_000L)
        assertNotNull(ends.onPhone(a, -62, 200_100L))
        assertNotNull(ends.guess(key, 200_500L))
    }

    /**
     * The afternoon drive of 25 December 2026 through this class, to check it against the figures of idea 64, which
     * were made with a script. Needs the private file named by SENTINEL_ENDS_REPLAY: lines "R,ms,address,level" for the
     * rear receiver and "P,ms,address,level,truth" for the phone (truth +1 ahead, -1 behind, 0 not judged), in the
     * order they would arrive. Writes what it finds beside that file.
     */
    @Test
    fun replayOfTheDriveWithAReceiverAtEachEnd() {
        val path = System.getenv("SENTINEL_ENDS_REPLAY")
        assumeTrue("no private recording configured", !path.isNullOrBlank() && File(path!!).isFile)
        val ends = EndsGuess()
        val ahead = ArrayList<Double>()
        val behind = ArrayList<Double>()
        var unmatched = 0
        File(path!!).forEachLine { line ->
            val p = line.split(',')
            when (p[0]) {
                "R" -> ends.onRouter(p[2], p[3].toInt(), p[1].toLong())
                "P" -> {
                    val truth = p[4].toInt()
                    val c = ends.onPhone(p[2], p[3].toInt(), p[1].toLong())
                    if (truth != 0) { if (c == null) unmatched++ else if (truth > 0) ahead += c.diffDb else behind += c.diffDb }
                }
            }
        }
        val cut = EndsGuess.Config().cutDb
        val rightAhead = ahead.count { it > cut }
        val rightBehind = behind.count { it <= cut }
        fun middle(v: List<Double>) = v.sorted().let { if (it.isEmpty()) Double.NaN else if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }
        File("$path.out.txt").writeText(
            "ahead ${ahead.size} behind ${behind.size} unmatched $unmatched\n" +
                "middle ahead ${"%.2f".format(java.util.Locale.US, middle(ahead))} middle behind ${"%.2f".format(java.util.Locale.US, middle(behind))}\n" +
                "right ahead $rightAhead right behind $rightBehind\n"
        )
        assertTrue(ahead.size + behind.size > 0)
    }
}
