package com.sentinelr8.engine.diagnostics

import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.util.Log
import com.sentinelr8.BuildConfig
import com.sentinelr8.Edition
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.domain.signatures.SignatureMatcher
import com.sentinelr8.engine.location.EndsGuess
import com.sentinelr8.engine.location.ListenerAlerts
import com.sentinelr8.engine.location.ListenerFeed
import com.sentinelr8.engine.location.SourcePinBoard
import com.sentinelr8.engine.location.SourcePlacer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * Developer's pin board, in the build with the drive recorder only ([BuildConfig.DRIVE_PROBE];
 * never in the Play edition). It rides on the recorder: the recorder hands it every position
 * fix and every Wi-Fi and Bluetooth hearing it already receives, and once a second the list of
 * alerts on screen. It starts no scan, transmits nothing and changes no alert.
 *
 * The board lives as long as the app does, so a marked test transmitter survives a stop and
 * start of scanning. Marks and finished passes are written into the recording as MARK and PASS
 * lines, and once a second near a marked place a PIN line says where the engine put the
 * transmitter beside where it truly is. The test is graded from those lines.
 */
object DevPins {
    private const val TAG = "DevPins"

    /**
     * Only in the owner's own edition. The map gives a patrol source a place at any speed, which the edition for
     * the store must not do ([com.sentinelr8.engine.intelligence.PatrolCarPrivacy]); before the map moves there it
     * has to go through that guard.
     */
    val enabled: Boolean get() = BuildConfig.DRIVE_PROBE && Edition.SHOWS_PATROL_CAR_DETAILS

    private val board = SourcePinBoard()
    private val shown = MutableStateFlow(SourcePinBoard.Snapshot())
    val state: StateFlow<SourcePinBoard.Snapshot> = shown

    @Volatile private var voice: TextToSpeech? = null
    @Volatile private var voiceReady = false

    init {
        board.onMark = { m ->
            DriveProbe.note(
                "MARK",
                String.format(Locale.US, "%s,%s,%s,%.7f,%.7f,%.1f,%d,%d", m.label, m.key, clean(m.name), m.lat, m.lon, m.accuracyM, m.rssi, m.fixes)
            )
            say("Marked. Now drive past it.")
        }
        board.onPassSaved = { m, n ->
            DriveProbe.note("PASS", "${m.label},${m.key},$n")
            say("Pass $n saved.")
        }
        board.onFarEnough = { say("Far enough.") }
        // The raw material of every "ahead or behind" guess: box, network, the phone's level, the listening box's level
        // of the same moment and on how many readings, their difference, and when it was heard.
        board.onEnds = { c ->
            DriveProbe.note(
                "END",
                String.format(Locale.US, "%s,%s,%d,%.1f,%d,%.1f,%d", c.key, c.address, c.phoneRssi, c.routerDb, c.routerReadings, c.diffDb, c.atMs)
            )
        }
        // A comparison judged after the car passed its source: box, difference, and how many metres ahead (behind: negative) the source was.
        board.onEndsJudged = { key, diffDb, aheadM -> DriveProbe.note("EJUD", String.format(Locale.US, "%s,%.1f,%.0f", key, diffDb, aheadM)) }
    }

    fun start(context: Context) {
        if (!enabled || voice != null) return
        try {
            voice = TextToSpeech(context.applicationContext) { status -> voiceReady = status == TextToSpeech.SUCCESS }
        } catch (t: Throwable) {
            Log.w(TAG, "no voice", t)
        }
    }

    @Volatile private var lastSpeedMps = 0.0

    fun onFix(tMs: Long, lat: Double, lon: Double, speedMps: Double, bearingDeg: Double?, accuracyM: Double) {
        if (!enabled) return
        lastSpeedMps = speedMps
        board.onFix(tMs, lat, lon, speedMps, bearingDeg, accuracyM)
    }

    fun onWifi(address: String, name: String, rssi: Int, heardAtMs: Long, open: Boolean = false) {
        if (!enabled) return
        if (open) synchronized(openKnown) {
            if (openKnown.size > 20_000) openKnown.clear()
            openKnown.add(address.uppercase(Locale.US))
        }
        // One source of Wi-Fi hearings for the places at a time: while the listening box is live it hears the same
        // networks far more often. The phone's own hearing is then only set beside the box's, for "ahead or behind".
        if (listenerLive()) {
            board.onPhoneWifiBeside(address, rssi, heardAtMs)
            return
        }
        board.onWifi(address, name.removeSurrounding("\""), rssi, heardAtMs, SystemClock.elapsedRealtime(), open)
    }

    // ---- The listening box in the car (see ListenerLink) ----
    private const val LISTENER_FRESH_MS = 5_000L
    private const val LISTENER_ALERT_HOLD_MS = 20_000L
    @Volatile private var listenerLastMs = 0L
    private class Up(val address: String, val label: String, val patrol: Boolean, var lastMs: Long, var rssi: Int)
    private val listenerUp = LinkedHashMap<String, Up>()
    private val openKnown = HashSet<String>()
    private val noMatch = ListenerAlerts.Shown("", false)
    private val ruleOf = object : LinkedHashMap<String, ListenerAlerts.Shown>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ListenerAlerts.Shown>?): Boolean = size > 6_000
    }

    private fun listenerLive() = SystemClock.elapsedRealtime() - listenerLastMs <= LISTENER_FRESH_MS

    /**
     * The listening box is there: called for every line it sends, its time signals included. On an empty road it
     * hears nothing for many seconds while the cable is as good as ever, and the map must not fall back to the
     * phone's own, three seconds late, hearings in the middle of a pass because of that.
     */
    fun onListenerAlive(nowMs: Long) {
        if (enabled) listenerLastMs = nowMs
    }

    /** How much earlier the map places a listening box's readings; written into the recording so a drive can be graded as it ran. */
    val listenerLateMs: Long get() = SourcePinBoard.Config().listenerStampLateMs

    /**
     * One reading of the listening box, already on the phone's clock. It feeds the map in place of the phone's own
     * Wi-Fi hearings. The app's built-in rules are applied to it too: a match is shown on the map as an alert of
     * its own, marked as the router's. That makes no sound and leaves the app's own alerts as they are.
     */
    fun onListener(h: ListenerFeed.Hearing, arrivedMs: Long) {
        if (!enabled) return
        listenerLastMs = arrivedMs
        val open = synchronized(openKnown) { h.address in openKnown }
        board.onListenerWifi(h.address, h.name, h.rssi, h.heardAtMs, arrivedMs, open)
        val match = synchronized(ruleOf) {
            ruleOf.getOrPut(h.address + "|" + h.name) {
                try {
                    val seen = RawSignalObservation(macOrId = h.address, nameOrSsid = h.name.ifEmpty { null }, rssi = h.rawRssi, source = SignalSource.WIFI)
                    SignatureMatcher.matchDetailed(seen, DefaultSignatureCatalog.defaultRules)?.let { ListenerAlerts.of(it) } ?: noMatch
                } catch (_: Throwable) {
                    noMatch
                }
            }
        }
        if (match.label.isEmpty()) return
        synchronized(listenerUp) {
            val key = SourcePlacer.boxKey(h.address)
            val u = listenerUp[key]
            if (u == null) {
                listenerUp[key] = Up(h.address, match.label, match.patrol, arrivedMs, h.rssi)
                DriveProbe.note("LAL", "$key,${clean(match.label)},${h.rawRssi}")
            } else {
                u.lastMs = arrivedMs
                u.rssi = h.rssi
            }
        }
    }

    fun onBle(address: String, rssi: Int, heardAtMs: Long) {
        if (enabled) board.onBluetooth(address, rssi, heardAtMs)
    }

    /** Once a second from the recorder, with the alerts the app is showing. */
    fun tick(alerts: List<DetectedThreat>) {
        if (!enabled) return
        val list = alerts.mapNotNull { t ->
            when (t.source) {
                SignalSource.WIFI -> SourcePinBoard.Alert(t.macOrId, true, label(t.category))
                SignalSource.BLE -> SourcePinBoard.Alert(t.macOrId, false, label(t.category))
                else -> null
            }
        }
        val now = SystemClock.elapsedRealtime()
        val all = ArrayList(list)
        synchronized(listenerUp) {
            listenerUp.values.removeAll { now - it.lastMs > LISTENER_ALERT_HOLD_MS }
            val have = list.filter { it.wifi }.map { SourcePlacer.boxKey(it.address) }.toHashSet()
            // The map has room for few rows: those about patrol first, then the strongest.
            for (u in listenerUp.values.sortedWith(compareByDescending<Up> { it.patrol }.thenByDescending { it.rssi })) {
                if (SourcePlacer.boxKey(u.address) !in have) all += SourcePinBoard.Alert(u.address, true, u.label + " (router)")
            }
        }
        val snap = board.snapshot(now, all)
        if (!sampleOn) shown.value = snap
        // A turn-round as the engine found it on the road: how many so far, and seconds since this one was found.
        if (snap.turnRounds != turnsSaid) {
            turnsSaid = snap.turnRounds
            if (snap.turnRounds > 0) DriveProbe.note("TURN", "${snap.turnRounds},${snap.turnAgoS}")
        }
        // The check of the two receivers, whenever it has moved on: what it found, hearings judged ahead and behind, their middles, the cut in use.
        snap.endsCheck?.let { c ->
            if (c.ahead + c.behind != endsCheckSaid) {
                endsCheckSaid = c.ahead + c.behind
                DriveProbe.note("ECHK", String.format(Locale.US, "%s,%d,%d,%.1f,%.1f,%.1f", c.standing.name, c.ahead, c.behind, c.aheadDb, c.behindDb, c.cutDb))
            }
        }
        // What the panel showed for each alert, once a second, so that its guesses can be graded afterwards:
        // box, label, metres along (and its range), live or passed, metres of steady level ("moves with you"),
        // side guess (-1 left, +1 right) with its share in percent, metres off the road, tag, note.
        for (r in snap.rows) {
            DriveProbe.note(
                "ROW",
                "${r.key},${clean(r.label)},${r.alongM},${r.lowM},${r.highM},${if (r.passed) "passed" else if (r.remembered) "remembered" else "live"},${r.withYouM},${r.side},${r.sidePct},${r.offM},${clean(r.tag)},${clean(r.note)}"
            )
            // The guess of ahead or behind as it was shown: box, +1 ahead or -1 behind, hearings, age in seconds, average difference.
            if (r.ends != 0) DriveProbe.note("EHINT", "${r.key},${r.ends},${r.endsHearings},${r.endsAgeS},${r.endsDiffDb}")
        }
        // The raw readings of the transmitter test, once a second while the car is near the marked place:
        // where the engine put it and how sure it was, beside where it truly is.
        val t = snap.test ?: return
        val p = t.pin ?: return
        if (t.distanceM <= 600) {
            DriveProbe.note(
                "PIN",
                "${t.label},${p.alongM},${p.lowM},${p.highM},${if (p.passed) "passed" else "live"},${t.aheadM ?: ""},${t.rightM ?: ""},${t.distanceM},${t.passes},${clean(p.note)}"
            )
        }
    }

    private var endsCheckSaid = 0
    private var turnsSaid = 0

    /** The "mark test" button. Only does something while the phone stands still. */
    @Volatile private var sampleOn = false

    /**
     * Shows made-up sources on the map, or ends that: a way to see every symbol at a standstill.
     * Nothing made up reaches the engine or the recording, which go on as before underneath.
     */
    fun sample(on: Boolean) {
        // Only at a standstill: a made-up map must never come up under a driver's eyes because the title was touched.
        if (on && lastSpeedMps > 1.5) return
        sampleOn = on
        shown.value = if (!on) SourcePinBoard.Snapshot() else SourcePinBoard.Snapshot(
            placedNearby = 9, withYou = 1, sample = true, fromMemory = 3, memoryPlaces = 34, turnRounds = 1, turnAgoS = 8,
            rows = listOf(
                SourcePinBoard.Row("Sample alert A", alongM = 150, lowM = 118, highM = 182, passed = false, note = "seen here 6 min ago (made up)", remembered = true),
                SourcePinBoard.Row("Sample alert B", alongM = 46, lowM = 30, highM = 61, passed = false, note = "made up", side = -1, sidePct = 82, sideSure = true, offM = 21, ends = 1, endsHearings = 2, endsAgeS = 4, endsDiffDb = 1),
                SourcePinBoard.Row("Sample alert C", alongM = -61, lowM = -79, highM = -43, passed = true, note = "made up", tag = SourcePinBoard.BUS_TAG, side = 1, sidePct = 58, offM = 37)
            ),
            dots = listOf(
                SourcePinBoard.Dot(205f, 165f, 245f, bluetooth = false, remembered = true),
                SourcePinBoard.Dot(110f, 78f, 142f, bluetooth = false, offM = 24f, side = 1, sideSure = true, remembered = true),
                SourcePinBoard.Dot(76f, 64f, 88f, bluetooth = false, offM = 15f, side = 1, sideSure = true),
                SourcePinBoard.Dot(40f, 30f, 50f, bluetooth = true, offM = 70f, side = 1, sideSure = true),
                SourcePinBoard.Dot(15f, 5f, 25f, bluetooth = false, offM = 46f),
                SourcePinBoard.Dot(-30f, -40f, -20f, bluetooth = true, offM = 24f, side = -1, passed = true),
                SourcePinBoard.Dot(-70f, -80f, -60f, bluetooth = false, passed = true)
            ),
            message = "SAMPLE: made-up sources, to show the symbols. Hold the status lines again to end it.",
            endsCheck = EndsGuess.Check(EndsGuess.Standing.WORKS, 31, 24, -0.5, -5.0, -2.75)
        )
    }

    fun markHere() {
        if (!enabled) return
        val said = board.requestMark(SystemClock.elapsedRealtime())
        shown.value = shown.value.copy(message = said, canMark = false)
        say(said)
    }

    fun clearMarks() {
        if (!enabled) return
        board.clearMarks()
        shown.value = shown.value.copy(test = null, message = "Marks cleared.")
    }

    private fun label(c: ThreatCategory): String = when (c) {
        ThreatCategory.MOBILE_PATROL_ROUTER -> "Patrol router"
        ThreatCategory.MOBILE_PATROL_BLE -> "Patrol Bluetooth"
        ThreatCategory.FIXED_ALPR -> "Plate camera"
        else -> c.name.lowercase(Locale.US).replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    private fun clean(s: String) = s.replace(',', ';').replace('\n', ' ')

    @Volatile private var drawFaultAtMs = 0L

    /**
     * The map could not be drawn. It is left out for that frame and the fault goes into the recording, at most
     * once in half a minute; the app and its alerts go on.
     */
    fun drawFault(e: Exception) {
        val now = SystemClock.elapsedRealtime()
        if (drawFaultAtMs != 0L && now - drawFaultAtMs < 30_000L) return
        drawFaultAtMs = now
        Log.w(TAG, "the map could not be drawn", e)
        try { DriveProbe.note("FAULT", "map,${e.javaClass.simpleName},${clean(e.message ?: "").take(120)}") } catch (_: Throwable) { }
    }

    private fun say(text: String) {
        val v = voice ?: return
        if (!voiceReady) return
        try { v.speak(text, TextToSpeech.QUEUE_ADD, null, "pins") } catch (_: Throwable) { }
    }
}
