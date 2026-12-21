package com.sentinelr8.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.sentinelr8.domain.model.SentinelHudState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Quick Settings tile: one tap locks out the current top RF threat at its location. */
class LockoutTileService : TileService() {

    /** Alive only while the Quick Settings panel shows the tile. */
    private var listening: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        // Follow the HUD while the panel is open, so the tile does not keep offering a threat
        // that has already gone (or stay inactive when one appears).
        listening = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
            scope.launch {
                SentinelServiceController.hudState
                    .map { tileTarget(it) }
                    .distinctUntilChanged()
                    .collect { render(it) }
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
        val message = when (SentinelServiceController.lockoutTopThreat()) {
            LockoutResult.SAVED -> "Top threat locked out here"
            LockoutResult.PENDING_GPS -> "Lockout will be saved at the next GPS fix"
            LockoutResult.REMOVED -> "Lockout removed"
            null -> "No RF threat to lock out"
        }
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        render(tileTarget(SentinelServiceController.hudState.value))
    }

    /** Name of the threat a tap would lock out, or null when a tap would do nothing. */
    private fun tileTarget(state: SentinelHudState): String? {
        val top = state.topThreat ?: return null
        // Same rule as the tap itself: crowd, map, R8 and aircraft alerts cannot be locked out here.
        return if (state.isScanning && ScanNotificationText.canLockOut(top)) top.displayName else null
    }

    private fun render(target: String?) {
        val tile = qsTile ?: return
        tile.state = if (target != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Lock out threat"
        tile.subtitle = target
        tile.updateTile()
    }
}
