package com.sentinelr8.engine.location

/**
 * Ahead of the car or behind it: a guess from two receivers at the two ends of the car.
 *
 * A level says "near" and not "where". But a receiver at the very back of a car, under the rear window, has the
 * whole car and its passengers between it and the road ahead, and a phone at the front has them between it and
 * the road behind. So a source ahead reads stronger on the phone than on the rear receiver, and a source behind
 * the other way round. Measured on the one drive with that arrangement (25 December 2026, idea 64 in
 * docs/next-feature/IDEAS.md): for a source 100 to 500 ft ahead the phone read 0.5 dB under the rear receiver in
 * the middle case, for one behind 5.0 dB under, and the gap was the same below 25 mph, where no error of the
 * clocks can make it. One hearing by the phone, cut at -3.5 dB, was right 74 times in 100: 79 of 100 for sources
 * ahead, 59 of 100 for sources behind.
 *
 * What this is not. The cut belongs to that car and that pair of places: on another car, with the rear receiver
 * on a seat, there was no gap at all. Within 100 ft of the car it was not measured. And the phone hears a passing
 * source about once, three seconds late, so the guess is old when it arrives: its age is part of it.
 *
 * Give it the rear receiver's readings as they come and the phone's hearings with their lateness already taken
 * off. Pure Kotlin; not safe for use from several threads at once, so call it under the caller's own lock.
 */
class EndsGuess(private val config: Config = Config()) {

    data class Config(
        /** The phone's level minus the rear receiver's: above this the source is taken to be ahead. */
        val cutDb: Double = -3.5,
        /** The rear receiver's readings count for a hearing of the phone when they lie within this of it. */
        val matchMs: Long = 750L,
        /** The rear receiver's readings are kept this long: a hearing of the phone arrives three to five seconds after it was made. */
        val routerKeepMs: Long = 12_000L,
        /** A comparison counts towards the guess for this long. */
        val holdMs: Long = 20_000L,
        /** More networks than this are never held at once; the longest unheard go first. */
        val maxAddresses: Int = 4_000
    )

    /** One hearing of the phone beside the rear receiver's readings of the same moment: the raw material of a guess. */
    data class Compared(
        val key: String, val address: String, val atMs: Long, val phoneRssi: Int,
        val routerDb: Double, val routerReadings: Int, val diffDb: Double
    )

    /**
     * @property ahead the guess
     * @property hearings how many hearings of the phone it rests on
     * @property diffDb their average difference, to be read against [Config.cutDb]
     * @property lastAtMs when the newest of them was made
     */
    data class Guess(val ahead: Boolean, val hearings: Int, val diffDb: Double, val lastAtMs: Long)

    private class Reading(val atMs: Long, val rssi: Int)
    private class Diff(val atMs: Long, val db: Double)

    private val router = HashMap<String, ArrayDeque<Reading>>()
    private val diffs = HashMap<String, ArrayDeque<Diff>>()
    private var newestMs = 0L

    /** A reading of the rear receiver, its level as a phone would hear it. */
    fun onRouter(address: String, rssi: Int, heardAtMs: Long) {
        val a = address.uppercase()
        if (a.length != 17) return
        val q = router.getOrPut(a) { ArrayDeque() }
        q.addLast(Reading(heardAtMs, rssi))
        while (q.size > 1 && heardAtMs - q.first().atMs > config.routerKeepMs) q.removeFirst()
        if (heardAtMs > newestMs) newestMs = heardAtMs
        if (router.size > config.maxAddresses) {
            router.values.removeAll { newestMs - it.last().atMs > config.routerKeepMs }
            // Still too many: a street with thousands of networks. Drop the weakest half; a source worth a guess is not among them.
            if (router.size > config.maxAddresses) {
                val levels = router.values.map { it.last().rssi }.sorted()
                val floor = levels[levels.size / 2]
                router.values.removeAll { it.last().rssi < floor }
            }
        }
    }

    /**
     * A hearing of the phone, [heardAtMs] being when the radio truly heard it. Gives back the comparison it led
     * to, or null when the rear receiver has no reading of that network in that moment.
     */
    fun onPhone(address: String, rssi: Int, heardAtMs: Long): Compared? {
        val a = address.uppercase()
        if (a.length != 17) return null
        val q = router[a] ?: return null
        var sum = 0.0
        var n = 0
        for (r in q) {
            if (r.atMs < heardAtMs - config.matchMs || r.atMs > heardAtMs + config.matchMs) continue
            sum += r.rssi
            n++
        }
        if (n == 0) return null
        val level = sum / n
        val key = SourcePlacer.boxKey(a)
        val d = diffs.getOrPut(key) { ArrayDeque() }
        d.addLast(Diff(heardAtMs, rssi - level))
        while (d.size > 1 && heardAtMs - d.first().atMs > config.holdMs) d.removeFirst()
        if (diffs.size > config.maxAddresses) diffs.values.removeAll { heardAtMs - it.last().atMs > config.holdMs }
        return Compared(key, a, heardAtMs, rssi, level, n, rssi - level)
    }

    /** The guess for one box now, or null when the phone has not heard it beside the rear receiver in the last [Config.holdMs]. */
    fun guess(key: String, nowMs: Long): Guess? {
        val d = diffs[key] ?: return null
        var sum = 0.0
        var n = 0
        var last = 0L
        for (x in d) {
            if (nowMs - x.atMs > config.holdMs) continue
            sum += x.db
            n++
            if (x.atMs > last) last = x.atMs
        }
        if (n == 0) return null
        val mean = sum / n
        return Guess(mean > config.cutDb, n, mean, last)
    }

    fun clear() {
        router.clear()
        diffs.clear()
        newestMs = 0L
    }
}
