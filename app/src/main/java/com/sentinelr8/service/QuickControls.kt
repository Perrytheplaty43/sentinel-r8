package com.sentinelr8.service

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.engine.audio.AlertPolicy

/**
 * What the Start/Stop tile, the home-screen widget and the launcher shortcuts show. Pure Kotlin,
 * unit tested. The text changes only when the situation does (no RSSI, no seconds), so the widget
 * is redrawn only then.
 */
object QuickStatus {

    enum class Level { OFF, ARMED, ALERT }

    data class View(
        val level: Level,
        /** "Off", "Armed", "Armed · muted", "ALERT". */
        val headline: String,
        /** Second line: the alert ("Axon Body · 450 ft"), or what a tap does. */
        val detail: String,
        /** Label of the widget button and the tile's action. */
        val action: String
    )

    fun of(state: SentinelHudState): View {
        if (!state.isScanning) return View(Level.OFF, "Off", "Tap START to scan", "START")
        val alert = state.topThreat?.takeIf(::isLiveAlert)
        if (alert != null) {
            return View(Level.ALERT, "ALERT", "${alert.displayName} · ${LiveUpdateChip.text(alert)}", "STOP")
        }
        val headline = if (state.settings.masterMuted) "Armed · muted" else "Armed"
        return View(Level.ARMED, headline, "Scanning, all clear", "STOP")
    }

    /** Tile subtitle: short enough for a Quick Settings tile. */
    fun tileSubtitle(state: SentinelHudState): String {
        val view = of(state)
        return when (view.level) {
            Level.OFF -> "Off"
            Level.ARMED -> if (state.settings.masterMuted) "Scanning · muted" else "Scanning"
            Level.ALERT -> state.topThreat?.let { LiveUpdateChip.text(it) } ?: "Alert"
        }
    }

    /** What the driver would want to see: not locked out, muted, HUD-only or off-route. */
    fun isLiveAlert(threat: DetectedThreat): Boolean =
        !threat.isLockedOut && !threat.isMuted && !threat.hudOnly && !AlertPolicy.isRouteSuppressed(threat)
}
