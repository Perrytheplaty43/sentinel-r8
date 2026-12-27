package com.sentinelr8.engine.location

import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10

/**
 * What is kept from one drive to the next about a Wi-Fi router the app alerts on, and what that says the
 * moment the router is heard again (pure Kotlin, unit tested; idea 73 in docs/next-feature/IDEAS.md).
 *
 * The app already quiets a router that its own alert log shows at one spot on separate days
 * ([com.sentinelr8.engine.intelligence.FixedRouterLearner]). That log holds only what the phone itself
 * alerted on, and the phone misses most routers on any one pass. A receiver that hears every router on
 * every pass knows three things the log cannot: that a router is there whenever its place is passed, that
 * it is there on some passes and gone on others, and that it has been heard a mile from where it was.
 *
 * **What is kept.** For each router one of two things: one place with a few counts, or the bare fact that
 * it moves. Never both: the first time a router is heard a mile from its place the place is thrown away,
 * so the book cannot hold the trail of a vehicle. No list of times, only the hour of the last counted day.
 * The caller gives each router under a scrambled key, so the book holds no address. Do not feed it
 * Bluetooth units: those are worn by people.
 *
 * **What it says** ([say]) for a router heard now, with the car where it is:
 * - [Kind.ALWAYS_HERE]: found at this place on two days or more, and not missing on passes;
 * - [Kind.SOMETIMES_HERE]: found here on more than one occasion, but missing on four passes in ten or more, so
 *   it comes and goes. For a router of the patrol class that is a vehicle that parks here: never a reason to
 *   quiet it. One that was met once and is missing on every pass after was only passing: it is forgotten;
 * - [Kind.MOVES]: was heard a mile or more from its place, too strongly to have been standing there: a vehicle;
 * - [Kind.HERE_BEFORE]: found here once before, too little to say more;
 * - [Kind.UNSURE]: it has a place, and the car is neither at it nor a mile from it;
 * - [Kind.NEW]: never met.
 *
 * It changes no alert. Whoever uses it for that must ask the owner first.
 */
class PlaceBook(private val rules: Rules = Rules()) {

    /**
     * The figures are the app's own where it has one ([com.sentinelr8.engine.intelligence.FixedRouterLearner]):
     * the size of one place, how far is "elsewhere", and how near is "here".
     */
    data class Rules(
        /** A hearing whose strongest reading was taken within this of the kept place found the router at its place. */
        val sameM: Double = 150.0,
        /** A reading taken with the car this far or more from the kept place may show that the router travels, see [reachM]. */
        val movesM: Double = 1_500.0,
        /**
         * A far reading counts only when it is stronger than the router could be from its kept place: its best
         * level there, less what open air takes off between this distance and where the car is. The first replay
         * (26 December 2026) had a strong router beside a main road, passed at one spot on every drive, that the
         * receiver also caught at -93 from another road 4,900 ft away; a rule of distance alone called it a vehicle.
         * Open air is the best case for a far hearing, so anything stronger than this was not standing at its place.
         */
        val reachM: Double = 316.0,
        /** Far readings it takes to throw the place away for good. One wild position fix must not do it. */
        val movesReadings: Int = 3,
        /** A new day is counted when the router is found at its place this long after the last counted day. */
        val dayApartMs: Long = 20 * 3_600_000L,
        /** Days at the place that make it "always here". */
        val alwaysDays: Int = 2,
        /** The car passes a kept place when it comes within this of it. */
        val passM: Double = 61.0,
        /** Passes are counted only for a place whose router was once heard at this level or better: a miss must mean something. */
        val passLevel: Int = -80,
        /** A pass ends when the car has been away from the place this long; a hearing that near in time to the pass counts for it. */
        val passSlackMs: Long = 90_000L,
        /** Passes of one place closer together than this are one pass (out and back along one street). */
        val passGapMs: Long = 600_000L,
        /** Passes it takes before misses say anything, and the share of them the router must be heard on to count as always there. */
        val someMinPasses: Int = 3,
        val minPresence: Double = 0.6,
        /** A router not heard for this long: that hearing is over, and its place is taken. */
        val hearingGapMs: Long = 60_000L,
        /** Readings a hearing needs before anything is kept from it. */
        val minReadings: Int = 3,
        /** "Here", for what is said: the car is within this of the kept place. */
        val nearM: Double = 300.0,
        /** The book holds this many routers; the ones heard longest ago go first. */
        val maxEntries: Int = 4_000
    )

    enum class Kind { NEW, HERE_BEFORE, ALWAYS_HERE, SOMETIMES_HERE, MOVES, UNSURE }

    /** What the book says of a router. [days], [passes] and [heard] are those of its kept place; 0 when it has none. */
    data class Said(val kind: Kind, val days: Int = 0, val passes: Int = 0, val heard: Int = 0)

    /** A kept place, for the map. */
    data class Kept(val lat: Double, val lon: Double, val kind: Kind, val days: Int, val passes: Int, val heard: Int)

    private class Entry(val key: String) {
        var lat = Double.NaN
        var lon = Double.NaN
        var days = 0
        var lastDayHour = 0L
        var passes = 0
        var heard = 0
        var top = -200
        var moves = false
        var touchedHour = 0L
        val placed: Boolean get() = !moves && !lat.isNaN()
    }

    /** A hearing going on now: the strongest reading with where the car was, and how many readings were a mile from the kept place. */
    private class Open(var n: Int, var top: Int, var lat: Double, var lon: Double, var topMs: Long, var lastMs: Long, var far: Int)

    private class Pass(val startMs: Long, var lastNearMs: Long)

    private val entries = LinkedHashMap<String, Entry>()
    private val open = HashMap<String, Open>()
    private val passing = HashMap<String, Pass>()
    private val lastPassMs = HashMap<String, Long>()
    private val lastHeardMs = HashMap<String, Long>()

    /** True when something that is kept has changed since [encode] was last called. */
    @get:Synchronized
    var changed: Boolean = false
        private set

    /** Routers in the book, and how many of them have a place. */
    @get:Synchronized
    val size: Int get() = entries.size

    @get:Synchronized
    val places: Int get() = entries.values.count { it.placed }

    /**
     * One reading of a router the app alerts on, with where the car was. [lat] and [lon] may be NaN when the
     * car's position is not known; the reading then only keeps the hearing alive.
     */
    @Synchronized
    fun onHearing(key: String, lat: Double, lon: Double, rssi: Int, atMs: Long): Said {
        if (key.isEmpty() || key.any { it == ',' || it == '\n' || it == '\r' }) return Said(Kind.NEW)
        lastHeardMs[key] = atMs
        val known = !lat.isNaN() && !lon.isNaN()
        val o = open[key]
        if (o == null) {
            open[key] = Open(1, rssi, if (known) lat else Double.NaN, if (known) lon else Double.NaN, atMs, atMs, 0)
        } else {
            o.n++
            o.lastMs = atMs
            if (known && (rssi > o.top || o.lat.isNaN())) {
                o.top = rssi; o.lat = lat; o.lon = lon; o.topMs = atMs
            }
        }
        val e = entries[key]
        if (e != null) {
            e.touchedHour = atMs / HOUR_MS
            if (known && e.placed && tooStrongFor(e, rssi, metres(lat, lon, e.lat, e.lon))) {
                val h = open.getValue(key)
                h.far++
                if (h.far >= rules.movesReadings) setMoves(e)
            }
        }
        return say(key, lat, lon, atMs)
    }

    /**
     * Where the car is, once for every position fix. Ends hearings that have gone quiet and counts passes of
     * kept places. [receiverLive]: a receiver that hears every router on every pass is running; without one
     * a miss means nothing, and no pass is counted.
     */
    @Synchronized
    fun onCar(lat: Double, lon: Double, atMs: Long, receiverLive: Boolean) {
        closeQuiet(atMs)
        if (lat.isNaN() || lon.isNaN()) return
        if (receiverLive) {
            for (e in entries.values) {
                if (!e.placed || e.top < rules.passLevel) continue
                if (kotlin.math.abs(e.lat - lat) > BOX_DEG || metres(lat, lon, e.lat, e.lon) > rules.passM) continue
                val p = passing[e.key]
                if (p == null) passing[e.key] = Pass(atMs, atMs) else p.lastNearMs = atMs
            }
        }
        if (passing.isEmpty()) return
        val going = passing.entries.iterator()
        while (going.hasNext()) {
            val (key, p) = going.next()
            if (atMs - p.lastNearMs < rules.passSlackMs) continue
            going.remove()
            // The receiver went quiet before the pass could be judged: nothing is counted.
            if (!receiverLive) continue
            val e = entries[key] ?: continue
            if (!e.placed) continue
            val before = lastPassMs[key]
            if (before != null && p.startMs - before < rules.passGapMs) continue
            lastPassMs[key] = p.startMs
            val h = lastHeardMs[key]
            e.passes++
            if (h != null && h >= p.startMs - rules.passSlackMs && h <= p.lastNearMs + rules.passSlackMs) e.heard++
            changed = true
            // Met once and never there again: a vehicle that was passing, and where it was met is not a place.
            if (e.passes >= rules.someMinPasses && e.heard == 0 && e.days <= 1) gone += key
        }
        for (key in gone) { entries.remove(key); lastPassMs.remove(key) }
        gone.clear()
    }

    private val gone = ArrayList<String>()

    /** The end of a drive: every hearing still going on is taken as over. */
    @Synchronized
    fun closeAll(atMs: Long) {
        for (key in open.keys.toList()) close(key, atMs)
        passing.clear()
    }

    /** What the book says of [key] with the car at ([lat], [lon]). Changes nothing. */
    @Synchronized
    fun say(key: String, lat: Double, lon: Double, atMs: Long): Said {
        val e = entries[key] ?: return Said(Kind.NEW)
        if (e.moves) return Said(Kind.MOVES)
        if (!e.placed) return Said(Kind.NEW)
        if (lat.isNaN() || lon.isNaN()) return Said(Kind.UNSURE, e.days, e.passes, e.heard)
        val d = metres(lat, lon, e.lat, e.lon)
        val o = open[key]
        // A mile off and too strong to be standing at its place: said at once, before the place is thrown away for good.
        if (o != null && tooStrongFor(e, o.top, d)) return Said(Kind.MOVES)
        if (d > rules.nearM) return Said(Kind.UNSURE, e.days, e.passes, e.heard)
        if (e.passes >= rules.someMinPasses && e.heard < rules.minPresence * e.passes) return Said(Kind.SOMETIMES_HERE, e.days, e.passes, e.heard)
        // Being found here again right now counts as a day, once the hearing is long enough to be kept.
        val today = if (o != null && o.n >= rules.minReadings && atMs / HOUR_MS - e.lastDayHour >= rules.dayApartMs / HOUR_MS) 1 else 0
        val days = e.days + today
        return Said(if (days >= rules.alwaysDays) Kind.ALWAYS_HERE else Kind.HERE_BEFORE, days, e.passes, e.heard)
    }

    /** Kept places within [withinM] of the car that are worth drawing before they are heard: the ones always or sometimes there. */
    @Synchronized
    fun near(lat: Double, lon: Double, withinM: Double, atMs: Long): List<Kept> {
        if (lat.isNaN() || lon.isNaN()) return emptyList()
        val out = ArrayList<Kept>()
        for (e in entries.values) {
            if (!e.placed || kotlin.math.abs(e.lat - lat) > BOX_DEG) continue
            if (metres(lat, lon, e.lat, e.lon) > withinM) continue
            val s = say(e.key, e.lat, e.lon, atMs)
            if (s.kind == Kind.ALWAYS_HERE || s.kind == Kind.SOMETIMES_HERE) out += Kept(e.lat, e.lon, s.kind, s.days, s.passes, s.heard)
        }
        return out
    }

    private fun closeQuiet(atMs: Long) {
        if (open.isEmpty()) return
        for (key in open.keys.toList()) {
            val o = open[key] ?: continue
            if (atMs - o.lastMs >= rules.hearingGapMs) close(key, atMs)
        }
        if (lastHeardMs.size > 2_000) lastHeardMs.values.removeAll { atMs - it > HOUR_MS }
    }

    /** A hearing is over: its strongest reading is where the router was found this time. */
    private fun close(key: String, atMs: Long) {
        val o = open.remove(key) ?: return
        if (o.n < rules.minReadings || o.lat.isNaN()) return
        val hour = o.topMs / HOUR_MS
        val e = entries[key]
        if (e == null) {
            val n = Entry(key)
            n.lat = o.lat; n.lon = o.lon; n.days = 1; n.lastDayHour = hour; n.top = o.top; n.touchedHour = hour
            entries[key] = n
            changed = true
            trim()
            return
        }
        e.touchedHour = hour
        if (!e.placed) return
        val d = metres(o.lat, o.lon, e.lat, e.lon)
        when {
            d <= rules.sameM -> {
                if (hour - e.lastDayHour >= rules.dayApartMs / HOUR_MS) {
                    e.days++; e.lastDayHour = hour; changed = true
                }
                // The strongest hearing ever was the closest pass: its place is the one kept.
                if (o.top > e.top) {
                    e.top = o.top; e.lat = o.lat; e.lon = o.lon; changed = true
                }
            }
            tooStrongFor(e, o.top, d) -> setMoves(e)
            // In between, or faintly from far off, it may have been heard from another street. Nothing is counted either way.
        }
    }

    /** A reading of [rssi] with the car [d] metres from the kept place could not have come from a router standing there. */
    private fun tooStrongFor(e: Entry, rssi: Int, d: Double): Boolean =
        d >= rules.movesM && rssi >= e.top - 20.0 * log10(d / rules.reachM)

    private fun setMoves(e: Entry) {
        e.moves = true
        e.lat = Double.NaN; e.lon = Double.NaN
        e.days = 0; e.lastDayHour = 0; e.passes = 0; e.heard = 0; e.top = -200
        passing.remove(e.key); lastPassMs.remove(e.key)
        changed = true
    }

    private fun trim() {
        if (entries.size <= rules.maxEntries) return
        val oldest = entries.values.sortedBy { it.touchedHour }.take(entries.size - rules.maxEntries)
        for (e in oldest) entries.remove(e.key)
    }

    /** The book as text, one router to a line. A router that moves has no place on its line. */
    @Synchronized
    fun encode(): String {
        val sb = StringBuilder(entries.size * 48 + 16)
        sb.append(HEAD).append('\n')
        for (e in entries.values) {
            if (e.moves) sb.append(e.key).append(",M,").append(e.touchedHour).append('\n')
            else if (e.placed) sb.append(
                String.format(Locale.US, "%s,%.5f,%.5f,%d,%d,%d,%d,%d,%d\n", e.key, e.lat, e.lon, e.days, e.lastDayHour, e.passes, e.heard, e.top, e.touchedHour)
            )
        }
        changed = false
        return sb.toString()
    }

    companion object {
        private const val HEAD = "placebook 1"
        private const val HOUR_MS = 3_600_000L
        /** A place further than this in latitude is not near: a cheap test before the distance is worked out (about 2 miles). */
        private const val BOX_DEG = 0.03

        /** A book from [encode]'s text. Lines it cannot read are left out; text of another version gives an empty book. */
        fun decode(text: String, rules: Rules = Rules()): PlaceBook {
            val book = PlaceBook(rules)
            val lines = text.lineSequence().iterator()
            if (!lines.hasNext() || lines.next().trim() != HEAD) return book
            for (line in lines) {
                val p = line.trim().split(',')
                try {
                    if (p.size == 3 && p[1] == "M" && p[0].isNotEmpty()) {
                        val e = Entry(p[0]); e.moves = true; e.touchedHour = p[2].toLong()
                        book.entries[e.key] = e
                    } else if (p.size == 9 && p[0].isNotEmpty()) {
                        val e = Entry(p[0])
                        e.lat = p[1].toDouble(); e.lon = p[2].toDouble()
                        e.days = p[3].toInt(); e.lastDayHour = p[4].toLong()
                        e.passes = p[5].toInt(); e.heard = p[6].toInt().coerceAtMost(e.passes)
                        e.top = p[7].toInt(); e.touchedHour = p[8].toLong()
                        if (e.lat.isNaN() || e.lon.isNaN() || e.lat !in -90.0..90.0 || e.lon !in -180.0..180.0 || e.days < 1) continue
                        book.entries[e.key] = e
                    }
                } catch (_: NumberFormatException) {
                    // A damaged line: that router is forgotten, the rest of the book stands.
                }
            }
            book.trim()
            return book
        }

        /** Metres between two places a few miles apart at most: flat-earth, good to a part in a thousand at that size. */
        fun metres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val k = cos(Math.toRadians((lat1 + lat2) / 2))
            return hypot((lon2 - lon1) * 111_320.0 * k, (lat2 - lat1) * 111_320.0)
        }
    }
}
