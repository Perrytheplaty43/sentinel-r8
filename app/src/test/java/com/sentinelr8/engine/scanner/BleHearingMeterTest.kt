package com.sentinelr8.engine.scanner

import com.sentinelr8.engine.scanner.BleHearingMeter.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Random

class BleHearingMeterTest {

    /**
     * Made-up broadcasters. Each repeats at its own pace plus the standard random delay of 0 to
     * 10 ms; the phone catches each broadcast with chance `share` and stamps it with a few
     * milliseconds of scatter.
     */
    private class Sim(val meter: BleHearingMeter = BleHearingMeter(), seed: Long = 7L) {
        class Adv(val address: String, val layout: Int, val intervalMs: Double, val rssi: Int, var nextMs: Double)

        val rnd = Random(seed)
        var nowMs = 1_000_000L
        val advs = ArrayList<Adv>()

        fun add(address: String, intervalMs: Double, rssi: Int = -60, layout: Int = 1): Adv {
            val a = Adv(address, layout, intervalMs, rssi, nowMs + rnd.nextDouble() * intervalMs)
            advs += a
            return a
        }

        fun run(seconds: Int, share: Double, speedMps: Double? = 0.0) {
            val end = nowMs + seconds * 1000L
            val events = ArrayList<LongArray>()
            if (speedMps != null) {
                var t = nowMs
                while (t < end) { events += longArrayOf(t, 0L, 0L); t += 1000L }
            }
            for ((i, a) in advs.withIndex()) {
                if (a.nextMs < nowMs) a.nextMs = nowMs + rnd.nextDouble() * a.intervalMs
                while (a.nextMs < end) {
                    if (rnd.nextDouble() < share) {
                        val t = (a.nextMs + rnd.nextGaussian() * 5.0).toLong().coerceIn(nowMs, end - 1)
                        events += longArrayOf(t, 1L, i.toLong())
                    }
                    a.nextMs += a.intervalMs + rnd.nextDouble() * 10.0
                }
            }
            events.sortWith(compareBy({ it[0] }, { it[1] }))
            for (e in events) {
                if (e[1] == 0L) meter.onSpeed(e[0], speedMps!!)
                else advs[e[2].toInt()].let { meter.onAdvertisement(e[0], it.address, it.layout, it.rssi) }
            }
            nowMs = end
        }

        fun reading() = meter.reading(nowMs)

        fun neighbours() {
            add("n1", 100.0); add("n2", 152.5); add("n3", 318.75, rssi = -70); add("n4", 1000.0); add("n5", 2000.0, rssi = -55)
        }
    }

    @Test
    fun aSteadyPaceIsRecoveredWhenMostBroadcastsAreMissed() {
        val rnd = Random(3)
        val steps = intArrayOf(7, 7, 8, 29, 13, 5, 11, 3)
        val times = LongArray(steps.size + 1)
        var t = 50_000.0
        times[0] = t.toLong()
        for ((i, k) in steps.withIndex()) {
            repeat(k) { t += 2000.0 + rnd.nextDouble() * 10.0 }
            times[i + 1] = (t + rnd.nextGaussian() * 5.0).toLong()
        }
        val p = BleHearingMeter.estimatePeriodMs(times)
        assertNotNull(p)
        assertEquals(2005.0, p!!, 6.0)
    }

    @Test
    fun randomTimesHaveNoPace() {
        val rnd = Random(5)
        val times = LongArray(20)
        var t = 0L
        for (i in times.indices) { t += 200 + rnd.nextInt(9_000); times[i] = t }
        assertNull(BleHearingMeter.estimatePeriodMs(times))
    }

    @Test
    fun goodHearingReadsNearTheTrueShare() {
        val s = Sim()
        s.neighbours()
        s.run(180, share = 0.8)
        val r = s.reading()
        assertEquals(0.8, r.share!!, 0.1)
        assertEquals(Level.GOOD, r.level)
        assertTrue("several references", r.references >= 3)
    }

    @Test
    fun reducedHearingReadsNearTheTrueShare() {
        val s = Sim()
        s.neighbours()
        s.run(300, share = 0.25)
        val r = s.reading()
        assertEquals(0.25, r.share!!, 0.08)
        assertEquals(Level.REDUCED, r.level)
    }

    @Test
    fun aSuddenLossOfHearingShowsWithinTwoMinutes() {
        val s = Sim()
        s.neighbours()
        s.run(180, share = 0.8)
        assertEquals(Level.GOOD, s.reading().level)
        s.run(120, share = 0.03)
        val r = s.reading()
        assertTrue("share ${r.share}", r.share!! < 0.12)
        assertEquals(Level.POOR, r.level)
    }

    @Test
    fun totalSilenceWhileStandingStillIsPoorNotUnknown() {
        val s = Sim()
        s.neighbours()
        s.run(180, share = 0.8)
        s.run(150, share = 0.0)
        val r = s.reading()
        assertEquals(Level.POOR, r.level)
        assertEquals(0.0, r.share!!, 0.02)
    }

    @Test
    fun hearingThatComesBackIsSeenAgain() {
        val s = Sim()
        s.neighbours()
        s.run(120, share = 0.8)
        s.run(180, share = 0.03)
        s.run(120, share = 0.8)
        assertEquals(Level.GOOD, s.reading().level)
    }

    @Test
    fun aDeviceThatLeavesIsNotReadAsDeafness() {
        val s = Sim()
        s.add("stays", 318.75)
        val leaves = s.add("leaves", 152.5)
        s.run(120, share = 0.8)
        s.advs.remove(leaves)
        for (step in 1..12) {
            s.run(10, share = 0.8)
            val r = s.reading()
            assertEquals("after ${step * 10} s", Level.GOOD, r.level)
            assertTrue("share ${r.share} after ${step * 10} s", r.share!! > 0.6)
        }
    }

    @Test
    fun whileMovingTheReadingRestsOnDevicesThatTravelAlong() {
        val s = Sim()
        s.add("cabin", 2000.0, rssi = -50)
        var worst = Level.GOOD
        // Good hearing: a roadside device comes into range every 10 s and is gone 10 s later.
        for (i in 0 until 30) {
            val passer = s.add("road$i", 100.0, rssi = -65)
            s.run(10, share = 0.8, speedMps = 20.0)
            s.advs.remove(passer)
            if (i >= 8 && s.reading().level.ordinal > worst.ordinal) worst = s.reading().level
        }
        assertEquals("never worse than good while hearing was good", Level.GOOD, worst)
        assertEquals(0.8, s.reading().share!!, 0.15)
        // Hearing collapses, as when audio starts streaming to the car.
        for (i in 30 until 60) {
            val passer = s.add("road$i", 100.0, rssi = -65)
            s.run(10, share = 0.03, speedMps = 20.0)
            s.advs.remove(passer)
        }
        val r = s.reading()
        assertEquals(Level.POOR, r.level)
        assertTrue("share ${r.share}", r.share!! < 0.12)
    }

    @Test
    fun aChangedAddressInTheCabinIsNotReadAsDeafness() {
        val s = Sim()
        val old = s.add("cabin-old", 2000.0, rssi = -50, layout = 9)
        s.run(300, share = 0.8, speedMps = 15.0)
        assertEquals(Level.GOOD, s.reading().level)
        s.advs.remove(old)
        s.add("cabin-new", 2000.0, rssi = -50, layout = 9)
        for (step in 1..18) {
            s.run(10, share = 0.8, speedMps = 15.0)
            assertNotEquals("after ${step * 10} s", Level.POOR, s.reading().level)
        }
        assertEquals(Level.GOOD, s.reading().level)
    }

    @Test
    fun weakDevicesAreNotUsedAndNothingMeansUnknown() {
        val s = Sim()
        assertEquals(Level.UNKNOWN, s.reading().level)
        s.add("far1", 100.0, rssi = -92); s.add("far2", 1000.0, rssi = -88)
        s.run(120, share = 0.3)
        val r = s.reading()
        assertEquals(Level.UNKNOWN, r.level)
        assertNull(r.share)
    }

    @Test
    fun twoKindsOfBroadcastFromOneAddressAreMeasuredSeparately() {
        val s = Sim()
        s.add("one", 100.0, layout = 1)
        s.add("one", 852.5, layout = 2)
        s.run(120, share = 0.8)
        val r = s.reading()
        assertEquals(2, r.references)
        assertEquals(0.8, r.share!!, 0.1)
    }

    @Test
    fun withoutSpeedItStillMeasures() {
        val s = Sim()
        s.neighbours()
        s.run(180, share = 0.8, speedMps = null)
        assertEquals(Level.GOOD, s.reading().level)
        s.run(120, share = 0.03, speedMps = null)
        assertEquals(Level.POOR, s.reading().level)
    }

    @Test
    fun missChanceForAnOncomingDevice() {
        // In range for 1.7 s (two cars closing at 60 m/s over 100 m), broadcasting every 0.3 s.
        assertTrue(BleHearingMeter.missChance(0.75, 1.7, 0.3) < 0.001)
        assertEquals(0.84, BleHearingMeter.missChance(0.03, 1.7, 0.3), 0.02)
        assertEquals(1.0, BleHearingMeter.missChance(0.0, 5.0, 0.3), 0.0)
    }

    /**
     * Replay of the owner's recorded evening. The recording is private and is not in the
     * repository: set SENTINEL_BLE_REPLAY to its path to run this. Rows, in time order:
     * `S,timeMs,speedMps`, `A,timeMs,address,layout,rssi`, `P,timeMs,name of the state that begins`
     * and optionally `M,timeMs,1 or 0` when the car starts or stops moving, which splits each state in two.
     */
    @Test
    fun replayOfTheRecordedEvening() {
        val path = System.getenv("SENTINEL_BLE_REPLAY")
        assumeTrue("no private recording configured", !path.isNullOrBlank() && File(path!!).isFile)
        val meter = BleHearingMeter()
        val order = ArrayList<String>()
        val shares = HashMap<String, ArrayList<Double>>()
        val levels = HashMap<String, HashMap<Level, Int>>()
        var phase = ""
        var phaseStart = 0L
        var nextRead = 0L
        var moving: Boolean? = null
        var fits = 0L
        val t0 = System.nanoTime()
        File(path).forEachLine { line ->
            val f = line.split(',')
            val t = f[1].toLong()
            // A reading every 5 s, skipping the first 60 s of each state so that it has settled.
            while (phase.isNotEmpty() && nextRead <= t) {
                if (nextRead - phaseStart >= 60_000L) {
                    val r = meter.reading(nextRead)
                    val name = when (moving) { null -> phase; true -> "$phase / moving"; false -> "$phase / not moving" }
                    if (name !in order) order += name
                    levels.getOrPut(name) { HashMap() }.merge(r.level, 1, Int::plus)
                    r.share?.let { shares.getOrPut(name) { ArrayList() } += it }
                }
                nextRead += 5_000L
            }
            when (f[0]) {
                "S" -> meter.onSpeed(t, f[2].toDouble())
                "A" -> { meter.onAdvertisement(t, f[2], f[3].toInt(), f[4].toInt()); fits++ }
                "P" -> { phase = f[2]; phaseStart = t; nextRead = t }
                "M" -> moving = f[2] == "1"
            }
        }
        println("REPLAY broadcasts=$fits seconds=${(System.nanoTime() - t0) / 1_000_000_000.0}")
        val medians = HashMap<String, Double>()
        for (p in order) {
            val v = shares[p]?.sorted().orEmpty()
            val lv = levels[p].orEmpty()
            if (v.isNotEmpty()) medians[p] = v[v.size / 2]
            println(
                "REPLAY state=$p readings=${lv.values.sum()} medianShare=${if (v.isEmpty()) "none" else "%.3f".format(v[v.size / 2])} " +
                    "low=${if (v.isEmpty()) "none" else "%.3f".format(v[v.size / 10])} high=${if (v.isEmpty()) "none" else "%.3f".format(v[v.size * 9 / 10])} " +
                    "good=${lv[Level.GOOD] ?: 0} reduced=${lv[Level.REDUCED] ?: 0} poor=${lv[Level.POOR] ?: 0} unknown=${lv[Level.UNKNOWN] ?: 0}"
            )
        }
        val noLink = medians.filterKeys { it.startsWith("no link") }.values
        val idle = medians.filterKeys { it.startsWith("link idle") }.values
        val audio = medians.filterKeys { it.startsWith("audio") }.values
        assumeTrue("the recording holds all three states, not split by motion", moving == null && noLink.isNotEmpty() && idle.isNotEmpty() && audio.isNotEmpty())
        assertTrue("no link reads higher than an idle link", noLink.min() > idle.max())
        assertTrue("an idle link reads higher than audio streaming", idle.min() > audio.max())
    }
}
