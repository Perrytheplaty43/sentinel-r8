package com.sentinelr8.engine.diagnostics

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import com.sentinelr8.BuildConfig
import com.sentinelr8.domain.model.DetectedThreat
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.concurrent.Executors

/**
 * Development-only recorder for the echo-ranging test (docs/next-feature/IDEAS.md, idea 9).
 *
 * It is compiled in but does nothing unless the build was made with `-PdriveProbe=true`
 * ([BuildConfig.DRIVE_PROBE]; never in the Play edition). When on, it rides along with a scan
 * session and writes one file per session into `files/probe/` in the app's own folder:
 * the GPS fixes, Wi-Fi scan results and Bluetooth broadcasts the service already receives, motion,
 * pressure and light sensors, the satellites in view, mobile cells, battery and heat, what the app
 * shows for each alert, and the round-trip time to ordinary routers.
 *
 * What it must never do, because the owner drives with this build:
 *  - it requests no Wi-Fi scan, starts no Bluetooth scan and does not turn GPS on by itself;
 *  - it ranges for one short window a minute only, because ranging takes radio time from scanning;
 *  - it is silent while an alert's own ranging is active ([alertBusy]);
 *  - every entry point swallows its own failures, so it cannot take the scan service down.
 *
 * Nothing leaves the phone.
 */
object DriveProbe {
    private const val TAG = "DriveProbe"

    val enabled: Boolean get() = BuildConfig.DRIVE_PROBE

    @Volatile private var session: Session? = null

    /** Starts recording if this build has the recorder switched on. Safe to call repeatedly. */
    @Synchronized
    fun start(context: Context, alertBusy: () -> Boolean, shown: () -> List<DetectedThreat> = { emptyList() }) {
        if (!enabled || session != null) return
        session = try {
            Session(context.applicationContext, alertBusy, shown).also { it.start() }
        } catch (t: Throwable) {
            Log.w(TAG, "recorder did not start", t)
            null
        }
    }

    @Synchronized
    fun stop() {
        val s = session ?: return
        session = null
        try { s.stop() } catch (t: Throwable) { Log.w(TAG, "recorder stop", t) }
    }

    /** Raw results of the alert ranging engine, so real alerts land in the same file. */
    fun onAlertRanging(results: List<RangingResult>) {
        val s = session ?: return
        try { s.alertResults(results) } catch (_: Throwable) { }
    }

    /** Every Bluetooth broadcast the app's own scan receives, at full rate. The recorder starts no scan. */
    fun onBle(result: android.bluetooth.le.ScanResult) {
        val s = session ?: return
        try { s.ble(result) } catch (_: Throwable) { }
    }

    /** Every attempt of the alert ranging engine, answered or not: which routers, how strong. */
    fun onAlertRequest(targets: List<ScanResult>) {
        val s = session ?: return
        try { s.alertRequest(targets) } catch (_: Throwable) { }
    }

    fun onAlertRangingFailure(code: Int) {
        val s = session ?: return
        try { s.alertFailure(code) } catch (_: Throwable) { }
    }

    /** A line from the developer's pin board: a marked test transmitter (MARK) or a finished pass of it (PASS). */
    fun note(kind: String, fields: String) {
        val s = session ?: return
        try { s.note(kind, fields) } catch (_: Throwable) { }
    }

    // One ranging window opens every CYCLE_MS. In its first SEARCH_MS a router that has just come
    // into range is picked; it is then followed until it stops answering or FOLLOW_MAX_MS is over.
    private const val CYCLE_MS = 60_000L
    private const val SEARCH_MS = 8_000L
    private const val FOLLOW_MAX_MS = 20_000L
    private const val FRESH_MS = 9_000L
    private const val MIN_LEVEL_DBM = -86
    private const val LOST_AFTER_FAILS = 6
    private const val COOLDOWN_MS = 90_000L
    private const val SENSOR_PERIOD_US = 50_000 // 20 readings a second
    private const val MIN_FREE_BYTES = 400L * 1024 * 1024

    /**
     * Timing requests to ordinary routers. Off since the road test of 2026-12-23 answered that
     * question (they fail from a moving car), so the recorder now only listens.
     */
    private const val RANGE_ORDINARY = false

    private class Session(
        private val ctx: Context,
        private val alertBusy: () -> Boolean,
        private val shown: () -> List<DetectedThreat>
    ) {
        private val lock = Any()
        private var writer: BufferedWriter? = null
        private var file: File? = null
        private val work = HandlerThread("drive-probe").apply { start() }
        private val sensorThread = HandlerThread("drive-probe-sensors").apply { start() }
        private val handler = Handler(work.looper)
        private val rttExecutor = Executors.newSingleThreadExecutor()
        @Volatile private var running = false
        private var errors = 0

        private val wifi = ctx.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        private val rtt = ctx.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
        private val locationManager = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        private val sensorManager = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

        // Work-thread state.
        private val recent = HashMap<String, Pair<ScanResult, Long>>()
        private val firstSeen = HashMap<String, Long>()
        private val lastStamp = HashMap<String, Long>()
        private val fullIeWritten = HashSet<String>()
        private val cooldownUntil = HashMap<String, Long>()
        private val rnd = Random(7)
        private var startedMs = 0L
        private var requestId = 0
        private var inFlightSince = 0L
        private var target: ScanResult? = null
        private var targetSince = 0L
        private var targetFails = 0
        private var targetOks = 0
        private var wasBusy = false
        private var lastSpaceCheck = 0L
        private var lastBattery = 0L
        private var lastCell = 0L
        private var lastLink = 0L
        private var lastLinkText = ""
        private var rawOn = false

        fun start() {
            val dir = File(ctx.getExternalFilesDir(null), "probe").apply { mkdirs() }
            val f = File(dir, "probe-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".csv")
            file = f
            writer = BufferedWriter(FileWriter(f), 1 shl 18)
            running = true
            startedMs = SystemClock.elapsedRealtime()
            DevPins.start(ctx)
            ListenerLink.start(ctx)
            line(
                "HEADER",
                "wall_ms=${System.currentTimeMillis()},embedded=1,cycle_ms=$CYCLE_MS,search_ms=$SEARCH_MS," +
                    "follow_max_ms=$FOLLOW_MAX_MS,min_level=$MIN_LEVEL_DBM,sdk=${Build.VERSION.SDK_INT},model=${Build.MODEL}"
            )
            handler.post { safe("gps") { startGps() } }
            handler.post { safe("wifi") { startWifi() } }
            handler.post { safe("sensors") { startSensors() } }
            handler.post { safe("sky") { startSky() } }
            handler.post(clockTick)
            handler.postDelayed(shownTick, 1_000L)
            handler.postDelayed(rangingTick, 3_000L)
        }

        fun stop() {
            running = false
            ListenerLink.stop()
            handler.removeCallbacksAndMessages(null)
            safe("stop") { ctx.unregisterReceiver(scanReceiver) }
            safe("stop") { locationManager?.removeUpdates(gpsListener) }
            safe("stop") { sensorManager?.unregisterListener(sensorListener) }
            safe("stop") { locationManager?.unregisterGnssStatusCallback(skyCallback) }
            safe("stop") { if (rawOn) locationManager?.unregisterGnssMeasurementsCallback(rawCallback) }
            synchronized(lock) {
                try { writer?.flush(); writer?.close() } catch (_: Throwable) { }
                writer = null
            }
            work.quitSafely(); sensorThread.quitSafely()
            rttExecutor.shutdown()
        }

        private inline fun safe(what: String, block: () -> Unit) {
            try {
                block()
            } catch (t: Throwable) {
                if (errors++ < 40) {
                    Log.w(TAG, "recorder: $what", t)
                    line("ERR", "$what:${t.javaClass.simpleName}:${t.message?.take(80)?.replace(',', ';')}")
                }
            }
        }

        private fun line(kind: String, fields: String, tMs: Long = SystemClock.elapsedRealtime()) {
            synchronized(lock) {
                val w = writer ?: return
                try {
                    w.write(tMs.toString()); w.write(","); w.write(kind); w.write(","); w.write(fields); w.newLine()
                } catch (t: Throwable) {
                    // Disk full or file gone: stop writing, keep the app running.
                    try { w.close() } catch (_: Throwable) { }
                    writer = null
                }
            }
        }

        private val clockTick = object : Runnable {
            override fun run() {
                if (!running) return
                safe("clock") {
                    val now = SystemClock.elapsedRealtime()
                    line("CLOCK", System.currentTimeMillis().toString())
                    synchronized(lock) { writer?.flush() }
                    if (now - lastBattery > 30_000L) {
                        lastBattery = now
                        safe("batt") {
                            val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
                            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                            line(
                                "BATT",
                                "${i?.getIntExtra("level", -1)},${i?.getIntExtra("temperature", -1)},${i?.getIntExtra("plugged", -1)}," +
                                    "${i?.getIntExtra("voltage", -1)},${bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)},${pm?.currentThermalStatus}"
                            )
                        }
                    }
                    if (now - lastCell > 10_000L) {
                        lastCell = now
                        safe("cell") { logCells() }
                    }
                    // What else the phone's radios are tied up with: on change, and every 20 s.
                    safe("link") {
                        val text = linkState()
                        if (text != lastLinkText || now - lastLink > 20_000L) {
                            lastLinkText = text; lastLink = now
                            line("LINK", text)
                        }
                    }
                    // Raw satellite measurements only while the app itself keeps GPS on, never by themselves.
                    val fixFresh = lastFixMs != 0L && now - lastFixMs < 6_000L
                    if (fixFresh && !rawOn) {
                        rawOn = true
                        safe("gnss") { startRaw() }
                    } else if (rawOn && now - lastFixMs > 120_000L) {
                        rawOn = false
                        safe("gnss") { locationManager?.unregisterGnssMeasurementsCallback(rawCallback) }
                    }
                    if (now - lastSpaceCheck > 60_000L) {
                        lastSpaceCheck = now
                        val free = file?.parentFile?.usableSpace ?: Long.MAX_VALUE
                        if (free < MIN_FREE_BYTES) {
                            line("ERR", "space:$free")
                            synchronized(lock) { try { writer?.flush(); writer?.close() } catch (_: Throwable) { }; writer = null }
                        }
                    }
                }
                handler.postDelayed(this, 2_000L)
            }
        }

        // ---- What the app shows for each radio alert, once a second, to grade it later ----
        fun note(kind: String, fields: String) {
            if (running) line(kind, fields)
        }

        private val shownTick = object : Runnable {
            override fun run() {
                if (!running) return
                safe("shown") {
                    val list = shown()
                    DevPins.tick(list)
                    var n = 0
                    for (t in list) {
                        if (n++ >= 12) break
                        fun clean(x: Any?) = x?.toString()?.replace(',', ';')?.replace('\n', ' ') ?: ""
                        line(
                            "HUD",
                            "${clean(t.id)},${t.source},${clean(t.macOrId)},${clean(t.ruleId)},${t.category},${t.confidence}," +
                                "${t.rawRssi},${String.format(Locale.US, "%.1f", t.smoothedRssi)},${t.trend}," +
                                "${t.distanceMeters ?: ""},${t.bearingDegrees ?: ""},${t.silentForMs},${t.passed},${t.hudOnly}," +
                                "${t.isLockedOut},${t.isMuted},${clean(t.direction)},${clean(t.distanceEstimate)}"
                        )
                    }
                }
                handler.postDelayed(this, 1_000L)
            }
        }

        // ---- Bluetooth: a tap on the app's own scan, every broadcast with its full payload ----
        fun ble(r: android.bluetooth.le.ScanResult) {
            if (!running) return
            // The app's scan hands its results over on the main thread, the one that draws the screen. The map and
            // the file each have a lock that other work can hold for a moment, so the tap does its own work on the
            // recorder's thread and the screen never waits for it. Each line carries the time the radio stamped.
            handler.post {
                safe("ble") {
                    DevPins.onBle(r.device.address, r.rssi, r.timestampNanos / 1_000_000L)
                    val rec = r.scanRecord
                    val raw = rec?.bytes
                    var n = raw?.size ?: 0
                    while (n > 0 && raw!![n - 1].toInt() == 0) n--
                    val name = (rec?.deviceName ?: "").replace(',', ';').replace('\n', ' ')
                    line(
                        "BLE",
                        "${r.device.address},${r.rssi},${r.txPower},${r.primaryPhy},${if (r.isConnectable) 1 else 0}," +
                            "${r.periodicAdvertisingInterval},$name,${if (raw != null && n > 0) hex(raw.copyOf(n)) else ""}",
                        r.timestampNanos / 1_000_000L
                    )
                }
            }
        }

        // ---- Sky view: every satellite's direction and signal strength, once a second ----
        private val skyCallback = object : android.location.GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(st: android.location.GnssStatus) {
                safe("sky") {
                    val sb = StringBuilder(st.satelliteCount * 24)
                    for (i in 0 until st.satelliteCount) {
                        if (i > 0) sb.append(' ')
                        sb.append(st.getConstellationType(i)).append('/').append(st.getSvid(i)).append('/')
                            .append(st.getAzimuthDegrees(i).toInt()).append('/').append(st.getElevationDegrees(i).toInt()).append('/')
                            .append(String.format(Locale.US, "%.1f", st.getCn0DbHz(i))).append('/').append(if (st.usedInFix(i)) 1 else 0)
                    }
                    line("SKY", "${st.satelliteCount},$sb")
                }
            }
        }

        @SuppressLint("MissingPermission")
        private fun startSky() {
            locationManager?.registerGnssStatusCallback(skyCallback, handler)
        }

        private val rawCallback = object : android.location.GnssMeasurementsEvent.Callback() {
            override fun onGnssMeasurementsReceived(e: android.location.GnssMeasurementsEvent) {
                safe("gnss") {
                    val t = SystemClock.elapsedRealtime()
                    for (m in e.measurements) {
                        line(
                            "GNSS",
                            String.format(
                                Locale.US, "%d,%d,%.1f,%.3f,%.3f,%d,%.3f,%d", m.constellationType, m.svid, m.cn0DbHz,
                                m.pseudorangeRateMetersPerSecond, m.pseudorangeRateUncertaintyMetersPerSecond, m.state,
                                m.accumulatedDeltaRangeMeters, m.accumulatedDeltaRangeState
                            ),
                            t
                        )
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        private fun startRaw() {
            locationManager?.registerGnssMeasurementsCallback(rawCallback, handler)
        }

        // ---- Mobile network cells in view: identity, signal, timing advance ----
        @SuppressLint("MissingPermission")
        private fun logCells() {
            val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager ?: return
            val cells = tm.allCellInfo ?: return
            var n = 0
            for (c in cells) {
                if (n++ >= 8) break
                line("CELL", c.toString().replace(',', ';').replace('\n', ' ').take(420))
            }
        }

        /**
         * Bluetooth audio and hands-free links, other Bluetooth low-energy links, whether Wi-Fi is
         * joined to a network, screen, sound playing, and how the phone is powered. No names or
         * addresses: counts and states only.
         */
        @SuppressLint("MissingPermission")
        private fun linkState(): String {
            fun t(block: () -> Any?): String = try { block()?.toString() ?: "" } catch (_: Throwable) { "?" }
            val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
            val ad = bm?.adapter
            val a2dp = t { ad?.getProfileConnectionState(android.bluetooth.BluetoothProfile.A2DP) }
            val hfp = t { ad?.getProfileConnectionState(android.bluetooth.BluetoothProfile.HEADSET) }
            val gatt = t { bm?.getConnectedDevices(android.bluetooth.BluetoothProfile.GATT)?.size }
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val wifiJoined = t {
                cm?.allNetworks?.any { n -> cm.getNetworkCapabilities(n)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true }
            }
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
            val music = t { am?.isMusicActive }
            val outs = t {
                am?.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type }?.distinct()?.sorted()?.joinToString("/")
            }
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            val screen = t { pm?.isInteractive }
            val plugged = t { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra("plugged", -1) }
            val car = t { (ctx.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager)?.currentModeType }
            return "a2dp=$a2dp,hfp=$hfp,gatt=$gatt,wifi=$wifiJoined,music=$music,outs=$outs,screen=$screen,plugged=$plugged,uimode=$car"
        }

        private fun rttExtra(r: RangingResult): String =
            if (Build.VERSION.SDK_INT >= 34) {
                try { "${r.measurementBandwidth},${r.measurementChannelFrequencyMHz}" } catch (_: Throwable) { "," }
            } else ","

        // ---- GPS: the fixes the service already asks for, taken from the passive provider, so the
        // recorder never keeps the satellite receiver on by itself (for example while parked) ----
        @Volatile private var lastFixMs = 0L
        private var activeGps = false
        private val gpsListener = LocationListener { l: Location ->
            safe("gps") {
                if (l.provider != LocationManager.GPS_PROVIDER) return@safe
                val t = l.elapsedRealtimeNanos / 1_000_000L
                if (t <= lastFixMs) return@safe
                lastFixMs = t
                DevPins.onFix(
                    t, l.latitude, l.longitude, l.speed.toDouble(),
                    if (l.hasBearing()) l.bearing.toDouble() else null, if (l.hasAccuracy()) l.accuracy.toDouble() else 50.0
                )
                line(
                    "GPS",
                    String.format(
                        Locale.US, "%.7f,%.7f,%.2f,%.1f,%.1f,%.2f", l.latitude, l.longitude, l.speed, l.bearing, l.accuracy,
                        if (l.hasSpeedAccuracy()) l.speedAccuracyMetersPerSecond else -1f
                    ),
                    t
                )
            }
        }

        @SuppressLint("MissingPermission")
        private fun startGps() {
            locationManager?.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 0L, 0f, gpsListener, work.looper)
            handler.postDelayed(gpsFallback, 25_000L)
        }

        /** Only if the passive provider turns out to deliver nothing while a scan session runs. */
        private val gpsFallback = Runnable {
            safe("gps") {
                if (running && !activeGps && lastFixMs == 0L) {
                    activeGps = true
                    line("ERR", "gps:passive_silent_using_active")
                    @SuppressLint("MissingPermission")
                    val r = locationManager?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, gpsListener, work.looper)
                }
            }
        }

        // ---- Wi-Fi: listen to the scans the service already makes; never ask for one ----
        private val scanReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                safe("scan") { onScanResults() }
            }
        }

        private fun startWifi() {
            // The receiver runs on the recorder's own thread, never on the main thread.
            ctx.registerReceiver(scanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), null, handler)
        }

        @SuppressLint("MissingPermission")
        private fun onScanResults() {
            if (!running) return
            val now = SystemClock.elapsedRealtime()
            val results = wifi?.scanResults.orEmpty()
            var fresh = 0
            if (fullIeWritten.size > 60_000) fullIeWritten.clear()
            if (lastStamp.size > 60_000) lastStamp.clear()
            for (sr in results) {
                val bssid = sr.BSSID ?: continue
                if (lastStamp[bssid] == sr.timestamp) continue
                lastStamp[bssid] = sr.timestamp
                fresh++
                val prev = recent[bssid]
                if (prev == null || now - prev.second > 120_000L) firstSeen[bssid] = now
                recent[bssid] = sr to now
                val ssid = (sr.wifiSsid?.toString() ?: "").replace(',', ';').replace('\n', ' ')
                // A network that asks for no password: with a vehicle router's address it marks a passenger network.
                val caps = sr.capabilities ?: ""
                val open = caps.isNotEmpty() && !(caps.contains("PSK") || caps.contains("EAP") || caps.contains("SAE") || caps.contains("WEP"))
                DevPins.onWifi(bssid, ssid, sr.level, sr.timestamp / 1000, open)
                // All beacon fields the first time a router is seen; afterwards only the load field (id 11).
                val full = fullIeWritten.add(bssid)
                val ies = StringBuilder()
                try {
                    for (ie in sr.informationElements.orEmpty()) {
                        if (!full && ie.id != 11) continue
                        if (ie.id == 0) continue
                        val b = ie.bytes
                        if (b.remaining() > 300 || ies.length > 1_600) continue
                        val arr = ByteArray(b.remaining()); b.get(arr)
                        if (ies.isNotEmpty()) ies.append(' ')
                        ies.append(ie.id).append('.').append(ie.idExt).append(':').append(hex(arr))
                    }
                } catch (_: Throwable) { }
                line("WIFI", "$bssid,$ssid,${sr.level},${sr.frequency},${sr.channelWidth},${if (sr.is80211mcResponder) 1 else 0},${sr.timestamp / 1000},$ies,${if (full) (sr.capabilities ?: "").replace(',', ';') else ""},${if (full && Build.VERSION.SDK_INT >= 30) sr.wifiStandard else ""}")
            }
            line("SCAN", "${results.size},$fresh")
            if (recent.size > 400) recent.entries.removeAll { now - it.value.second > 30_000L }
            if (firstSeen.size > 60_000) firstSeen.clear()
        }

        // ---- Round-trip ranging to one ordinary router at a time, in one short window a minute ----
        private val rangingTick = object : Runnable {
            override fun run() {
                if (!running) return
                var sent = false
                safe("rtt") { sent = rangeOnce() }
                // Nothing sent: look again shortly. Otherwise the result callback re-arms.
                if (!sent) handler.postDelayed(this, if (RANGE_ORDINARY) 250L else 1_000L)
            }
        }

        private fun rearm(delayMs: Long) {
            handler.removeCallbacks(rangingTick)
            if (running) handler.postDelayed(rangingTick, delayMs)
        }

        private fun dropTarget(reason: String, now: Long) {
            val t = target ?: return
            line("TGT", "-,${t.BSSID},$reason,$targetOks")
            t.BSSID?.let { cooldownUntil[it] = now + COOLDOWN_MS }
            target = null
        }

        @SuppressLint("MissingPermission")
        private fun rangeOnce(): Boolean {
            val mgr = rtt ?: return false
            val now = SystemClock.elapsedRealtime()
            if (inFlightSince != 0L && now - inFlightSince < 12_000L) return false
            // An alert's own ranging always goes first: stay off the air while one is active.
            val busy = try { alertBusy() } catch (_: Throwable) { true }
            if (busy != wasBusy) { wasBusy = busy; line("BUSY", if (busy) "1" else "0") }
            if (busy) { dropTarget("alert", now); return false }
            if (!RANGE_ORDINARY) return false
            if (!mgr.isAvailable) return false

            target?.let { t ->
                when {
                    targetFails >= LOST_AFTER_FAILS -> dropTarget("lost", now)
                    now - targetSince > FOLLOW_MAX_MS -> dropTarget("time", now)
                    else -> recent[t.BSSID]?.let { target = it.first }
                }
            }
            if (target == null) {
                val inSearch = (now - startedMs) % CYCLE_MS < SEARCH_MS
                if (!inSearch) return false
                val cands = recent.values.asSequence()
                    .filter { now - it.second <= 10_000L }
                    .map { it.first }
                    .filter { sr ->
                        val b = sr.BSSID ?: return@filter false
                        sr.level >= MIN_LEVEL_DBM && sr.frequency < 5925 && sr.frequency !in 5250..5730 &&
                            (cooldownUntil[b] ?: 0L) <= now && now - (firstSeen[b] ?: 0L) <= FRESH_MS
                    }
                    .toList()
                if (cands.isEmpty()) return false
                val pick = cands[rnd.nextInt(cands.size)]
                target = pick; targetSince = now; targetFails = 0; targetOks = 0
                line("TGT", "+,${pick.BSSID},${pick.level},${pick.frequency}")
                if (cooldownUntil.size > 20_000) cooldownUntil.clear()
            }
            val sr = target ?: return false
            val b = RangingRequest.Builder()
            if (sr.is80211mcResponder) b.addAccessPoint(sr) else b.addNon80211mcCapableAccessPoint(sr)
            val id = ++requestId
            val sent = SystemClock.elapsedRealtime()
            inFlightSince = sent
            line("RREQ", "$id,1")
            mgr.startRanging(b.build(), rttExecutor, object : RangingResultCallback() {
                override fun onRangingFailure(code: Int) {
                    safe("rttcb") {
                        line("RFAIL", "$id,$code,${SystemClock.elapsedRealtime() - sent}")
                        handler.post {
                            if (id == requestId) { inFlightSince = 0L; targetFails++; rearm(150L) }
                        }
                    }
                }

                override fun onRangingResults(results: MutableList<RangingResult>) {
                    safe("rttcb") {
                        val took = SystemClock.elapsedRealtime() - sent
                        var ok = false
                        for (r in results) {
                            val mac = r.macAddress?.toString() ?: "?"
                            if (r.status == RangingResult.STATUS_SUCCESS) {
                                ok = true
                                line("RTT", "$id,$mac,0,${r.distanceMm},${r.distanceStdDevMm},${r.rssi},${r.numAttemptedMeasurements},${r.numSuccessfulMeasurements},${if (r.is80211mcMeasurement) 1 else 0},${r.rangingTimestampMillis},$took,${rttExtra(r)}")
                            } else {
                                line("RTT", "$id,$mac,${r.status},,,,,,,,$took")
                            }
                        }
                        handler.post {
                            if (id == requestId) {
                                inFlightSince = 0L
                                if (ok) { targetOks++; targetFails = 0 } else targetFails++
                                rearm(10L)
                            }
                        }
                    }
                }
            })
            return true
        }

        fun alertRequest(targets: List<ScanResult>) {
            if (!running) return
            val sb = StringBuilder()
            for (sr in targets) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(sr.BSSID).append('/').append(sr.level).append('/').append(sr.frequency)
            }
            line("EREQ", "${targets.size},$sb")
        }

        fun alertFailure(code: Int) {
            if (running) line("EFAIL", code.toString())
        }

        /** What the alert ranging engine measured, written as its own kind of line. */
        fun alertResults(results: List<RangingResult>) {
            if (!running) return
            for (r in results) {
                val mac = r.macAddress?.toString() ?: "?"
                if (r.status == RangingResult.STATUS_SUCCESS) {
                    line("ERTT", "$mac,0,${r.distanceMm},${r.distanceStdDevMm},${r.rssi},${r.numAttemptedMeasurements},${r.numSuccessfulMeasurements},${if (r.is80211mcMeasurement) 1 else 0},${r.rangingTimestampMillis},${rttExtra(r)}")
                } else {
                    line("ERTT", "$mac,${r.status},,,,,,,")
                }
            }
        }

        // ---- Motion sensors, 20 readings a second ----
        private val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val kind = when (e.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> "ACC"
                    Sensor.TYPE_GYROSCOPE -> "GYR"
                    Sensor.TYPE_MAGNETIC_FIELD -> "MAG"
                    Sensor.TYPE_PRESSURE -> "BARO"
                    Sensor.TYPE_ROTATION_VECTOR -> "ROT"
                    Sensor.TYPE_GAME_ROTATION_VECTOR -> "GROT"
                    Sensor.TYPE_LIGHT -> "LUX"
                    else -> return
                }
                val v = e.values
                val sb = StringBuilder(48)
                for (i in 0 until minOf(v.size, 4)) {
                    if (i > 0) sb.append(',')
                    sb.append(String.format(Locale.US, "%.4f", v[i]))
                }
                line(kind, sb.toString(), e.timestamp / 1_000_000L)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        private fun startSensors() {
            val sm = sensorManager ?: return
            val h = Handler(sensorThread.looper)
            for (type in intArrayOf(
                Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_MAGNETIC_FIELD,
                Sensor.TYPE_PRESSURE, Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_LIGHT
            )) {
                val s = sm.getDefaultSensor(type) ?: continue
                val period = when (type) {
                    Sensor.TYPE_PRESSURE -> 40_000 // pressure pulses are short
                    Sensor.TYPE_LIGHT -> 200_000
                    else -> SENSOR_PERIOD_US
                }
                sm.registerListener(sensorListener, s, period, h)
            }
        }

        private fun hex(b: ByteArray): String {
            val sb = StringBuilder(b.size * 2)
            for (x in b) {
                val v = x.toInt() and 0xff
                sb.append(HEX[v ushr 4]).append(HEX[v and 15])
            }
            return sb.toString()
        }
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
