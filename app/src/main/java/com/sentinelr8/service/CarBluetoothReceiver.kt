package com.sentinelr8.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.sentinelr8.MainActivity
import com.sentinelr8.engine.auto.CarBluetoothRules

/**
 * The phone connected to / disconnected from a Bluetooth device. ACL connection broadcasts are
 * exempt from the implicit-broadcast limits, so this manifest receiver wakes the app even when it
 * is not running. Only the car device picked in Setup matters, and only with a car automation on.
 */
class CarBluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val connected = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val address = runCatching { device?.address }.getOrNull()
        val settings = SentinelServiceController.hudState.value.settings
        if (!CarBluetoothRules.isCarEvent(settings, address)) return
        runCatching { SentinelServiceController.onCarBluetooth(context.applicationContext, connected) }
            .onFailure { Log.w(TAG, "Car Bluetooth handling failed", it) }
    }

    private companion object {
        const val TAG = "CarBluetoothReceiver"
    }
}

/** Notifications for the car automations: what was stopped, and a tap to start when Android refused. */
internal object AutoScanNotifier {
    private const val CHANNEL_ID = "sentinel_r8_auto"
    private const val NOTIFICATION_ID = 8090

    fun postStopped(context: Context, reason: String) =
        post(context, "Sentinel R8 stopped", "$reason. Tap to start scanning again.")

    fun postTapToStart(context: Context, reason: String) =
        post(context, "Car connected", "$reason Tap to start Sentinel R8.")

    fun cancel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.cancel(NOTIFICATION_ID) }
    }

    private fun post(context: Context, title: String, text: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Sentinel R8 auto start / stop", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When scanning was stopped automatically, or could not start by itself"
                setShowBadge(false)
            }
        )
        // Opening the app is always allowed to start a location service; the extra asks it to.
        val open = PendingIntent.getActivity(
            context, 5,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_START_SCAN, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }
}
