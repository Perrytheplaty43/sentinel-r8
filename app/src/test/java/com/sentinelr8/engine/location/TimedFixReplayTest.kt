package com.sentinelr8.engine.location

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Replays timed readings from recordings through [TimedFix], reading by reading, as the phone would get them.
 * Runs only when `SENTINEL_TIMED_REPLAY` names a feed file; the feed is made from private recordings and is
 * never in the repository.
 *
 * Feed rows, in order of time: `R,key,tMs,eastM,northM,readingM,carSpeedMps`.
 *
 * Rows written to `SENTINEL_TIMED_OUT`, one for every reading:
 * `O,key,tMs,n,kind,closingMps,placeEast,placeNorth,extraM,rmsM,sideKnown,distanceM` (empty where there is none).
 */
class TimedFixReplayTest {
    @Test
    fun replay() {
        val feed = System.getenv("SENTINEL_TIMED_REPLAY")
        assumeTrue(feed != null && File(feed).isFile)
        val out = System.getenv("SENTINEL_TIMED_OUT")?.let { File(it).printWriter() }
        val fixes = HashMap<String, TimedFix>()
        fun f(v: Double) = String.format(Locale.US, "%.1f", v)
        File(feed!!).forEachLine { line ->
            val p = line.split(',')
            if (p[0] != "R" || p.size < 7) return@forEachLine
            val t = p[2].toLong()
            val fix = fixes.getOrPut(p[1]) { TimedFix() }
            fix.add(TimedFix.Range(t, p[3].toDouble(), p[4].toDouble(), p[5].toDouble(), p[6].toDouble()))
            val r = fix.result(t) ?: return@forEachLine
            val pl = r.place
            out?.println(
                "O,${p[1]},$t,${r.n},${r.kind},${r.closingMps?.let { f(it) } ?: ""}," +
                    "${pl?.let { f(it.east) } ?: ""},${pl?.let { f(it.north) } ?: ""},${pl?.let { f(it.extraM) } ?: ""}," +
                    "${pl?.let { f(it.rmsM) } ?: ""},${pl?.sideKnown ?: ""},${if (r.distanceM.isNaN()) "" else f(r.distanceM)}"
            )
        }
        out?.close()
    }
}
