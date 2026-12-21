package com.sentinelr8.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sentinelr8.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Quick Settings tile: lit while scanning. A tap stops scanning, or opens Sentinel and starts it
 * (opening the app is always allowed to start the location service; a background start is not).
 */
class ScanTileService : TileService() {

    private var listening: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
            scope.launch {
                SentinelServiceController.hudState
                    .map { it.isScanning to QuickStatus.tileSubtitle(it) }
                    .distinctUntilChanged()
                    .collect { (scanning, subtitle) -> render(scanning, subtitle) }
            }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        listening = null
        super.onStopListening()
    }

    override fun onDestroy() {
        listening?.cancel()
        listening = null
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (SentinelServiceController.hudState.value.isScanning) {
            SentinelServiceController.stopScanning(applicationContext)
            render(false, "Off")
        } else if (isLocked) {
            unlockAndRun { openAndStart() }
        } else {
            openAndStart()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAndStart() {
        val intent = startIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 7, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun render(scanning: Boolean, subtitle: String) {
        val tile = qsTile ?: return
        tile.state = if (scanning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Sentinel scan"
        tile.subtitle = subtitle
        tile.updateTile()
    }

    companion object {
        /** Opens the HUD and starts scanning (MainActivity handles the extra). */
        fun startIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_START_SCAN, true)
    }
}
