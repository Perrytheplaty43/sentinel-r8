package com.sentinelr8.ui.hud

import com.sentinelr8.domain.model.CrowdLinkState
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

    /** Crowd / SABRE quick toggle: the chip must not look healthy unless the plugin is answering. */
    fun crowdChip(enabled: Boolean, state: CrowdLinkState): PillState = when {
        !enabled -> PillState("SABRE OFF", PillLevel.OFF)
        // Enabled but the scanner is idle: grey, without claiming crowd alerts are off.
        state == CrowdLinkState.OFF -> PillState("SABRE", PillLevel.OFF)
        state == CrowdLinkState.OK -> PillState("SABRE OK", PillLevel.OK)
        state == CrowdLinkState.NO_PLUGIN -> PillState("NO SABRE", PillLevel.ERROR)
        state == CrowdLinkState.AWAITING_APPROVAL -> PillState("SABRE ?", PillLevel.PENDING)
        state == CrowdLinkState.ERROR -> PillState("SABRE !", PillLevel.PENDING)
        else -> PillState("SABRE …", PillLevel.PENDING)
    }

    /** "LAST HEARD 12s" for a stale RF track. */
    fun lastHeard(silentForMs: Long): String = "LAST HEARD ${(silentForMs / 1000L).coerceAtLeast(0L)}s"
}
