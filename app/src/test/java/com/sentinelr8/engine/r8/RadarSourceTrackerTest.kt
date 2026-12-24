package com.sentinelr8.engine.r8

import com.sentinelr8.engine.r8.RadarSourceTracker.Motion
import com.sentinelr8.engine.r8.RadarSourceTracker.Reading
import com.sentinelr8.engine.r8.RadarSourceTracker.Side
import com.sentinelr8.engine.r8.RadarSourceTracker.Trend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class RadarSourceTrackerTest {

    /** Drives at [mps], feeding speed once a second and one reading every half second. */
    private class Drive(val tracker: RadarSourceTracker = RadarSourceTracker()) {
        var nowMs = 1_000_000L
        var last: RadarSourceTracker.Source? = null

        fun run(
            seconds: Int,
            mps: Double,
            band: String = "KA",
            ghz: (Int) -> Double = { 33.800 },
            level: (Int) -> Int = { 50 },
            side: (Int) -> Side = { Side.FRONT },
            heard: Boolean = true
        ) {
            for (half in 0 until seconds * 2) {
                if (half % 2 == 0) tracker.onSpeed(nowMs, mps)
                if (heard) last = tracker.onReading(Reading(nowMs, band, ghz(half), level(half), side(half)))
                nowMs += 500
            }
        }
    }

    @Test
    fun aSlowlyDriftingFrequencyAcrossDropoutsIsOneSource() {
        val d = Drive()
        d.run(20, 28.0, ghz = { 33.830 })
        val first = d.last!!.id
        d.run(60, 28.0, heard = false)
        d.run(20, 28.0, ghz = { 33.829 })
        d.run(90, 28.0, heard = false)
        d.run(20, 28.0, ghz = { 33.827 })
        assertEquals(first, d.last!!.id)
        assertEquals(3, d.last!!.pieces)
        assertEquals(1, d.tracker.sources(d.nowMs).size)
    }

    @Test
    fun anotherBandAFarFrequencyOrALongSilenceIsANewSource() {
        val d = Drive()
        d.run(10, 20.0, ghz = { 33.800 })
        val a = d.last!!.id
        d.run(5, 20.0, band = "K", ghz = { 24.150 })
        assertNotEquals(a, d.last!!.id)
        d.run(5, 20.0, ghz = { 34.700 })
        assertNotEquals(a, d.last!!.id)
        d.run(130, 20.0, heard = false)
        d.run(5, 20.0, ghz = { 33.800 })
        assertNotEquals("a source silent for over two minutes is forgotten", a, d.last!!.id)
    }

    @Test
    fun twoSourcesOnTheSameBandAtOnceStaySeparate() {
        val t = RadarSourceTracker()
        var ms = 0L
        val ids = HashSet<Int>()
        repeat(40) {
            t.onSpeed(ms, 20.0)
            ids += t.onReading(Reading(ms, "K", 24.107, 70, Side.FRONT)).id
            ids += t.onReading(Reading(ms, "K", 24.127, 60, Side.REAR)).id
            ms += 500
        }
        assertEquals(2, ids.size)
        assertEquals(2, t.sources(ms).size)
    }

    @Test
    fun aRoadsideSourceIsAheadThenPassed() {
        val d = Drive()
        d.run(25, 27.0, level = { 40 + it * 2 })
        assertEquals(Motion.AHEAD, d.last!!.motion)
        assertEquals(Trend.RISING, d.last!!.trend)
        d.run(2, 27.0, level = { 150 }, side = { Side.SIDE })
        assertEquals(Motion.ALONGSIDE, d.last!!.motion)
        d.run(5, 27.0, level = { 140 - it * 8 }, side = { Side.REAR })
        assertEquals(Motion.PASSED, d.last!!.motion)
        assertEquals(Trend.FALLING, d.last!!.trend)
    }

    @Test
    fun aSourceThatStaysInFrontForKilometresIsTravellingAhead() {
        val d = Drive()
        d.run(90, 28.0)                                   // about 2.5 km: a long roadside approach can last this far
        assertEquals(Motion.AHEAD, d.last!!.motion)
        d.run(30, 28.0)                                   // about 3.4 km
        assertEquals(Motion.TRAVELLING_AHEAD, d.last!!.motion)
        assertTrue(d.last!!.frontM > 3_000.0)
    }

    @Test
    fun aDropoutWithTheSourceInFrontOnBothSidesStillCountsAsRoadInFront() {
        val d = Drive()
        d.run(10, 30.0)
        d.run(100, 30.0, heard = false)                   // 3 km unheard, inside the two-minute limit
        d.run(5, 30.0)
        assertEquals(Motion.TRAVELLING_AHEAD, d.last!!.motion)
    }

    @Test
    fun standingStillAddsNoRoadAndNoSpeedMeansNoCall() {
        val d = Drive()
        d.run(600, 0.0)
        assertEquals(Motion.AHEAD, d.last!!.motion)
        assertEquals(0.0, d.last!!.frontM, 0.001)
        val t = RadarSourceTracker()
        var s: RadarSourceTracker.Source? = null
        for (i in 0 until 2_000) s = t.onReading(Reading(i * 500L, "KA", 33.800, 50, Side.FRONT))
        assertEquals("without speed nothing is ever called travelling", Motion.AHEAD, s!!.motion)
    }

    @Test
    fun aSourceHeardOnlyFromBehindForKilometresIsFollowing() {
        val d = Drive()
        d.run(40, 25.0, band = "K", ghz = { 24.159 }, side = { Side.REAR })
        assertEquals(Motion.BEHIND, d.last!!.motion)
        d.run(100, 25.0, band = "K", ghz = { 24.159 }, side = { Side.REAR })
        assertEquals(Motion.FOLLOWING, d.last!!.motion)
    }

    @Test
    fun aPassedSourceIsNeverCalledTravelling() {
        val d = Drive()
        d.run(20, 27.0, level = { 40 + it * 3 })
        d.run(3, 27.0, side = { Side.REAR })
        d.run(200, 27.0, side = { Side.REAR }, level = { 30 })
        assertEquals(Motion.PASSED, d.last!!.motion)
    }

    /**
     * Replay of the owner's recorded drives. The recording is private and is not in the repository:
     * set SENTINEL_RADAR_REPLAY to its path to run this. Rows are `S,timeMs,speedMps` and
     * `R,timeMs,band,frequencyGhz,level,side`, in time order; a row `D` starts a new day.
     */
    @Test
    fun replayOfRecordedDrives() {
        val path = System.getenv("SENTINEL_RADAR_REPLAY")
        assumeTrue("no private recording configured", !path.isNullOrBlank() && File(path!!).isFile)
        var tracker = RadarSourceTracker()
        class Seen(var first: Long, var last: Long, var pieces: Int, var frontM: Double, var road: Double, var band: String,
                   var passed: Boolean = false, var certainAtM: Double? = null, var certainAfterS: Long? = null,
                   var peak: Int = 0, var following: Boolean = false)
        val all = ArrayList<Seen>()
        var live = HashMap<Int, Seen>()
        File(path).forEachLine { line ->
            val f = line.split(',')
            when (f[0]) {
                "D" -> { tracker = RadarSourceTracker(); live = HashMap() }
                "S" -> tracker.onSpeed(f[1].toLong(), f[2].toDouble())
                "R" -> {
                    val side = when (f[5]) { "F" -> Side.FRONT; "S" -> Side.SIDE; "R" -> Side.REAR; else -> Side.UNKNOWN }
                    val s = tracker.onReading(Reading(f[1].toLong(), f[2], f[3].toDouble(), f[4].toInt(), side))
                    val seen = live.getOrPut(s.id) { Seen(s.firstHeardMs, s.lastHeardMs, 1, 0.0, 0.0, s.band).also { all += it } }
                    seen.last = s.lastHeardMs; seen.pieces = s.pieces; seen.road = s.roadM; seen.peak = s.peakLevel
                    if (s.motion != Motion.PASSED) seen.frontM = maxOf(seen.frontM, s.frontM)
                    if (s.motion == Motion.TRAVELLING_AHEAD && seen.certainAtM == null) {
                        seen.certainAtM = s.frontM; seen.certainAfterS = (s.lastHeardMs - s.firstHeardMs) / 1000
                    }
                    if (s.motion == Motion.FOLLOWING) seen.following = true
                    if (s.motion == Motion.PASSED) seen.passed = true
                }
            }
        }
        val passed = all.filter { it.passed }
        val certain = all.filter { it.certainAtM != null }
        println("REPLAY sources=${all.size} joinedFromPieces=${all.sumOf { it.pieces }} passed=${passed.size}")
        println("REPLAY calledTravelling=${certain.size} ofWhichLaterPassed=${passed.count { it.certainAtM != null }} following=${all.count { it.following }}")
        println("REPLAY longestFrontRoadOfAPassedSourceM=${passed.maxOfOrNull { it.frontM }?.toInt()}")
        for (s in all.filter { it.frontM >= 1_000.0 || it.certainAtM != null || it.following }) {
            println(
                "REPLAY long band=${s.band} seconds=${(s.last - s.first) / 1000} pieces=${s.pieces} roadM=${s.road.toInt()} " +
                    "frontM=${s.frontM.toInt()} peak=${s.peak} passed=${s.passed} calledAtM=${s.certainAtM?.toInt()} calledAfterS=${s.certainAfterS} following=${s.following}"
            )
        }
        assertEquals("a source that was later passed must never have been called travelling for certain",
            0, passed.count { it.certainAtM != null })
    }
}
