package com.sentinelr8.engine.location

import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.domain.signatures.SignatureMatcher
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * A recorded drive run again through the pin board, fed the way the developer build feeds it: every fix,
 * every hearing, and once a second the alerts on screen. What comes out is what the map would have drawn.
 *
 * The recording is private and is not in the repository. Set SENTINEL_PINS_REPLAY to a feed file to run
 * this; without it the test is skipped. Rows of the feed, in time order:
 * `F,timeMs,lat,lon,speedMps,bearingDeg,accuracyM` a fix (bearing empty when there is none);
 * `W,arrivedMs,address,rssi,heardMs,open,name` a Wi-Fi hearing (open: 1 when the network asks for no password);
 * `B,timeMs,address,rssi` a Bluetooth hearing;
 * `P,arrivedMs,address,rssi,stampMs` a Wi-Fi hearing of the phone itself while a listening box feeds the map (with SENTINEL_PINS_LISTENER=1);
 * `T,timeMs,address|w|label;address|b|label` one tick with the alerts shown (w: Wi-Fi, b: Bluetooth).
 *
 * Other settings, all optional: SENTINEL_PINS_OUT (where the rows go; default beside the feed),
 * SENTINEL_PINS_LATE_MS (how late the feed's Wi-Fi stamps run: 3000 for a phone, 0 for a listener that stamps
 * a hearing when it happens), SENTINEL_PINS_MAX_ROWS (alert rows kept; the app keeps 2),
 * SENTINEL_PINS_MEMORY=0 (no source is drawn from an earlier pass),
 * SENTINEL_PINS_ROUND=0 (a place is never drawn ahead against the metres driven),
 * SENTINEL_PINS_REMEMBER_RSSI (the weakest pass that is remembered, to set the map beside the one an earlier rule gave),
 * SENTINEL_PINS_SNAP_AT (times in ms, separated by `;`, at which every dot of the map is written too), and
 * SENTINEL_PINS_ALERTS=rules, which takes the Wi-Fi alerts from the app's own rules applied to the feed's
 * hearings instead of from the T rows. That last one is a simplification: an alert is up from the first
 * hearing that matches a rule until [ALERT_HOLD_MS] after the last, with none of the app's other conditions.
 *
 * Rows written: `R` an alert row as the developer build records it, with the time in front; `U` an alert
 * with no place yet; `A` a rule-made alert coming up; `S` and `D` the whole map at the asked-for times;
 * `J` a hearing of the phone judged ahead or behind once its source was passed (box, difference, metres ahead),
 * `E` the check of the two receivers whenever it has moved on, and `N` a turn-round the engine has found
 * (its count, and how many seconds before the tick it was found).
 */
class SourcePinBoardReplayTest {

    @Test
    fun replayOfARecordedDriveThroughThePinBoard() {
        val path = System.getenv("SENTINEL_PINS_REPLAY")
        assumeTrue("no private recording configured", !path.isNullOrBlank() && File(path!!).isFile)
        val out = File(System.getenv("SENTINEL_PINS_OUT")?.takeIf { it.isNotBlank() } ?: "$path.rows.csv")
        val lateEnv = System.getenv("SENTINEL_PINS_LATE_MS")?.toLongOrNull()
        // SENTINEL_PINS_LISTENER=1: the feed's Wi-Fi hearings are a listening box's, and take the path the live feed takes.
        val listener = System.getenv("SENTINEL_PINS_LISTENER") == "1"
        val maxRows = System.getenv("SENTINEL_PINS_MAX_ROWS")?.toIntOrNull() ?: 2
        val byRules = System.getenv("SENTINEL_PINS_ALERTS") == "rules"
        val snapAt = (System.getenv("SENTINEL_PINS_SNAP_AT") ?: "").split(';').mapNotNull { it.trim().toLongOrNull() }

        val base = SourcePinBoard.Config(maxRows = maxRows)
        // SENTINEL_PINS_MEMORY=0: no source is drawn from an earlier pass, to set the map with the memory beside the map without it.
        val noMemory = System.getenv("SENTINEL_PINS_MEMORY") == "0"
        // SENTINEL_PINS_ROUND=0: a place is never drawn ahead against the metres driven, to see what that rule alone changes.
        val noRound = System.getenv("SENTINEL_PINS_ROUND") == "0"
        var placing = SourcePlacer.Config()
        if (noMemory) placing = placing.copy(rememberRssi = Int.MAX_VALUE)
        if (noRound) placing = placing.copy(roundBehindM = Double.MAX_VALUE)
        System.getenv("SENTINEL_PINS_REMEMBER_RSSI")?.toIntOrNull()?.let { placing = placing.copy(rememberRssi = it) }
        val board = SourcePinBoard(
            placer = SourcePlacer(placing),
            config = if (listener) base.copy(listenerStampLateMs = lateEnv ?: base.listenerStampLateMs) else base.copy(wifiStampLateMs = lateEnv ?: 3_000L)
        )
        val rules = DefaultSignatureCatalog.defaultRules
        class Up(val address: String, val label: String, var lastMs: Long)
        val up = LinkedHashMap<String, Up>()
        var ticks = 0
        var rows = 0
        var made = 0
        fun clean(s: String) = s.replace(',', ';').replace('\n', ' ')
        fun label(c: ThreatCategory): String = when (c) {
            ThreatCategory.MOBILE_PATROL_ROUTER -> "Patrol router"
            ThreatCategory.MOBILE_PATROL_BLE -> "Patrol Bluetooth"
            ThreatCategory.FIXED_ALPR -> "Plate camera"
            else -> c.name.lowercase(Locale.US).replace('_', ' ').replaceFirstChar { it.uppercase() }
        }

        var judged = 0
        var checkSaid = 0
        var lastCheck: EndsGuess.Check? = null
        var turnsSaid = 0
        out.bufferedWriter().use { w ->
            board.onEndsJudged = { key, diffDb, aheadM ->
                judged++
                w.write(String.format(Locale.US, "J,%s,%.1f,%.0f\n", key, diffDb, aheadM))
            }
            File(path).forEachLine { line ->
                val f = line.split(',', limit = 7)
                when (f[0]) {
                    "F" -> board.onFix(f[1].toLong(), f[2].toDouble(), f[3].toDouble(), f[4].toDouble(), f[5].toDoubleOrNull(), f[6].toDouble())
                    "B" -> board.onBluetooth(f[2], f[3].toInt(), f[1].toLong())
                    "P" -> board.onPhoneWifiBeside(f[2], f[3].toInt(), f[4].toLong())
                    "W" -> {
                        val arrived = f[1].toLong()
                        val address = f[2]
                        val rssi = f[3].toInt()
                        val heard = f[4].toLong()
                        val name = if (f.size > 6) f[6] else ""
                        if (listener) board.onListenerWifi(address, name, rssi, heard, arrived, f[5] == "1")
                        else board.onWifi(address, name, rssi, heard, arrived, f[5] == "1")
                        if (byRules) {
                            val seen = RawSignalObservation(
                                macOrId = address.uppercase(Locale.US), nameOrSsid = name.ifEmpty { null }, rssi = rssi,
                                source = SignalSource.WIFI, timestampMs = heard
                            )
                            val m = SignatureMatcher.matchDetailed(seen, rules)
                            if (m != null) {
                                val key = SourcePlacer.boxKey(address)
                                val u = up[key]
                                if (u == null || arrived - u.lastMs > ALERT_HOLD_MS) {
                                    up[key] = Up(address, label(m.rule.category), arrived)
                                    made++
                                    w.write("A,$arrived,$key,${label(m.rule.category)},${m.rule.id},$rssi\n")
                                } else {
                                    u.lastMs = arrived
                                }
                            }
                        }
                    }
                    "T" -> {
                        val t = f[1].toLong()
                        val alerts = ArrayList<SourcePinBoard.Alert>()
                        if (f.size > 2 && f[2].isNotBlank()) {
                            for (a in f[2].split(';')) {
                                val p = a.split('|')
                                if (p.size != 3) continue
                                val wifi = p[1] == "w"
                                if (!byRules || !wifi) alerts += SourcePinBoard.Alert(p[0], wifi, p[2])
                            }
                        }
                        if (byRules) {
                            up.values.removeAll { t - it.lastMs > ALERT_HOLD_MS }
                            for (u in up.values) alerts += SourcePinBoard.Alert(u.address, true, u.label)
                        }
                        val snap = board.snapshot(t, alerts)
                        ticks++
                        if (snap.turnRounds != turnsSaid) {
                            turnsSaid = snap.turnRounds
                            w.write("N,$t,${snap.turnRounds},${snap.turnAgoS}\n")
                        }
                        snap.endsCheck?.let { c ->
                            lastCheck = c
                            if (c.ahead + c.behind >= checkSaid + 20) {
                                checkSaid = c.ahead + c.behind
                                w.write(String.format(Locale.US, "E,%d,%s,%d,%d,%.1f,%.1f,%.1f\n", t, c.standing.name, c.ahead, c.behind, c.aheadDb, c.behindDb, c.cutDb))
                            }
                        }
                        for (r in snap.rows) {
                            rows++
                            w.write(
                                "R,$t,${r.key},${clean(r.label)},${r.alongM},${r.lowM},${r.highM},${if (r.passed) "passed" else if (r.remembered) "remembered" else "live"}," +
                                    "${r.withYouM},${r.side},${r.sidePct},${if (r.sideSure) 1 else 0},${r.offM},${clean(r.tag)},${clean(r.note)}\n"
                            )
                        }
                        for (u in snap.unplaced) w.write("U,$t,${clean(u)}\n")
                        if (snapAt.any { abs(it - t) <= 500L }) {
                            w.write("S,$t,${snap.placedNearby},${snap.withYou},${snap.rows.size},${clean(snap.message)}\n")
                            for (d in snap.dots) {
                                w.write(
                                    String.format(
                                        Locale.US, "D,%d,%.1f,%.1f,%.1f,%d,%.1f,%d,%d\n",
                                        t, d.alongM, d.lowM, d.highM, if (d.bluetooth) 1 else 0, d.offM, d.side, if (d.sideSure) 1 else 0
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        lastCheck?.let { c ->
            out.appendText(String.format(Locale.US, "E,end,%s,%d,%d,%.1f,%.1f,%.1f\n", c.standing.name, c.ahead, c.behind, c.aheadDb, c.behindDb, c.cutDb))
        }
        println("pin board replay: $ticks ticks, $rows alert rows, $made alerts made by the rules, $judged hearings judged, written to ${out.name}")
        assertTrue("the feed held no ticks", ticks > 0)
    }

    private companion object {
        /** How long a rule-made alert stays up after the last hearing that matched. */
        const val ALERT_HOLD_MS = 20_000L
    }
}
