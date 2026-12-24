package com.sentinelr8.engine.r8

import kotlin.math.abs

/**
 * Joins the radar detector's alert readings into sources and says what each source is doing
 * relative to the car (pure Kotlin, unit tested, no Android dependencies).
 *
 * Two things the alert list alone does not give:
 *  - **One source.** A transmitter whose frequency drifts slowly, or whose signal drops out for a
 *    while, comes back as a new alert. Readings of the same band within a small, gap-dependent
 *    frequency tolerance are joined into one source with one stable id.
 *  - **Whether it travels with the car.** A source at the roadside is passed within the distance
 *    at which it can be heard. A source that stays in front for more road than that was never at
 *    the roadside: it is moving the same way, ahead. The same holds behind the car.
 *
 * Distances come from the car's own speed ([onSpeed], about once a second). Without speed no
 * road is counted and no source is ever called travelling: the answer stays [Motion.AHEAD].
 *
 * Measured on two recorded days (2,345 readings, 85 alert pieces joined into 51 sources, 16 of
 * them passed): the longest road any source that was later passed stayed in front was about
 * 2,400 m, so [Config.travelCertainM] is set above that. An earlier call from "the signal has not
 * grown" was tried and removed: it wrongly called one long roadside approach. See
 * docs/next-feature/IDEAS.md, ideas 45 and 46. Nothing here changes how an alert sounds.
 */
class RadarSourceTracker(private val config: Config = Config()) {

    data class Config(
        /** Readings this close in frequency are the same transmitter. */
        val baseToleranceMhz: Double = 2.0,
        /** Extra tolerance per minute of silence, for slow drift across a dropout. */
        val driftMhzPerMinute: Double = 1.0,
        /** A source silent for longer than this is forgotten. */
        val maxGapMs: Long = 120_000L,
        /** In front (or behind) for this much road without being passed: travelling with the car. */
        val travelCertainM: Double = 3_000.0,
        /** Rear readings in a row, after a time in front, that count as passed. */
        val passConfirmReadings: Int = 3,
        /** Front readings needed before a later rear reading can mean "passed". */
        val minFrontReadings: Int = 6,
        /** Speed samples further apart than this do not add road (GPS gap). */
        val maxSpeedStepMs: Long = 3_000L,
        /** Level change per second that counts as rising or falling. */
        val trendPerSecond: Double = 3.0,
        val trendWindowMs: Long = 4_000L
    )

    enum class Side { FRONT, SIDE, REAR, UNKNOWN }

    enum class Motion {
        /** Heard from the front; nothing yet says it is not at the roadside. */
        AHEAD,
        /** Heard from the side. */
        ALONGSIDE,
        /** Was in front, is now behind: passed. */
        PASSED,
        /** Heard only from behind so far. */
        BEHIND,
        /** In front for more road than any roadside source can be heard over. */
        TRAVELLING_AHEAD,
        /** Behind, never in front, for more road than a roadside source can be heard over. */
        FOLLOWING
    }

    enum class Trend { RISING, STEADY, FALLING }

    /** One alert slot of one detector frame. [level] is the detector's fine reading (about 20 to 200). */
    data class Reading(
        val timeMs: Long,
        val band: String,
        val frequencyGhz: Double,
        val level: Int,
        val side: Side
    )

    /** What is known about one source right now. */
    data class Source(
        val id: Int,
        val band: String,
        val frequencyGhz: Double,
        val firstHeardMs: Long,
        val lastHeardMs: Long,
        /** Separate alerts that were joined into this source. */
        val pieces: Int,
        /** Road driven since it was first heard, metres. */
        val roadM: Double,
        /** Road driven while it was in front and not yet passed, metres. */
        val frontM: Double,
        val rearM: Double,
        val level: Int,
        val peakLevel: Int,
        val side: Side,
        val trend: Trend,
        val motion: Motion
    )

    private class Track(val id: Int, val band: String, first: Reading, val odoAtStart: Double) {
        var frequencyGhz = first.frequencyGhz
        val firstMs = first.timeMs
        var lastMs = first.timeMs
        var lastOdo = odoAtStart
        var lastSide = first.side
        var pieces = 1
        var frontM = 0.0
        var rearM = 0.0
        var frontReadings = 0
        var readings = 0
        var rearRun = 0
        var frontRun = 0
        var passed = false
        var level = first.level
        var peak = first.level
        val recent = ArrayDeque<Pair<Long, Int>>()
    }

    private val tracks = ArrayList<Track>()
    private var nextId = 1
    private var odoM = 0.0
    private var lastSpeedMs = Long.MIN_VALUE
    private var lastSpeedMps = 0.0

    /** The car's speed, about once a second. Builds the odometer that every distance here uses. */
    fun onSpeed(timeMs: Long, speedMps: Double) {
        if (!speedMps.isFinite() || speedMps < 0.0) return
        if (lastSpeedMs != Long.MIN_VALUE) {
            val dt = timeMs - lastSpeedMs
            if (dt in 1..config.maxSpeedStepMs) odoM += (speedMps + lastSpeedMps) / 2.0 * dt / 1000.0
        }
        lastSpeedMs = timeMs
        lastSpeedMps = speedMps
    }

    /** One reading from the detector. Returns the source it belongs to, as it stands now. */
    fun onReading(r: Reading): Source {
        expire(r.timeMs)
        var best: Track? = null
        var bestDiff = Double.MAX_VALUE
        for (t in tracks) {
            if (t.band != r.band) continue
            val gapMs = (r.timeMs - t.lastMs).coerceAtLeast(0L)
            val tolerance = config.baseToleranceMhz + config.driftMhzPerMinute * gapMs / 60_000.0
            val diff = abs(r.frequencyGhz - t.frequencyGhz) * 1000.0
            if (diff <= tolerance && diff < bestDiff) { best = t; bestDiff = diff }
        }
        val t = best ?: Track(nextId++, r.band, r, odoM).also { tracks += it }
        if (best != null) advance(t, r) else note(t, r)
        return snapshot(t)
    }

    /** Every source heard within [Config.maxGapMs] of [nowMs], strongest first. */
    fun sources(nowMs: Long): List<Source> {
        expire(nowMs)
        return tracks.map { snapshot(it) }.sortedByDescending { it.level }
    }

    fun reset() {
        tracks.clear(); odoM = 0.0; lastSpeedMs = Long.MIN_VALUE; lastSpeedMps = 0.0
    }

    private fun expire(nowMs: Long) {
        tracks.removeAll { nowMs - it.lastMs > config.maxGapMs }
    }

    private fun advance(t: Track, r: Reading) {
        val road = (odoM - t.lastOdo).coerceAtLeast(0.0)
        if (r.timeMs - t.lastMs > PIECE_GAP_MS) t.pieces++
        // Road between two readings counts for a side only when the source was on that side at
        // both ends. A dropout with the source in front before and after means it was not passed.
        if (!t.passed && t.lastSide == Side.FRONT && r.side == Side.FRONT) t.frontM += road
        if (t.lastSide == Side.REAR && r.side == Side.REAR) t.rearM += road
        t.frequencyGhz = r.frequencyGhz
        t.lastMs = r.timeMs
        t.lastOdo = odoM
        note(t, r)
    }

    private fun note(t: Track, r: Reading) {
        t.readings++
        t.level = r.level
        if (r.level > t.peak) t.peak = r.level
        when (r.side) {
            Side.FRONT -> { t.frontReadings++; t.frontRun++; t.rearRun = 0 }
            Side.REAR -> { t.rearRun++; t.frontRun = 0 }
            else -> { }
        }
        if (!t.passed && t.rearRun >= config.passConfirmReadings &&
            t.frontReadings >= config.minFrontReadings && t.frontReadings * 2 >= t.readings - t.rearRun
        ) {
            t.passed = true
        }
        // A source that is solidly in front again after a pass has overtaken the car: count afresh.
        if (t.passed && t.frontRun >= REACQUIRE_FRONT_READINGS) {
            t.passed = false; t.frontM = 0.0
        }
        t.lastSide = r.side
        t.recent.addLast(r.timeMs to r.level)
        while (t.recent.size > 1 && r.timeMs - t.recent.first().first > config.trendWindowMs) t.recent.removeFirst()
    }

    private fun snapshot(t: Track) = Source(
        id = t.id,
        band = t.band,
        frequencyGhz = t.frequencyGhz,
        firstHeardMs = t.firstMs,
        lastHeardMs = t.lastMs,
        pieces = t.pieces,
        roadM = (t.lastOdo - t.odoAtStart).coerceAtLeast(0.0),
        frontM = t.frontM,
        rearM = t.rearM,
        level = t.level,
        peakLevel = t.peak,
        side = t.lastSide,
        trend = trend(t),
        motion = motion(t)
    )

    private fun motion(t: Track): Motion {
        if (t.passed) return Motion.PASSED
        val neverInFront = t.frontReadings * 5 < t.readings
        if (neverInFront) {
            return when {
                t.rearM >= config.travelCertainM -> Motion.FOLLOWING
                t.lastSide == Side.SIDE -> Motion.ALONGSIDE
                t.lastSide == Side.REAR -> Motion.BEHIND
                else -> Motion.AHEAD
            }
        }
        if (t.frontM >= config.travelCertainM) return Motion.TRAVELLING_AHEAD
        return when (t.lastSide) {
            Side.SIDE -> Motion.ALONGSIDE
            Side.REAR -> Motion.BEHIND
            else -> Motion.AHEAD
        }
    }

    private fun trend(t: Track): Trend {
        if (t.recent.size < 4) return Trend.STEADY
        val t0 = t.recent.first().first
        var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
        for ((ms, level) in t.recent) {
            val x = (ms - t0) / 1000.0
            sx += x; sy += level; sxx += x * x; sxy += x * level
        }
        val n = t.recent.size
        val den = n * sxx - sx * sx
        if (den < 1e-6) return Trend.STEADY
        val slope = (n * sxy - sx * sy) / den
        return when {
            slope >= config.trendPerSecond -> Trend.RISING
            slope <= -config.trendPerSecond -> Trend.FALLING
            else -> Trend.STEADY
        }
    }

    private companion object {
        /** The detector reports about twice a second; a longer silence is a new alert piece. */
        const val PIECE_GAP_MS = 3_000L
        const val REACQUIRE_FRONT_READINGS = 20
    }
}
