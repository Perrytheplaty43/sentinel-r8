package com.sentinelr8.engine.location

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Puts every heard source at a place on the road the car has driven, relative to the car (pure
 * Kotlin, unit tested, no Android dependencies).
 *
 * Why it works: on the test drive of 24 December 2026 the phone heard nearly every standing source
 * only when the car was almost beside it. So where the car was when it heard a source is already
 * the source's place along the road, good to a few tens of metres, and it gets better with every
 * further hearing.
 *
 * How it works: the engine keeps its own count of metres driven. For each source it remembers the
 * strongest hearing in every 5 metres of road, and puts the source at the average of those
 * places, weighted by signal strength. Keeping one hearing per 5 metres stops a long wait at a
 * red light from dragging the place towards the light. The hearings of one source form a "pass":
 * a pass ends when the car has driven 300 m without hearing the source again.
 *
 * What it states, and how sure it is: every [Pin] carries a range along the road that held the
 * source in 8 cases of 10 on the test drive. The ranges come from that drive (about 2,800 routers
 * and 1,600 Bluetooth devices, three laps of one loop; a source's place from one lap was checked
 * against its place from the other laps). Ranges set on half of the sources held the other half
 * in 79% of 6,501 cases.
 *
 * What it cannot say: how far off the road a source is, or on which side. One listener on a
 * straight road hears the same thing from a source on the left and one on the right. The pin is
 * always on the road the car drove.
 *
 * What the numbers were measured on: home routers and home devices behind walls. A source in the
 * open, such as a router on a vehicle, carries further; its ranges are wider than stated here by
 * an amount nobody has measured yet. See docs/next-feature/IDEAS.md, "What the placing engine
 * showed".
 *
 * Memory: places of earlier passes are kept only while the engine object lives. They say whether a
 * source is met again at the same place, and they let a source that was passed with a clear rise and fall be drawn
 * where it was as soon as it is heard again, before the car reaches it ([Pin.remembered]); a
 * source that has moved or travelled with the car is never drawn from memory. Do not store
 * places between drives for sources that moved: a remembered trail of one vehicle is not
 * something this app keeps.
 *
 * Clock: [onFix] and [onLook] take milliseconds on one shared clock that never jumps, such as
 * time since the phone started. Nothing here changes how an alert behaves.
 */
class SourcePlacer(private val config: Config = Config()) {

    enum class Kind { WIFI, BLUETOOTH }

    /** LIVE: the car has not yet driven [Config.passGapM] past the last hearing. PASSED: it has, and the range is the tighter one measured for finished passes. */
    enum class State { LIVE, PASSED }

    enum class Movement {
        /** Heard on one pass only, so nothing can be said. */
        FIRST_PASS,
        /** Met again within [Config.sameM] of every earlier place: it stands there. */
        SAME_PLACE,
        /** Met again further away than that, but not further than a standing source can be heard from. */
        UNSURE,
        /** Met again further away than any standing source of the test drive could be heard from, or known to have travelled with the car. */
        MOVED,
        /** Heard without a break over more road than any standing source of the test drive: it rides in the car or drives along with it. */
        WITH_CAR
    }

    data class Config(
        /** One hearing, the strongest, is kept per this much road. */
        val binM: Double = 5.0,
        /** A pass ends when the car has driven this far without hearing the source. */
        val passGapM: Double = 300.0,
        /** Two passes that put a source within this distance agree: 9 in 10 pairs of passes of one standing router were within 51 m. */
        val sameM: Double = 60.0,
        /**
         * Two passes further apart than this cannot be one standing source. Twice the longest
         * stretch of road over which one pass heard a router on the test drive (437 m). The
         * factor of two is a guess at sources in the open, which the test drive did not have.
         */
        val movedM: Double = 900.0,
        /** Heard without a break over this much road: it travels with the car. Same reasoning as [movedM]. */
        val withCarM: Double = 900.0,
        /**
         * The same for a source heard by a listening box in the car, which hears a standing source from much
         * further off than a phone does: two miles. On the first two drives on the live feed (25 and 26 December
         * 2026) the box heard a source without a break over more than 900 m of road 167 times, and at least 72 times it
         * stood: the car met it again at the same place on the way back. Over more than two miles it was 19 times,
         * and once it stood.
         */
        val withCarDenseM: Double = 3_219.0,
        /** The signal counts as falling when the latest hearing is this far below the strongest... */
        val fallingDb: Int = 6,
        /** ...and the strongest was at least this long ago. */
        val fallingAfterMs: Long = 1_500L,
        /** Speeds below this count as standing, so that a parked car does not add metres. */
        val minSpeedMps: Double = 0.5,
        /** Hearings more than this long after the last position fix are not placed. */
        val maxFixGapMs: Long = 5_000L,
        /** How much driven road is kept in memory: both limits must be passed before a fix is dropped. */
        val trackKeepM: Double = 1_500.0,
        val trackKeepMs: Long = 120_000L,
        /** The car's direction is taken over this much road. */
        val headingOverM: Double = 8.0,
        /** Earlier passes remembered per source. */
        val keepPasses: Int = 6,
        val maxSources: Int = 8_000,
        /** [pins] lists a source until the car is this far past its last hearing. */
        val showBehindM: Double = 500.0,
        /**
         * A finished pass is remembered as the place of its source when its strongest hearing was at least this
         * strong and the source was heard from at least [rememberThroughM] of road before its place to as far
         * after it. This is the rule the memory was measured with: on the out-and-back drive of 26 December
         * 2026 it kept 124 of 1,705 boxes; all were heard again on the way back, in the middle case from 340 ft
         * before the car reached them, and the place of the way out lay 37 ft from the place the way back gave.
         *
         * The level was -70 at first. Passes down to -80 were measured on the three drives of that evening against
         * marks written first: their place lay within 115 ft of the place the next pass gave for 8 pairs in 10, no
         * wider than for stronger passes on that road, and none in a hundred had gone elsewhere. That about doubles
         * what is remembered. A place kept from a pass of [rememberStrongRssi] or better keeps the tighter range
         * ([rememberLowM]); one kept only from weaker passes gets [rememberWeakLowM] to [rememberWeakHighM].
         * Passes weaker than -80 are wider (8 in 10 within 176 ft) and have no mark of their own yet.
         */
        val rememberRssi: Int = -80,
        val rememberStrongRssi: Int = -70,
        val rememberThroughM: Double = 61.0,
        /**
         * A remembered place is used only while the car is no further from it than [rememberReach] times the
         * road the source was heard over on that pass, plus [rememberSlackM]. A source heard from further off
         * than that is not where it was. On that drive the first hearing came from 0.7 of that reach in the
         * middle case and from 1.1 of it in 9 of 10; these two numbers are a guess that leaves room above that.
         */
        val rememberReach: Double = 1.5,
        val rememberSlackM: Double = 100.0,
        /**
         * Once the pass in progress has a hearing this strong, the source is near where that was heard: within
         * about 160 ft, by the bands of the drive of 25 December 2026. A remembered place further than
         * [rememberNearM] from there is given up for this pass, because the source has moved.
         */
        val rememberNearRssi: Int = -60,
        val rememberNearM: Double = 100.0,
        /**
         * The car has turned round when a point of the road it drove between [turnMinM] and [turnMaxM] ago lies
         * within [turnNearM] of it and was driven in the opposite direction, by more than [turnDeg]. Every pass
         * in progress ends there: the engine counts a pass along one line of metres driven, and after a
         * turn-round that line folds back on itself, so that a source passed just before the turn would be drawn
         * further and further behind the car while the car drives back towards it. Found on the out-and-back
         * drives of 26 December 2026, where the two worst places of all, over 2,000 ft out, were such sources.
         */
        val turnMinM: Double = 40.0,
        val turnMaxM: Double = 400.0,
        val turnNearM: Double = 25.0,
        val turnDeg: Double = 135.0,
        /**
         * The range around a remembered place, metres along the car's direction. A first range of 22 m, fitted on
         * one drive, held the place on the next drive for only 55 of 100 boxes. This one is fitted on both
         * out-and-back drives of 26 December 2026, which were of one route: 32 m either way held the place the
         * return pass gives for 80 of 100 boxes over the two, for 91 on the first drive and 67 on the second. So
         * it is "about 8 in 10, somewhere between 2 in 3 and 9 in 10" until a drive on other roads says more.
         * It was tried by how strongly the remembered pass was heard; that moves the middle of the error (41 ft
         * at -65 or stronger, 57 ft weaker) but not the width that holds 8 of 10, so there is one range.
         */
        val rememberLowM: Int = -32,
        val rememberHighM: Int = 32,
        /**
         * The range around a place remembered only from passes weaker than [rememberStrongRssi]: 40 m either way
         * held the place the next pass gave for 80 of 100 such pairs over the three drives of 26 December 2026,
         * where 32 m held 72.
         */
        val rememberWeakLowM: Int = -40,
        val rememberWeakHighM: Int = 40,
        /**
         * The course the phone reports with a fix is kept for the turn-round rule when the car is doing at least
         * this; below it a phone's course is a guess, and the last one kept stands. Over 726 miles of recorded
         * drives the rule, working out direction from positions, found 68 turn-rounds where there were none: at a
         * slow, sharp bend the position stands still for a moment while the metres driven go on. With the reported
         * course it found 28, and 36 of the 37 real ones. It sees a real one about 30 ft later; [roundBehindM]
         * covers those metres.
         */
        val courseMinSpeedMps: Double = 2.0,
        /**
         * A place is a point on the ground. When metres driven put a source more than [roundBehindM] behind the car
         * while that point lies more than [roundAwayM] off and within [roundDeg] of the car's nose, the car has come
         * round to it, and the source is drawn by where the point is. This covers the seconds after a turn-round
         * before [turnMinM] can see it, in which such a source was drawn up to 800 ft behind while 600 ft ahead,
         * and a way back that never crosses the road driven before.
         */
        val roundBehindM: Double = 30.0,
        val roundAwayM: Double = 30.0,
        val roundDeg: Double = 60.0
    )

    /**
     * One source, relative to the car at the latest position fix.
     *
     * @property lat best place of the source: a point on the road the car drove, or just ahead of the car
     * @property alongM metres along the road from the car to that place: positive ahead, negative behind
     * @property lowM nearest-behind end of the range that held the source in 8 cases of 10, same measure
     * @property highM furthest-ahead end of that range
     * @property distanceM straight line from the car to the place
     * @property bearingDeg compass direction of that line, 0 north, 90 east
     * @property relativeDeg the same direction from the car's nose: 0 ahead, 90 right, -90 left, 180 behind; null until the car has moved
     * @property roadM where the hearings put the source, in metres driven since the engine started, before the typical lead of the range is added
     * @property places stretches of 5 m of road the source was heard from on this pass
     * @property looks hearings on this pass
     * @property earlierPasses passes of this source before this one
     * @property fromLastPlaceM how far this pass puts it from where the pass before put it
     * @property sinceLastMs time between the strongest hearing of the pass before and of this one; for a remembered place, since the pass it is remembered from
     * @property remembered the place is where an earlier pass put the source, not where this pass's own hearings put it: the source was passed closely before and is being heard again
     * @property acrossM for a remembered place, metres to the right of the line the car is driving along (negative: left); otherwise 0, since a pass by itself says nothing across the road
     */
    data class Pin(
        val id: String,
        val kind: Kind,
        val state: State,
        val lat: Double,
        val lon: Double,
        val alongM: Double,
        val lowM: Double,
        val highM: Double,
        val distanceM: Double,
        val bearingDeg: Double,
        val relativeDeg: Double?,
        val roadM: Double,
        val places: Int,
        val looks: Int,
        val strongestRssi: Int,
        val movement: Movement,
        val earlierPasses: Int,
        val fromLastPlaceM: Double?,
        val sinceLastMs: Long?,
        val remembered: Boolean = false,
        val acrossM: Double = 0.0
    )

    /**
     * One pass of one source, as remembered.
     *
     * @property roadM the place, in metres driven since the engine started
     * @property middleM typical distance of the source ahead of [roadM] for finished passes of this kind
     * @property lowM range around [roadM] that held the source in 8 cases of 10 (negative: behind)
     * @property fromRoadM first and [toRoadM] last metre of road the source was heard from
     * @property weight sum of the signal powers that went into the place, for averaging passes
     * @property withCar the source travelled with the car on this pass, so it has no place
     * @property closed false for the pass still in progress
     */
    data class Pass(
        val lat: Double,
        val lon: Double,
        val roadM: Double,
        val middleM: Int,
        val lowM: Int,
        val highM: Int,
        val fromRoadM: Double,
        val toRoadM: Double,
        val atMs: Long,
        val firstAtMs: Long,
        val lastAtMs: Long,
        val places: Int,
        val looks: Int,
        val strongestRssi: Int,
        val weight: Double,
        val withCar: Boolean,
        val closed: Boolean
    )

    /** Typical place of the source relative to where the hearings put it, and the range that held it in 8 cases of 10. Metres along the road, positive ahead. */
    data class Range(val middleM: Int, val lowM: Int, val highM: Int)

    private class Fix(var tMs: Long, var odo: Double, var lat: Double, var lon: Double, var course: Double = Double.NaN)
    private class Bin(var rssi: Int, var odo: Double)

    private class Live(val firstAtMs: Long, odo: Double) {
        val bins = HashMap<Long, Bin>()
        var looks = 0
        var strongest = Int.MIN_VALUE
        var strongestAtMs = 0L
        var lastRssi = 0
        var lastAtMs = 0L
        var lastOdo = odo
        var lowOdo = odo
        var highOdo = odo
        var withCar = false
        var rawOdo = odo
        var weight = 0.0
        var lat = Double.NaN
        var lon = Double.NaN
    }

    private class Source(val kind: Kind) {
        var live: Live? = null
        val past = ArrayDeque<Pass>()
        var mover = false
    }

    private val track = ArrayDeque<Fix>()
    private var odo = 0.0
    private var lastSpeed = 0.0

    /** The course last reported by the phone while the car was moving; NaN until there has been one. */
    private var keptCourse = Double.NaN

    /** Metres driven at the point where the car last turned round; null if it has not. */
    private var turnOdo: Double? = null
    private var turnsFound = 0
    private var turnFoundAtMs = 0L

    /**
     * How often the car has been found to turn round since the engine started, and the clock of the fix at which
     * the latest was found (0: never). For the developer's screen and the recording, so that a turn-round found at
     * an ordinary corner can be seen as it happens; nothing is placed by them.
     */
    val turnRounds: Int @Synchronized get() = turnsFound
    val lastTurnAtMs: Long @Synchronized get() = turnFoundAtMs

    /** Sources whose place is kept from an earlier pass of this drive and may be drawn from it when they are heard again. */
    val memoryPlaces: Int @Synchronized get() = sources.values.count { s -> !s.mover && s.past.any { memorable(it) } }
    private val sources = object : LinkedHashMap<String, Source>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Source>?): Boolean = size > config.maxSources
    }

    /** Metres driven since the engine started, at the latest position fix. */
    val drivenM: Double @Synchronized get() = odo

    /**
     * Metres driven at a moment, in the same count the places are kept in; null when no position fix covers that
     * moment. Anything set against a place must be taken from this count and no other: a count summed from the
     * distances between fixes runs a little longer than this one, which is summed from the speeds.
     */
    @Synchronized
    fun drivenAt(tMs: Long): Double? = odoAt(tMs)

    internal val trackSize: Int @Synchronized get() = track.size
    internal val sourceCount: Int @Synchronized get() = sources.size

    /**
     * A position fix of the car. Fixes that are not later than the one before are ignored. [courseDeg] is the
     * direction of travel the phone reports with the fix, if it reports one; see [Config.courseMinSpeedMps].
     */
    @Synchronized
    fun onFix(tMs: Long, lat: Double, lon: Double, speedMps: Double, courseDeg: Double? = null) {
        val v = if (speedMps >= config.minSpeedMps) speedMps else 0.0
        val last = track.lastOrNull()
        if (last != null) {
            val dt = tMs - last.tMs
            if (dt <= 0L) return
            odo += if (dt <= config.maxFixGapMs) (v + lastSpeed) / 2.0 * dt / 1000.0 else distanceM(last.lat, last.lon, lat, lon)
        }
        lastSpeed = v
        if (courseDeg != null && !courseDeg.isNaN() && speedMps >= config.courseMinSpeedMps) keptCourse = courseDeg
        val n = track.size
        if (last != null && n >= 2 && odo - track[n - 2].odo < STILL_M) {
            // Standing: keep only the first and the latest fix of the stop, however long it lasts.
            last.tMs = tMs; last.odo = odo; last.lat = lat; last.lon = lon; last.course = keptCourse
        } else {
            track.addLast(Fix(tMs, odo, lat, lon, keptCourse))
        }
        while (track.size > 2 && odo - track[1].odo > config.trackKeepM && tMs - track[1].tMs > config.trackKeepMs) track.removeFirst()
        findTurn()
    }

    /**
     * One hearing of a source. [heardAtMs] is when the radio heard it, which for Wi-Fi is seconds
     * before the result reaches the app; the source is placed where the car was at that moment.
     * Returns the source's pin, or null when the car's position at that moment is not known.
     */
    @Synchronized
    fun onLook(id: String, kind: Kind, rssi: Int, heardAtMs: Long, dense: Boolean = false): Pin? {
        val o = odoAt(heardAtMs) ?: return null
        val s = sources.getOrPut(id) { Source(kind) }
        var c = s.live
        val turn = turnOdo
        if (c != null && turn != null && !c.withCar) {
            // A late result from before the turn-round, for a pass begun after it: it belongs to the pass that has ended.
            if (o <= turn && c.lowOdo > turn) return pin(id, s, c)
            // Heard again after the car turned round: what was heard before the turn is a finished pass.
            if (o > turn && c.highOdo <= turn) {
                close(s, c)
                c = null
            }
        }
        if (c != null && abs(o - c.lastOdo) > config.passGapM) {
            close(s, c)
            c = null
        }
        if (c == null) {
            c = Live(heardAtMs, o)
            s.live = c
        }
        if (!c.withCar) {
            val key = floor(o / config.binM).toLong()
            val b = c.bins[key]
            if (b == null) c.bins[key] = Bin(rssi, o) else if (rssi > b.rssi) { b.rssi = rssi; b.odo = o }
        }
        c.looks++
        c.lastOdo = o
        c.lastRssi = rssi
        c.lastAtMs = heardAtMs
        c.lowOdo = min(c.lowOdo, o)
        c.highOdo = max(c.highOdo, o)
        if (rssi >= c.strongest) { c.strongest = rssi; c.strongestAtMs = heardAtMs }
        if (!c.withCar && c.highOdo - c.lowOdo >= (if (dense) config.withCarDenseM else config.withCarM)) {
            c.withCar = true
            c.bins.clear()
            s.mover = true
        }
        if (!c.withCar) {
            var sum = 0.0
            var w = 0.0
            for (b in c.bins.values) {
                val p = 10.0.pow(b.rssi / 10.0)
                sum += p * b.odo
                w += p
            }
            c.rawOdo = sum / w
            c.weight = w
            placeAt(c.rawOdo)?.let { c.lat = it[0]; c.lon = it[1] }
            if (!c.lat.isNaN()) {
                for (p in s.past) if (!p.withCar && distanceM(c.lat, c.lon, p.lat, p.lon) > config.movedM) s.mover = true
            }
        }
        return pin(id, s, c)
    }

    /** The pin of one source as it stands now, or null if it was never heard. */
    @Synchronized
    fun pinOf(id: String): Pin? {
        val s = sources[id] ?: return null
        return pin(id, s, s.live ?: return null)
    }

    /** Every source the car is within [Config.showBehindM] of its last hearing, nearest first. */
    @Synchronized
    fun pins(): List<Pin> {
        val out = ArrayList<Pin>()
        for ((id, s) in sources) {
            val c = s.live ?: continue
            if (odo - c.lastOdo <= config.showBehindM) out += pin(id, s, c)
        }
        out.sortBy { abs(it.alongM) }
        return out
    }

    /** The remembered passes of one source, oldest first; the last one is the pass in progress. */
    @Synchronized
    fun passesOf(id: String): List<Pass> {
        val s = sources[id] ?: return emptyList()
        val out = ArrayList<Pass>(s.past)
        s.live?.let { out += record(s.kind, it, closed = false) }
        return out
    }

    /** Forgets everything, for the end of a drive. */
    @Synchronized
    fun clear() {
        track.clear()
        sources.clear()
        odo = 0.0
        lastSpeed = 0.0
        keptCourse = Double.NaN
        turnOdo = null
        turnsFound = 0
        turnFoundAtMs = 0L
    }

    private fun close(s: Source, c: Live) {
        s.past.addLast(record(s.kind, c, closed = true))
        while (s.past.size > config.keepPasses) s.past.removeFirst()
    }

    private fun record(kind: Kind, c: Live, closed: Boolean): Pass {
        val r = rangeFor(kind, c.bins.size, c.looks, c.strongest, falling = false, passed = true)
        return Pass(
            lat = c.lat, lon = c.lon, roadM = c.rawOdo, middleM = r.middleM, lowM = r.lowM, highM = r.highM,
            fromRoadM = c.lowOdo, toRoadM = c.highOdo, atMs = c.strongestAtMs, firstAtMs = c.firstAtMs, lastAtMs = c.lastAtMs,
            places = c.bins.size, looks = c.looks, strongestRssi = c.strongest, weight = c.weight, withCar = c.withCar, closed = closed
        )
    }

    private fun pin(id: String, s: Source, c: Live): Pin {
        val car = track.last()
        val heading = heading()
        val earlier = s.past.size
        if (c.withCar) {
            return Pin(
                id, s.kind, State.LIVE, car.lat, car.lon, 0.0, 0.0, 0.0, 0.0, heading ?: 0.0, heading?.let { 0.0 }, odo,
                0, c.looks, c.strongest, Movement.WITH_CAR, earlier, null, null
            )
        }
        val passed = odo - c.lastOdo > config.passGapM
        val falling = c.lastRssi <= c.strongest - config.fallingDb && c.lastAtMs - c.strongestAtMs >= config.fallingAfterMs
        val r = rangeFor(s.kind, c.bins.size, c.looks, c.strongest, falling, passed)
        val bestOdo = c.rawOdo + r.middleM
        val at = placeAt(bestOdo) ?: doubleArrayOf(c.lat, c.lon)
        val lat = if (at[0].isNaN()) car.lat else at[0]
        val lon = if (at[1].isNaN()) car.lon else at[1]
        val bearing = bearingDeg(car.lat, car.lon, lat, lon)
        var far = 0.0
        var fromLast: Double? = null
        var sinceLast: Long? = null
        var placed = 0
        if (!c.lat.isNaN()) {
            for (p in s.past) {
                if (p.withCar) continue
                val d = distanceM(c.lat, c.lon, p.lat, p.lon)
                far = max(far, d)
                fromLast = d
                sinceLast = c.strongestAtMs - p.atMs
                placed++
            }
        }
        val movement = when {
            s.mover -> Movement.MOVED
            placed == 0 -> Movement.FIRST_PASS
            far <= config.sameM -> Movement.SAME_PLACE
            else -> Movement.UNSURE
        }
        val m = if (passed) null else remembered(s, c, car)
        if (m != null) {
            // Heard again and not yet passed: this pass's own hearings only say "near". Where it was says more.
            val d = distanceM(car.lat, car.lon, m.lat, m.lon)
            val b = bearingDeg(car.lat, car.lon, m.lat, m.lon)
            val rel = heading?.let { normalise(b - it) }
            val along = if (rel == null) d else d * cos(Math.toRadians(rel))
            val across = if (rel == null) 0.0 else d * sin(Math.toRadians(rel))
            return Pin(
                id = id, kind = s.kind, state = State.LIVE, lat = m.lat, lon = m.lon,
                alongM = along,
                lowM = along + if (m.strong) config.rememberLowM else config.rememberWeakLowM,
                highM = along + if (m.strong) config.rememberHighM else config.rememberWeakHighM,
                distanceM = d, bearingDeg = b, relativeDeg = rel, roadM = c.rawOdo,
                places = c.bins.size, looks = c.looks, strongestRssi = c.strongest, movement = movement,
                earlierPasses = earlier, fromLastPlaceM = fromLast, sinceLastMs = c.lastAtMs - m.atMs,
                remembered = true, acrossM = across
            )
        }
        val turn = turnOdo
        val turned = turn != null && c.highOdo <= turn && odo > turn
        if (turned || cameRound(car, heading, bestOdo, lat, lon, bearing)) {
            // Heard before the car turned round and not since, or the car has come round to it some other way.
            // Metres driven no longer say where it is; the place itself does.
            val d = distanceM(car.lat, car.lon, lat, lon)
            val rel = heading?.let { normalise(bearing - it) }
            val along = if (rel == null) d else d * cos(Math.toRadians(rel))
            // The car drives that road the other way now: what lay beyond the place then lies before it now.
            return Pin(
                id = id, kind = s.kind, state = if (passed) State.PASSED else State.LIVE, lat = lat, lon = lon,
                alongM = along, lowM = along - (r.highM - r.middleM), highM = along - (r.lowM - r.middleM),
                distanceM = d, bearingDeg = bearing, relativeDeg = rel, roadM = c.rawOdo,
                places = c.bins.size, looks = c.looks, strongestRssi = c.strongest, movement = movement,
                earlierPasses = earlier, fromLastPlaceM = fromLast, sinceLastMs = sinceLast
            )
        }
        return Pin(
            id = id, kind = s.kind, state = if (passed) State.PASSED else State.LIVE, lat = lat, lon = lon,
            alongM = bestOdo - odo, lowM = c.rawOdo + r.lowM - odo, highM = c.rawOdo + r.highM - odo,
            distanceM = distanceM(car.lat, car.lon, lat, lon), bearingDeg = bearing,
            relativeDeg = heading?.let { normalise(bearing - it) }, roadM = c.rawOdo,
            places = c.bins.size, looks = c.looks, strongestRssi = c.strongest, movement = movement,
            earlierPasses = earlier, fromLastPlaceM = fromLast, sinceLastMs = sinceLast
        )
    }

    /**
     * Whether the car has come round to a place that metres driven put behind it: the place lies ahead of the nose,
     * by the road just driven and by the phone's reported course alike. See [Config.roundBehindM].
     */
    private fun cameRound(car: Fix, heading: Double?, placeOdo: Double, lat: Double, lon: Double, bearing: Double): Boolean {
        if (heading == null || placeOdo - odo >= -config.roundBehindM) return false
        if (distanceM(car.lat, car.lon, lat, lon) <= config.roundAwayM) return false
        if (abs(normalise(bearing - heading)) > config.roundDeg) return false
        return car.course.isNaN() || abs(normalise(bearing - car.course)) <= config.roundDeg
    }

    private class Memory(val lat: Double, val lon: Double, val atMs: Long, val strong: Boolean)

    /** Whether a finished pass is good enough to remember its place by; see [Config.rememberRssi]. */
    private fun memorable(p: Pass): Boolean {
        if (p.withCar || p.lat.isNaN() || p.strongestRssi < config.rememberRssi) return false
        val place = p.roadM + p.middleM
        return place - p.fromRoadM >= config.rememberThroughM && p.toRoadM - place >= config.rememberThroughM
    }

    /**
     * Where earlier passes put this source, if it may be drawn there now; null otherwise. The place is that of
     * the latest pass good enough to remember, averaged with every other such pass that agrees with it; where
     * any of those was a strong pass ([Config.rememberStrongRssi]) only the strong ones give the place, since a
     * range was measured for each kind and not for a mix. It is not used for a source that has moved or
     * travelled with the car, nor while the car is further from it than the source could be heard from before,
     * nor once the pass in progress has itself come close to the source somewhere else.
     */
    private fun remembered(s: Source, c: Live, car: Fix): Memory? {
        if (s.mover || c.withCar) return null
        var last: Pass? = null
        for (p in s.past) if (memorable(p)) last = p
        if (last == null) return null
        var strong = false
        for (p in s.past) {
            if (memorable(p) && p.strongestRssi >= config.rememberStrongRssi && distanceM(p.lat, p.lon, last.lat, last.lon) <= config.sameM) strong = true
        }
        var lat = 0.0
        var lon = 0.0
        var n = 0
        for (p in s.past) {
            if (!memorable(p) || distanceM(p.lat, p.lon, last.lat, last.lon) > config.sameM) continue
            if (strong && p.strongestRssi < config.rememberStrongRssi) continue
            lat += p.lat; lon += p.lon; n++
        }
        lat /= n
        lon /= n
        val place = last.roadM + last.middleM
        val reach = max(place - last.fromRoadM, last.toRoadM - place)
        if (distanceM(car.lat, car.lon, lat, lon) > reach * config.rememberReach + config.rememberSlackM) return null
        if (c.strongest >= config.rememberNearRssi && !c.lat.isNaN() && distanceM(c.lat, c.lon, lat, lon) > config.rememberNearM) return null
        return Memory(lat, lon, last.atMs, strong)
    }

    /** Looks for a turn-round at the latest fix, and ends there every pass that was in progress; see [Config.turnMinM]. */
    private fun findTurn() {
        val car = track.lastOrNull() ?: return
        val h = directionAt(track.size - 1) ?: return
        var best = -1
        var bestD = config.turnNearM
        for (i in track.size - 2 downTo 0) {
            val p = track[i]
            val back = car.odo - p.odo
            if (back < config.turnMinM) continue
            if (back > config.turnMaxM) break
            val d = distanceM(car.lat, car.lon, p.lat, p.lon)
            if (d > bestD) continue
            val dir = directionAt(i) ?: continue
            if (abs(normalise(dir - h)) < config.turnDeg) continue
            best = i
            bestD = d
        }
        if (best < 0) return
        val apex = (car.odo + track[best].odo) / 2.0
        val before = turnOdo
        // The same turn is found again at every fix while the car drives back along the road it came by.
        if (before != null && apex - before < config.turnMinM) return
        turnOdo = apex
        turnsFound++
        turnFoundAtMs = car.tMs
        for (s in sources.values) {
            val c = s.live ?: continue
            if (!c.withCar) splitAt(s, c, apex)
        }
    }

    /**
     * Direction of travel at a point of the kept road: the course the phone reported there, or, where it has never
     * reported one, worked out over the [Config.headingOverM] before the point, twice over for steadiness; null near
     * the start of the road.
     */
    private fun directionAt(i: Int): Double? {
        val at = track[i]
        if (!at.course.isNaN()) return at.course
        for (j in i - 1 downTo 0) {
            val p = track[j]
            if (at.odo - p.odo >= 2.0 * config.headingOverM) return bearingDeg(p.lat, p.lon, at.lat, at.lon)
        }
        return null
    }

    /**
     * Ends the part of a pass that was heard before the car turned round at [apex] metres driven. What was heard
     * since the turn begins a new pass. A pass with nothing heard since the turn is left as it is: it ends when
     * the source is next heard ([onLook]), and until then it is drawn by its place and not by metres driven ([pin]).
     */
    private fun splitAt(s: Source, c: Live, apex: Double) {
        if (c.lowOdo > apex) return
        var firstAfter = Double.MAX_VALUE
        for (b in c.bins.values) if (b.odo > apex) firstAfter = min(firstAfter, b.odo)
        if (firstAfter == Double.MAX_VALUE) return
        val n = Live(timeAt(firstAfter) ?: c.lastAtMs, firstAfter)
        val it = c.bins.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (e.value.odo > apex) { n.bins[e.key] = e.value; it.remove() }
        }
        n.lastRssi = c.lastRssi
        n.lastAtMs = c.lastAtMs
        if (c.bins.isEmpty()) {
            // Every place it was heard from lies after the turn: it is one pass, begun there.
            n.looks = c.looks
            settle(n)
            n.lastOdo = n.highOdo
            s.live = n
            return
        }
        // Hearings are not kept one by one: they are shared out by the places each part was heard from.
        val share = n.bins.size.toDouble() / (n.bins.size + c.bins.size)
        n.looks = max(1, (c.looks * share + 0.5).toInt())
        c.looks = max(1, c.looks - n.looks)
        settle(n)
        n.lastOdo = n.highOdo
        settle(c)
        var lastBin: Bin? = null
        for (b in c.bins.values) if (lastBin == null || b.odo > lastBin.odo) lastBin = b
        c.lastOdo = c.highOdo
        c.lastRssi = lastBin?.rssi ?: c.strongest
        c.lastAtMs = timeAt(c.highOdo) ?: c.strongestAtMs
        close(s, c)
        s.live = n
    }

    /** Works a pass's strongest hearing, its ends and its place out again from the places it was heard from, after some were taken away. */
    private fun settle(c: Live) {
        var top: Bin? = null
        var low = Double.MAX_VALUE
        var high = -Double.MAX_VALUE
        var sum = 0.0
        var w = 0.0
        for (b in c.bins.values) {
            if (top == null || b.rssi > top.rssi) top = b
            low = min(low, b.odo)
            high = max(high, b.odo)
            val p = 10.0.pow(b.rssi / 10.0)
            sum += p * b.odo
            w += p
        }
        if (top == null) return
        c.strongest = top.rssi
        c.strongestAtMs = timeAt(top.odo) ?: c.strongestAtMs
        c.lowOdo = low
        c.highOdo = high
        c.rawOdo = sum / w
        c.weight = w
        c.lat = Double.NaN
        c.lon = Double.NaN
        placeAt(c.rawOdo)?.let { c.lat = it[0]; c.lon = it[1] }
    }

    /** The moment the car had driven [odoM] metres, by the fixes; null for a count the kept road does not cover. */
    private fun timeAt(odoM: Double): Long? {
        val first = track.firstOrNull() ?: return null
        val last = track.last()
        if (odoM < first.odo || odoM > last.odo) return null
        var lo = 0
        var hi = track.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (track[mid].odo <= odoM) lo = mid else hi = mid
        }
        val a = track[lo]
        val b = track[hi]
        val f = if (b.odo > a.odo) (odoM - a.odo) / (b.odo - a.odo) else 0.0
        return a.tMs + (f * (b.tMs - a.tMs)).toLong()
    }

    /** Metres driven at a moment, between two fixes or up to [Config.maxFixGapMs] after the last one. */
    private fun odoAt(tMs: Long): Double? {
        val first = track.firstOrNull() ?: return null
        val last = track.last()
        if (tMs < first.tMs || tMs > last.tMs + config.maxFixGapMs) return null
        if (tMs >= last.tMs) return last.odo + lastSpeed * (tMs - last.tMs) / 1000.0
        var lo = 0
        var hi = track.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (track[mid].tMs <= tMs) lo = mid else hi = mid
        }
        val a = track[lo]
        val b = track[hi]
        return a.odo + (tMs - a.tMs).toDouble() / (b.tMs - a.tMs) * (b.odo - a.odo)
    }

    /** The point of the driven road at a metre count, or straight ahead of the car for a count not yet driven. */
    private fun placeAt(odoM: Double): DoubleArray? {
        val first = track.firstOrNull() ?: return null
        val last = track.last()
        if (odoM < first.odo) return null
        if (odoM >= last.odo) {
            val ahead = odoM - last.odo
            val h = heading()
            if (ahead < STILL_M || h == null) return doubleArrayOf(last.lat, last.lon)
            return moved(last.lat, last.lon, h, ahead)
        }
        var lo = 0
        var hi = track.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (track[mid].odo <= odoM) lo = mid else hi = mid
        }
        val a = track[lo]
        val b = track[hi]
        val f = if (b.odo > a.odo) (odoM - a.odo) / (b.odo - a.odo) else 0.0
        return doubleArrayOf(a.lat + f * (b.lat - a.lat), a.lon + f * (b.lon - a.lon))
    }

    /** Direction of travel over the last [Config.headingOverM] of road, or null before the car has moved that far. */
    private fun heading(): Double? {
        val last = track.lastOrNull() ?: return null
        for (i in track.size - 2 downTo 0) {
            val p = track[i]
            if (last.odo - p.odo >= config.headingOverM) return bearingDeg(p.lat, p.lon, last.lat, last.lon)
        }
        return null
    }

    companion object {
        private const val STILL_M = 0.01
        private const val EARTH_M = 6_371_000.0

        /**
         * The range table, measured on the drive of 24 December 2026 from every standing source
         * that was heard on more than one lap. "Places" are stretches of 5 m of road the source
         * was heard from. While a source is being heard its place is typically a little ahead of
         * where the hearings put it, because the car has not reached it yet; after the pass the
         * middle is at zero.
         */
        fun rangeFor(kind: Kind, places: Int, looks: Int, strongestRssi: Int, falling: Boolean, passed: Boolean): Range = when (kind) {
            Kind.WIFI -> when {
                passed && places <= 1 -> when {
                    strongestRssi >= -70 -> Range(1, -27, 23)
                    strongestRssi >= -80 -> Range(-1, -31, 28)
                    strongestRssi >= -88 -> Range(0, -36, 39)
                    else -> Range(1, -65, 58)
                }
                passed && places == 2 -> Range(-1, -32, 28)
                passed -> Range(0, -22, 25)
                places <= 1 -> when {
                    strongestRssi >= -70 -> Range(5, -22, 38)
                    strongestRssi >= -80 -> Range(10, -24, 54)
                    strongestRssi >= -88 -> Range(11, -26, 74)
                    else -> Range(20, -57, 93)
                }
                places == 2 -> if (falling) Range(7, -22, 39) else Range(6, -22, 53)
                else -> if (falling) Range(1, -16, 26) else Range(8, -17, 44)
            }
            Kind.BLUETOOTH -> when {
                passed && places <= 1 -> Range(-10, -58, 9)
                passed && places <= 3 -> Range(-3, -20, 9)
                passed -> Range(0, -10, 11)
                looks <= 1 -> Range(14, -11, 38)
                places <= 1 -> Range(12, -1, 36)
                places <= 3 -> Range(11, -3, 31)
                else -> if (falling) Range(2, -10, 15) else Range(8, -3, 23)
            }
        }

        /**
         * One name for the networks of one box. A router's radios for the two Wi-Fi bands usually
         * have addresses that differ only in the last digit, and a second network sent by the
         * same radio (a guest or passenger network beside the main one) usually differs only in
         * the first byte. Both are dropped. The range table was measured with every radio counted
         * by itself. Counted together, on the 700 passes of 25 December 2026 that a second
         * receiver gave the true place for, the pins came out better, not worse: beyond 197 ft in
         * 30 passes where it had been 55, and the stated range held in 78 of 100 where it had
         * been 73. A vehicle router seen that day gave 24 readings this way and 9 by its one name.
         */
        fun boxKey(address: String): String {
            val a = address.trim().uppercase()
            return if (a.length == 17) a.substring(3, 16) else a.dropLast(1)
        }

        internal fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val p1 = Math.toRadians(lat1)
            val p2 = Math.toRadians(lat2)
            val dp = p2 - p1
            val dl = Math.toRadians(lon2 - lon1)
            val h = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
            return 2 * EARTH_M * asin(min(1.0, sqrt(h)))
        }

        internal fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val p1 = Math.toRadians(lat1)
            val p2 = Math.toRadians(lat2)
            val dl = Math.toRadians(lon2 - lon1)
            val y = sin(dl) * cos(p2)
            val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
            return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
        }

        /** The point [metres] from a point in a compass direction. Flat-ground arithmetic, good to centimetres over a kilometre. */
        internal fun moved(lat: Double, lon: Double, bearingDeg: Double, metres: Double): DoubleArray {
            val b = Math.toRadians(bearingDeg)
            val dLat = metres * cos(b) / EARTH_M
            val dLon = metres * sin(b) / (EARTH_M * cos(Math.toRadians(lat)))
            return doubleArrayOf(lat + Math.toDegrees(dLat), lon + Math.toDegrees(dLon))
        }

        private fun normalise(deg: Double): Double {
            var d = deg % 360.0
            if (d > 180.0) d -= 360.0
            if (d <= -180.0) d += 360.0
            return d
        }
    }
}
