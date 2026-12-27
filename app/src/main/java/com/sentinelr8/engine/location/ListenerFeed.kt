package com.sentinelr8.engine.location

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The live stream of a listening box in the car, turned into hearings on the phone's clock. The box only
 * receives; it hands its readings to the phone over a cable. Pure Kotlin: no Android and no network here.
 *
 * Lines of the stream: `#hello,boot=N,now=SECONDS` once at the start; `#now,SECONDS` at least once a second,
 * the box's own clock at the moment of sending; `#look,start,end,channels...` ahead of the readings of one look;
 * and a reading, `lookStart,lookEnd,address,channel,level,noise,onChannel,name`. Times are seconds on the box's
 * clock. A look visits its channels in turn, so a reading is put at the middle of its channel's share of the look.
 *
 * The two clocks are tied by the `now` lines. A line can reach the phone late but never early, so the smallest
 * (arrival on the phone minus the box's `now`) of the last half minute is the difference between the clocks.
 */
class ListenerFeed(private val config: Config = Config()) {

    data class Config(
        /** How many of the latest clock lines are kept for the tie. */
        val ties: Int = 30,
        /** A reading older than this when it arrives is a leftover, not live, and is dropped. */
        val maxAgeMs: Long = 8_000L,
        /**
         * How much stronger the box reads than a phone at the same moment (measured: 8 to 9 dB at 2.4 GHz, 4 to 6 at
         * 5 GHz). It is taken off, so that the map's tables, which were measured on a phone, still fit.
         */
        val gain24Db: Int = 8,
        val gain5Db: Int = 5
    )

    /**
     * One reading of the box: [rssi] is the level a phone would have read, [rawRssi] what the box read. [spec] is the
     * channel as the box wrote it, with the width of a wide network (`157/80`, `36l`); [channel] is its number alone.
     */
    data class Hearing(val address: String, val name: String, val channel: Int, val rssi: Int, val rawRssi: Int, val heardAtMs: Long, val spec: String = "")

    private val recent = ArrayDeque<Double>()
    private var order24: List<Int> = emptyList()
    private var order5: List<Int> = emptyList()

    /** The box's count of its own power-ups, from its greeting; -1 before one came. */
    var boot: Int = -1
        private set
    var hearings: Long = 0
        private set
    var dropped: Long = 0
        private set

    /** Phone clock minus box clock in milliseconds; null before the first clock line. */
    val offsetMs: Double? get() = recent.minOrNull()

    /** One line of the stream and the phone's clock when it arrived. Gives back the reading it holds, if it holds one. */
    fun onLine(line: String, arrivedMs: Long): Hearing? {
        if (line.isEmpty()) return null
        if (line[0] == '#') {
            when {
                line.startsWith("#now,") -> line.substring(5).trim().toDoubleOrNull()?.let { tie(it, arrivedMs) }
                line.startsWith("#hello,") -> {
                    // A new connection, perhaps after a power-up of the box: its clock may have started again.
                    recent.clear()
                    order24 = emptyList()
                    order5 = emptyList()
                    for (part in line.split(',')) {
                        if (part.startsWith("boot=")) boot = part.substring(5).trim().toIntOrNull() ?: -1
                        if (part.startsWith("now=")) part.substring(4).trim().toDoubleOrNull()?.let { tie(it, arrivedMs) }
                    }
                }
                line.startsWith("#look,") -> {
                    val channels = line.split(',').drop(3).mapNotNull { it.trim().toIntOrNull() }
                    if (channels.isNotEmpty()) {
                        if (channels[0] <= 14) order24 = channels else order5 = channels
                    }
                }
            }
            return null
        }
        val f = line.split(',', limit = 8)
        val start = f.getOrNull(0)?.toDoubleOrNull()
        val end = f.getOrNull(1)?.toDoubleOrNull()
        // A wide network's channel comes with its width, as in 157/80: the number in front is the channel it announces itself on.
        val channel = f.getOrNull(3)?.takeWhile { it.isDigit() }?.toIntOrNull()
        val level = f.getOrNull(4)?.toIntOrNull()
        val off = offsetMs
        if (f.size < 7 || start == null || end == null || channel == null || level == null || off == null ||
            f[2].length != 17 || level >= 0 || level < -110 || end < start
        ) {
            dropped++
            return null
        }
        val order = (if (channel <= 14) order24 else order5).ifEmpty { listOf(channel) }
        var k = 0
        for (i in order.indices) if (abs(order[i] - channel) < abs(order[k] - channel)) k = i
        val seconds = start + (k + 0.5) / order.size * (end - start)
        val heard = (seconds * 1000.0 + off).roundToLong()
        if (arrivedMs - heard > config.maxAgeMs || heard - arrivedMs > 1_000L) {
            dropped++
            return null
        }
        hearings++
        val gain = if (channel <= 14) config.gain24Db else config.gain5Db
        return Hearing(f[2].uppercase(), if (f.size > 7) nameOf(f[7]) else "", channel, level - gain, level, heard, f[3].trim())
    }

    private fun tie(boxSeconds: Double, arrivedMs: Long) {
        recent.addLast(arrivedMs - boxSeconds * 1000.0)
        while (recent.size > config.ties) recent.removeFirst()
    }

    companion object {
        /**
         * A network name as the box writes it, made into the name a phone gives for the same network. The box
         * writes every byte that is not plain text as `\xNN`. A hidden network that sends zeros in place of a name
         * therefore arrives as `\x00\x00...`, where a phone gives an empty name; left as it came, the app's rules
         * took it for a name someone had typed, and a hidden router of a make they know was shown as a fleet's.
         * Found on 27 December 2026 while checking an outside audit; no such router had been met on any drive.
         */
        fun nameOf(written: String): String {
            if (written.indexOf('\\') < 0) return written
            val bytes = java.io.ByteArrayOutputStream(written.length)
            var i = 0
            while (i < written.length) {
                val c = written[i]
                val hex = if (c == '\\' && i + 3 < written.length && written[i + 1] == 'x') written.substring(i + 2, i + 4).toIntOrNull(16) else null
                if (hex != null) {
                    bytes.write(hex)
                    i += 4
                } else {
                    bytes.write(c.toString().toByteArray(Charsets.UTF_8))
                    i++
                }
            }
            return String(bytes.toByteArray(), Charsets.UTF_8).filterNot { it.isISOControl() }
        }

        /** No line of the feed is nearly this long; see [readLine]. */
        const val MAX_LINE = 600

        /**
         * One line of the feed, and never more than [max] characters of it. Whatever answers on the feed's port is
         * not trusted to end its lines: a line longer than that is an error, so that the connection is closed and
         * made afresh instead of the phone's memory filling up. Null at the end of the stream.
         */
        fun readLine(reader: java.io.Reader, max: Int = MAX_LINE): String? {
            val sb = StringBuilder(96)
            while (true) {
                val c = reader.read()
                if (c < 0) return if (sb.isEmpty()) null else sb.toString()
                if (c == '\n'.code) return sb.toString()
                if (c == '\r'.code) continue
                if (sb.length >= max) throw java.io.IOException("a line without an end")
                sb.append(c.toChar())
            }
        }
    }
}
