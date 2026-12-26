package com.sentinelr8.engine.diagnostics

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import android.util.Log
import com.sentinelr8.engine.location.ListenerFeed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket

/**
 * The cable to a listening box in the car, in the build with the drive recorder only. The box is a spare router
 * that only receives; it is wired to the phone through a network adapter, and it sends the phone a line for
 * every network it hears. This class reads those lines and hands them to the developer's map ([DevPins]).
 *
 * It only reads: nothing is ever written to the connection, and it is opened only over a wired network, to that
 * network's own gateway, and kept only if the far end greets as the listening box. No Wi-Fi or mobile network is
 * touched. Every reading goes into the recording as an RTR line, and the state of the link as LSN lines.
 */
object ListenerLink {
    private const val TAG = "ListenerLink"
    private const val PORT = 7799
    private const val FALLBACK_HOST = "192.168.1.1"

    private val shown = MutableStateFlow("ROUTER: off")

    /** One short line for the map: off, no cable, connecting, no answer, or live with readings a minute. */
    val status: StateFlow<String> = shown

    @Volatile private var running = false
    @Volatile private var wired: Network? = null
    @Volatile private var socket: Socket? = null
    private var thread: Thread? = null
    private var cm: ConnectivityManager? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            wired = network
        }

        override fun onLost(network: Network) {
            if (wired == network) {
                wired = null
                try { socket?.close() } catch (_: Throwable) { }
            }
        }
    }

    @Synchronized
    fun start(context: Context) {
        if (!DevPins.enabled || running) return
        running = true
        val c = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        cm = c
        try {
            c?.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).build(), callback)
        } catch (t: Throwable) {
            Log.w(TAG, "cannot watch for a wired network", t)
        }
        thread = Thread({ loop() }, "listener-link").apply { isDaemon = true; start() }
    }

    @Synchronized
    fun stop() {
        if (!running) return
        running = false
        try { cm?.unregisterNetworkCallback(callback) } catch (_: Throwable) { }
        try { socket?.close() } catch (_: Throwable) { }
        thread?.interrupt()
        thread = null
        wired = null
        shown.value = "ROUTER: off"
    }

    private fun loop() {
        val feed = ListenerFeed()
        var lastNote = 0L
        while (running) {
            val net = wired
            var s: Socket? = null
            try {
                if (net != null) {
                    val host = gateway(net) ?: FALLBACK_HOST
                    shown.value = "ROUTER: connecting"
                    s = net.socketFactory.createSocket()
                    socket = s
                    s.connect(InetSocketAddress(host, PORT), 2_500)
                } else {
                    // Desk test: with no wired network, the phone's own port, which a developer's cable can forward to the box.
                    // Nothing listens there otherwise, so this fails at once and the status stays "no cable".
                    s = Socket()
                    socket = s
                    try {
                        s.connect(InetSocketAddress("127.0.0.1", PORT), 400)
                    } catch (t: Throwable) {
                        try { s.close() } catch (_: Throwable) { }
                        socket = null
                        shown.value = "ROUTER: no cable"
                        pause(2_000L)
                        continue
                    }
                }
                s.soTimeout = 5_000
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8), 32 * 1024)
                val hello = ListenerFeed.readLine(reader)
                if (hello == null || !hello.startsWith("#hello,")) throw IllegalStateException("the far end is not the listening box")
                feed.onLine(hello, SystemClock.elapsedRealtime())
                DriveProbe.note("LSN", "live,boot=${feed.boot},late_ms=${DevPins.listenerLateMs}")
                Log.i(TAG, "listening box answers, power-up ${feed.boot}")
                var count = 0
                var windowStart = SystemClock.elapsedRealtime()
                shown.value = "ROUTER: live"
                while (running) {
                    val line = ListenerFeed.readLine(reader) ?: break
                    val now = SystemClock.elapsedRealtime()
                    DevPins.onListenerAlive(now)
                    val h = feed.onLine(line, now)
                    if (h != null) {
                        count++
                        DevPins.onListener(h, now)
                        DriveProbe.note("RTR", "${h.address},${h.channel},${h.rawRssi},${h.heardAtMs},${h.name.replace(',', ';')}")
                    }
                    if (now - windowStart >= 5_000L) {
                        val perMinute = (count * 60_000L / (now - windowStart)).toInt()
                        count = 0
                        windowStart = now
                        shown.value = "ROUTER: live · $perMinute a minute" + if (net == null) " (desk test)" else ""
                        if (now - lastNote >= 30_000L) {
                            lastNote = now
                            DriveProbe.note("LSN", "rate=$perMinute,offset_ms=${feed.offsetMs?.toLong()},heard=${feed.hearings},dropped=${feed.dropped}")
                        }
                    }
                }
            } catch (t: Throwable) {
                if (running) {
                    shown.value = "ROUTER: no answer"
                    DriveProbe.note("LSN", "lost,${t.javaClass.simpleName}")
                    Log.w(TAG, "link lost: $t")
                }
            } finally {
                try { s?.close() } catch (_: Throwable) { }
                socket = null
            }
            pause(1_500L)
        }
    }

    private fun pause(ms: Long) {
        try { Thread.sleep(ms) } catch (_: InterruptedException) { }
    }

    /** The wired network's own gateway: the box hands out the addresses on its cable, so that is the box. */
    private fun gateway(net: Network): String? = try {
        cm?.getLinkProperties(net)?.routes?.mapNotNull { it.gateway }?.firstOrNull { it is Inet4Address && !it.isAnyLocalAddress }?.hostAddress
    } catch (_: Throwable) {
        null
    }
}
