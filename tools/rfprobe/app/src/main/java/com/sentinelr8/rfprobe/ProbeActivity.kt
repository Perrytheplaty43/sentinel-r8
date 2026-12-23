package com.sentinelr8.rfprobe

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * One screen, one button. Launch with `--ez autostart true` to begin recording at once, and
 * `--ez ranging false` to record without sending ranging frames.
 */
class ProbeActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var button: Button
    private val ui = Handler(Looper.getMainLooper())
    private var wantRanging = true

    private companion object {
        /** What a plain tap on START records: stay on one router at a time, as the feature would on one alert; scan pacing alternates each minute. */
        const val DRIVE_TRACK = 1
        const val DRIVE_SCAN_EVERY = -1L
    }

    private val needed = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        wantRanging = intent?.getBooleanExtra("ranging", true) ?: true
        status = TextView(this).apply { textSize = 16f; setTextColor(Color.WHITE); setPadding(48, 48, 48, 48) }
        button = Button(this).apply { textSize = 28f; setOnClickListener { toggle() } }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.BLACK)
            addView(button, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 420))
            addView(status)
        })
        if (!hasAll()) requestPermissions(needed, 1)
        else if (intent?.getBooleanExtra("autostart", false) == true && !ProbeService.running) start()
        ui.post(refresh)
    }

    override fun onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy() }

    private fun hasAll() = needed.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun toggle() {
        if (ProbeService.running) startService(Intent(this, ProbeService::class.java).setAction(ProbeService.ACTION_STOP))
        else if (hasAll()) start() else requestPermissions(needed, 1)
    }

    private fun start() {
        ProbeService.counts.clear()
        val i = Intent(this, ProbeService::class.java).putExtra(ProbeService.EXTRA_RANGING, wantRanging)
        intent?.let { src ->
            i.putExtra(ProbeService.EXTRA_PEERS, src.getIntExtra("peers", 3))
            i.putExtra(ProbeService.EXTRA_SCAN_EVERY_MS, src.getLongExtra("scanEvery", DRIVE_SCAN_EVERY))
            i.putExtra(ProbeService.EXTRA_LOCK, src.getIntExtra("lock", 0))
            i.putExtra(ProbeService.EXTRA_24_ONLY, src.getBooleanExtra("only24", false))
            i.putExtra(ProbeService.EXTRA_BURST, src.getIntExtra("burst", 0))
            i.putExtra(ProbeService.EXTRA_TRACK, src.getIntExtra("track", DRIVE_TRACK))
            i.putExtra(ProbeService.EXTRA_MIN_LEVEL, src.getIntExtra("minLevel", -86))
        }
        startForegroundService(i)
    }

    private val refresh = object : Runnable {
        override fun run() {
            val on = ProbeService.running
            button.text = if (on) "STOP" else "START RECORDING"
            button.setBackgroundColor(if (on) Color.rgb(150, 30, 30) else Color.rgb(20, 110, 60))
            val c = ProbeService.counts
            fun n(k: String) = c[k]?.get() ?: 0
            status.text = if (!on && c.isEmpty()) "Not recording." else
                (if (on) "Recording. You can switch to another app.\n\n" else "Stopped.\n\n") +
                    "GPS fixes ${n("GPS")}\nWi-Fi scans ${n("SCAN")}  routers ${n("WIFI")}\n" +
                    "Ranging sent ${n("RREQ")}  answers ${n("RTT")}  failed ${n("RFAIL")}\n" +
                    "Bluetooth ${n("BLE")}\nMotion ${n("ACC")}  Satellites ${n("GNSS")}\nErrors ${n("ERR")}\n\n" +
                    ProbeService.fileName.substringAfterLast('/')
            ui.postDelayed(this, 1_000L)
        }
    }
}
