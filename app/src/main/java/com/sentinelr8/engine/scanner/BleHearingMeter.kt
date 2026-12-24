package com.sentinelr8.engine.scanner

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Measures how much of the Bluetooth around it the phone is actually hearing (pure Kotlin, unit
 * tested, no Android dependencies).
 *
 * Why it is needed: Android reports a scan as healthy while almost nothing reaches the app. On
 * the test phone, audio streaming to a car over Bluetooth cut the broadcasts delivered to the app
 * by about forty times, with no error and no change in the scan's reported state. The app cannot
 * warn about what it cannot hear unless it measures its own hearing.
 *
 * How it works: every Bluetooth broadcaster repeats at its own fixed pace. So the gaps between
 * two hearings of one device are whole multiples of that pace, and the pace can be recovered
 * from the gaps even when most broadcasts are missed. Once a device's pace is known, the share of
 * its broadcasts that were caught is simply hearings divided by broadcasts sent. Strong devices
 * nearby serve as free reference signals: fixed ones while the phone stands still, and ones that
 * travel with the phone (in the cabin) while it moves.
 *
 * It never makes up a number. With no usable reference device the reading is [Level.UNKNOWN].
 *
 * Measured on the evening of 23 December 2026 at one spot (see docs/next-feature/IDEAS.md, idea
 * 49): 74 to 82% with no car link, 35% and 19% with the link up and idle, 3 to 5% while audio
 * streamed. Nothing here changes how an alert behaves.
 */
class BleHearingMeter(private val config: Config = Config()) {

    data class Config(
        /** Only devices at least this strong are used as references: a weak one is missed for its own reasons. */
        val strongRssi: Int = -75,
        /** Hearings of one device before its pace is worked out. */
        val minHearings: Int = 6,
        /** Normal look-back for a reading. */
        val windowMs: Long = 60_000L,
        /** Look-back used when the normal one holds too few hearings to say anything. */
        val maxWindowMs: Long = 300_000L,
        /** A reference counts only if it should have sent at least this many broadcasts in the look-back. */
        val minExpected: Double = 8.0,
        /** While the phone has not moved, a silent reference is taken to be still there for this long. */
        val stationaryGraceMs: Long = 300_000L,
        /** A reference that travels with the phone is taken to be still there for this long. */
        val carriedGraceMs: Long = 600_000L,
        /** Heard across this much road: it travels with the phone. */
        val carriedAfterM: Double = 200.0,
        /** A reference that does not travel with the phone is left behind after this much road. */
        val goneAfterM: Double = 60.0,
        /** Share caught with nothing else using the radio. Measured 74 to 82% on the test phone. */
        val normalShare: Double = 0.75,
        val maxDevices: Int = 300,
        /** Scatter of the time stamps the phone puts on broadcasts, milliseconds. */
        val timingNoiseMs: Double = 8.0,
        val maxSpeedStepMs: Long = 3_000L
    )

    enum class Level {
        /** At least 60% of normal. */
        GOOD,
        /** 20 to 60% of normal. */
        REDUCED,
        /** Under 20% of normal: most of what passes is missed. */
        POOR,
        /** No reference device to measure against. */
        UNKNOWN
    }

    data class Reading(
        /** Share of nearby strong devices' broadcasts that reached the app, 0 to 1. Null when unknown. */
        val share: Double?,
        /** The same against [Config.normalShare], capped at 1. Null when unknown. */
        val ofNormal: Double?,
        val level: Level,
        /** Reference devices the reading rests on. */
        val references: Int,
        /** Hearings of those devices inside the look-back. */
        val hearings: Int,
        val windowMs: Long
    )

    private class Device(val address: String, val layout: Int, val firstMs: Long, val odoFirst: Double) {
        val times = LongArray(RING)
        var count = 0
        var lastMs = firstMs
        var odoLast = odoFirst
        var rssi = 0.0
        var periodMs = 0.0
        var fittedAtCount = 0
        var fittedAtMs = 0L
        var failedFits = 0
        val bucketCount = IntArray(BUCKETS)
        val bucketIndex = LongArray(BUCKETS) { -1L }

        fun add(timeMs: Long) {
            times[count % RING] = timeMs
            count++
            val idx = timeMs / BUCKET_MS
            val slot = (idx % BUCKETS).toInt()
            if (bucketIndex[slot] != idx) { bucketIndex[slot] = idx; bucketCount[slot] = 0 }
            bucketCount[slot]++
        }

        /** Hearings from the bucket holding [fromMs] to the bucket holding [toMs]. */
        fun heard(fromMs: Long, toMs: Long): Int {
            var n = 0
            var idx = fromMs / BUCKET_MS
            val last = toMs / BUCKET_MS
            while (idx <= last) {
                val slot = (idx % BUCKETS).toInt()
                if (bucketIndex[slot] == idx) n += bucketCount[slot]
                idx++
            }
            return n
        }

        fun recentTimes(): LongArray {
            val n = min(count, RING)
            val out = LongArray(n)
            for (i in 0 until n) out[i] = times[(count - n + i) % RING]
            return out
        }
    }

    private val devices = HashMap<String, Device>()
    private var odoM = 0.0
    private var lastSpeedMs = Long.MIN_VALUE
    private var lastSpeedMps = 0.0

    /** The phone's speed, about once a second. Without it every reference is treated as standing still. */
    fun onSpeed(timeMs: Long, speedMps: Double) {
        if (!speedMps.isFinite() || speedMps < 0.0) return
        if (lastSpeedMs != Long.MIN_VALUE) {
            val dt = timeMs - lastSpeedMs
            if (dt in 1..config.maxSpeedStepMs) odoM += (speedMps + lastSpeedMps) / 2.0 * dt / 1000.0
        }
        lastSpeedMs = timeMs
        lastSpeedMps = speedMps
    }

    /**
     * One received broadcast. [layout] is any number that is the same for broadcasts of the same
     * kind from one device (for example a hash of the data-field types and lengths), so that a
     * device sending two kinds of broadcast at two paces is not mistaken for one pace.
     */
    fun onAdvertisement(timeMs: Long, address: String, layout: Int, rssi: Int) {
        val key = "$address/$layout"
        var d = devices[key]
        if (d == null) {
            if (devices.size >= config.maxDevices) evict(timeMs)
            d = Device(address, layout, timeMs, odoM)
            d.rssi = rssi.toDouble()
            devices[key] = d
        }
        if (timeMs < d.lastMs) return
        d.add(timeMs)
        d.lastMs = timeMs
        d.odoLast = odoM
        d.rssi += (rssi - d.rssi) * 0.1
        val due = d.count >= config.minHearings &&
            (d.fittedAtCount == 0 || d.count >= d.fittedAtCount * 2 || timeMs - d.fittedAtMs >= REFIT_MS)
        if (due) {
            val fitted = estimatePeriodMs(d.recentTimes(), config.timingNoiseMs)
            // One failed fit keeps the old pace; two in a row drop the device as a reference.
            if (fitted != null) { d.periodMs = fitted; d.failedFits = 0 } else if (++d.failedFits >= 2) d.periodMs = 0.0
            d.fittedAtCount = d.count
            d.fittedAtMs = timeMs
        }
    }

    /** The reading as it stands at [nowMs]. */
    fun reading(nowMs: Long): Reading {
        val short = collect(nowMs, config.windowMs)
        if (short.references > 0 && short.hearings >= MIN_HEARINGS_FOR_SHORT_WINDOW) return short
        // Too few hearings to be exact: look further back, and believe whichever look-back is lower,
        // so that a minute of silence is not averaged away by what was heard before it.
        val wide = collect(nowMs, config.maxWindowMs)
        if (short.references == 0) return wide
        if (wide.references == 0) return short
        return if (wide.share!! < short.share!!) wide else short
    }

    fun reset() {
        devices.clear(); odoM = 0.0; lastSpeedMs = Long.MIN_VALUE; lastSpeedMps = 0.0
    }

    private class Ref(val d: Device, val startMs: Long, val graceEndMs: Long, val heard: Int)

    private fun collect(nowMs: Long, windowMs: Long): Reading {
        val refs = ArrayList<Ref>()
        for (d in devices.values) {
            if (d.periodMs <= 0.0 || d.rssi < config.strongRssi) continue
            val carried = d.odoLast - d.odoFirst >= config.carriedAfterM
            val grace = when {
                carried -> config.carriedGraceMs
                odoM - d.odoLast < config.goneAfterM -> config.stationaryGraceMs
                else -> 0L
            }
            val start = max(nowMs - windowMs, d.firstMs) / BUCKET_MS * BUCKET_MS
            val graceEnd = min(nowMs, d.lastMs + grace)
            if (graceEnd <= start) continue
            refs += Ref(d, start, graceEnd, d.heard(start, nowMs))
        }
        // First pass: what the references heard in the last seconds say, each up to its own last hearing.
        val heardShares = ArrayList<Double>()
        for (r in refs) {
            if (r.heard == 0 || r.d.lastMs <= r.startMs) continue
            if (nowMs - r.d.lastMs > max(LIVE_MS.toDouble(), 4.0 * r.d.periodMs)) continue
            val expected = (r.d.lastMs - r.startMs) / r.d.periodMs
            if (expected >= config.minExpected) heardShares += min(1.0, r.heard / expected)
        }
        val heardShare = median(heardShares)
        // Second pass. Deafness silences every reference at once; a device that has left falls
        // silent alone. A silence that the others' hearing, right now, makes very unlikely means it
        // has left, and its silence is then not counted. With nothing heard lately there is no such
        // evidence, and every silent reference counts as missed.
        val shares = ArrayList<Double>()
        var hearings = 0
        for (r in refs) {
            var end = r.graceEndMs
            if (heardShare != null && end > r.d.lastMs) {
                val silentBroadcasts = (end - r.d.lastMs) / r.d.periodMs
                if ((1.0 - heardShare).pow(silentBroadcasts) < LEFT_BELOW) end = max(r.d.lastMs, r.startMs)
            }
            val expected = (end - r.startMs) / r.d.periodMs
            if (expected < config.minExpected) continue
            shares += min(1.0, r.heard / expected)
            hearings += r.heard
        }
        val share = median(shares) ?: return Reading(null, null, Level.UNKNOWN, 0, 0, windowMs)
        val ofNormal = min(1.0, share / config.normalShare)
        val level = when {
            ofNormal >= 0.6 -> Level.GOOD
            ofNormal >= 0.2 -> Level.REDUCED
            else -> Level.POOR
        }
        return Reading(share, ofNormal, level, shares.size, hearings, windowMs)
    }

    private fun median(values: MutableList<Double>): Double? {
        if (values.isEmpty()) return null
        values.sort()
        val m = values.size / 2
        return if (values.size % 2 == 1) values[m] else (values[m - 1] + values[m]) / 2.0
    }

    private fun evict(nowMs: Long) {
        devices.entries.removeAll { nowMs - it.value.lastMs > STALE_MS }
        if (devices.size < config.maxDevices) return
        val oldest = devices.entries.filter { it.value.odoLast - it.value.odoFirst < config.carriedAfterM }
            .minByOrNull { it.value.lastMs } ?: devices.entries.minByOrNull { it.value.lastMs }
        if (oldest != null) devices.remove(oldest.key)
    }

    companion object {
        private const val RING = 33
        private const val BUCKET_MS = 5_000L
        private const val BUCKETS = 64
        private const val REFIT_MS = 60_000L
        private const val STALE_MS = 900_000L
        private const val MIN_HEARINGS_FOR_SHORT_WINDOW = 5
        /** A silence less likely than this, given what the other references are hearing, means the device has left. */
        private const val LEFT_BELOW = 0.01
        private const val LIVE_MS = 15_000L

        /** Every pace a broadcaster may use (20 ms to 10.24 s in steps of 0.625 ms), plus its mean random delay of 5 ms. */
        private val GRID_MS: DoubleArray = DoubleArray(16_353) { 25.0 + it * 0.625 }
        private val GRID_LN: DoubleArray = DoubleArray(GRID_MS.size) { ln(GRID_MS[it]) }
        /** Scatter each broadcast adds to the pace: the random delay is spread evenly over 0 to 10 ms. */
        private const val DELAY_SD_MS = 2.9
        private const val LN_2PI = 1.8378770664093453

        /**
         * The pace of one device from the times it was heard, or null when the gaps do not fit a
         * steady pace. Works when most broadcasts were missed: a gap of seven paces fits as well
         * as a gap of one. Each candidate pace is scored by how much better the gaps fit whole
         * multiples of it than they would by chance; a stray gap costs a fixed amount, no more.
         */
        fun estimatePeriodMs(timesMs: LongArray, timingNoiseMs: Double = 8.0): Double? {
            val gaps = DoubleArray(max(0, timesMs.size - 1))
            var n = 0
            for (i in 1 until timesMs.size) {
                val g = (timesMs[i] - timesMs[i - 1]).toDouble()
                if (g > 10.0) gaps[n++] = g
            }
            if (n < 5) return null
            var best = -1
            var bestScore = Double.NEGATIVE_INFINITY
            val noise2 = timingNoiseMs * timingNoiseMs
            for (c in GRID_MS.indices) {
                val p = GRID_MS[c]
                var score = 0.0
                for (i in 0 until n) {
                    val k = max(1L, (gaps[i] / p).roundToLong())
                    val r = gaps[i] - k * p
                    val s2 = noise2 + k * DELAY_SD_MS * DELAY_SD_MS
                    val gain = -0.5 * r * r / s2 - 0.5 * (LN_2PI + ln(s2)) + GRID_LN[c]
                    score += if (gain < -3.0) -3.0 else gain
                }
                if (score > bestScore) { bestScore = score; best = c }
            }
            if (best < 0 || bestScore / n < 1.0) return null
            val p = GRID_MS[best]
            var fit = 0
            for (i in 0 until n) {
                val k = max(1L, (gaps[i] / p).roundToLong())
                val r = gaps[i] - k * p
                if (abs(r) < 3.0 * sqrt(noise2 + k * DELAY_SD_MS * DELAY_SD_MS)) fit++
            }
            return if (fit >= n * 0.8) p else null
        }

        /**
         * Chance that a device in range for [dwellSeconds], broadcasting every [intervalSeconds],
         * is not heard once, when the phone catches [share] of broadcasts. Treats each broadcast as
         * caught or missed on its own; measured silences on the test evening matched this to
         * within a few points.
         */
        fun missChance(share: Double, dwellSeconds: Double, intervalSeconds: Double): Double {
            if (intervalSeconds <= 0.0 || dwellSeconds <= 0.0) return 1.0
            val s = share.coerceIn(0.0, 1.0)
            return (1.0 - s).pow(dwellSeconds / intervalSeconds)
        }
    }
}
