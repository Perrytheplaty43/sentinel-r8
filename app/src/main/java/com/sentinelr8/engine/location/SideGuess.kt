package com.sentinelr8.engine.location

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A crude guess at which side of the road a standing source is on, from the hearings of one
 * pass (pure Kotlin, experimental, for the developer's panel only).
 *
 * Every place on a grid around the strongest hearing is tried: if the source stood there, how
 * well would "the level falls with distance" explain the levels heard? On a straight road a
 * place and its mirror image across the road explain them equally well, and the guess says so:
 * its share stays under a half. Where the car's path bends near the source the two differ and
 * one side wins. That is how the one source with a known side was placed, a bus passed at a
 * junction on 25 December 2026, from a second receiver with ten times a phone's readings. With
 * a phone's few readings this is a guess. It has not been checked against anything yet.
 */
object SideGuess {

    /** One hearing: where the car was, which way it pointed, and the level. */
    class Look(val lat: Double, val lon: Double, val headingDeg: Double?, val rssi: Int)

    /**
     * @property side -1 for left of the car as it passed, +1 for right
     * @property share of the places that explain the levels about as well as the best one, the part lying on that side (0 to 1); a straight pass gives under a half
     * @property offRoadM how far off the car's path the best place lies
     * @property fitDb how well the best place explains the levels: the typical miss
     */
    data class Guess(val side: Int, val share: Double, val offRoadM: Double, val fitDb: Double, val looks: Int)

    /**
     * Null when there is too little to go on: fewer than [minLooks] hearings, a strongest one
     * below [minStrongest], levels spanning less than [minSpanDb], a car that covered less than
     * [minTravelM], or no known direction of travel.
     */
    fun of(looks: List<Look>, minLooks: Int = 6, minSpanDb: Int = 10, minStrongest: Int = -78, minTravelM: Double = 40.0): Guess? {
        val n = looks.size
        if (n < minLooks) return null
        var top = looks[0]
        var low = looks[0].rssi
        for (l in looks) {
            if (l.rssi > top.rssi) top = l
            if (l.rssi < low) low = l.rssi
        }
        val heading = top.headingDeg ?: return null
        if (top.rssi < minStrongest || top.rssi - low < minSpanDb) return null
        // Metres east and north of where the car was at the strongest hearing.
        val perLon = cos(Math.toRadians(top.lat)) * 111_320.0
        val e = DoubleArray(n) { (looks[it].lon - top.lon) * perLon }
        val nn = DoubleArray(n) { (looks[it].lat - top.lat) * 110_540.0 }
        var minE = e[0]; var maxE = e[0]; var minN = nn[0]; var maxN = nn[0]
        for (i in 1 until n) {
            if (e[i] < minE) minE = e[i]
            if (e[i] > maxE) maxE = e[i]
            if (nn[i] < minN) minN = nn[i]
            if (nn[i] > maxN) maxN = nn[i]
        }
        if (hypot(maxE - minE, maxN - minN) < minTravelM) return null
        // The unit vector pointing to the car's right, as east and north parts.
        val h = Math.toRadians(heading)
        val rightE = cos(h)
        val rightN = -sin(h)
        val size = 2 * HALF + 1
        val miss = DoubleArray(size * size)
        var best = Double.MAX_VALUE
        var bestAt = 0
        val s = DoubleArray(n)
        for (gy in 0 until size) for (gx in 0 until size) {
            val ce = (gx - HALF) * STEP_M
            val cn = (gy - HALF) * STEP_M
            var cell = Double.MAX_VALUE
            for (slope in SLOPES) {
                var sum = 0.0
                for (i in 0 until n) {
                    val d = max(hypot(e[i] - ce, nn[i] - cn), 5.0)
                    s[i] = looks[i].rssi - slope * log10(d)
                    sum += s[i]
                }
                val a = sum / n
                var sq = 0.0
                for (i in 0 until n) sq += (s[i] - a) * (s[i] - a)
                val rms = sqrt(sq / n)
                if (rms < cell) cell = rms
            }
            miss[gy * size + gx] = cell
            if (cell < best) {
                best = cell
                bestAt = gy * size + gx
            }
        }
        // Every place that explains the levels about as well as the best one, by side.
        val limit = best + max(0.7, 0.2 * best)
        var left = 0
        var right = 0
        var all = 0
        for (gy in 0 until size) for (gx in 0 until size) {
            if (miss[gy * size + gx] > limit) continue
            all++
            val r = (gx - HALF) * STEP_M * rightE + (gy - HALF) * STEP_M * rightN
            if (r > 3.0) right++ else if (r < -3.0) left++
        }
        val bestRight = ((bestAt % size) - HALF) * STEP_M * rightE + ((bestAt / size) - HALF) * STEP_M * rightN
        val side = if (right > left) 1 else if (left > right) -1 else if (bestRight >= 0.0) 1 else -1
        return Guess(side, max(left, right).toDouble() / all, abs(bestRight), best, n)
    }

    /** The grid reaches 90 m each way from the strongest hearing, in steps of 6 m. */
    private const val HALF = 15
    private const val STEP_M = 6.0

    /** Level lost for each tenfold of distance: open air, and a cluttered street. */
    private val SLOPES = doubleArrayOf(-20.0, -30.0)
}
