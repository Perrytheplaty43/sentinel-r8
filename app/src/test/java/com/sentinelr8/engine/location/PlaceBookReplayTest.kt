package com.sentinelr8.engine.location

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Replays recordings through [PlaceBook] in the order they were driven, the book carried from one to the
 * next as the phone would carry it. Runs only when `SENTINEL_BOOK_REPLAY` names a feed file; the feed is
 * made from private recordings and is never in the repository. Times are milliseconds of the wall clock.
 *
 * Feed rows:
 * - `C,t,lat,lon,live` the car's position; live is 1 while a receiver that hears every router is running
 * - `H,t,key,lat,lon,rssi` a reading of a router the app alerts on, with where the car was
 * - `Q,t,key,lat,lon,tag` a question: what does the book say of this router here and now? (for instance at
 *   the moment the phone logged an alert for it); nothing is changed by it
 * - `X,t` the end of a recording
 *
 * Rows written to `SENTINEL_BOOK_OUT`:
 * - `F,t,key,kind,days,passes,heard` what the book said at the first reading of each hearing of a router
 * - `Q,t,key,kind,days,passes,heard,tag` the answer to a question
 * - `E,key,kind,days,passes,heard` every router in the book at the end, said at its own place
 * - `T,text` the book's text at the end, line by line
 *
 * `SENTINEL_BOOK_SAVE=1` writes the book to text and reads it back at every `X`, as the phone does between drives.
 */
class PlaceBookReplayTest {
    @Test
    fun replay() {
        val feed = System.getenv("SENTINEL_BOOK_REPLAY")
        assumeTrue(feed != null && File(feed).isFile)
        val out = System.getenv("SENTINEL_BOOK_OUT")?.let { File(it).printWriter() }
        val save = System.getenv("SENTINEL_BOOK_SAVE") == "1"
        var book = PlaceBook()
        val lastHeard = HashMap<String, Long>()
        val place = HashMap<String, DoubleArray>()
        val gapMs = PlaceBook.Rules().hearingGapMs
        var lastT = 0L
        File(feed!!).forEachLine { line ->
            val p = line.split(',')
            when (p[0]) {
                "C" -> book.onCar(p[2].toDouble(), p[3].toDouble(), p[1].toLong(), p[4] == "1")
                "H" -> {
                    val t = p[1].toLong()
                    val key = p[2]
                    val s = book.onHearing(key, p[3].toDouble(), p[4].toDouble(), p[5].toInt(), t)
                    val before = lastHeard.put(key, t)
                    if (before == null || t - before >= gapMs) out?.println("F,$t,$key,${s.kind},${s.days},${s.passes},${s.heard}")
                    place[key] = doubleArrayOf(p[3].toDouble(), p[4].toDouble())
                }
                "Q" -> {
                    val s = book.say(p[2], p[3].toDouble(), p[4].toDouble(), p[1].toLong())
                    out?.println("Q,${p[1]},${p[2]},${s.kind},${s.days},${s.passes},${s.heard},${p.getOrElse(5) { "" }}")
                }
                "X" -> {
                    book.closeAll(p[1].toLong())
                    lastHeard.clear()
                    if (save) book = PlaceBook.decode(book.encode())
                }
            }
            if (p.size > 1) p[1].toLongOrNull()?.let { lastT = it }
        }
        book.closeAll(lastT)
        val text = book.encode()
        for (line in text.lineSequence().drop(1)) {
            val key = line.substringBefore(',')
            if (key.isEmpty()) continue
            val parts = line.split(',')
            val s = if (parts.size == 9) book.say(key, parts[1].toDouble(), parts[2].toDouble(), lastT) else book.say(key, Double.NaN, Double.NaN, lastT)
            out?.println(String.format(Locale.US, "E,%s,%s,%d,%d,%d", key, s.kind, s.days, s.passes, s.heard))
        }
        text.lineSequence().forEach { if (it.isNotEmpty()) out?.println("T,$it") }
        out?.close()
        println("place book replay: ${book.size} routers, ${book.places} with a place")
    }
}
