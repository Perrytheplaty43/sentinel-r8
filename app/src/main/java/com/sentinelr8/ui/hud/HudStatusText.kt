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

    /**
     * Police-aircraft (ADS-B) pill, one short line: AIR OK / AIR 429 / AIR OFF, matching the
     * R8 and SABRE pills. Needs-attention states are amber or red, never a silent "OK".
     */
    fun airPill(enabled: Boolean, status: String): PillState {
        if (!enabled) return PillState("AIR OFF", PillLevel.OFF)
        val s = status.trim().lowercase(Locale.US)
        return when {
            s.isEmpty() || s == "idle" -> PillState("AIR", PillLevel.OFF)
            s == "ads-b off" || s == "off" -> PillState("AIR OFF", PillLevel.OFF)
            s.startsWith("ads-b ok") -> PillState("AIR OK", PillLevel.OK)
            s.contains("429") -> PillState("AIR 429", PillLevel.PENDING)
            s.contains("key") -> PillState("AIR KEY", PillLevel.ERROR)
            s.contains("offline") -> PillState("AIR OFFLINE", PillLevel.ERROR)
            s.contains("no gps") -> PillState("AIR NO GPS", PillLevel.PENDING)
            s.contains("bad data") -> PillState("AIR ERR", PillLevel.ERROR)
            Regex("""ads-b \d{3}""").containsMatchIn(s) ->
                PillState("AIR " + s.substringAfter("ads-b ").take(3), PillLevel.ERROR)
            else -> PillState("AIR …", PillLevel.PENDING)
        }
    }

    /** "2,400 ft", or null when the feed gave no altitude. */
    fun altitudeLabel(feet: Int?): String? =
        feet?.let { String.format(Locale.US, "%,d ft", it) }

    /** "N123WP · C206": registration and type, either may be missing. */
    fun aircraftIdLabel(registration: String?, type: String?): String? =
        listOfNotNull(registration?.takeIf { it.isNotBlank() }, type?.takeIf { it.isNotBlank() })
            .joinToString(" · ")
            .takeIf { it.isNotEmpty() }

    /** "ON: I-405 N" for the road the Same-Road filter thinks the car is on. */
    fun roadLabel(road: String?): String? =
        road?.trim()?.takeIf { it.isNotEmpty() }?.let { "ON: $it" }

    /** "LAST HEARD 12s" for a stale RF track. */
    fun lastHeard(silentForMs: Long): String = "LAST HEARD ${(silentForMs / 1000L).coerceAtLeast(0L)}s"
}
