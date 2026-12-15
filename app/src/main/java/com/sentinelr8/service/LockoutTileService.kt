package com.sentinelr8.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/** Quick Settings tile: one tap locks out the current top RF threat at its location. */
class LockoutTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val state = SentinelServiceController.hudState.value
        val top = state.topThreat
        tile.state = if (state.isScanning && top != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Lock out threat"
        tile.updateTile()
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
        onStartListening()
    }
}
