package com.sentinelr8.engine.location

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * What the timed distances to one network add up to. Pure Kotlin: no Android here.
 *
 * A phone can time how long a router takes to answer a frame. What comes back is not the distance: the router
 * waits a moment of its own before it answers, and this phone does not take that wait out. Measured on a desk
 * and in older recordings (26 December 2026), every reading is about two miles too long, by a length that
 * differs from one router to the next by up to 1,500 ft but stays the same for one router within some 20 ft.
 *
 * So one reading says nothing, and what is used is how the readings change as the car moves:
 *
 *  - How fast the reading shrinks is how fast the source comes nearer, whatever the extra length. A standing
 *    source can never come nearer faster than the car drives; one that does is coming towards the car. One whose
 *    reading holds while the car covers a long stretch is driving along with it.
 *  - Once the car has passed a standing source, the readings fall and rise again, and one place and one extra
 *    length fit them all. That gives the place along the road and, which no reading of signal strength gives,
 *    how far off the road it is. Before the pass the readings only fall, and a nearer place with a longer wait
 *    fits them as well as a further place with a shorter one: no place is given then.
 *
 * On a straight stretch the left and the right of the road give the same readings, so the side stays open until
 * the path bends.
 *
 * Real readings are not clean (older road recordings, looked at on 26 December 2026): now and then one reply
 * reads hundreds of feet off, and some routers scatter by a hundred feet from one reply to the next. So the
 * speed is the middle one of the speeds between all pairs of readings, a place is fitted once more with the
 * readings that miss it widely left out, and nothing is said of a source whose readings do not hold a line.
 * Readings that fit no standing place are not called movement: scatter alone does that.
 *
 * A limit, known: a source that crosses the car's path slowly gives readings that fall and rise much as a
 * standing one's do, and with the extra length free to take up the difference it can pass for one.
 */
class TimedFix(private val rules: Rules = Rules()) {

    data class Rules(
        val keepMs: Long = 25_000L,
        val maxRanges: Int = 60,
        /** A place needs this many readings, taken over this much of the car's path. */
        val minForPlace: Int = 5,
        val minSpanM: Double = 25.0,
        /**
         * "Passed": by the fitted place, the source was this much further from the car at the first and at the last
         * reading than at its nearest, and three times what the readings miss the fit by, with [turnMin] readings
         * or more on either side of the nearest. One late reading that happens to come out long must not make a
         * pass, and neither may readings that hardly change: those fit a place far off to the side as well as
         * any, which is why a best place at the very edge of where it is looked for is no place either.
         */
        val turnM: Double = 10.0,
        val turnRms: Double = 3.0,
        val turnMin: Int = 2,
        /**
         * The readings fit one standing place when they miss it by no more than this in the usual case. (The one
         * clean pass in the older recordings missed by 3 m; a router whose replies scattered missed by 8.)
         */
        val goodRmsM: Double = 6.0,
        /** A reading that misses the fitted place by more than this, and by three times what the others do, is left out of a second fit. */
        val outlierM: Double = 12.0,
        /** How far from the car's path a place is looked for. No reply has come from further. */
        val searchM: Double = 250.0,
        /** The shrinking of the reading is read off the latest readings of this long, three or more over at least this long. */
        val closingWindowMs: Long = 5_000L,
        val closingMinMs: Long = 1_500L,
        /**
         * A source that comes nearer this much faster than the car drove over the same stretch is coming towards
         * it. Judged on the readings of the last [oncomingWindowMs], and said only on [oncomingMin] of them over
         * [oncomingMinMs], all but one of which hold their line within [lineM], and only when it is faster by
         * [oncomingSe] times what the scatter of those readings leaves open. Fewer or wilder readings can look
         * like it by scatter alone. Then kept for [oncomingHoldMs], since it stops being true as it passes.
         */
        val oncomingOverMps: Double = 8.0,
        val oncomingWindowMs: Long = 8_000L,
        val oncomingMin: Int = 7,
        val oncomingMinMs: Long = 2_000L,
        val oncomingHoldMs: Long = 8_000L,
        val lineM: Double = 8.0,
        val oncomingSe: Double = 3.5,
        /**
         * "Travels with the car". While the car covers a straight stretch, the reading of a standing source has
         * to change by a least amount, the less the further off the source stands; and from further than
         * [replyReachM] no reply comes. A source whose readings, the lowest and the highest tenth left out,
         * changed by less than [withShare] of that least amount over [withPathM] or more is not standing.
         */
        val withPathM: Double = 200.0,
        val withMin: Int = 6,
        val replyReachM: Double = 300.0,
        val withShare: Double = 0.6,
        /** Left and right are told apart when the mirrored place misses by this many metres more in the usual case. */
        val sideGapM: Double = 4.0
    )

    /** One timed reading as the phone gave it, extra length and all, and where the car was, in metres east and north of any fixed point. */
    class Range(val atMs: Long, val east: Double, val north: Double, val distanceM: Double, val carSpeedMps: Double)

    enum class Kind { TOO_FEW, STANDING, ONCOMING, WITH_YOU, UNSURE }

    /**
     * The place of a standing source, in the same metres as the ranges, and the extra length of its router.
     * [otherEast], [otherNorth] is the same place mirrored across the car's path; while [sideKnown] is false the
     * source may as well be there.
     */
    data class Place(
        val east: Double, val north: Double, val otherEast: Double, val otherNorth: Double, val sideKnown: Boolean,
        val extraM: Double, val rmsM: Double, val spanM: Double
    )

    data class Result(
        val n: Int,
        /** When the newest reading was taken. */
        val latestAtMs: Long,
        /** The true distance at the newest reading, the router's extra length taken out; NaN while that length is not known. */
        val distanceM: Double,
        /** Metres a second by which the source comes nearer (going away: negative); null when too few readings say. */
        val closingMps: Double?,
        val kind: Kind,
        val place: Place?
    )

    private val ranges = ArrayDeque<Range>()
    private var oncomingUntilMs = 0L
    private var cached: Result? = null
    private var cachedN = -1L
    private var added = 0L

    @Synchronized
    fun add(r: Range) {
        // The extra length alone is some 3,000 m; anything far outside that is not a reading.
        if (r.distanceM.isNaN() || r.distanceM < -50.0 || r.distanceM > 8_000.0 || r.east.isNaN() || r.north.isNaN()) return
        if (ranges.isNotEmpty() && r.atMs < ranges.last().atMs) return
        ranges.addLast(r)
        while (ranges.size > rules.maxRanges) ranges.removeFirst()
        added++
        // Judged at every reading, not only when someone looks: a source coming the other way is in reach for a few seconds.
        val c = slope(ArrayList(ranges), rules.oncomingWindowMs)
        if (c != null && c.n >= rules.oncomingMin && c.ms >= rules.oncomingMinMs && c.lineM <= rules.lineM &&
            c.closingMps - c.carMps >= max(rules.oncomingOverMps, rules.oncomingSe * c.seMps)
        ) {
            oncomingUntilMs = r.atMs + rules.oncomingHoldMs
        }
    }

    /** What the readings say now; null when there is none young enough. */
    @Synchronized
    fun result(nowMs: Long): Result? {
        while (ranges.isNotEmpty() && nowMs - ranges.first().atMs > rules.keepMs) { ranges.removeFirst(); added++ }
        if (ranges.isEmpty()) return null
        // "Coming towards you" ends by the clock, so a result that says it is not kept.
        cached?.let { if (cachedN == added && it.kind != Kind.ONCOMING) return it }
        val list = ArrayList(ranges)
        val last = list.last()
        val closing = slope(list, rules.closingWindowMs)?.takeIf { it.ms >= rules.closingMinMs }?.closingMps
        val path = pathLength(list)
        val kind: Kind
        var place: Place? = null
        when {
            list.size < 3 -> kind = Kind.TOO_FEW
            nowMs <= oncomingUntilMs -> kind = Kind.ONCOMING
            travelsWith(list) -> kind = Kind.WITH_YOU
            list.size < rules.minForPlace || path < rules.minSpanM -> kind = Kind.UNSURE
            else -> {
                var fit = fit(list, path)
                // Once more without the readings that miss it widely, if there are any and enough are left.
                val usual = fit.misses.sorted()[fit.misses.size / 2]
                val keep = list.filterIndexed { i, _ -> fit.misses[i] <= max(rules.outlierM, 3.0 * usual) }
                if (keep.size < list.size && keep.size >= rules.minForPlace) fit = fit(keep, path)
                kind = if (fit.passed && fit.place.rmsM <= rules.goodRmsM) { place = fit.place; Kind.STANDING } else Kind.UNSURE
            }
        }
        val distance = place?.let { max(0.0, last.distanceM - it.extraM) } ?: Double.NaN
        return Result(list.size, last.atMs, distance, closing, kind, place).also { cached = it; cachedN = added }
    }

    private class Slope(val closingMps: Double, val n: Int, val ms: Long, val carMps: Double, val lineM: Double, val seMps: Double)

    /**
     * How fast the readings of the last [windowMs] shrink, as metres a second of coming nearer: the middle one
     * of the speeds between every two readings, which one or two wild readings do not move. With it: how far
     * all but one of the readings lie from that line at most, what that scatter leaves open in the speed, and
     * the car's own speed over the very same stretch (while it brakes, its speed now would be too low a bar).
     */
    private fun slope(list: List<Range>, windowMs: Long): Slope? {
        val newest = list.last().atMs
        val w = list.filter { newest - it.atMs <= windowMs }
        if (w.size < 3) return null
        val t0 = w.first().atMs
        val secs = w.map { (it.atMs - t0) / 1000.0 }
        val slopes = ArrayList<Double>()
        for (i in w.indices) for (j in i + 1 until w.size) {
            val dt = secs[j] - secs[i]
            if (dt >= 0.3) slopes += (w[j].distanceM - w[i].distanceM) / dt
        }
        if (slopes.size < 3) return null
        slopes.sort()
        val slope = slopes[slopes.size / 2]
        val cuts = w.indices.map { w[it].distanceM - slope * secs[it] }.sorted()
        val mid = cuts[cuts.size / 2]
        val off = cuts.map { kotlin.math.abs(it - mid) }.sorted()
        val line = if (off.size >= 5) off[off.size - 2] else off.last()
        val mean = secs.average()
        val se = (line / 1.4) / sqrt(secs.sumOf { (it - mean) * (it - mean) }).coerceAtLeast(1e-6)
        return Slope(-slope, w.size, w.last().atMs - w.first().atMs, w.map { it.carSpeedMps }.average(), line, se)
    }

    private fun pathLength(list: List<Range>): Double {
        var sum = 0.0
        for (i in 1 until list.size) sum += hypot(list[i].east - list[i - 1].east, list[i].north - list[i - 1].north)
        return sum
    }

    /** See [Rules.withPathM]. */
    private fun travelsWith(list: List<Range>): Boolean {
        if (list.size < rules.withMin) return false
        val cut = list.size / 10
        val kept = list.sortedBy { it.distanceM }.subList(cut, list.size - cut)
        val spread = kept.last().distanceM - kept.first().distanceM
        val first = kept.minByOrNull { it.atMs } ?: return false
        val last = kept.maxByOrNull { it.atMs } ?: return false
        // The straight line between where the car was at the first and at the last of them: a path that turns back counts for little.
        val chord = hypot(last.east - first.east, last.north - first.north)
        if (chord < rules.withPathM) return false
        val least = hypot(chord / 2.0, rules.replyReachM) - rules.replyReachM
        return spread <= rules.withShare * least
    }

    private class Fit(val place: Place, val passed: Boolean, val misses: DoubleArray)

    /**
     * The standing place and the extra length that the readings fit best. The place is searched on a grid laid
     * along the car's path, first coarse and then finer round the best point; for each place the best extra
     * length is simply the average of what is left over. A grid cannot run away the way a step-by-step solver
     * can when the readings are few and scattered.
     */
    private fun fit(list: List<Range>, path: Double): Fit {
        val a = list.first()
        val b = list.last()
        var ux = b.east - a.east
        var uy = b.north - a.north
        val ul = hypot(ux, uy)
        if (ul < 1e-6) { ux = 1.0; uy = 0.0 } else { ux /= ul; uy /= ul }
        // To the right of the way the car drives.
        val vx = uy
        val vy = -ux
        val reach = rules.searchM
        val n = list.size
        val out = DoubleArray(2)

        fun cost(px: Double, py: Double): Double {
            var sum = 0.0
            for (r in list) sum += r.distanceM - hypot(px - r.east, py - r.north)
            val extra = sum / n
            var ss = 0.0
            for (r in list) {
                val e = r.distanceM - hypot(px - r.east, py - r.north) - extra
                ss += e * e
            }
            out[0] = extra
            out[1] = sqrt(ss / n)
            return ss
        }

        // The best place on either side of the line through the first and the last of the car's positions.
        var bestAlong = 0.0
        var bestAcross = 0.0
        var bestCost = Double.MAX_VALUE
        var bestExtra = 0.0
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
                    if (c < bestCost) { bestCost = c; bestAlong = al; bestAcross = sd; bestExtra = out[0]; bestRms = out[1] }
                    sd += step
                }
                al += step
            }
            lowA = bestAlong - 2 * step; highA = bestAlong + 2 * step
            lowS = bestAcross - 2 * step; highS = bestAcross + 2 * step
            step /= 4.0
        }
        val px = a.east + bestAlong * ux + bestAcross * vx
        val py = a.north + bestAlong * uy + bestAcross * vy
        // The same place mirrored across that line: on a straight path it fits the readings exactly as well, and
        // the side is open. Where the path bends it fits worse, and by how much says whether the side is known.
        val mx = a.east + bestAlong * ux - bestAcross * vx
        val my = a.north + bestAlong * uy - bestAcross * vy
        cost(mx, my)
        val known = out[1] - bestRms >= rules.sideGapM
        // Passed: by this place, the car was nearest somewhere between the first and the last reading, and clearly
        // further at both. Only then do the readings pin the place and the extra length apart.
        var nearest = Double.MAX_VALUE
        var nearestAt = 0
        for ((i, r) in list.withIndex()) {
            val d = hypot(px - r.east, py - r.north)
            if (d < nearest) { nearest = d; nearestAt = i }
        }
        val turn = max(rules.turnM, rules.turnRms * bestRms)
        val edge = reach - 2.0 * max(4.0, reach / 30.0)
        val inside = kotlin.math.abs(bestAcross) < edge && bestAlong > -edge && bestAlong < ul + edge
        val passed = inside && nearestAt >= rules.turnMin && nearestAt <= n - 1 - rules.turnMin &&
            hypot(px - a.east, py - a.north) - nearest >= turn && hypot(px - b.east, py - b.north) - nearest >= turn
        val misses = DoubleArray(n) { kotlin.math.abs(list[it].distanceM - hypot(px - list[it].east, py - list[it].north) - bestExtra) }
        return Fit(Place(px, py, mx, my, known, bestExtra, bestRms, path), passed, misses)
    }

    companion object {
        /** A length either side of a timed place that covers it, from how well the readings fit: wider when they fit badly. */
        fun reachM(p: Place): Double = 8.0 + 2.0 * p.rmsM
    }
}
