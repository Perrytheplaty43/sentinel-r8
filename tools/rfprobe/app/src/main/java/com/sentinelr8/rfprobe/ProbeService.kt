package com.sentinelr8.rfprobe

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssMeasurementsEvent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Records, for a test drive: GPS, Wi-Fi scans (with every beacon field), round-trip ranging to the
 * routers just heard, Bluetooth LE at full rate, motion sensors and raw satellite measurements.
 * One CSV in the app's own files folder; nothing leaves the phone. See docs/next-feature.
 *
 * Line format: elapsed_ms,KIND,fields... (elapsed = SystemClock.elapsedRealtime at the event).
 */
class ProbeService : Service() {

    private var writer: BufferedWriter? = null
    private val lock = Any()
    private lateinit var wifi: WifiManager
    private var rtt: WifiRttManager? = null
    private lateinit var wake: PowerManager.WakeLock
    private val work = HandlerThread("probe-work").apply { start() }
    private val sensorThread = HandlerThread("probe-sensors").apply { start() }
    private val handler by lazy { Handler(work.looper) }
    private val rttExecutor = Executors.newSingleThreadExecutor()
    private val gnssExecutor = Executors.newSingleThreadExecutor()

    /** Routers heard recently: BSSID -> newest scan result and when we got it. */
    private val recent = HashMap<String, Pair<ScanResult, Long>>()
    private val lastStamp = HashMap<String, Long>()
    private var lastScanResultsMs = 0L
    private var lastScanReqMs = 0L
    private var locked: List<String> = emptyList()
    private val firstSeen = HashMap<String, Long>()

    /** A router the recorder stays on, as the real feature would after an alert. */
    private class Target(val bssid: String, var sr: ScanResult, val sinceMs: Long) { var fails = 0; var oks = 0 }
    private val tracked = ArrayList<Target>()
    private val cooldownUntil = HashMap<String, Long>()
    private val rnd = java.util.Random(7)
    private var requestId = 0
    private var inFlightSince = 0L
    private var rotate = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        rangingEnabled = intent?.getBooleanExtra(EXTRA_RANGING, true) ?: true
        peersPerRequest = (intent?.getIntExtra(EXTRA_PEERS, 3) ?: 3).coerceIn(1, 10)
        scanEveryMs = intent?.getLongExtra(EXTRA_SCAN_EVERY_MS, 0L) ?: 0L
        lockCount = (intent?.getIntExtra(EXTRA_LOCK, 0) ?: 0).coerceIn(0, 10)
        band24Only = intent?.getBooleanExtra(EXTRA_24_ONLY, false) ?: false
        burstSize = intent?.getIntExtra(EXTRA_BURST, 0) ?: 0
        trackCount = (intent?.getIntExtra(EXTRA_TRACK, 0) ?: 0).coerceIn(0, 4)
        minLevel = intent?.getIntExtra(EXTRA_MIN_LEVEL, -84) ?: -84
        startForeground(
            1, notification("Recording"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        )
        running = true
        val name = "probe-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".csv"
        val file = File(getExternalFilesDir(null), name)
        fileName = file.absolutePath
        writer = BufferedWriter(FileWriter(file), 1 shl 16)
        line("HEADER", "wall_ms=${System.currentTimeMillis()},ranging=$rangingEnabled,peers=$peersPerRequest,scan_every_ms=$scanEveryMs,lock=$lockCount,only24=$band24Only,burst=$burstSize,track=$trackCount,min_level=$minLevel,sdk=${android.os.Build.VERSION.SDK_INT},model=${android.os.Build.MODEL}")
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rfprobe:rec")
        wake.acquire(4 * 60 * 60 * 1000L)
        wifi = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        rtt = getSystemService(WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
        startGps()
        startWifi()
        startBle()
        startSensors()
        startGnssRaw()
        handler.post(clockTick)
        if (rangingEnabled) handler.postDelayed(rangingTick, 1_000L)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(scanReceiver) }
        runCatching { (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(gpsListener) }
        runCatching { (getSystemService(LOCATION_SERVICE) as LocationManager).unregisterGnssMeasurementsCallback(gnssCallback) }
        runCatching { (getSystemService(SENSOR_SERVICE) as SensorManager).unregisterListener(sensorListener) }
        stopBle()
        synchronized(lock) { runCatching { writer?.flush(); writer?.close() }; writer = null }
        runCatching { if (wake.isHeld) wake.release() }
        work.quitSafely(); sensorThread.quitSafely()
        super.onDestroy()
    }

    private fun line(kind: String, fields: String, tMs: Long = SystemClock.elapsedRealtime()) {
        synchronized(lock) {
            val w = writer ?: return
            w.write(tMs.toString()); w.write(","); w.write(kind); w.write(","); w.write(fields); w.newLine()
        }
        counts.getOrPut(kind) { AtomicInteger() }.incrementAndGet()
    }

    private val clockTick = object : Runnable {
        override fun run() {
            line("CLOCK", System.currentTimeMillis().toString())
            synchronized(lock) { runCatching { writer?.flush() } }
            handler.postDelayed(this, 2_000L)
        }
    }

    // ---- GPS ----
    private val gpsListener = LocationListener { l: Location ->
        line(
            "GPS",
            String.format(Locale.US, "%.7f,%.7f,%.2f,%.1f,%.1f,%.2f", l.latitude, l.longitude, l.speed, l.bearing, l.accuracy,
                if (l.hasSpeedAccuracy()) l.speedAccuracyMetersPerSecond else -1f),
            l.elapsedRealtimeNanos / 1_000_000L
        )
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, gpsListener, work.looper) }
            .onFailure { line("ERR", "gps:${it.javaClass.simpleName}") }
    }

    // ---- Wi-Fi scans, back to back like the app ----
    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            handler.post { onScanResults() }
        }
    }

    private val scanWatchdog = object : Runnable {
        override fun run() {
            val quiet = SystemClock.elapsedRealtime() - lastScanReqMs
            val every = effectiveScanEvery()
            if (every > 0L) { if (quiet >= every) requestScan() }
            else if (SystemClock.elapsedRealtime() - lastScanResultsMs > 9_000L && quiet > 9_000L) requestScan()
            handler.postDelayed(this, 500L)
        }
    }

    private fun startWifi() {
        registerReceiver(scanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
        requestScan()
        handler.postDelayed(scanWatchdog, 2_000L)
    }

    /** 0 = back to back. A negative setting alternates each minute: back to back, then one scan per 8 s. */
    private fun effectiveScanEvery(): Long {
        if (scanEveryMs >= 0L) return scanEveryMs
        val slow = (SystemClock.elapsedRealtime() / 60_000L) % 2L == 1L
        if (slow != lastRegimeSlow) { lastRegimeSlow = slow; line("REGIME", if (slow) "scan8s" else "scan_b2b") }
        return if (slow) 8_000L else 0L
    }
    private var lastRegimeSlow: Boolean? = null

    @Suppress("DEPRECATION")
    private fun requestScan() {
        lastScanReqMs = SystemClock.elapsedRealtime()
        val ok = runCatching { wifi.startScan() }.getOrDefault(false)
        line("SCANREQ", if (ok) "1" else "0")
    }

    @SuppressLint("MissingPermission")
    private fun onScanResults() {
        val now = SystemClock.elapsedRealtime()
        lastScanResultsMs = now
        val results = runCatching { wifi.scanResults }.getOrNull().orEmpty()
        var fresh = 0
        for (sr in results) {
            val bssid = sr.BSSID ?: continue
            if (lastStamp[bssid] == sr.timestamp) continue
            lastStamp[bssid] = sr.timestamp
            fresh++
            synchronized(recent) {
                val prev = recent[bssid]
                if (prev == null || now - prev.second > 120_000L) firstSeen[bssid] = now
                recent[bssid] = sr to now
            }
            val ssid = (sr.wifiSsid?.toString() ?: "").replace(',', ';').replace('\n', ' ')
            val ies = StringBuilder()
            runCatching {
                for (ie in sr.informationElements.orEmpty()) {
                    val b = ie.bytes
                    val arr = ByteArray(b.remaining()); b.get(arr)
                    if (ies.isNotEmpty()) ies.append(' ')
                    ies.append(ie.id).append('.').append(ie.idExt).append(':').append(hex(arr))
                }
            }
            line("WIFI", "$bssid,$ssid,${sr.level},${sr.frequency},${sr.channelWidth},${if (sr.is80211mcResponder) 1 else 0},${sr.timestamp / 1000},$ies")
        }
        line("SCAN", "${results.size},$fresh")
        if (effectiveScanEvery() == 0L) requestScan()
    }

    // ---- Round-trip ranging to the routers just heard: one request at a time ----
    private val rangingTick = object : Runnable {
        override fun run() {
            val sent = runCatching { rangeOnce() }.onFailure { line("ERR", "rtt:${it.javaClass.simpleName}:${it.message?.take(60)}") }.getOrDefault(false)
            // Nothing sent (no routers yet, or one still in flight): look again shortly. Otherwise the callback re-arms.
            if (!sent) handler.postDelayed(this, 200L)
        }
    }

    private fun rearm(delayMs: Long) {
        handler.removeCallbacks(rangingTick)
        handler.postDelayed(rangingTick, delayMs)
    }

    @SuppressLint("MissingPermission")
    private fun rangeOnce(): Boolean {
        val mgr = rtt ?: return false
        val now = SystemClock.elapsedRealtime()
        if (inFlightSince != 0L && now - inFlightSince < 12_000L) return false
        if (!mgr.isAvailable) { line("RUNAVAIL", ""); return false }
        val pool = synchronized(recent) {
            recent.entries.removeAll { now - it.value.second > maxOf(15_000L, scanEveryMs + 10_000L) }
            recent.values.map { it.first }
                .filter { !band24Only || it.frequency < 3000 }
                .sortedByDescending { it.level }
        }
        if (pool.isEmpty()) return false
        val targets: List<ScanResult> = if (trackCount > 0) {
            pickTracked(pool, now)
        } else if (lockCount > 0) {
            // Stay on the same few routers (the strongest when first seen) to measure the best rate.
            if (locked.isEmpty()) locked = pool.take(lockCount).mapNotNull { it.BSSID }
            pool.filter { it.BSSID in locked }.take(peersPerRequest).ifEmpty { pool.take(peersPerRequest) }
        } else {
            // Everyone gets a turn, so weak routers are sampled as often as strong ones.
            List(minOf(peersPerRequest, pool.size)) { pool[(rotate++) % pool.size] }.distinctBy { it.BSSID }
        }
        if (targets.isEmpty()) return false
        val b = RangingRequest.Builder()
        if (burstSize > 0) {
            runCatching { b.setRttBurstSize(burstSize.coerceIn(RangingRequest.getMinRttBurstSize(), RangingRequest.getMaxRttBurstSize())) }
        }
        var added = 0
        for (sr in targets) {
            runCatching {
                if (sr.is80211mcResponder) b.addAccessPoint(sr) else b.addNon80211mcCapableAccessPoint(sr)
                added++
            }
        }
        if (added == 0) return false
        val id = ++requestId
        val sent = SystemClock.elapsedRealtime()
        inFlightSince = sent
        line("RREQ", "$id,$added")
        mgr.startRanging(b.build(), rttExecutor, object : RangingResultCallback() {
            override fun onRangingFailure(code: Int) {
                line("RFAIL", "$id,$code,${SystemClock.elapsedRealtime() - sent}")
                if (id == requestId) { inFlightSince = 0L; rearm(150L) }
            }

            override fun onRangingResults(results: MutableList<RangingResult>) {
                val took = SystemClock.elapsedRealtime() - sent
                for (r in results) {
                    val mac = r.macAddress?.toString() ?: "?"
                    if (r.status == RangingResult.STATUS_SUCCESS) {
                        line("RTT", "$id,$mac,0,${r.distanceMm},${r.distanceStdDevMm},${r.rssi},${r.numAttemptedMeasurements},${r.numSuccessfulMeasurements},${if (r.is80211mcMeasurement) 1 else 0},${r.rangingTimestampMillis},$took")
                    } else {
                        line("RTT", "$id,$mac,${r.status},,,,,,,,$took")
                    }
                    if (trackCount > 0) synchronized(tracked) {
                        tracked.firstOrNull { it.bssid.equals(mac, ignoreCase = true) }?.let {
                            if (r.status == RangingResult.STATUS_SUCCESS) { it.oks++; it.fails = 0 } else it.fails++
                        }
                    }
                }
                if (id == requestId) { inFlightSince = 0L; rearm(10L) }
            }
        })
        return true
    }

    /**
     * Track mode: stay on up to [trackCount] routers until each stops answering, like the real
     * feature would after an alert. New targets are routers that have just come into range.
     */
    private fun pickTracked(pool: List<ScanResult>, now: Long): List<ScanResult> = synchronized(tracked) {
        val it = tracked.iterator()
        while (it.hasNext()) {
            val t = it.next()
            val reason = when {
                t.fails >= 6 -> "lost"
                now - t.sinceMs > 30_000L -> "time"
                else -> null
            } ?: continue
            line("TGT", "-,${t.bssid},$reason,${t.oks}")
            cooldownUntil[t.bssid] = now + 90_000L
            it.remove()
        }
        for (t in tracked) pool.firstOrNull { p -> p.BSSID == t.bssid }?.let { fresh -> t.sr = fresh }
        if (tracked.size < trackCount) {
            val have = tracked.map { t -> t.bssid }.toSet()
            val cands = pool.filter { sr ->
                val b = sr.BSSID ?: return@filter false
                b !in have && sr.level >= minLevel && sr.frequency < 5925 && sr.frequency !in 5250..5730 &&
                    (cooldownUntil[b] ?: 0L) <= now && now - (firstSeen[b] ?: 0L) <= 9_000L
            }
            val picks = cands.shuffled(rnd).take(trackCount - tracked.size)
            for (sr in picks) {
                tracked += Target(sr.BSSID, sr, now)
                line("TGT", "+,${sr.BSSID},${sr.level},${sr.frequency}")
            }
        }
        tracked.map { t -> t.sr }
    }

    // ---- Bluetooth LE at full rate, restarted every 4 minutes (Android slows a long scan after 5) ----
    private val bleCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, r: android.bluetooth.le.ScanResult) {
            val rec = r.scanRecord
            val name = (rec?.deviceName ?: "").replace(',', ';').replace('\n', ' ')
            line("BLE", "${r.device.address},${r.rssi},${r.txPower},$name,${hex(rec?.bytes ?: ByteArray(0))}", r.timestampNanos / 1_000_000L)
        }

        override fun onScanFailed(errorCode: Int) { line("ERR", "ble:$errorCode") }
    }

    private val bleRestart = object : Runnable {
        override fun run() {
            stopBle(); startBleScan()
            handler.postDelayed(this, 4 * 60_000L)
        }
    }

    private fun startBle() { handler.post(bleRestart) }

    @SuppressLint("MissingPermission")
    private fun startBleScan() {
        val scanner = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter?.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).setLegacy(false)
            .setPhy(android.bluetooth.BluetoothDevice.PHY_LE_1M).setReportDelay(0).build()
        runCatching { scanner.startScan(null, settings, bleCallback) }.onFailure { line("ERR", "ble:${it.javaClass.simpleName}") }
    }

    @SuppressLint("MissingPermission")
    private fun stopBle() {
        runCatching { (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter?.bluetoothLeScanner?.stopScan(bleCallback) }
    }

    // ---- Motion sensors at 50 Hz ----
    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val kind = when (e.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> "ACC"
                Sensor.TYPE_GYROSCOPE -> "GYR"
                Sensor.TYPE_MAGNETIC_FIELD -> "MAG"
                Sensor.TYPE_PRESSURE -> "BARO"
                Sensor.TYPE_GAME_ROTATION_VECTOR -> "GROT"
                Sensor.TYPE_ROTATION_VECTOR -> "ROT"
                else -> return
            }
            val v = e.values
            val s = when (v.size) {
                1 -> String.format(Locale.US, "%.3f", v[0])
                3 -> String.format(Locale.US, "%.4f,%.4f,%.4f", v[0], v[1], v[2])
                else -> String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", v[0], v[1], v[2], v.getOrElse(3) { 0f })
            }
            line(kind, s, e.timestamp / 1_000_000L)
        }

        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    private fun startSensors() {
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        val h = Handler(sensorThread.looper)
        for (t in intArrayOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_MAGNETIC_FIELD, Sensor.TYPE_PRESSURE,
            Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR)) {
            sm.getDefaultSensor(t)?.let { sm.registerListener(sensorListener, it, 20_000, h) } ?: line("ERR", "nosensor:$t")
        }
    }

    // ---- Raw satellite measurements (own motion only; cheap to keep) ----
    private val gnssCallback = object : GnssMeasurementsEvent.Callback() {
        override fun onGnssMeasurementsReceived(ev: GnssMeasurementsEvent) {
            val t = SystemClock.elapsedRealtime()
            for (m in ev.measurements) {
                line("GNSS", String.format(Locale.US, "%d,%d,%.1f,%.3f,%.3f,%d", m.constellationType, m.svid, m.cn0DbHz,
                    m.pseudorangeRateMetersPerSecond, m.pseudorangeRateUncertaintyMetersPerSecond, m.state), t)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startGnssRaw() {
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        runCatching { lm.registerGnssMeasurementsCallback(gnssExecutor, gnssCallback) }
            .onFailure { line("ERR", "gnss:${it.javaClass.simpleName}") }
    }

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("probe", "RF Probe", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "probe").setContentTitle("RF Probe").setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_compass).setOngoing(true).build()
    }

    companion object {
        const val ACTION_STOP = "com.sentinelr8.rfprobe.STOP"
        const val EXTRA_RANGING = "ranging"
        const val EXTRA_PEERS = "peers"
        const val EXTRA_SCAN_EVERY_MS = "scanEvery"
        const val EXTRA_LOCK = "lock"
        const val EXTRA_24_ONLY = "only24"
        const val EXTRA_BURST = "burst"
        const val EXTRA_TRACK = "track"
        const val EXTRA_MIN_LEVEL = "minLevel"
        @Volatile var trackCount = 0
        @Volatile var minLevel = -84
        @Volatile var burstSize = 0
        @Volatile var peersPerRequest = 3
        @Volatile var scanEveryMs = 0L
        @Volatile var lockCount = 0
        @Volatile var band24Only = false
        @Volatile var running = false
        @Volatile var rangingEnabled = true
        @Volatile var fileName = ""
        val counts = java.util.concurrent.ConcurrentHashMap<String, AtomicInteger>()
        private val HEX = "0123456789abcdef".toCharArray()
        fun hex(b: ByteArray): String {
            val out = CharArray(b.size * 2)
            for (i in b.indices) {
                val v = b[i].toInt() and 0xFF
                out[i * 2] = HEX[v ushr 4]; out[i * 2 + 1] = HEX[v and 0x0F]
            }
            return String(out)
        }
    }
}
