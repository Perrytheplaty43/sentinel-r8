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
        /** The strip shows sources from this far behind the car (500 ft)... */
        val stripBehindM: Double = 152.4,
        /** ...to this far ahead (300 ft). */
        val stripAheadM: Double = 91.44,
        val maxDots: Int = 80,
        val maxRows: Int = 2,
        /**
         * After the car has not moved for this long, every placed source is forgotten: a new drive
         * starts with an empty road. The places of earlier passes are for telling "same place"
         * from "elsewhere" within one outing, never a record of where a source was on other days.
         */
        val forgetAfterMs: Long = 30 * 60_000L
    )

    /** A source the app is showing as an alert right now. */
    data class Alert(val address: String, val wifi: Boolean, val label: String)

    /** One source: metres along the road from the car (positive ahead), its range, and what is known of earlier passes. The screen words them in feet, see [where]. */
    data class Row(val label: String, val alongM: Int, val lowM: Int, val highM: Int, val passed: Boolean, val note: String)

    /** One source on the strip. */
    data class Dot(val alongM: Float, val lowM: Float, val highM: Float, val bluetooth: Boolean)

    /**
     * The marked transmitter: where it truly is from the car, and the engine's pin for it.
     *
     * @property aheadM true metres ahead of the car's nose (negative: behind); null until the car's direction is known
     * @property rightM true metres to the right of the car (negative: left)
     */
    data class Test(val label: String, val name: String, val aheadM: Int?, val rightM: Int?, val distanceM: Int, val pin: Row?, val passes: Int)

    data class Snapshot(
        val placedNearby: Int = 0,
        val rows: List<Row> = emptyList(),
        val dots: List<Dot> = emptyList(),
        val test: Test? = null,
        val message: String = "",
        val canMark: Boolean = false,
        val marking: Boolean = false
    )

    /** A transmitter whose true place the driver marked. */
    data class Mark(val label: String, val key: String, val name: String, val lat: Double, val lon: Double, val accuracyM: Double, val atMs: Long, val rssi: Int, val fixes: Int)

    private class Look(val name: String, val rssi: Int, val atMs: Long)
    private class Pending(val key: String, val name: String, val rssi: Int, val startMs: Long) {
        val fixes = ArrayList<DoubleArray>()
    }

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
    private var passesSaid = 0
    private var wasOver = false
    private var lastMovingMs = 0L

    /** Called with every new mark, to write it into the recording. */
    var onMark: ((Mark) -> Unit)? = null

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
        placer.onFix(tMs, lat, lon, speedMps)
        this.lat = lat
        this.lon = lon
        speed = speedMps
        lastFixMs = tMs
        if (bearingDeg != null && speedMps >= 2.0) heading = bearingDeg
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
     */
    @Synchronized
    fun onWifi(address: String, name: String, rssi: Int, heardAtMs: Long, arrivedAtMs: Long) {
        val key = SourcePlacer.boxKey(address)
        placer.onLook(key, SourcePlacer.Kind.WIFI, rssi, heardAtMs - config.wifiStampLateMs)
        val looks = heard.getOrPut(key) { ArrayDeque() }
        looks.addLast(Look(name, rssi, arrivedAtMs))
        while (arrivedAtMs - looks.first().atMs > config.markFreshMs) looks.removeFirst()
        if (heard.size > 600) heard.values.removeAll { arrivedAtMs - it.last().atMs > config.markFreshMs }
    }

    @Synchronized
    fun onBluetooth(address: String, rssi: Int, heardAtMs: Long) {
        placer.onLook(address.uppercase(), SourcePlacer.Kind.BLUETOOTH, rssi, heardAtMs)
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
        heard.clear()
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
        val mark = marks.lastOrNull()
        val used = HashSet<String>()
        val rows = ArrayList<Row>()
        for (a in alerts) {
            val key = if (a.wifi) SourcePlacer.boxKey(a.address) else a.address.uppercase()
            if (!used.add(key)) continue
            val pin = placer.pinOf(key) ?: continue
            if (rows.size < config.maxRows) rows += row(a.label, pin)
        }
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
        for (pin in placer.pins()) {
            if (pin.movement == SourcePlacer.Movement.WITH_CAR || pin.movement == SourcePlacer.Movement.MOVED) continue
            if (pin.alongM < -config.stripBehindM || pin.alongM > config.stripAheadM) continue
            nearby++
            if (pin.id in used || dots.size >= config.maxDots) continue
            dots += Dot(pin.alongM.toFloat(), pin.lowM.toFloat(), pin.highM.toFloat(), pin.kind == SourcePlacer.Kind.BLUETOOTH)
        }
        return Snapshot(
            placedNearby = nearby, rows = rows, dots = dots, test = test, message = message,
            canMark = pending == null && !lat.isNaN() && speed <= config.standingMps, marking = pending != null
        )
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

    private fun row(label: String, pin: SourcePlacer.Pin): Row {
        val minutes = pin.sinceLastMs?.let { (it / 60_000.0).roundToInt() }
        val ago = when {
            minutes == null -> ""
            minutes < 1 -> "a moment ago"
            minutes == 1 -> "1 min ago"
            else -> "$minutes min ago"
        }
        val note = when (pin.movement) {
            SourcePlacer.Movement.FIRST_PASS -> "first time"
            SourcePlacer.Movement.SAME_PLACE -> "same place as $ago"
            SourcePlacer.Movement.UNSURE -> "${feet(pin.fromLastPlaceM?.roundToInt() ?: 0)} ft from where it was $ago"
            SourcePlacer.Movement.MOVED -> "it moves"
            SourcePlacer.Movement.WITH_CAR -> "travels with you"
        }
        return Row(label, pin.alongM.roundToInt(), pin.lowM.roundToInt(), pin.highM.roundToInt(), pin.state == SourcePlacer.State.PASSED, note)
    }

    companion object {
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

        /** Takes metres, says feet: "80 ft behind to 180 ft ahead". */
        fun range(lowM: Int, highM: Int): String {
            fun end(m: Int) = if (m < 0) "${feet(m)} ft behind" else "${feet(m)} ft ahead"
            return "${end(lowM)} to ${end(highM)}"
        }
    }
}
