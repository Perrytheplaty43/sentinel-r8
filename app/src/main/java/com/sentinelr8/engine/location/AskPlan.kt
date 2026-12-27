package com.sentinelr8.engine.location

/**
 * Whom to ask for a timed reply, and when. Pure Kotlin: no Android here.
 *
 * A phone can time how long a router takes to acknowledge a frame and so measure the distance to it. The phone
 * alone learns of a router from a scan result that is seconds old, and by then a router beside the road is out
 * of reach (the road test of 23 December 2026: 2 requests in 100 answered at speed). A listening box in the car
 * names a source and its channel within a fraction of a second of first hearing it. This class keeps what the
 * box (and the phone's own scans) heard last and says which sources are worth a request right now.
 *
 * The rules, in the order they are applied:
 *  - only a source heard a moment ago, at a level at which a reply has ever come back;
 *  - a source the app's rules match always; any other source only when the test switch is on;
 *  - a source that did not answer is left alone for a while, unless it is clearly stronger than when last asked;
 *  - matched sources first, then sources that have answered (several distances of one source are worth more
 *    than one each of many), then the strongest; while a matched source is in reach, nothing else is asked;
 *  - of one box one network only: each network of a box answers after a wait of its own, so their distances
 *    cannot be put together;
 *  - one source in a request. Measured on a desk with the app scanning (26 December 2026): a request for one
 *    source takes half a second, for three a second and a half. So one a request is no faster overall; what
 *    it gives is that a matched source gets every request. The few sources that are followed are asked in turn;
 *  - in the test, a source that has just answered is asked alone for as long as it goes on answering. On the
 *    road (26 December 2026) one request in five was answered, a quarter of the routers answered well and a
 *    quarter never, and after an answer the next request to the same router was answered nearly three times
 *    as often as after none. Asked in turn with two others, hardly a router gave the five readings a place
 *    needs. A source the rules match is not touched by this: it has every request anyway;
 *  - a network on a double-width channel at 2.4 GHz is asked on its main half alone ([asAsked]): the phone
 *    refuses the wide request outright.
 */
class AskPlan(private val rules: Rules = Rules()) {

    data class Rules(
        /** The weakest level, on a phone's scale, at which a source is asked. Standing still, no reply came below it. */
        val askRssi: Int = -84,
        /** How long a hearing of the listening box counts as "now". */
        val freshMs: Long = 1_500L,
        /** Sources in one request, and how many sources are followed in turn while each is asked alone. */
        val maxTargets: Int = 1,
        val followed: Int = 3,
        /** Networks of one box that may be asked. */
        val perBox: Int = 1,
        /** Requests in a row with no answer before a source is left alone, and for how long. */
        val missesBeforeWait: Int = 2,
        val waitMs: Long = 2_500L,
        /** A source that answered within [stayMs] is allowed this many requests in a row with no answer. */
        val missesAfterAnswer: Int = 4,
        val stayMs: Long = 5_000L,
        /** In the test: a source that answered within [stayMs] is asked alone. */
        val stay: Boolean = true,
        /** Read this much stronger than at the last request, a waiting source is asked again at once. */
        val strongerDb: Int = 4,
        /** The same network is not asked more often than this. */
        val minGapMs: Long = 200L,
        val forgetMs: Long = 30_000L,
        val maxSources: Int = 800
    )

    /**
     * Where a network sends: its channel number, that channel's frequency, the width of the whole block it uses
     * and the middle of that block (0 for a plain 20 MHz channel, as Android writes it).
     */
    data class Channel(val number: Int, val freqMhz: Int, val widthMhz: Int, val centerMhz: Int) {
        val band5: Boolean get() = freqMhz >= 4_900
    }

    data class Target(val address: String, val box: String, val channel: Channel, val rssi: Int, val matched: Boolean, val heardAtMs: Long)

    private class Source(val address: String, val box: String) {
        var channel = Channel(0, 0, 20, 0)
        var rssi = -200
        var heardAtMs = 0L
        var freshUntilMs = 0L
        var matched = false
        var misses = 0
        var lastAskMs = 0L
        var lastAskRssi = -200
        var waitUntilMs = 0L
        var answered = 0
        var lastAnswerMs = 0L
    }

    private val sources = HashMap<String, Source>()

    /** Requests sent and answers got, per network, since the start. */
    var asked = 0L
        private set
    var answered = 0L
        private set

    /**
     * One hearing: the network's address, where it sends, its level on a phone's scale, when it was heard and
     * whether the app's rules match it. [holdMs] is how long the hearing counts as "now": short for the
     * listening box, longer for a phone's scan result, which is seconds old when it arrives.
     */
    @Synchronized
    fun onHearing(address: String, channel: Channel, rssi: Int, heardAtMs: Long, matched: Boolean, holdMs: Long = rules.freshMs) {
        if (address.length != 17) return
        val key = address.uppercase()
        val s = sources.getOrPut(key) { Source(key, SourcePlacer.boxKey(key)) }
        if (heardAtMs < s.heardAtMs) return
        s.channel = channel
        s.rssi = rssi
        s.heardAtMs = heardAtMs
        s.freshUntilMs = heardAtMs + holdMs
        // Once matched, matched: one network of a box may carry the name the rule goes by and the next reading none.
        if (matched) s.matched = true
        if (sources.size > rules.maxSources) sources.values.removeAll { heardAtMs - it.heardAtMs > rules.forgetMs }
    }

    /** The sources to put into the next request, best first; empty when nothing is worth asking. */
    @Synchronized
    fun next(nowMs: Long, askAll: Boolean): List<Target> {
        val can = ArrayList<Source>()
        for (s in sources.values) {
            if (!s.matched && !askAll) continue
            if (nowMs > s.freshUntilMs || s.rssi < rules.askRssi) continue
            if (!askable(s.channel)) continue
            if (nowMs - s.lastAskMs < rules.minGapMs) continue
            if (nowMs < s.waitUntilMs && s.rssi < s.lastAskRssi + rules.strongerDb) continue
            can += s
        }
        if (can.isEmpty()) return emptyList()
        can.sortWith(
            compareByDescending<Source> { it.matched }
                .thenByDescending { justAnswered(it, nowMs) }
                .thenByDescending { it.rssi }
        )
        // While a source the rules match is in reach it has the air to itself.
        val anyMatched = can.first().matched
        val set = ArrayList<Source>()
        val perBox = HashMap<String, ArrayList<Source>>()
        val room = maxOf(rules.maxTargets, rules.followed)
        for (s in can) {
            if (set.size >= room) break
            if (anyMatched && !s.matched) break
            val mates = perBox.getOrPut(s.box) { ArrayList() }
            // Of one box: [Rules.perBox] networks at most, and a further one only on the other band.
            if (mates.size >= rules.perBox || mates.any { it.channel.band5 == s.channel.band5 }) continue
            mates += s
            set += s
        }
        // In the test, the source that answered last is asked alone while it goes on answering.
        val staying = if (rules.stay && !anyMatched) set.filter { justAnswered(it, nowMs) }.maxByOrNull { it.lastAnswerMs } else null
        // Otherwise one source a request: of those followed, the one that has waited longest.
        val pick = when {
            staying != null -> listOf(staying)
            rules.maxTargets == 1 -> listOfNotNull(set.minByOrNull { it.lastAskMs })
            else -> set.take(rules.maxTargets)
        }
        return pick.map { Target(it.address, it.box, it.channel, it.rssi, it.matched, it.heardAtMs) }
    }

    private fun justAnswered(s: Source, nowMs: Long) = s.answered > 0 && nowMs - s.lastAnswerMs <= rules.stayMs

    /** A request has gone out to these networks. */
    @Synchronized
    fun onAsked(addresses: Collection<String>, nowMs: Long) {
        for (a in addresses) {
            val s = sources[a.uppercase()] ?: continue
            s.lastAskMs = nowMs
            s.lastAskRssi = s.rssi
            asked++
        }
    }

    /** What came of asking one network. */
    @Synchronized
    fun onAnswer(address: String, ok: Boolean, nowMs: Long) {
        val s = sources[address.uppercase()] ?: return
        if (ok) {
            s.misses = 0
            s.waitUntilMs = 0L
            s.answered++
            s.lastAnswerMs = nowMs
            answered++
        } else {
            s.misses++
            // A source that has just answered is worth a few more requests than one that never has.
            val allowed = if (justAnswered(s, nowMs)) maxOf(rules.missesAfterAnswer, rules.missesBeforeWait) else rules.missesBeforeWait
            if (s.misses >= allowed) s.waitUntilMs = nowMs + rules.waitMs
        }
    }

    /** A whole request failed without a word about any one network: each of them counts as not answered. */
    @Synchronized
    fun onFailed(addresses: Collection<String>, nowMs: Long) {
        for (a in addresses) onAnswer(a, false, nowMs)
    }

    companion object {
        /**
         * A phone may not send on the channels it has to share with weather radar unless it is joined to a network
         * there, and the bands above 5.9 GHz are another matter again. Sources there are heard and never asked.
         * The same goes for the edges a phone here may not use freely: 2.4 GHz above channel 11 and 5 GHz above
         * channel 165. What is left is channels 1 to 11, 36 to 48 and 149 to 165, by the main channel; a block
         * wider than that is narrowed by [asAsked].
         */
        fun askable(c: Channel): Boolean = c.freqMhz in 2_412..2_462 || c.freqMhz in 5_180..5_240 || c.freqMhz in 5_745..5_825

        /**
         * The channel a request is sent on. At 2.4 GHz a network that uses a double-width block is asked on its
         * main channel alone, as a plain 20 MHz one: this phone refuses a timing request for the wide block
         * within a hundredth of a second, however the request is built (302 of 302 on the road, 26 December
         * 2026). Every router listens on its main channel.
         *
         * At 5 GHz a request is sent across the whole block it names, so a block may not reach outside the
         * channels [askable] allows. A 160 MHz block always does (36 to 64 takes in radar channels, 149 to 177
         * the top of the band): the 80 MHz half around the main channel is asked. A block that still reaches
         * outside is asked on its main channel alone.
         */
        fun asAsked(c: Channel): Channel {
            if (!c.band5) return if (c.widthMhz > 20) Channel(c.number, c.freqMhz, 20, 0) else c
            if (c.widthMhz <= 20) return c
            val block = if (c.widthMhz >= 160) Channel(c.number, c.freqMhz, 80, freqOf(blockStart(c.number, 16) + 6)) else c
            val low = block.centerMhz - block.widthMhz / 2
            val high = block.centerMhz + block.widthMhz / 2
            val inside = (low >= 5_170 && high <= 5_250) || (low >= 5_735 && high <= 5_835)
            return if (inside) block else Channel(c.number, c.freqMhz, 20, 0)
        }

        /** The frequency of a channel number, or 0 for a number that is none. */
        fun freqOf(number: Int): Int = when (number) {
            in 1..13 -> 2_407 + 5 * number
            14 -> 2_484
            in 32..177 -> 5_000 + 5 * number
            else -> 0
        }

        /**
         * A channel as the listening box writes it: `6` (20 MHz), `6u` and `36l` (40 MHz, the named channel being
         * the upper or the lower half), `44/80` and `100/160` (the named channel inside a wider block). Null for
         * anything else.
         */
        fun channelOf(spec: String): Channel? {
            val digits = spec.takeWhile { it.isDigit() }
            val number = digits.toIntOrNull() ?: return null
            val freq = freqOf(number)
            if (freq == 0) return null
            val rest = spec.substring(digits.length).trim().lowercase()
            return when {
                rest.isEmpty() -> Channel(number, freq, 20, 0)
                rest == "l" -> Channel(number, freq, 40, freq + 10)
                rest == "u" -> Channel(number, freq, 40, freq - 10)
                rest == "/40" && number >= 32 -> Channel(number, freq, 40, freqOf(blockStart(number, 8) + 2))
                rest == "/80" && number >= 32 -> Channel(number, freq, 80, freqOf(blockStart(number, 16) + 6))
                rest == "/160" && number >= 32 -> Channel(number, freq, 160, freqOf(blockStart(number, 32) + 14))
                else -> null
            }
        }

        /** From a phone's own scan result: the frequency it names, the block's width in MHz and its middle. */
        fun channelOf(freqMhz: Int, widthMhz: Int, centerMhz: Int): Channel? {
            val number = when {
                freqMhz == 2_484 -> 14
                freqMhz in 2_412..2_472 -> (freqMhz - 2_407) / 5
                freqMhz in 5_160..5_885 -> (freqMhz - 5_000) / 5
                else -> return null
            }
            return Channel(number, freqMhz, widthMhz, if (widthMhz <= 20) 0 else centerMhz)
        }

        /** The first channel of the block of [span] channel numbers that [number] lies in. The 5 GHz blocks start at 36, at 100 and at 149. */
        private fun blockStart(number: Int, span: Int): Int {
            val base = when {
                number >= 149 -> 149
                number >= 100 -> 100
                else -> 36
            }
            return base + (number - base) / span * span
        }
    }
}
