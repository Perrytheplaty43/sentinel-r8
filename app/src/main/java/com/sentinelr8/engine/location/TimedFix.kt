package com.sentinelr8.engine.location

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * What the timed distances to one source add up to. Pure Kotlin: no Android here.
 *
 * Each timed distance says the source lies on a circle round where the car was at that moment. Several of them,
 * taken from different points of the car's path, leave one place where a standing source can be: its position
 * along the road and, which no reading of signal strength gives, how far off the road it is. On a straight
 * stretch the left and the right of the road give the same distances, so the side stays open until the path
 * bends.
 *
 * A router does not answer at once but after a short wait of its own, which differs from make to make and adds
 * one fixed, unknown length to every distance it gives. That length is solved for together with the place, held
 * loosely near zero. It cannot be told apart from the distance off the road unless the car comes close, so a
 * place got only on the approach is good along the road and vague across it.
 *
 * Distances that fit no standing place mean the source moves. How fast the distance shrinks, set against the
 * car's own speed, then says which way: a standing source can never come nearer faster than the car drives.
 */
class TimedFix(private val rules: Rules = Rules()) {

    data class Rules(
        val keepMs: Long = 25_000L,
        val maxRanges: Int = 40,
        /** How far from zero the fixed extra length of a router is expected to lie, and the most that is allowed. An assumption, not measured. */
        val biasSdM: Double = 15.0,
        val maxBiasM: Double = 45.0,
        /** A place needs this many distances, taken over this much of the car's path. */
        val minForPlace: Int = 4,
        val minSpanM: Double = 25.0,
        /** The distances fit a standing place when they miss it by no more than this in the usual case; by this much they do not. */
        val goodRmsM: Double = 7.0,
        val movingRmsM: Double = 14.0,
        val minForMoving: Int = 5,
        /** The shrinking of the distance is read off the latest distances of this long, three or more over at least this long. */
        val closingWindowMs: Long = 6_000L,
        val closingMinMs: Long = 1_500L,
        /**
         * A source that comes nearer this much faster than the car drives is coming towards it. Said only on
         * [oncomingMin] distances over [oncomingMinMs]: fewer, and the noise of the distances alone can look like it.
         */
        val oncomingOverMps: Double = 6.0,
        val oncomingMin: Int = 4,
        val oncomingMinMs: Long = 2_000L,
        /** "Travels with the car": the distance held within [withSpreadM] over [withPathM] of driving, never above [withNearM]. */
        val withPathM: Double = 80.0,
        val withSpreadM: Double = 10.0,
        val withNearM: Double = 60.0,
        /** Left and right are told apart when the worse side misses by this many metres more in the usual case. */
        val sideGapM: Double = 4.0
    )

    /** One timed distance and where the car was, in metres east and north of any fixed point. */
    class Range(val atMs: Long, val east: Double, val north: Double, val distanceM: Double, val sdM: Double, val carSpeedMps: Double)

    enum class Kind { TOO_FEW, STANDING, ONCOMING, WITH_YOU, MOVING, UNSURE }

    /**
     * The place of a standing source, in the same metres as the ranges. [otherEast], [otherNorth] is the same
     * place mirrored across the car's path; while [sideKnown] is false the source may as well be there.
     */
    data class Place(
        val east: Double, val north: Double, val otherEast: Double, val otherNorth: Double, val sideKnown: Boolean,
        val biasM: Double, val rmsM: Double, val spanM: Double
    )

    data class Result(
        val n: Int,
        /** The newest timed distance and when it was taken. */
        val latestM: Double,
        val latestAtMs: Long,
        /** Metres a second by which the distance shrinks (growing: negative); null when too few distances say. */
        val closingMps: Double?,
        val kind: Kind,
        val place: Place?
    )

    private val ranges = ArrayDeque<Range>()
    private var closingN = 0
    private var closingMs = 0L
    private var closingCarMps = 0.0
    private var cached: Result? = null
    private var cachedN = -1L
    private var added = 0L

    @Synchronized
    fun add(r: Range) {
        if (r.distanceM.isNaN() || r.distanceM < -30.0 || r.distanceM > 600.0 || r.east.isNaN() || r.north.isNaN()) return
        if (ranges.isNotEmpty() && r.atMs < ranges.last().atMs) return
        ranges.addLast(r)
        while (ranges.size > rules.maxRanges) ranges.removeFirst()
        added++
    }

    /** What the distances say now; null when there is none young enough. */
    @Synchronized
    fun result(nowMs: Long): Result? {
        while (ranges.isNotEmpty() && nowMs - ranges.first().atMs > rules.keepMs) { ranges.removeFirst(); added++ }
        if (ranges.isEmpty()) return null
        cached?.let { if (cachedN == added) return it }
        val list = ArrayList(ranges)
        val last = list.last()
        val closing = closing(list)
        val path = pathLength(list)
        val kind: Kind
        var place: Place? = null
        val dMax = list.maxOf { it.distanceM }
        val dMin = list.minOf { it.distanceM }
        when {
            list.size >= 4 && path >= rules.withPathM && dMax - dMin <= rules.withSpreadM && dMax <= rules.withNearM -> kind = Kind.WITH_YOU
            closing != null && closing >= closingCarMps + rules.oncomingOverMps && closingN >= rules.oncomingMin && closingMs >= rules.oncomingMinMs -> kind = Kind.ONCOMING
            list.size < rules.minForPlace || path < rules.minSpanM -> kind = if (list.size < 3) Kind.TOO_FEW else Kind.UNSURE
            else -> {
                val fit = fit(list, path)
                kind = when {
                    fit.rmsM <= rules.goodRmsM -> { place = fit; Kind.STANDING }
                    list.size >= rules.minForMoving && fit.rmsM >= rules.movingRmsM -> Kind.MOVING
                    else -> Kind.UNSURE
                }
            }
        }
        return Result(list.size, last.distanceM, last.atMs, closing, kind, place).also { cached = it; cachedN = added }
    }

    /** Least-squares slope of distance against time over the latest distances, as metres a second of coming nearer. */
    private fun closing(list: List<Range>): Double? {
        val newest = list.last().atMs
        val w = list.filter { newest - it.atMs <= rules.closingWindowMs }
        closingN = w.size
        closingMs = if (w.isEmpty()) 0L else w.last().atMs - w.first().atMs
        // The car's own speed over the very stretch the shrinking is read off: while it brakes, its speed now would be too low a bar.
        closingCarMps = if (w.isEmpty()) 0.0 else w.map { it.carSpeedMps }.average()
        if (w.size < 3 || closingMs < rules.closingMinMs) return null
        val t0 = w.first().atMs
        val tm = w.map { (it.atMs - t0) / 1000.0 }.average()
        val dm = w.map { it.distanceM }.average()
        var stt = 0.0
        var std = 0.0
        for (r in w) {
            val dt = (r.atMs - t0) / 1000.0 - tm
            stt += dt * dt
            std += dt * (r.distanceM - dm)
        }
        if (stt <= 1e-9) return null
        return -(std / stt)
    }

    private fun pathLength(list: List<Range>): Double {
        var sum = 0.0
        for (i in 1 until list.size) sum += hypot(list[i].east - list[i - 1].east, list[i].north - list[i - 1].north)
        return sum
    }

    /**
     * The standing place the distances fit best. Searched on a grid laid along the car's path, first coarse and
     * then finer round the best point, once for each side of the path. A grid cannot run away the way a
     * step-by-step solver can when the distances are few and noisy.
     */
    private fun fit(list: List<Range>, path: Double): Place {
        val a = list.first()
        val b = list.last()
        var ux = b.east - a.east
        var uy = b.north - a.north
        val ul = hypot(ux, uy)
        if (ul < 1e-6) { ux = 1.0; uy = 0.0 } else { ux /= ul; uy /= ul }
        // To the right of the way the car drives.
        val vx = uy
        val vy = -ux
        val reach = list.maxOf { it.distanceM } + rules.maxBiasM
        val w = DoubleArray(list.size) { 1.0 / max(list[it].sdM, 2.0).let { s -> s * s } }
        val prior = 1.0 / (rules.biasSdM * rules.biasSdM)
        val out = DoubleArray(4)

        fun cost(px: Double, py: Double): Double {
            var sw = 0.0
            var swr = 0.0
            for (i in list.indices) {
                val r = list[i].distanceM - hypot(px - list[i].east, py - list[i].north)
                sw += w[i]; swr += w[i] * r
            }
            val bias = (swr / (sw + prior)).coerceIn(-rules.maxBiasM, rules.maxBiasM)
            var c = prior * bias * bias
            var ss = 0.0
            for (i in list.indices) {
                val e = list[i].distanceM - hypot(px - list[i].east, py - list[i].north) - bias
                c += w[i] * e * e
                ss += e * e
            }
            out[2] = bias
            out[3] = sqrt(ss / list.size)
            return c
        }

        // The best place on either side of the line through the first and the last of the car's positions.
        var bestAlong = 0.0
        var bestAcross = 0.0
        var bestCost = Double.MAX_VALUE
        var bestBias = 0.0
        var bestRms = 0.0
        var lowA = -reach
        var highA = ul + reach
        var lowS = -reach
        var highS = reach
        var step = max(4.0, reach / 30.0)
        repeat(4) {
            var al = lowA
            while (al <= highA + 1e-9) {
                var sd = lowS
                while (sd <= highS + 1e-9) {
                    val c = cost(a.east + al * ux + sd * vx, a.north + al * uy + sd * vy)
                    if (c < bestCost) { bestCost = c; bestAlong = al; bestAcross = sd; bestBias = out[2]; bestRms = out[3] }
                    sd += step
                }
                al += step
            }
            lowA = bestAlong - 2 * step; highA = bestAlong + 2 * step
            lowS = bestAcross - 2 * step; highS = bestAcross + 2 * step
            step /= 4.0
        }
        // The same place mirrored across that line: on a straight path it fits the distances exactly as well, and
        // the side is open. Where the path bends it fits worse, and by how much says whether the side is known.
        val mx = a.east + bestAlong * ux - bestAcross * vx
        val my = a.north + bestAlong * uy - bestAcross * vy
        cost(mx, my)
        val known = out[3] - bestRms >= rules.sideGapM
        return Place(
            east = a.east + bestAlong * ux + bestAcross * vx,
            north = a.north + bestAlong * uy + bestAcross * vy,
            otherEast = mx, otherNorth = my,
            sideKnown = known, biasM = bestBias, rmsM = bestRms, spanM = path
        )
    }

    companion object {
        /** A length either side of a timed place that covers it, from how well the distances fit: wider when they fit badly. */
        fun reachM(p: Place): Double = 8.0 + 2.0 * p.rmsM + if (abs(p.biasM) > 20.0) 6.0 else 0.0
    }
}
