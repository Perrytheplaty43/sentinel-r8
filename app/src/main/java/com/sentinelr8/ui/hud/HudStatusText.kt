package com.sentinelr8.ui.hud

import java.util.Locale

/** Health level for HUD status pills. */
enum class PillLevel { OFF, OK, PENDING, ERROR }

data class PillState(val label: String, val level: PillLevel)

/** Pure HUD status text (unit tested; no Compose). */
object HudStatusText {

    /**
     * Uniden R8 pill. The bridge is off by default (Setup > Uniden R8), so "R8 OFF" is the normal
     * state for a car without the detector; it is shown dim, never as an error.
     */
    fun r8Pill(enabled: Boolean, status: String): PillState {
        if (!enabled || status.equals("Off", ignoreCase = true) || status.equals("Idle", ignoreCase = true)) {
            return PillState("R8 OFF", PillLevel.OFF)
        }
        val s = status.lowercase(Locale.US)
        return when {
            s.startsWith("connected") || s.contains("live") -> PillState("R8 LINKED", PillLevel.OK)
            s.startsWith("connecting") || s.startsWith("discovering") || s.startsWith("negotiating") ->
                PillState("R8 SEARCHING", PillLevel.PENDING)
            s.startsWith("pair your") -> PillState("R8 NOT PAIRED", PillLevel.ERROR)
            s.contains("permission") -> PillState("R8 NO PERMISSION", PillLevel.ERROR)
            s.contains("bluetooth off") -> PillState("R8 BT OFF", PillLevel.ERROR)
            s.contains("error") || s.contains("failed") -> PillState("R8 ERROR", PillLevel.ERROR)
            else -> PillState("R8 SEARCHING", PillLevel.PENDING)
        }
    }

    /** Waze quick toggle: the chip must not look healthy while every poll fails. */
    fun wazeChip(enabled: Boolean, blocked: Boolean, error: Boolean): PillState = when {
        !enabled -> PillState("WAZE", PillLevel.OFF)
        blocked -> PillState("WAZE 403", PillLevel.ERROR)
        error -> PillState("WAZE !", PillLevel.PENDING)
        else -> PillState("WAZE", PillLevel.OK)
    }

    /** "LAST HEARD 12s" for a stale RF track. */
    fun lastHeard(silentForMs: Long): String = "LAST HEARD ${(silentForMs / 1000L).coerceAtLeast(0L)}s"
}
