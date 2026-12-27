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
 * So it checks itself as the car drives. Once the car has passed a standing source the place of that source is
 * known, and with it whether each earlier hearing was made with the source ahead or behind: give those back with
 * [onJudged]. From them [check] says whether the two receivers tell ahead from behind in this car at all. If they
 * do, the cut is set half way between the two kinds as measured here; if they hear alike, no guess is given.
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
        /** A guess is shown for this long after its newest hearing, with its age beside it. */
        val holdMs: Long = 20_000L,
        /**
         * A guess rests on its newest hearing and on those made within this before it: two scans of the phone at
         * most. Anything older was made from another place on the road, often with the source on the other side of the car.
         */
        val averageMs: Long = 5_000L,
        /** More networks than this are never held at once; the longest unheard go first. */
        val maxAddresses: Int = 4_000,
        /** The check says nothing before it has this many judged hearings of sources ahead, and as many of sources behind. */
        val checkMinSide: Int = 30,
        /**
         * Sources ahead must read at least this much stronger on the phone, against the rear receiver, than sources
         * behind. With less, one hearing is right little more often than a coin. Measured: 5 dB with the rear
         * receiver under the rear window of one car, about 2 dB with it on a back seat of another.
         */
        val checkMinGapDb: Double = 3.0,
        /** The check rests on the latest this many judged hearings of each kind. */
        val checkKeep: Int = 150
    )

    /** What the check of the two receivers has found in this car. */
    enum class Standing {
        /** Too few judged hearings yet: guesses are made with [Config.cutDb], measured in another car. */
        UNCHECKED,
        /** Sources ahead read stronger on the phone than sources behind: guesses are made with the cut measured here. */
        WORKS,
        /** The two receivers hear sources ahead and behind alike: no guess is made. */
        ALIKE
    }

    /**
     * The check as it stands.
     *
     * @property ahead judged hearings of sources ahead, and [behind] of sources behind, that it rests on
     * @property aheadDb the middle difference (the phone's level less the rear receiver's) for sources ahead; [behindDb] for sources behind
     * @property cutDb the cut that guesses are made with now
     */
    data class Check(val standing: Standing, val ahead: Int, val behind: Int, val aheadDb: Double, val behindDb: Double, val cutDb: Double) {
        /** How much stronger sources ahead read than sources behind; what the whole guess lives on. */
        val gapDb: Double get() = aheadDb - behindDb
    }

    /** One hearing of the phone beside the rear receiver's readings of the same moment: the raw material of a guess. */
    data class Compared(
        val key: String, val address: String, val atMs: Long, val phoneRssi: Int,
        val routerDb: Double, val routerReadings: Int, val diffDb: Double
    )

    /**
     * @property ahead the guess
     * @property hearings how many hearings of the phone it rests on: the newest and those within [Config.averageMs] before it
     * @property diffDb their average difference, to be read against the cut in use ([Check.cutDb])
     * @property lastAtMs when the newest of them was made
     */
    data class Guess(val ahead: Boolean, val hearings: Int, val diffDb: Double, val lastAtMs: Long)

    private class Reading(val atMs: Long, val rssi: Int)
    private class Diff(val atMs: Long, val db: Double)

    private val router = HashMap<String, ArrayDeque<Reading>>()
    private val diffs = HashMap<String, ArrayDeque<Diff>>()
    private var newestMs = 0L
    private val judgedAhead = ArrayDeque<Double>()
    private val judgedBehind = ArrayDeque<Double>()
    private var checked: Check? = null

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

    /**
     * A comparison whose truth has come in: the car has passed the source, so it is known whether the source was
     * [ahead] or behind when the phone heard it. Give only standing sources passed closely, heard 100 to 500 ft off.
     */
    fun onJudged(diffDb: Double, ahead: Boolean) {
        val q = if (ahead) judgedAhead else judgedBehind
        q.addLast(diffDb)
        while (q.size > config.checkKeep) q.removeFirst()
        checked = null
    }

    /** Whether the two receivers tell ahead from behind in this car, from the hearings judged so far. */
    fun check(): Check {
        checked?.let { return it }
        val a = middle(judgedAhead)
        val b = middle(judgedBehind)
        val enough = judgedAhead.size >= config.checkMinSide && judgedBehind.size >= config.checkMinSide
        val c = when {
            !enough -> Check(Standing.UNCHECKED, judgedAhead.size, judgedBehind.size, a, b, config.cutDb)
            a - b >= config.checkMinGapDb -> Check(Standing.WORKS, judgedAhead.size, judgedBehind.size, a, b, (a + b) / 2)
            else -> Check(Standing.ALIKE, judgedAhead.size, judgedBehind.size, a, b, config.cutDb)
        }
        checked = c
        return c
    }

    private fun middle(q: ArrayDeque<Double>): Double {
        if (q.isEmpty()) return 0.0
        val v = q.sorted()
        return if (v.size % 2 == 1) v[v.size / 2] else (v[v.size / 2 - 1] + v[v.size / 2]) / 2
    }

    /**
     * The guess for one box now. Null when the phone has not heard it beside the rear receiver in the last
     * [Config.holdMs], and null for every box once the check has found that the two receivers hear alike.
     */
    fun guess(key: String, nowMs: Long): Guess? {
        val c = check()
        if (c.standing == Standing.ALIKE) return null
        val d = diffs[key] ?: return null
        var last = Long.MIN_VALUE
        for (x in d) if (nowMs - x.atMs <= config.holdMs && x.atMs > last) last = x.atMs
        if (last == Long.MIN_VALUE) return null
        var sum = 0.0
        var n = 0
        for (x in d) {
            if (x.atMs > last || last - x.atMs > config.averageMs) continue
            sum += x.db
            n++
        }
        val mean = sum / n
        return Guess(mean > c.cutDb, n, mean, last)
    }

    /**
     * Forgets the readings and the guesses. The check stays: it is about the car and where the two receivers lie
     * in it, which a long stop does not change. A move of either receiver shows in it as new hearings come in.
     */
    fun clear() {
        router.clear()
        diffs.clear()
        newestMs = 0L
    }

    /** Forgets the check as well. */
    fun clearCheck() {
        judgedAhead.clear()
        judgedBehind.clear()
        checked = null
    }
}
