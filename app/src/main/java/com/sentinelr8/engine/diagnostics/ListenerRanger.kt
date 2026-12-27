package com.sentinelr8.engine.diagnostics

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.MacAddress
import android.net.wifi.ScanResult
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.ResponderConfig
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.sentinelr8.engine.intelligence.RttVelocitySample
import com.sentinelr8.engine.location.AskPlan
import com.sentinelr8.engine.location.ListenerFeed
import com.sentinelr8.engine.scanner.RttRangePoint
import com.sentinelr8.engine.scanner.RttVelocityMath
import com.sentinelr8.engine.scanner.WifiRttRangingEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Timed replies on the listening box's word, in the build with the drive recorder only.
 *
 * The phone can time how long a router takes to acknowledge a frame, which gives the distance to it. Until now
 * it could only ask a router it had scanned itself, and a scan result is seconds old: at speed the router was
 * out of reach before it was asked. The listening box in the car names a source and its channel as it hears
 * it, and that is all a request needs. [AskPlan] says whom to ask; this object sends the requests, one at a time
 * and one after the other for as long as something is worth asking, and hands each timed distance to the map
 * ([DevPins.onTimed]).
 *
 * It takes over the work of the app's own ranging in this build: sources the app is alerting on that the phone
 * has scanned itself are asked here too, and their closing speed is given to the alert engine as before. The
 * owner's "Wi-Fi ranging" setting switches both.
 *
 * What it sends: timing requests to sources the app's rules match, a few a second while one is in reach. With
 * the test switch on ([setAskAll]) also to ordinary routers, because sources the rules match are too rare to
 * measure anything on. The switch is off whenever asking starts or stops, so it never outlives the scanning it
 * was set in; it is only set at a standstill, and can be cleared at any speed.
 *
 * Every request goes into the recording as an ASK line and every answer as an ANS line.
 */
object ListenerRanger {
    private const val TAG = "ListenerRanger"
    private const val IN_FLIGHT_TIMEOUT_MS = 6_000L
    private const val IDLE_MS = 120L
    private const val BUSY_MS = 40L
    /** A phone's scan result is about three seconds old when it arrives; a source in it counts as there for this long after its stamp. */
    private const val PHONE_SCAN_HOLD_MS = 8_000L
    private const val PHONE_SCAN_KEEP_MS = 20_000L
    /**
     * What this phone gives for a router that answers without the timing protocol is not the distance: the
     * router's own wait before it answers is still in it, some 3,000 m, differing from router to router. Readings
     * are passed on as they come, and [com.sentinelr8.engine.location.TimedFix] works from how they change.
     */
    private const val MIN_READING_MM = -50_000
    private const val MAX_READING_MM = 8_000_000
    /** A source is asked the same way for as long as it is being followed: the two ways can read some 40 ft apart. */
    private const val WAY_HOLD_MS = 30_000L

    /** The frames in every other request of the test while the car stands; the usual number is 8. */
    private const val TRIAL_BURST = 3

    private val plan = AskPlan()
    private val shown = MutableStateFlow("TIMED: off")

    /** One short line for the screen: off, or how many requests went out and how many were answered. */
    val status: StateFlow<String> = shown

    private val allState = MutableStateFlow(false)

    /** The test switch: ordinary routers are asked too. */
    val askAll: StateFlow<Boolean> = allState

    @Volatile private var running = false
    @Volatile private var rtt: WifiRttManager? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var handler: Handler? = null
    private var thread: HandlerThread? = null
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var scans: () -> List<ScanResult> = { emptyList() }
    @Volatile private var alertMacs: () -> Set<String> = { emptySet() }
    @Volatile private var onVelocity: ((String, RttVelocitySample) -> Unit)? = null

    // The asking thread only.
    private var requestId = 0L
    private var inFlightSince = 0L
    private var inFlight: List<String> = emptyList()
    private var flip = false
    private var lastScanList: List<ScanResult>? = null
    private var lastAlerting: Set<String> = emptySet()
    private var lastEverything = false
    private var lastAlertLookMs = 0L
    private class Seen(val sr: ScanResult, val atMs: Long)
    private val phoneScan = HashMap<String, Seen>()
    private val configSaid = HashSet<String>()
    private class Way(val viaScan: Boolean, var atMs: Long)
    private val wayOf = HashMap<String, Way>()

    /**
     * The kind of frame a network asked by its channel alone has answered to ([frameOf]), how often it has been
     * asked that way without an answer ([frameMisses]), and the kind in the request now under way ([frameAsked]).
     * A router that sends the newer kind of frame answers the older kind about half the time, and a router that
     * does not know the newer kind cannot answer it at all (two desk checks, 26 December 2026); the channel does
     * not say which it is. So the two kinds are tried in turn until one is answered, and that one is kept for
     * the source: the two read some 40 ft apart, and one source's readings must not be mixed.
     */
    private val frameOf = HashMap<String, Int>()
    private val frameMisses = HashMap<String, Int>()
    private val frameAsked = HashMap<String, Int>()
    @Volatile private var sent = 0L
    @Volatile private var got = 0L

    // The answering thread only.
    private val history = HashMap<String, ArrayDeque<RttRangePoint>>()

    /**
     * Starts asking. [scans] gives the phone's own newest scan results, [alertMacs] the networks of the sources
     * the app is alerting on, and [onVelocity] takes the closing speed of such a source for the alert engine.
     */
    @Synchronized
    fun start(context: Context, scans: () -> List<ScanResult>, alertMacs: () -> Set<String>, onVelocity: (String, RttVelocitySample) -> Unit): Boolean {
        if (!DevPins.enabled) return false
        if (running) return true
        val ctx = context.applicationContext
        if (!WifiRttRangingEngine.isSupported(ctx)) {
            shown.value = "TIMED: this phone cannot"
            return false
        }
        rtt = ctx.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager ?: return false
        appContext = ctx
        this.scans = scans
        this.alertMacs = alertMacs
        this.onVelocity = onVelocity
        val t = HandlerThread("listener-ranger").also { it.start() }
        thread = t
        val h = Handler(t.looper)
        handler = h
        running = true
        clearAskAll()
        h.post {
            requestId++
            inFlightSince = 0L
            inFlight = emptyList()
        }
        h.post(tick)
        say()
        return true
    }

    @Synchronized
    fun stop() {
        if (!running) return
        running = false
        clearAskAll()
        handler?.removeCallbacksAndMessages(null)
        handler = null
        thread?.quitSafely()
        thread = null
        onVelocity = null
        say()
    }

    /**
     * The test switch. Setting it is only taken at a standstill and while asking runs: nothing on this screen is
     * to be operated while driving. Clearing it is taken at any speed, since that only sends less. Gives back what
     * it is set to afterwards.
     */
    fun setAskAll(on: Boolean): Boolean {
        if (!DevPins.enabled) return allState.value
        if (on && (!running || !DevPins.standing())) return allState.value
        if (allState.value != on) {
            allState.value = on
            DriveProbe.note("ATEST", if (on) "1" else "0")
            say()
        }
        return on
    }

    /** The test switch never outlives the scanning it was set in: every start and every stop of asking leaves it off. */
    private fun clearAskAll() {
        if (!allState.value) return
        allState.value = false
        DriveProbe.note("ATEST", "0")
    }

    /** One reading of the listening box, and whether the app's rules match it. */
    fun onHearing(h: ListenerFeed.Hearing, matched: Boolean) {
        if (!running) return
        val channel = AskPlan.channelOf(h.spec.ifEmpty { h.channel.toString() }) ?: return
        plan.onHearing(h.address, channel, h.rssi, h.heardAtMs, matched)
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            var wait = IDLE_MS
            try {
                wait = step()
            } catch (t: Throwable) {
                Log.w(TAG, "asking failed", t)
            }
            handler?.postDelayed(this, wait)
        }
    }

    /** Sends the next request if one is due. Gives back how soon to look again. */
    private fun step(): Long {
        val now = SystemClock.elapsedRealtime()
        if (inFlightSince != 0L && now - inFlightSince < IN_FLIGHT_TIMEOUT_MS) return BUSY_MS
        if (inFlightSince != 0L) {
            // No word came back about the request at all. Its sources count as not answered, as after any other
            // failure, so that one that cannot be reached is not asked again and again.
            val lost = inFlight
            DriveProbe.note("AFAIL", "$requestId,timeout,${now - inFlightSince}")
            lost.forEach { frameAnswered(it, false) }
            plan.onFailed(lost, now)
        }
        inFlightSince = 0L
        inFlight = emptyList()
        val mgr = rtt ?: return 2_000L
        if (!mgr.isAvailable || !permitted()) return 2_000L
        val all = allState.value
        readPhoneScans(now, all)
        val targets = plan.next(now, all)
        if (targets.isEmpty()) return IDLE_MS
        send(mgr, targets, now, all)
        return BUSY_MS
    }

    /**
     * The phone's own scan results. A source the app is alerting on is asked from them, as the app's own ranging
     * did. In the test, with no listening box there, every source in them is: that is the test at a desk.
     */
    private fun readPhoneScans(now: Long, all: Boolean) {
        val results = try { scans() } catch (_: Throwable) { emptyList() }
        val everything = all && !DevPins.routerLive()
        // The same list is gone through again only when what is asked from it has changed: a source newly alerted
        // on, or the test switch. Whether an alert is new is looked up twice a second at most.
        val newList = results !== lastScanList
        if (!newList && everything == lastEverything && now - lastAlertLookMs < 500L) return
        lastAlertLookMs = now
        val alerting = try { alertMacs() } catch (_: Throwable) { emptySet() }
        if (!newList && everything == lastEverything && alerting == lastAlerting) return
        lastScanList = results
        lastAlerting = alerting
        lastEverything = everything
        for (sr in results) {
            val bssid = sr.BSSID?.uppercase(Locale.US) ?: continue
            val atMs = sr.timestamp / 1_000L
            if (atMs <= 0L || now - atMs > PHONE_SCAN_KEEP_MS) continue
            phoneScan[bssid] = Seen(sr, atMs)
            val matched = bssid in alerting
            if (!matched && !everything) continue
            val channel = AskPlan.channelOf(sr.frequency, widthMhz(sr.channelWidth), sr.centerFreq0) ?: continue
            plan.onHearing(bssid, channel, sr.level, atMs, matched, PHONE_SCAN_HOLD_MS)
        }
        if (phoneScan.size > 600) phoneScan.values.removeAll { now - it.atMs > PHONE_SCAN_KEEP_MS }
    }

    private fun widthMhz(code: Int): Int = when (code) {
        ScanResult.CHANNEL_WIDTH_40MHZ -> 40
        ScanResult.CHANNEL_WIDTH_80MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
        ScanResult.CHANNEL_WIDTH_160MHZ -> 160
        else -> 20
    }

    @SuppressLint("MissingPermission", "NewApi")
    private fun send(mgr: WifiRttManager, targets: List<AskPlan.Target>, now: Long, all: Boolean) {
        val id = ++requestId
        val b = RangingRequest.Builder()
        val asked = ArrayList<String>()
        val sb = StringBuilder()
        if (wayOf.size > 2_000) wayOf.values.removeAll { now - it.atMs > WAY_HOLD_MS }
        // In the test, standing still, every other request carries fewer frames: an answered request brings all of
        // its frames back as a rule, so a shorter one may cost nothing and take less time. Never for a matched source.
        var burst = 0
        if (all && id % 2L == 1L && DevPins.standing() && targets.none { it.matched } && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                burst = TRIAL_BURST.coerceIn(RangingRequest.getMinRttBurstSize(), RangingRequest.getMaxRttBurstSize())
                b.setRttBurstSize(burst)
            } catch (_: Throwable) {
                burst = 0
            }
        }
        for (heard in targets) {
            // A double-width channel at 2.4 GHz is asked on its main half alone, and a block at 5 GHz that reaches
            // outside the channels a phone may send on freely on the part of it that lies inside; then never by
            // the scan result, which names the whole block.
            val narrow = AskPlan.asAsked(heard.channel)
            val narrowed = narrow != heard.channel
            val t = if (narrowed) heard.copy(channel = narrow) else heard
            // From the phone's own scan result when it has one, else from the channel alone, as the listening box's
            // word allows. In the test every other source the phone has scanned is asked from the channel alone
            // all the same, and the answers of the two kinds are compared afterwards. Whichever way a source is
            // first asked it is asked for as long as it is followed (an older scan result will do for that).
            val before = wayOf[t.address]?.takeIf { now - it.atMs <= WAY_HOLD_MS }
            val seen = phoneScan[t.address]?.takeIf { now - it.atMs <= PHONE_SCAN_KEEP_MS || before?.viaScan == true }
            val viaScan = when {
                seen == null || narrowed -> false
                before != null -> before.viaScan
                all -> { flip = !flip; flip }
                else -> true
            }
            if (before != null && before.viaScan == viaScan) before.atMs = now else wayOf[t.address] = Way(viaScan, now)
            // Before Android 13 a request can only be built from the phone's own scan result.
            if (!viaScan && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) continue
            val how = try {
                if (viaScan && seen != null) {
                    if (seen.sr.is80211mcResponder) { b.addAccessPoint(seen.sr); "S2" } else { b.addNon80211mcCapableAccessPoint(seen.sr); "S1" }
                } else {
                    val frame = frameFor(t, asking = true, hint = seen?.let { androidFrame(it.sr) })
                    b.addResponder(config(t, frame))
                    // C: from the channel alone; CS: the same, though the phone has a scan result; v or h: the newer or the
                    // older kind of frame; n: a double-width channel asked on its main half alone.
                    (if (seen != null) "CS" else "C") + (if (frame == ScanResult.PREAMBLE_VHT) "v" else "h") + (if (narrowed) "n" else "")
                }
            } catch (e: Throwable) {
                Log.d(TAG, "a source could not be put into the request", e)
                continue
            }
            asked += t.address
            if (sb.isNotEmpty()) sb.append(' ')
            // network / how the request was built / level on the phone's scale / frequency / width / matched by the rules / age of the hearing
            sb.append(t.address).append('/').append(how).append('/').append(t.rssi).append('/').append(t.channel.freqMhz).append('/')
                .append(t.channel.widthMhz).append('/').append(if (t.matched) 1 else 0).append('/').append(now - t.heardAtMs)
            if (seen != null && configSaid.size < 3_000 && configSaid.add(t.address)) {
                // How Android itself would tune to this network, beside how this code does from the channel alone.
                try { DriveProbe.note("ACFG", "${t.address},${describe(ResponderConfig.fromScanResult(seen.sr))},${describe(config(t, frameFor(t, hint = androidFrame(seen.sr))))}") } catch (_: Throwable) { }
            }
        }
        if (asked.isEmpty()) return
        plan.onAsked(asked, now)
        inFlightSince = now
        inFlight = asked
        sent += asked.size
        DriveProbe.note("ASK", "$id,${asked.size},${if (DevPins.routerLive()) 1 else 0},${if (all) 1 else 0},$sb")
        // A request of the test that carried fewer frames than the usual number: its number and how many.
        if (burst > 0) DriveProbe.note("ABST", "$id,$burst")
        val callback = object : RangingResultCallback() {
            override fun onRangingFailure(code: Int) {
                val at = SystemClock.elapsedRealtime()
                DriveProbe.note("AFAIL", "$id,$code,${at - now}")
                asked.forEach { frameAnswered(it, false) }
                plan.onFailed(asked, at)
                done(id)
            }

            override fun onRangingResults(results: List<RangingResult>) {
                try {
                    answers(id, results, now)
                } catch (t: Throwable) {
                    Log.w(TAG, "an answer could not be read", t)
                } finally {
                    done(id)
                }
            }
        }
        try {
            mgr.startRanging(b.build(), executor, callback)
        } catch (t: Throwable) {
            Log.w(TAG, "the request could not be sent", t)
            DriveProbe.note("AFAIL", "$id,${t.javaClass.simpleName},0")
            plan.onFailed(asked, now)
            inFlightSince = 0L
            inFlight = emptyList()
        }
    }

    private fun done(id: Long) {
        handler?.post {
            if (id == requestId) {
                inFlightSince = 0L
                inFlight = emptyList()
            }
        }
        say()
    }

    @SuppressLint("NewApi")
    private fun answers(id: Long, results: List<RangingResult>, sentAt: Long) {
        val now = SystemClock.elapsedRealtime()
        val took = now - sentAt
        for (r in results) {
            val mac = r.macAddress?.toString()?.uppercase(Locale.US) ?: continue
            if (r.status != RangingResult.STATUS_SUCCESS) {
                DriveProbe.note("ANS", "$id,$mac,${r.status},,,,,,,,$took")
                frameAnswered(mac, false)
                plan.onAnswer(mac, false, now)
                continue
            }
            val mc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && r.is80211mcMeasurement
            DriveProbe.note(
                "ANS",
                "$id,$mac,0,${r.distanceMm},${r.distanceStdDevMm},${r.rssi},${r.numAttemptedMeasurements},${r.numSuccessfulMeasurements},${if (mc) 1 else 0},${r.rangingTimestampMillis},$took"
            )
            frameAnswered(mac, true)
            plan.onAnswer(mac, true, now)
            got++
            if (r.distanceMm < MIN_READING_MM || r.distanceMm > MAX_READING_MM) continue
            val at = r.rangingTimestampMillis.takeIf { it in 1..now } ?: now
            DevPins.onTimed(mac, r.distanceMm / 1000.0, at, r.rssi)
            velocity(mac, r.distanceMm / 1000.0, at, mc, now)
        }
    }

    /** The closing speed of a source the app is alerting on, for the alert engine, as the app's own ranging gave it. */
    private fun velocity(mac: String, distanceM: Double, atMs: Long, mc: Boolean, now: Long) {
        val sink = onVelocity ?: return
        val h = history.getOrPut(mac) { ArrayDeque() }
        h.addLast(RttRangePoint(distanceM, atMs))
        while (h.isNotEmpty() && (now - h.first().elapsedMs > RttVelocityMath.WINDOW_MS || h.size > RttVelocityMath.MAX_POINTS)) h.removeFirst()
        if (history.size > 200) history.values.removeAll { it.isEmpty() || now - it.last().elapsedMs > RttVelocityMath.WINDOW_MS }
        val alerting = try { alertMacs() } catch (_: Throwable) { emptySet() }
        if (mac !in alerting) return
        RttVelocityMath.closingVelocity(h.toList(), mc, System.currentTimeMillis())?.let { sink(mac, it) }
    }

    /** A request for a network of which only the address and the channel are known. */
    @SuppressLint("NewApi")
    /**
     * The kind of frame to ask a network with when only its channel is known; with [asking], noted as the kind
     * of the request now going out. See [frameOf]. Answers come in on another thread, hence the lock.
     */
    private fun frameFor(t: AskPlan.Target, asking: Boolean = false, hint: Int? = null): Int = synchronized(frameOf) {
        val frame = when {
            // A wide block at 5 GHz is only ever sent by a router that takes the newer kind.
            t.channel.band5 && t.channel.widthMhz >= 80 -> ScanResult.PREAMBLE_VHT
            t.address in frameOf -> frameOf.getValue(t.address)
            else -> {
                // The kind tried first: Android's own choice where the phone has scanned the network ([hint]); else
                // the older kind at 2.4 GHz, where most routers send no other, and the newer at 5 GHz. After every
                // request with no answer, the other one. On the road of 26 December 2026 the kind Android would
                // have chosen was answered a little more often than the other (41 against 35 in 100 where it
                // chose the older, 27 against 20 where it chose the newer): a small difference on few requests.
                val first = hint ?: if (t.channel.band5) ScanResult.PREAMBLE_VHT else ScanResult.PREAMBLE_HT
                val other = if (first == ScanResult.PREAMBLE_VHT) ScanResult.PREAMBLE_HT else ScanResult.PREAMBLE_VHT
                if ((frameMisses[t.address] ?: 0) % 2 == 0) first else other
            }
        }
        if (asking) frameAsked[t.address] = frame
        frame
    }

    /** The kind of frame Android itself would ask a scanned network with, when it is one of the two this code sends. */
    @SuppressLint("NewApi")
    private fun androidFrame(sr: ScanResult): Int? = try {
        ResponderConfig.fromScanResult(sr).preamble.takeIf { it == ScanResult.PREAMBLE_HT || it == ScanResult.PREAMBLE_VHT }
    } catch (_: Throwable) {
        null
    }

    private fun frameAnswered(address: String, answered: Boolean) = synchronized(frameOf) {
        val frame = frameAsked.remove(address) ?: return@synchronized
        if (frameOf.size > 3_000) { frameOf.clear(); frameMisses.clear() }
        if (answered) {
            if (address !in frameOf) frameOf[address] = frame
        } else if (address !in frameOf) {
            frameMisses[address] = (frameMisses[address] ?: 0) + 1
        }
    }

    private fun config(t: AskPlan.Target, preamble: Int): ResponderConfig {
        val width = when (t.channel.widthMhz) {
            40 -> ScanResult.CHANNEL_WIDTH_40MHZ
            80 -> ScanResult.CHANNEL_WIDTH_80MHZ
            160 -> ScanResult.CHANNEL_WIDTH_160MHZ
            else -> ScanResult.CHANNEL_WIDTH_20MHZ
        }
        val b = ResponderConfig.Builder()
            .setMacAddress(MacAddress.fromString(t.address.lowercase(Locale.US)))
            .setFrequencyMhz(t.channel.freqMhz)
            // For a plain 20 MHz channel Android itself names the channel's own frequency as the middle of the block.
            .setCenterFreq0Mhz(if (t.channel.centerMhz == 0) t.channel.freqMhz else t.channel.centerMhz)
            .setChannelWidth(width)
            .setPreamble(preamble)
            .set80211mcSupported(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) b.setResponderType(ResponderConfig.RESPONDER_AP)
        return b.build()
    }

    @SuppressLint("NewApi")
    private fun describe(c: ResponderConfig): String =
        "f=${c.frequencyMhz};c0=${c.centerFreq0Mhz};w=${c.channelWidth};p=${c.preamble};mc=${if (c.is80211mcSupported) 1 else 0}"

    private fun permitted(): Boolean {
        val ctx = appContext ?: return false
        fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
        return has(Manifest.permission.ACCESS_FINE_LOCATION) && has(Manifest.permission.ACCESS_WIFI_STATE) && has(Manifest.permission.CHANGE_WIFI_STATE) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || has(Manifest.permission.NEARBY_WIFI_DEVICES))
    }

    private fun say() {
        shown.value = when {
            !running -> "TIMED: off"
            allState.value -> "TIMED: $got of $sent answered · TEST, ASKING ALL"
            else -> "TIMED: $got of $sent answered"
        }
    }
}
