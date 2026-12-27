package com.sentinelr8.engine.location

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The developer's pin board: feeds a [SourcePlacer] and turns what it knows into the few rows a
 * crude screen panel shows (pure Kotlin, unit tested, no Android dependencies).
 *
 * It also runs the transmitter test. The driver puts a transmitter (a second phone with its
 * hotspot on) at a spot, holds this phone against it and asks for a mark. The board takes the
 * strongest Wi-Fi source of the last minute as the transmitter and the average of ten seconds of
 * position fixes as its true place. From then on it shows the true place beside the engine's
 * pin, and counts the passes. The truth is what the recordings of 24 December 2026 lacked.
 *
 * Wi-Fi sources are named by [SourcePlacer.boxKey], so that the radios of one box count as one
 * source. The engine's range table was measured with every radio by itself; the transmitter
 * test grades the engine as it is fed here.
 */
class SourcePinBoard(private val placer: SourcePlacer = SourcePlacer(), private val config: Config = Config()) {

    data class Config(
        /** A mark is refused above this speed: nothing is operated while the car moves. */
        val standingMps: Double = 1.5,
        /**
         * The transmitter must be at least this strong, so that another network is not marked by
         * mistake. Measured on a desk on 24 December 2026: with the two phones touching the
         * transmitter read about -10, and the strongest other network in the room -35. So a mark
         * asks for the phones to be held together.
         */
        val markMinRssi: Int = -30,
        /**
         * How far back the strongest hearing is looked for when a mark is asked for. A standing
         * phone gets a new reading of one network only every ten seconds or so, with gaps of up to
         * a minute (same desk, same evening): with 15 seconds a reading of the transmitter was on
         * hand in only 62 of 100 moments, with 60 seconds in 99.
         */
        val markFreshMs: Long = 60_000L,
        /** Position fixes are averaged over this long for the true place. */
        val markCollectMs: Long = 10_000L,
        val markMinFixes: Int = 5,
        /** A mark is refused when the fixes are worse than this. */
        val markMaxAccuracyM: Double = 12.0,
        /**
         * How late this phone stamps a Wi-Fi hearing. The phone gives every result of one scan the
         * same time, and that time is about three seconds after the radio heard it. Found on the
         * drive of 25 December 2026, the first one that passed the same networks in both
         * directions: each direction put a network past its place, so the two places of one
         * network lay 290 ft apart in the middle case, further apart the faster the car. With
         * every stamp taken three seconds earlier they lay 80 ft apart, with no lean left at any
         * speed; 2.5 and 3.5 seconds were both worse. The drive of 23 December gave the same
         * three seconds. Bluetooth hearings carry their own times and showed no such lean. Laps
         * driven in one direction, as on 24 December, cannot show it: every lap is late alike.
         */
        val wifiStampLateMs: Long = 3_000L,
        /**
         * A source whose level stays within [withYouBandDb] while the car covers [withYouM]
         * (1,000 ft) is moving along with the car: a standing source cannot hold its level on a
         * road that leads past it. From the one known case, a bus that drove ahead of the car on
         * 25 December 2026: its level held over 2,000 ft of driving, where 8 of the 243 other
         * boxes with enough readings held theirs over 1,000 ft. Experimental.
         */
        val withYouBandDb: Int = 8,
        val withYouM: Double = 305.0,
        val withYouMinLooks: Int = 5,
        /**
         * The same rule for a source heard by a listening box in the car, which hears much farther and many times
         * as often as the phone: there it needs a mile, not 1,000 ft. On the drive of 25 December 2026, replayed
         * on the box's readings, 1,000 ft labelled 186 of 6,337 boxes on one leg, nearly all of them standing
         * sources heard from far off on a fast road, and a bus that stood at a light. A mile labelled 5, among
         * them the one known true case, a patrol car that followed for two miles and then overtook.
         */
        val withYouDenseM: Double = 1_609.0,
        /**
         * A source that has held its level and then rises this far above it is being passed after all: it was
         * a standing source heard from afar, and the label is taken back.
         */
        val withYouRiseDb: Int = 12,
        /**
         * How late a listening box's readings lie against the phone's position fixes: nothing to correct. On the
         * first two drives on the live feed (25 and 26 December 2026; 1,884 and 2,265 networks seen from both
         * directions) the places leaned 15 and 21 ft backward at every speed, which is not a time error; fitted
         * as time it is a tenth of a second, early on one drive and late on the other. A value of 0.9 s stood
         * here for a few hours: it came from a drive on which a laptop tied the two clocks, and was that tie's
         * own lag. Kept as a setting for a listener that does stamp late.
         */
        val listenerStampLateMs: Long = 0L,
        /**
         * A listening box's source counts as not yet passed while the strongest level of its last
         * [approachRecentMs] is less than this far under the strongest of the pass. Until then its range is
         * stretched to [approachBand]. Experimental.
         */
        val approachFallenDb: Int = 6,
        val approachRecentMs: Long = 2_000L,
        /** Hearings of one source further apart than this belong to different passes. */
        val passGapMs: Long = 20_000L,
        /** An open or passenger-named network of the same box counts for this long. */
        val publicFreshMs: Long = 10 * 60_000L,
        /** From this share on, the side guess is drawn as a side; below it the panel says it cannot tell. */
        val sideSureShare: Double = 0.75,
        /**
         * The strip shows sources from this far behind the car (300 ft)...
         * Until 26 December 2026 it ran from 500 ft behind to 300 ft ahead, when nothing was known of a source before
         * the car reached it. A source drawn from memory is known well before, so most of the strip now lies ahead.
         */
        val stripBehindM: Double = 91.44,
        /** ...to this far ahead (800 ft). */
        val stripAheadM: Double = 243.84,
        val maxDots: Int = 80,
        val maxRows: Int = 2,
        /**
         * After the car has not moved for this long, every placed source is forgotten: a new drive
         * starts with an empty road. The places of earlier passes are for telling "same place"
         * from "elsewhere" within one outing, never a record of where a source was on other days.
         */
        val forgetAfterMs: Long = 30 * 60_000L,
        /**
         * A position fix the phone itself calls worse than this (164 ft) is still used, since a rough place beats
         * none, but the map says so. On the last recording of 26 December 2026 the fixes were good to 281 ft in
         * the middle case for twenty minutes, and for three and a half of them there was none at all, while the
         * map drew its places as if nothing were wrong.
         */
        val roughFixM: Double = 50.0,
        /** A hearing set beside the listening box waits this long for the car to pass its source; then it is dropped unjudged. */
        val endsJudgeWithinMs: Long = 180_000L,
        /** The waiting hearings are looked through this often; a source is not passed any sooner than that. */
        val endsJudgeEveryMs: Long = 5_000L,
        /** No more than this many hearings wait at once. */
        val endsWaitingMax: Int = 1_500,
        /** Only a source the car passed at this level or stronger is used to judge hearings: its place is the surest. */
        val endsCloseRssi: Int = -70,
        /** A hearing is judged when its source lay between these two distances along the road, ahead or behind: 100 and 500 ft. */
        val endsNearM: Double = 30.5,
        val endsFarM: Double = 152.4,
        /**
         * Only a source the car drove right through the range of is used: heard from at least this far before its
         * place and at least this far after. One heard from where the car was parked and then left behind has a
         * place that means little, and on the first replay such sources hid a difference that was there.
         */
        val endsThroughM: Double = 60.0,
        /** A hearing is judged against a pass only if it was made no more than this long before the pass's first or after its last hearing. */
        val endsPassSlackMs: Long = 2_000L,
        /** A remembered place this far or more off the line the car is driving along is drawn on its side of the road; nearer than that it is on the road, as far as anyone can tell. */
        val rememberAcrossM: Double = 15.0,
        /** A timed place nearer the car's line than this is on the road, as far as anyone can tell; further behind than [timedPassedM] it is passed. */
        val timedOnRoadM: Int = 5,
        val timedPassedM: Double = 15.0
    )

    /** A source the app is showing as an alert right now. */
    data class Alert(val address: String, val wifi: Boolean, val label: String)

    /** One source: metres along the road from the car (positive ahead), its range, and what is known of earlier passes. The screen words them in feet, see [where]. */
    data class Row(
        val label: String, val alongM: Int, val lowM: Int, val highM: Int, val passed: Boolean, val note: String,
        /** The box's name, for the recording. */
        val key: String = "",
        /** Metres of driving over which its level held, when that is far enough to say it moves with the car; otherwise 0. */
        val withYouM: Int = 0,
        /** What kind of vehicle it probably is, when something says so; otherwise empty. */
        val tag: String = "",
        /** The side guess: -1 left of the road, +1 right, 0 none. A guess, see [SideGuess]. */
        val side: Int = 0,
        /** Its share in percent, and whether that is enough to draw it as a side. */
        val sidePct: Int = 0,
        val sideSure: Boolean = false,
        /** The guessed distance off the car's path, metres; 0 when there is none. */
        val offM: Int = 0,
        /** Ahead of the car or behind it, by the phone against a receiver at the back of the car ([EndsGuess]): +1 ahead, -1 behind, 0 no guess. */
        val ends: Int = 0,
        /** The hearings of the phone that guess rests on, the age of the newest in seconds, and their average difference in dB. */
        val endsHearings: Int = 0,
        val endsAgeS: Int = 0,
        val endsDiffDb: Int = 0,
        /**
         * The place is where an earlier pass put this source, not where the hearings of this pass put it
         * ([SourcePlacer.Pin.remembered]). Then [side] and [offM] are not guesses either: they are where that
         * place lies from the line the car is driving along.
         */
        val remembered: Boolean = false,
        /**
         * For a remembered place, metres from the car in a straight line. When the road bends between the car
         * and the place, [alongM] alone reads short, since it is only the part of the way that lies straight ahead.
         */
        val awayM: Int = 0,
        /**
         * The timed distance to the source in metres, straight from the car, the router's own extra length taken
         * out (0: no young reading, or that length is not known yet, which it is not before the source is passed);
         * the age of the newest timed reading in seconds; and how many readings there are of this pass. See [TimedFix].
         */
        val timedM: Int = 0,
        val timedAgeS: Int = 0,
        val timedN: Int = 0,
        /** Metres a second by which the timed distance shrinks (growing: negative); NaN when not known. */
        val closingMps: Float = Float.NaN,
        /** What the timed distances say of the source: "", "STANDING", "ONCOMING", "WITH_YOU", "MOVING". */
        val timedKind: String = "",
        /** The place of this row is the one the timed distances give, not the one read off the levels. */
        val timedPlace: Boolean = false,
        /** False for an alert that has no place on the road: only what else is known of it is in the row. */
        val placed: Boolean = true
    )

    /**
     * One source on the map. [offM] is the guessed distance off the car's path (0: none), [side]
     * the guessed side (-1 left, +1 right, 0 not known) and [sideSure] whether that guess is
     * strong enough to draw the source on that side only.
     */
    data class Dot(
        val alongM: Float, val lowM: Float, val highM: Float, val bluetooth: Boolean,
        val offM: Float = 0f, val side: Int = 0, val sideSure: Boolean = false,
        /** Drawn where an earlier pass of this drive put it, not where it is being heard now. */
        val remembered: Boolean = false,
        /** The car is well past it. */
        val passed: Boolean = false
    )

    /**
     * The marked transmitter: where it truly is from the car, and the engine's pin for it.
     *
     * @property aheadM true metres ahead of the car's nose (negative: behind); null until the car's direction is known
     * @property rightM true metres to the right of the car (negative: left)
     */
    data class Test(val label: String, val name: String, val aheadM: Int?, val rightM: Int?, val distanceM: Int, val pin: Row?, val passes: Int)

    data class Snapshot(
        val placedNearby: Int = 0,
        /** Wi-Fi boxes heard in the last half minute whose level says they move with the car (the car's own devices among them). */
        val withYou: Int = 0,
        val rows: List<Row> = emptyList(),
        /** Labels of the alerts that are showing but have no place on the road yet (too few hearings). */
        val unplaced: List<String> = emptyList(),
        val dots: List<Dot> = emptyList(),
        val test: Test? = null,
        val message: String = "",
        val canMark: Boolean = false,
        val marking: Boolean = false,
        /** True while the panel shows made-up sources, asked for by a long press on its title, to check the symbols. */
        val sample: Boolean = false,
        /** Says so when the car's own position is rough or missing, since every place on the map hangs on it; otherwise empty. */
        val fixNote: String = "",
        /** The check of the receivers at the two ends of the car ([EndsGuess.check]); null until a hearing has been judged. */
        val endsCheck: EndsGuess.Check? = null,
        /** Sources on the strip that are drawn from memory just now. */
        val fromMemory: Int = 0,
        /** Sources whose place is kept from an earlier pass of this drive ([SourcePlacer.memoryPlaces]). */
        val memoryPlaces: Int = 0,
        /** Turn-rounds found on this drive, and seconds since the latest was found (-1: none). */
        val turnRounds: Int = 0,
        val turnAgoS: Int = -1,
        /** The alerts of [unplaced] again, as rows: no place on the road, but a timed distance or "ahead or behind" may be known. */
        val bare: List<Row> = emptyList(),
        /** The car stands still, as far as the last fix says: the only time a switch on the screen is offered. */
        val standing: Boolean = false
    )

    /** A transmitter whose true place the driver marked. */
    data class Mark(val label: String, val key: String, val name: String, val lat: Double, val lon: Double, val accuracyM: Double, val atMs: Long, val rssi: Int, val fixes: Int)

    private class Look(val name: String, val rssi: Int, val atMs: Long)
    private class Pending(val key: String, val name: String, val rssi: Int, val startMs: Long) {
        val fixes = ArrayList<DoubleArray>()
    }

    /** Where the car was: one entry per position fix, three minutes back. */
    private class Fix(val atMs: Long, val lat: Double, val lon: Double, val heading: Double?, val odoM: Double)

    /** One hearing with where the car was when it was heard. */
    private class Heard(val lat: Double, val lon: Double, val heading: Double?, val odoM: Double, val rssi: Int, val atMs: Long)

    /** The hearings of one box on the pass in progress: all of them, and the latest run within the level band. */
    private class HeardPass {
        val looks = ArrayDeque<Heard>()
        val level = ArrayDeque<Heard>()
        var steadyM = 0.0
        var steadyTop = -200
        var dense = false
        var added = 0
        var guessAt = -1
        var guess: SideGuess.Guess? = null
        var strongest = -200
        /** The strongest level of the pass so far, kept apart from [looks], which holds only the latest of them. */
        var top = -200
    }

    private val trail = ArrayDeque<Fix>()
    private val endsGuess = EndsGuess()

    /**
     * The timed readings of each network (each network of a box answers after a wait of its own, so they are
     * kept apart), the network of each box that answered last, and the fixed point the metres east and north
     * are counted from.
     */
    private val timed = HashMap<String, TimedFix>()
    private val timedOf = HashMap<String, String>()
    private var lat0 = Double.NaN
    private var lon0 = Double.NaN

    /** A hearing of the phone set beside the listening box, waiting for the car to pass its source so that it can be judged. */
    private class EndsWaiting(val key: String, val atMs: Long, val diffDb: Double, val odoM: Double)
    private val endsWaiting = ArrayDeque<EndsWaiting>()
    private var endsJudgedAtMs = 0L
    private val passesHeard = HashMap<String, HeardPass>()
    private val publicSeen = HashMap<String, Long>()
    private var odoM = 0.0

    /** For every Wi-Fi source, its hearings of the last [Config.markFreshMs], oldest first. */
    private val heard = HashMap<String, ArrayDeque<Look>>()
    private val marks = ArrayList<Mark>()
    private var pending: Pending? = null
    private var message = ""
    private var lat = Double.NaN
    private var lon = Double.NaN
    private var speed = 0.0
    private var heading: Double? = null
    private var lastFixMs = 0L
    private var fixAccuracyM = 0.0
    private var passesSaid = 0
    private var wasOver = false
    private var lastMovingMs = 0L

    /** Called with every new mark, to write it into the recording. */
    var onMark: ((Mark) -> Unit)? = null

    /** Called with every hearing of the phone that could be set beside the listening box's readings of the same moment, to write it into the recording. */
    var onEnds: ((EndsGuess.Compared) -> Unit)? = null

    /**
     * Called when such a hearing has been judged, the car having passed its source: the box, the difference, and
     * how many metres ahead of the car (behind: negative) the source was when the phone heard it.
     */
    var onEndsJudged: ((String, Double, Double) -> Unit)? = null

    /** Called when the car has finished another pass of the marked transmitter, with the number of passes so far. */
    var onPassSaved: ((Mark, Int) -> Unit)? = null

    /**
     * Called when the car has got far enough from the marked transmitter without that counting as
     * a pass: the drive away from the spot where it was marked. The driver may turn round now.
     */
    var onFarEnough: ((Mark) -> Unit)? = null

    val allMarks: List<Mark> @Synchronized get() = ArrayList(marks)

    @Synchronized
    fun onFix(tMs: Long, lat: Double, lon: Double, speedMps: Double, bearingDeg: Double?, accuracyM: Double) {
        if (speedMps >= 2.0) {
            if (lastMovingMs != 0L && tMs - lastMovingMs > config.forgetAfterMs) clearPlaces()
            lastMovingMs = tMs
        }
        placer.onFix(tMs, lat, lon, speedMps, bearingDeg)
        if (!this.lat.isNaN() && tMs > lastFixMs && tMs - lastFixMs <= 5_000L && speedMps >= 1.0) {
            odoM += SourcePlacer.distanceM(this.lat, this.lon, lat, lon)
        }
        if (lat0.isNaN()) { lat0 = lat; lon0 = lon }
        this.lat = lat
        this.lon = lon
        speed = speedMps
        lastFixMs = tMs
        fixAccuracyM = accuracyM
        if (bearingDeg != null && speedMps >= 2.0) heading = bearingDeg
        trail.addLast(Fix(tMs, lat, lon, heading, odoM))
        while (tMs - trail.first().atMs > 180_000L) trail.removeFirst()
        val p = pending ?: return
        if (speedMps > config.standingMps) {
            pending = null
            message = "The phone moved, so nothing was marked. Stand still and try again."
        } else {
            p.fixes += doubleArrayOf(lat, lon, accuracyM.coerceAtLeast(1.0))
        }
    }

    /**
     * A Wi-Fi hearing. [heardAtMs] is the time the phone stamped on it, [arrivedAtMs] when the
     * result reached the app. The engine is given the stamp less [Config.wifiStampLateMs].
     * [open] says the network asks for no password.
     */
    @Synchronized
    fun onWifi(
        address: String, name: String, rssi: Int, heardAtMs: Long, arrivedAtMs: Long, open: Boolean = false,
        /** How late this hearing's stamp runs: a phone's scan about three seconds, a listening box that stamps a hearing as it happens none. */
        stampLateMs: Long = config.wifiStampLateMs,
        /** Heard by a listening box, which hears far more often and much farther than a phone. */
        dense: Boolean = false
    ) {
        val key = SourcePlacer.boxKey(address)
        val atMs = heardAtMs - stampLateMs
        placer.onLook(key, SourcePlacer.Kind.WIFI, rssi, atMs, dense)
        hear(key, rssi, atMs, dense)
        if (dense) endsGuess.onRouter(address, rssi, atMs) else endsGuess.onPhone(address, rssi, atMs)?.let { compared(it) }
        if (open || passengerName(name)) publicSeen[key] = arrivedAtMs
        val looks = heard.getOrPut(key) { ArrayDeque() }
        looks.addLast(Look(name, rssi, arrivedAtMs))
        while (arrivedAtMs - looks.first().atMs > config.markFreshMs) looks.removeFirst()
        if (heard.size > 600) heard.values.removeAll { arrivedAtMs - it.last().atMs > config.markFreshMs }
    }

    /** A Wi-Fi hearing of a listening box in the car: its own lateness, and the longer "with you" rule of a dense feed. */
    @Synchronized
    fun onListenerWifi(address: String, name: String, rssi: Int, heardAtMs: Long, arrivedAtMs: Long, open: Boolean = false) {
        onWifi(address, name, rssi, heardAtMs, arrivedAtMs, open, config.listenerStampLateMs, dense = true)
    }

    /**
     * A Wi-Fi hearing of the phone itself while a listening box feeds the map. It places nothing: the box hears the
     * same network far more often and on time. It is set beside the box's readings of the same moment, which with
     * the box at the very back of the car says whether the source is ahead or behind ([EndsGuess]).
     */
    @Synchronized
    fun onPhoneWifiBeside(address: String, rssi: Int, heardAtMs: Long) {
        endsGuess.onPhone(address, rssi, heardAtMs - config.wifiStampLateMs)?.let { compared(it) }
    }

    /**
     * A timed reading of a Wi-Fi source, taken at [atMs] on the phone's clock, with the level the phone read on
     * the reply. [readingM] is what the phone gave, the router's own extra length of some two miles included.
     * It is filed with where the car was at that moment; the level is one more hearing of the phone to set
     * beside the listening box's ([EndsGuess]), and unlike a scan result it carries its true time.
     */
    @Synchronized
    fun onTimed(address: String, readingM: Double, atMs: Long, rssi: Int) {
        val net = address.uppercase()
        if (net.length != 17) return
        if (rssi in -110..-1) endsGuess.onPhone(net, rssi, atMs)?.let { compared(it) }
        val at = carAt(atMs) ?: return
        if (timed.size > 200) {
            timed.values.removeAll { it.result(atMs) == null }
            timedOf.values.removeAll { it !in timed }
        }
        timedOf[SourcePlacer.boxKey(net)] = net
        timed.getOrPut(net) { TimedFix() }.add(TimedFix.Range(atMs, at[0], at[1], readingM, at[2]))
    }

    /**
     * Where the car was at [tMs]: metres east, metres north, and its speed. Null when no fix is near.
     *
     * Between two fixes it is the point between them. Later than the newest fix, which is the usual case on the
     * road (an answer comes while the car is between two fixes and the next one is not there yet), the car is
     * carried on from the newest fix at the pace and in the direction of the last stretch, for a second and a half
     * at most. Until 27 December 2026 it was left at the newest fix, which put every timed reading up to a
     * second of driving behind where the car was: an outside audit found it.
     */
    private fun carAt(tMs: Long): DoubleArray? {
        if (trail.isEmpty() || lat0.isNaN()) return null
        var after: Fix? = null
        var before: Fix? = null
        var earlier: Fix? = null
        for (i in trail.indices.reversed()) {
            val f = trail[i]
            if (f.atMs > tMs) after = f else {
                before = f
                if (i > 0) earlier = trail[i - 1]
                break
            }
        }
        if (before != null && after == null) {
            val ahead = tMs - before.atMs
            if (ahead > 3_000L) return null
            val stretch = if (earlier == null) 0.0 else (before.atMs - earlier.atMs).toDouble()
            // Standing, or with no stretch to go by, the newest fix is where the car is.
            if (earlier == null || stretch <= 0.0 || stretch > 2_500.0 || speed < 1.0) return doubleArrayOf(east(before.lon), north(before.lat), speed)
            val k = ahead.coerceAtMost(1_500L) / stretch
            return doubleArrayOf(east(before.lon + (before.lon - earlier.lon) * k), north(before.lat + (before.lat - earlier.lat) * k), speed)
        }
        val a = before ?: after ?: return null
        val b = after ?: before ?: return null
        if (abs(a.atMs - tMs) > 3_000L || abs(b.atMs - tMs) > 3_000L) return null
        val span = (b.atMs - a.atMs).toDouble()
        val k = if (span <= 0.0) 0.0 else ((tMs - a.atMs) / span).coerceIn(0.0, 1.0)
        val la = a.lat + (b.lat - a.lat) * k
        val lo = a.lon + (b.lon - a.lon) * k
        val v = if (span <= 0.0) speed else SourcePlacer.distanceM(a.lat, a.lon, b.lat, b.lon) / (span / 1000.0)
        return doubleArrayOf(east(lo), north(la), v)
    }

    private fun east(lon: Double) = (lon - lon0) * cos(Math.toRadians(lat0)) * 111_320.0
    private fun north(lat: Double) = (lat - lat0) * 110_540.0

    /**
     * A row with what the timed distances say put into it. A standing place they give replaces the row's own:
     * it is measured, where the row's own is read off levels, and it has a distance off the road.
     */
    private fun withTimed(r: Row, key: String, nowMs: Long): Row {
        val t = timedOf[key]?.let { timed[it] }?.result(nowMs) ?: return r
        val age = ((nowMs - t.latestAtMs) / 1000L).toInt().coerceAtLeast(0)
        var out = r.copy(
            timedM = if (age <= TIMED_FRESH_S && !t.distanceM.isNaN()) t.distanceM.roundToInt().coerceAtLeast(1) else 0,
            timedAgeS = age, timedN = t.n,
            closingMps = t.closingMps?.toFloat() ?: Float.NaN,
            timedKind = when (t.kind) {
                TimedFix.Kind.STANDING, TimedFix.Kind.ONCOMING, TimedFix.Kind.WITH_YOU -> t.kind.name
                else -> ""
            }
        )
        val p = t.place
        val h = heading
        if (p == null || h == null || lat.isNaN() || r.withYouM > 0) return out
        val rad = Math.toRadians(h)
        val dx = p.east - east(lon)
        val dy = p.north - north(lat)
        val along = dx * sin(rad) + dy * cos(rad)
        val across = dx * cos(rad) - dy * sin(rad)
        val reach = TimedFix.reachM(p)
        val off = abs(across).roundToInt()
        out = out.copy(
            alongM = along.roundToInt(), lowM = (along - reach).roundToInt(), highM = (along + reach).roundToInt(),
            passed = along < -config.timedPassedM,
            side = if (off < config.timedOnRoadM) 0 else if (!p.sideKnown) 0 else if (across < 0) -1 else 1,
            sidePct = 0, sideSure = p.sideKnown && off >= config.timedOnRoadM,
            offM = if (off < config.timedOnRoadM) 0 else off,
            remembered = false, awayM = 0, timedPlace = true, placed = true
        )
        return out
    }

    private fun compared(c: EndsGuess.Compared) {
        onEnds?.invoke(c)
        // In the placer's count of metres driven, because that is the count the source's place will be in.
        val odo = placer.drivenAt(c.atMs) ?: return
        endsWaiting.addLast(EndsWaiting(c.key, c.atMs, c.diffDb, odo))
        while (endsWaiting.size > config.endsWaitingMax) endsWaiting.removeFirst()
    }

    /**
     * Judges the waiting hearings whose source the car has now passed. The place of a passed source is known, so
     * it is known whether the source lay ahead or behind when the phone heard it. Only standing sources passed
     * closely and driven right through the range of count, and only hearings made 100 to 500 ft off, which is
     * where the difference was measured.
     *
     * The distance is the place minus where the car was at the hearing, both in the placer's count of metres
     * driven. It used to be worked out through this board's own count, which is summed from the distances between
     * fixes and runs a little longer than the placer's: over the minute between a hearing and its judging that
     * put the source about 35 ft further ahead than it was, on the first drive made with the check. Hearings made
     * right beside a source were then counted as made ahead of it and many made behind it were dropped, and the
     * check read "alike" in a car where the difference was 4 dB.
     */
    private fun judgeEnds(nowMs: Long) {
        if (endsWaiting.isEmpty() || abs(nowMs - endsJudgedAtMs) < config.endsJudgeEveryMs) return
        endsJudgedAtMs = nowMs
        val pins = HashMap<String, SourcePlacer.Pin?>()
        val it = endsWaiting.iterator()
        while (it.hasNext()) {
            val w = it.next()
            if (nowMs - w.atMs > config.endsJudgeWithinMs) { it.remove(); continue }
            val pin = pins.getOrPut(w.key) { placer.pinOf(w.key) } ?: continue
            if (pin.state != SourcePlacer.State.PASSED) continue
            it.remove()
            if (pin.movement == SourcePlacer.Movement.WITH_CAR || pin.movement == SourcePlacer.Movement.MOVED) continue
            if (pin.strongestRssi < config.endsCloseRssi) continue
            val pass = placer.passesOf(w.key).lastOrNull() ?: continue
            // A hearing counts for the pass it was made on, not for a later pass of the same source.
            if (w.atMs < pass.firstAtMs - config.endsPassSlackMs || w.atMs > pass.lastAtMs + config.endsPassSlackMs) continue
            val place = pass.roadM + pass.middleM
            if (place - pass.fromRoadM < config.endsThroughM || pass.toRoadM - place < config.endsThroughM) continue
            val aheadM = place - w.odoM
            if (abs(aheadM) < config.endsNearM || abs(aheadM) > config.endsFarM) continue
            endsGuess.onJudged(w.diffDb, aheadM > 0)
            onEndsJudged?.invoke(w.key, w.diffDb, aheadM)
        }
    }

    @Synchronized
    fun onBluetooth(address: String, rssi: Int, heardAtMs: Long) {
        placer.onLook(address.uppercase(), SourcePlacer.Kind.BLUETOOTH, rssi, heardAtMs)
        hear(address.uppercase(), rssi, heardAtMs)
    }

    /** Keeps a hearing with where the car was at that moment, for the guesses across the road and for "moves with you". */
    private fun hear(key: String, rssi: Int, atMs: Long, dense: Boolean = false) {
        val f = fixAt(atMs) ?: return
        val p = passesHeard.getOrPut(key) { HeardPass() }
        if (dense) p.dense = true
        if (p.looks.isNotEmpty() && atMs - p.looks.last().atMs > config.passGapMs) {
            p.looks.clear()
            p.level.clear()
            p.steadyM = 0.0
            p.steadyTop = -200
            p.top = -200
            // A new pass is judged by who hears it now, not by who heard the one before.
            p.dense = dense
        }
        if (rssi > p.top) p.top = rssi
        val h = Heard(f.lat, f.lon, f.heading, f.odoM, rssi, atMs)
        p.looks.addLast(h)
        p.added++
        if (p.looks.size > 150) p.looks.removeFirst()
        // The latest run of hearings whose levels all lie within the band, and how far the car drove over it.
        p.level.addLast(h)
        if (p.level.size > 150) p.level.removeFirst()
        while (p.level.maxOf { it.rssi } - p.level.minOf { it.rssi } > config.withYouBandDb) p.level.removeFirst()
        // Held its level and now rises far above it: it is being passed, so it stood. The label is taken back.
        if (p.steadyM > 0.0 && rssi >= p.steadyTop + config.withYouRiseDb) p.steadyM = 0.0
        if (p.level.size >= config.withYouMinLooks) {
            val run = p.level.last().odoM - p.level.first().odoM
            if (run > p.steadyM) {
                p.steadyM = run
                p.steadyTop = p.level.maxOf { it.rssi }
            }
        }
        if (passesHeard.size > 1500) passesHeard.values.removeAll { it.looks.isEmpty() || atMs - it.looks.last().atMs > 120_000L }
    }

    private fun withYouNeed(p: HeardPass) = if (p.dense) config.withYouDenseM else config.withYouM

    private class Across(val offM: Int, val side: Int, val pct: Int, val sure: Boolean)

    /**
     * The crude guess across the road for the pass in progress of this source: how far off the
     * car's path, and on which side. With enough hearings it comes from [SideGuess]; with fewer,
     * the distance is read off the strongest level and the side is not known. Worked out again
     * only when a new hearing has come in.
     */
    private fun across(key: String, bluetooth: Boolean): Across? {
        val p = passesHeard[key] ?: return null
        if (p.looks.isEmpty()) return null
        if (p.guessAt != p.added) {
            p.guessAt = p.added
            val n = p.looks.size
            val use = if (n <= 40) p.looks.toList() else List(40) { p.looks[it * n / 40] }
            p.guess = SideGuess.of(use.map { SideGuess.Look(it.lat, it.lon, it.heading, it.rssi) })
            p.strongest = p.looks.maxOf { it.rssi }
        }
        val g = p.guess ?: return Across(offRoadByLevel(p.strongest, bluetooth), 0, 0, false)
        return Across(g.offRoadM.roundToInt(), g.side, (g.share * 100).roundToInt(), g.share >= config.sideSureShare)
    }

    /**
     * The driver asks to mark the transmitter at the phone's place. Returns what to tell them.
     * The mark itself is made by [snapshot] once enough position fixes are in.
     */
    @Synchronized
    fun requestMark(nowMs: Long): String {
        message = when {
            pending != null -> "Still marking. Keep standing still."
            lat.isNaN() || nowMs - lastFixMs > 5_000L -> "No position yet. Wait under open sky for a moment."
            speed > config.standingMps -> "Stop first. A mark can only be made standing still."
            else -> {
                // The strongest hearing of each source within the memory, then the strongest source.
                val best = heard.entries
                    .mapNotNull { e -> e.value.filter { nowMs - it.atMs <= config.markFreshMs }.maxByOrNull { it.rssi }?.let { e.key to it } }
                    .maxByOrNull { it.second.rssi }
                val seconds = config.markFreshMs / 1000
                when {
                    best == null -> "No Wi-Fi heard in the last $seconds seconds. Is scanning on? Wait a few seconds and try again."
                    best.second.rssi < config.markMinRssi ->
                        "Hold the phone right against the transmitter, wait ten seconds and try again. " +
                            "The strongest signal in the last $seconds seconds was only ${best.second.rssi}."
                    else -> {
                        pending = Pending(best.first, best.second.name, best.second.rssi, nowMs)
                        "Marking \"${best.second.name}\". Stand still for ${config.markCollectMs / 1000} seconds."
                    }
                }
            }
        }
        return message
    }

    /** Forgets every placed source, for a new drive. A marked transmitter stays marked; its passes are counted afresh. */
    @Synchronized
    fun clearPlaces() {
        placer.clear()
        endsGuess.clear()
        endsWaiting.clear()
        heard.clear()
        passesHeard.clear()
        publicSeen.clear()
        passesSaid = 0
        wasOver = false
    }

    /** Forgets the marks, for a new test. */
    @Synchronized
    fun clearMarks() {
        marks.clear()
        pending = null
        passesSaid = 0
        wasOver = false
        message = "Marks cleared."
    }

    /** What the panel shows now. Call about once a second with the alerts on screen. */
    @Synchronized
    fun snapshot(nowMs: Long, alerts: List<Alert>): Snapshot {
        finishMark(nowMs)
        judgeEnds(nowMs)
        val mark = marks.lastOrNull()
        val used = HashSet<String>()
        val rows = ArrayList<Row>()
        val unplaced = ArrayList<String>()
        val bare = ArrayList<Row>()
        for (a in alerts) {
            val key = if (a.wifi) SourcePlacer.boxKey(a.address) else a.address.uppercase()
            if (!used.add(key)) continue
            val pin = placer.pinOf(key)
            if (pin == null) {
                // No place on the road from its levels yet. Timed distances may give one all the same, and ahead or behind may be known.
                val g = if (a.wifi) endsGuess.guess(key, nowMs) else null
                val r = withTimed(
                    Row(
                        a.label, 0, 0, 0, false, "", key,
                        ends = if (g == null) 0 else if (g.ahead) 1 else -1,
                        endsHearings = g?.hearings ?: 0,
                        endsAgeS = if (g == null) 0 else ((nowMs - g.lastAtMs) / 1000L).toInt().coerceAtLeast(0),
                        endsDiffDb = g?.diffDb?.roundToInt() ?: 0,
                        placed = false
                    ),
                    key, nowMs
                )
                if (r.placed) {
                    if (rows.size < config.maxRows) rows += r
                    continue
                }
                val ends = if (g == null) "" else if (g.ahead) "  AHEAD?" else "  BEHIND?"
                if (unplaced.size < config.maxRows) { unplaced += a.label + ends; bare += r }
                continue
            }
            if (rows.size < config.maxRows) rows += withTimed(row(a.label, pin, key, a.wifi, nowMs), key, nowMs)
        }
        val withYou = passesHeard.values.count { it.steadyM >= withYouNeed(it) && it.looks.isNotEmpty() && nowMs - it.looks.last().atMs <= 30_000L }
        var test: Test? = null
        if (mark != null) {
            used += mark.key
            val pin = placer.pinOf(mark.key)
            // A pass counts once the car is well past it. The engine only files a pass away when the
            // source is heard again, which in this test is a whole lap later, so the pass still in
            // progress counts as soon as the engine calls it passed.
            val over = pin?.state == SourcePlacer.State.PASSED
            val passes = placer.passesOf(mark.key).count { !it.withCar && it.firstAtMs > mark.atMs && (it.closed || over) }
            if (passes > passesSaid) {
                passesSaid = passes
                onPassSaved?.invoke(mark, passes)
            } else if (over && !wasOver) {
                onFarEnough?.invoke(mark)
            }
            wasOver = over
            var ahead: Int? = null
            var right: Int? = null
            var distance = 0
            if (!lat.isNaN()) {
                val d = SourcePlacer.distanceM(lat, lon, mark.lat, mark.lon)
                distance = d.roundToInt()
                heading?.let { h ->
                    val rel = Math.toRadians(SourcePlacer.bearingDeg(lat, lon, mark.lat, mark.lon) - h)
                    ahead = (d * cos(rel)).roundToInt()
                    right = (d * sin(rel)).roundToInt()
                }
            }
            test = Test(mark.label, mark.name, ahead, right, distance, pin?.let { row(mark.label, it) }, passes)
        }
        val dots = ArrayList<Dot>()
        var nearby = 0
        var fromMemory = 0
        for (pin in placer.pins()) {
            if (pin.movement == SourcePlacer.Movement.WITH_CAR || pin.movement == SourcePlacer.Movement.MOVED) continue
            if (pin.alongM < -config.stripBehindM || pin.alongM > config.stripAheadM) continue
            nearby++
            if (pin.remembered) fromMemory++
            if (pin.id in used || dots.size >= config.maxDots) continue
            val bluetooth = pin.kind == SourcePlacer.Kind.BLUETOOTH
            val passed = pin.state == SourcePlacer.State.PASSED
            if (pin.remembered && abs(pin.acrossM) >= config.rememberAcrossM) {
                // Drawn where it was: that place has a true position across the car's path, which no guess of the side should replace.
                dots += Dot(pin.alongM.toFloat(), pin.lowM.toFloat(), pin.highM.toFloat(), bluetooth, abs(pin.acrossM).toFloat(), if (pin.acrossM < 0) -1 else 1, true, remembered = true, passed = passed)
                continue
            }
            val a = if (pin.remembered) null else across(pin.id, bluetooth)
            dots += Dot(pin.alongM.toFloat(), pin.lowM.toFloat(), pin.highM.toFloat(), bluetooth, a?.offM?.toFloat() ?: 0f, a?.side ?: 0, a?.sure ?: false, remembered = pin.remembered, passed = passed)
        }
        val turnAt = placer.lastTurnAtMs
        return Snapshot(
            fromMemory = fromMemory, memoryPlaces = placer.memoryPlaces, turnRounds = placer.turnRounds,
            turnAgoS = if (turnAt == 0L) -1 else ((nowMs - turnAt) / 1000L).coerceIn(0L, 99_999L).toInt(),
            placedNearby = nearby, withYou = withYou, rows = rows, unplaced = unplaced, dots = dots, test = test, message = message,
            canMark = pending == null && !lat.isNaN() && speed <= config.standingMps, marking = pending != null,
            fixNote = fixNote(nowMs),
            endsCheck = endsGuess.check().takeIf { it.ahead + it.behind > 0 },
            bare = bare,
            standing = speed <= config.standingMps
        )
    }

    /** Whether the car's own position can be trusted just now; see [Config.roughFixM]. */
    private fun fixNote(nowMs: Long): String = when {
        lastFixMs == 0L -> ""
        nowMs - lastFixMs > 5_000L -> "NO POSITION for ${((nowMs - lastFixMs) / 1000L).coerceAtMost(999L)} s: nothing can be placed"
        fixAccuracyM > config.roughFixM -> "POSITION ROUGH (good to ${feet(fixAccuracyM.roundToInt())} ft): places are rough"
        else -> ""
    }

    private fun finishMark(nowMs: Long) {
        val p = pending ?: return
        if (nowMs - p.startMs < config.markCollectMs) return
        pending = null
        if (p.fixes.size < config.markMinFixes) {
            message = "Too few position fixes, so nothing was marked. Wait under open sky and try again."
            return
        }
        val accuracy = p.fixes.map { it[2] }.sorted()[p.fixes.size / 2]
        if (accuracy > config.markMaxAccuracyM) {
            message = "The position is only good to ${feet(accuracy.roundToInt())} ft here, so nothing was marked. Try under open sky."
            return
        }
        var w = 0.0
        var sumLat = 0.0
        var sumLon = 0.0
        for (f in p.fixes) {
            val k = 1.0 / (f[2] * f[2])
            w += k; sumLat += k * f[0]; sumLon += k * f[1]
        }
        val mark = Mark("T${marks.size + 1}", p.key, p.name, sumLat / w, sumLon / w, accuracy, nowMs, p.rssi, p.fixes.size)
        marks += mark
        passesSaid = 0
        wasOver = false
        message = "Marked ${mark.label}: \"${mark.name}\", position good to about ${feet(accuracy.roundToInt())} ft. Now drive past it."
        onMark?.invoke(mark)
    }

    /** The position fix nearest in time, if one lies within five seconds. */
    private fun fixAt(tMs: Long): Fix? {
        var best: Fix? = null
        for (i in trail.indices.reversed()) {
            val f = trail[i]
            if (best == null || abs(f.atMs - tMs) < abs(best.atMs - tMs)) best = f
            if (f.atMs <= tMs) break
        }
        return best?.takeIf { abs(it.atMs - tMs) <= 5_000L }
    }

    private fun row(label: String, pin: SourcePlacer.Pin, key: String = "", wifi: Boolean = false, nowMs: Long = 0L): Row {
        var steady = 0
        var tag = ""
        var side = 0
        var sidePct = 0
        var sideSure = false
        var off = 0
        val p = passesHeard[key]
        if (p != null && p.steadyM >= withYouNeed(p)) {
            steady = p.steadyM.roundToInt()
        } else {
            across(key, !wifi)?.let { a ->
                side = a.side
                sidePct = a.pct
                sideSure = a.sure
                off = a.offM
            }
        }
        if (wifi && publicSeen[key]?.let { nowMs - it <= config.publicFreshMs } == true) tag = BUS_TAG
        val minutes = pin.sinceLastMs?.let { (it / 60_000.0).roundToInt() }
        val ago = when {
            minutes == null -> ""
            minutes < 1 -> "a moment ago"
            minutes == 1 -> "1 min ago"
            else -> "$minutes min ago"
        }
        val note = if (pin.remembered) "seen here ${ago.ifEmpty { "before" }}" else when (pin.movement) {
            SourcePlacer.Movement.FIRST_PASS -> "first time"
            SourcePlacer.Movement.SAME_PLACE -> "same place as $ago"
            SourcePlacer.Movement.UNSURE -> "${feet(pin.fromLastPlaceM?.roundToInt() ?: 0)} ft from where it was $ago"
            SourcePlacer.Movement.MOVED -> "it moves"
            SourcePlacer.Movement.WITH_CAR -> "travels with you"
        }
        // A listening box hears a source long before the car reaches it, at a level that says "near" and not
        // where. Until the level has fallen from its top, the range covers where such sources truly were.
        var low = pin.lowM
        var high = pin.highM
        if (pin.remembered && steady == 0 && abs(pin.acrossM) >= config.rememberAcrossM) {
            // A remembered place has a true position across the car's path as well. It is not a guess of the side.
            side = if (pin.acrossM < 0) -1 else 1
            sidePct = 0
            sideSure = true
            off = abs(pin.acrossM).roundToInt()
        }
        // A remembered place has its own range; the widening below is for a place this pass has yet to find.
        if (!pin.remembered && p != null && p.dense && steady == 0 && p.looks.isNotEmpty() && pin.state == SourcePlacer.State.LIVE && pin.movement != SourcePlacer.Movement.WITH_CAR) {
            val from = p.looks.last().atMs - config.approachRecentMs
            var recent = -200
            for (h in p.looks) if (h.atMs >= from && h.rssi > recent) recent = h.rssi
            if (recent > p.top - config.approachFallenDb) {
                val band = approachBand(recent)
                low = minOf(low, band[0].toDouble())
                high = maxOf(high, band[1].toDouble())
            }
        }
        val g = if (wifi && key.isNotEmpty()) endsGuess.guess(key, nowMs) else null
        return Row(
            label, pin.alongM.roundToInt(), low.roundToInt(), high.roundToInt(), pin.state == SourcePlacer.State.PASSED, note,
            key, steady, tag, side, sidePct, sideSure, off,
            ends = if (g == null) 0 else if (g.ahead) 1 else -1,
            endsHearings = g?.hearings ?: 0,
            endsAgeS = if (g == null) 0 else ((nowMs - g.lastAtMs) / 1000L).toInt().coerceAtLeast(0),
            endsDiffDb = g?.diffDb?.roundToInt() ?: 0,
            remembered = pin.remembered && steady == 0,
            awayM = if (pin.remembered && steady == 0) pin.distanceM.roundToInt() else 0
        )
    }

    companion object {
        /** What a row drawn from memory says of itself, for the screen: "FROM MEMORY: seen here 6 min ago". Empty for any other row. */
        fun memoryWords(r: Row): String = if (r.remembered) "FROM MEMORY: ${r.note}" else ""

        /**
         * Where a row's source is, in the fewest words. A remembered place that lies off to one side, as when the
         * road turns before it, is given by its straight distance and its side, because "ahead" would be wrong.
         */
        fun whereWords(r: Row): String =
            if (r.remembered && r.side != 0 && r.sideSure) "${feet(r.awayM)} ft, ${if (r.side < 0) "LEFT" else "RIGHT"}" else where(r.alongM)

        /** Shown beside an alert whose box also sends a network for the public. */
        /** A timed reading older than this many seconds says nothing about now. */
        const val TIMED_FRESH_S = 5

        /**
         * What the timed readings of a row say, in feet and miles an hour. With the distance, once the router's
         * extra length is known: "TIMED 465 ft away · closing 31 mph". Before that only how fast the gap closes:
         * "TIMED · 7 replies · closing 31 mph". Empty when there is no reading; old readings are only named.
         */
        fun timedWords(r: Row): String {
            if (r.timedN == 0) return ""
            if (r.timedAgeS > TIMED_FRESH_S) return "TIMED · last reply ${r.timedAgeS} s ago"
            val sb = StringBuilder()
            if (r.timedM > 0) sb.append("TIMED ${feet(r.timedM)} ft away") else sb.append("TIMED · ${r.timedN} ${if (r.timedN == 1) "reply" else "replies"}")
            if (r.timedM > 0 && r.timedAgeS >= 2) sb.append(" · ${r.timedAgeS} s ago")
            if (!r.closingMps.isNaN()) {
                val mph = (r.closingMps * 2.23694f).roundToInt()
                if (mph >= 2) sb.append(" · closing $mph mph") else if (mph <= -2) sb.append(" · going away ${-mph} mph") else sb.append(" · distance steady")
            }
            return sb.toString()
        }

        /** What the timed distances say the source does, in words; empty when they say nothing. */
        fun timedKindWords(r: Row): String = when (r.timedKind) {
            "ONCOMING" -> "COMING TOWARDS YOU"
            "WITH_YOU" -> "DRIVING ALONG WITH YOU"
            "STANDING" -> if (r.timedPlace) "TIMED PLACE · it stands still" else ""
            else -> ""
        }

        const val BUS_TAG = "LIKELY A BUS (open passenger Wi-Fi)"

        private val PASSENGER_WORDS = listOf("wifi", "wi-fi", "ride", "bus", "transit", "metro", "guest", "free", "public", "passenger", "onboard")

        /**
         * A name of the kind a network for passengers carries. With an open network from the same
         * box it marks public transport: the bus of 25 December 2026, which the app spoke an alert
         * for, sent one beside the network the rule matched. One example; a label, not a rule.
         */
        fun passengerName(name: String): Boolean {
            val n = name.lowercase()
            return n.isNotBlank() && PASSENGER_WORDS.any { it in n }
        }

        /**
         * Where a source heard by a listening box truly was against the car, metres along the road (behind,
         * ahead), while its level had not yet fallen from its top: the band that held 8 of 10, by the level
         * of the last two seconds as a phone would hear it. Read off one recording of the first drive on the
         * live feed (25 December 2026; 3,435 passes) and judged on the three other recordings of that night
         * (10,830 passes): with it the range held the true place in 89 of 100 seconds, against 52 without,
         * and for sources passed closely in 82 of 100 at 200 ft short of them and 94 of 100 at 100 ft,
         * against 11 and 15. A strong level lies behind the car because the strongest reading of the last
         * two seconds is a second old on average. Those drives were mostly fast road; in town the bands are
         * probably shorter than this. Those figures judge the range against the place the same pass gives in
         * the end. Against the place a pass in the opposite direction gives, which the range had no part in, it
         * held about two times in three at 200 ft short and six in seven at 100 ft (outside audit, 26 December 2026).
         */
        fun approachBand(rssi: Int): IntArray = when {
            rssi >= -53 -> intArrayOf(-47, 3)
            rssi >= -59 -> intArrayOf(-46, 2)
            rssi >= -65 -> intArrayOf(-52, 6)
            rssi >= -71 -> intArrayOf(-47, 28)
            rssi >= -77 -> intArrayOf(-41, 56)
            rssi >= -83 -> intArrayOf(-40, 63)
            else -> intArrayOf(-50, 157)
        }

        /**
         * A crude distance from a level, metres: the strongest hearing of a pass taken as the
         * nearest point, at -40 one metre from a Wi-Fi source (-58 from a Bluetooth one) and 25
         * dB down for each tenfold of distance. A phone mostly gets one strong reading per pass,
         * somewhere near the nearest point, so this is often wrong by two or three times.
         */
        fun offRoadByLevel(rssi: Int, bluetooth: Boolean): Int {
            val atOneMetre = if (bluetooth) -58.0 else -40.0
            return Math.pow(10.0, (atOneMetre - rssi) / 25.0).coerceIn(3.0, 150.0).roundToInt()
        }

        /**
         * Metres as feet for the screen, never negative: to the foot under 20 ft, to 5 ft under
         * 200 ft, to 10 ft beyond. The engine and the recording stay in metres; only the words on
         * the screen are in feet.
         */
        fun feet(m: Int): Int {
            val ft = abs(m) * 3.28084
            val step = if (ft < 20.0) 1 else if (ft < 200.0) 5 else 10
            return (ft / step).roundToInt() * step
        }

        /** Takes metres, says feet: "40 ft ahead", "100 ft behind", "beside you". */
        fun where(alongM: Int): String = when {
            alongM > 2 -> "${feet(alongM)} ft ahead"
            alongM < -2 -> "${feet(alongM)} ft behind"
            else -> "beside you"
        }

        /**
         * The check of the two receivers in a line: what it has found in this car and on how many hearings.
         * Empty when there is nothing to say yet.
         */
        fun endsCheckWords(c: EndsGuess.Check?): String = when {
            c == null -> ""
            c.standing == EndsGuess.Standing.UNCHECKED ->
                "FRONT/BACK CHECK: ${c.ahead} ahead, ${c.behind} behind judged; needs 30 of each"
            c.standing == EndsGuess.Standing.WORKS ->
                "FRONT/BACK WORKS: ahead reads ${String.format(java.util.Locale.US, "%.1f", c.gapDb)} dB stronger than behind (${c.ahead + c.behind} judged)"
            else ->
                "FRONT/BACK OFF: ahead and behind read alike, ${String.format(java.util.Locale.US, "%+.1f", c.gapDb)} dB (${c.ahead + c.behind} judged). Router at the very back?"
        }

        /**
         * A row's guess of ahead or behind in a few words, with what it rests on: the phone's level against the rear
         * receiver's, on how many hearings, and how old the newest is. Empty when there is no guess.
         */
        fun endsWords(r: Row): String = if (r.ends == 0) "" else
            "${if (r.ends > 0) "AHEAD?" else "BEHIND?"} ${if (r.endsDiffDb >= 0) "+" else ""}${r.endsDiffDb} dB x${r.endsHearings}, ${r.endsAgeS} s ago"

        /** Takes metres, says feet: "80 ft behind to 180 ft ahead". */
        fun range(lowM: Int, highM: Int): String {
            fun end(m: Int) = if (m < 0) "${feet(m)} ft behind" else "${feet(m)} ft ahead"
            return "${end(lowM)} to ${end(highM)}"
        }
    }
}
