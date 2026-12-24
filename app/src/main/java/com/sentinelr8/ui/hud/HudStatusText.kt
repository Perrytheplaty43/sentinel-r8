package com.sentinelr8.ui.hud

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.crowd.CrowdAlertProjector
import java.util.Locale
import kotlin.math.roundToInt

/** Health level for HUD status pills. */
enum class PillLevel { OFF, OK, PENDING, ERROR }

data class PillState(val label: String, val level: PillLevel)

/** Pure HUD status text (unit tested; no Compose). */
object HudStatusText {

    /**
     * Uniden R8 pill. The bridge is off by default (Setup > Uniden R8), so "R8 OFF" is the normal
     * state for a car without the detector; it is shown dim, never as an error.
     */
    /** "R8 LINKED • 12.4V" while linked and a voltage is known (experimental R8 voltage). */
    fun withVoltage(state: PillState, volts: Double?): PillState =
        if (volts == null || state.level != PillLevel.OK) state
        else state.copy(label = state.label + " • " + String.format(Locale.US, "%.1fV", volts))

    fun r8Pill(enabled: Boolean, status: String): PillState {
        if (!enabled || status.equals("Off", ignoreCase = true) || status.equals("Idle", ignoreCase = true)) {
            return PillState("R8 OFF", PillLevel.OFF)
        }
        val s = status.trim().lowercase(Locale.US)
        return when {
            // Checked first: "Connecting <device name>..." carries the Bluetooth name, which must
            // not be able to turn the pill green (a name containing "live") or red.
            s.startsWith("connecting") || s.startsWith("reconnecting") ||
                s.startsWith("discovering") || s.startsWith("negotiating") ->
                PillState("R8 SEARCHING", PillLevel.PENDING)
            s.startsWith("connected") || s.startsWith("live") -> PillState("R8 LINKED", PillLevel.OK)
            s.startsWith("pair your") -> PillState("R8 NOT PAIRED", PillLevel.ERROR)
            s.contains("permission") -> PillState("R8 NO PERMISSION", PillLevel.ERROR)
            s.contains("bluetooth off") -> PillState("R8 BT OFF", PillLevel.ERROR)
            // "R8 service not found - retrying": the device answers but not as an R8 (wrong device
            // or firmware). It keeps retrying, but SEARCHING would hide that it can never link.
            s.contains("error") || s.contains("failed") || s.contains("not found") ->
                PillState("R8 ERROR", PillLevel.ERROR)
            else -> PillState("R8 SEARCHING", PillLevel.PENDING)
        }
    }

    /** Crowd / SABRE quick toggle: the chip must not look healthy unless the plugin is answering. */
    fun crowdChip(
        enabled: Boolean,
        state: CrowdLinkState,
        label: String = Edition.CROWD_LABEL,
        pluginExpected: Boolean = Edition.EXPECTS_CROWD_PLUGIN
    ): PillState = when {
        !enabled -> PillState("$label OFF", PillLevel.OFF)
        // Enabled but the scanner is idle: grey, without claiming crowd alerts are off.
        state == CrowdLinkState.OFF -> PillState(label, PillLevel.OFF)
        state == CrowdLinkState.OK -> PillState("$label OK", PillLevel.OK)
        state == CrowdLinkState.NO_PLUGIN -> if (pluginExpected) PillState("NO $label", PillLevel.ERROR) else PillState("NO PLUG-IN", PillLevel.OFF)
        state == CrowdLinkState.AWAITING_APPROVAL -> PillState("$label ?", PillLevel.PENDING)
        state == CrowdLinkState.ERROR -> PillState("$label !", PillLevel.PENDING)
        else -> PillState("$label …", PillLevel.PENDING)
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
            s.contains("paused") -> PillState("AIR PAUSED", PillLevel.PENDING)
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
    /** "PACING 1:35": how long a unit has been travelling with us. */
    fun pacingLabel(pacingForMs: Long): String {
        val s = (pacingForMs / 1000L).coerceAtLeast(0L)
        return "PACING ${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    fun lastHeard(silentForMs: Long): String = "LAST HEARD ${(silentForMs / 1000L).coerceAtLeast(0L)}s"

    /**
     * Packet / scan counter for the narrow heartbeat pills: at most 4 characters ("987", "1.2k",
     * "45k", "1.4M"). The BLE packet count is cumulative and passes a million on a long drive.
     * Truncated, never rounded up ("9.9k", not "10.0k"), and locale-free digits.
     */
    fun compactCount(count: Long): String {
        val c = count.coerceAtLeast(0L)
        return when {
            c < 1_000L -> c.toString()
            c < 10_000L -> "${c / 1_000L}.${(c % 1_000L) / 100L}k"
            c < 1_000_000L -> "${c / 1_000L}k"
            c < 10_000_000L -> "${c / 1_000_000L}.${(c % 1_000_000L) / 100_000L}M"
            else -> "${c / 1_000_000L}M"
        }
    }

    /** Speed readout; a non-finite value (bad provider data) shows a dash instead of crashing the HUD. */
    fun speedLabel(mph: Float): String =
        if (mph.isFinite()) mph.roundToInt().coerceAtLeast(0).toString() else "—"

    /** 8-point compass label for a heading in degrees (any range); a dash when not finite. */
    fun cardinal(degrees: Float): String {
        if (!degrees.isFinite()) return "—"
        val normalized = ((degrees % 360f) + 360f) % 360f
        return CARDINALS[(normalized / 45f).roundToInt() % 8]
    }

    /**
     * Distance for a crowd / map entry that carries meters but no [DistanceEstimate]: the same
     * "420 ft" / "1.2 mi" format as every other exact distance on the HUD.
     */
    fun exactDistanceLabel(meters: Double?): String? =
        meters?.takeIf { it.isFinite() && it >= 0.0 }?.let {
            DistanceEstimate(it, it, it, isExact = true, source = DirectionSource.EXACT_GPS).formatDisplay()
        }

    /**
     * Unique LazyColumn keys for the feed. Ids are unique per source in normal operation, but one
     * learned site can be projected twice (two clusters of the same MAC, both within range) with
     * the same id, and a duplicate key crashes LazyColumn. Repeats get a "#n" suffix instead of
     * being dropped, so both entries stay listed.
     */
    fun uniqueKeys(ids: List<String>): List<String> {
        val used = HashSet<String>(ids.size * 2)
        return ids.map { id ->
            var key = id
            var n = 1
            while (!used.add(key)) key = "$id#${n++}"
            key
        }
    }

    /**
     * Driver-facing label for a crowd report's SABRE subtype ("Police Hiding"). Never the raw
     * enum. Accepts both "POLICE_HIDING" and the already-readable "Police Hiding" (test alerts).
     */
    fun crowdLabel(subtype: String?): String =
        CrowdAlertProjector.formatSubtypeLabel(subtype?.trim()?.replace(' ', '_'))

    /** Short subtype tag for the crowd card subtitle: HIDING / VISIBLE / SPEED CAM / POLICE. */
    fun crowdShortLabel(subtype: String?): String = when (crowdLabel(subtype)) {
        "Police Hiding" -> "HIDING"
        "Police Visible" -> "VISIBLE"
        "Mobile Speed Camera" -> "SPEED CAM"
        else -> "POLICE"
    }

    /** Age of a crowd report: "just now", "4 min ago", "2 h ago". */
    fun reportAge(ageMs: Long): String {
        val min = ageMs.coerceAtLeast(0L) / 60_000L
        return when {
            min < 1L -> "just now"
            min < 60L -> "$min min ago"
            else -> "${min / 60L} h ago"
        }
    }

    /**
     * Crowd card title: the street first, so truncation keeps the part that says where it is.
     * Without a street (vendor "Crowd report" or blank) the report type is the title.
     */
    fun crowdTitle(t: DetectedThreat): String {
        val street = t.vendor.trim()
        return if (street.isEmpty() || street.equals(CROWD_NO_STREET, ignoreCase = true)) crowdLabel(t.subtype)
        else street
    }

    /** Crowd card subtitle: "HIDING • 4 min ago • ON ROUTE" (OFF ROUTE, or PARKED – SILENT). */
    fun crowdSubtitle(t: DetectedThreat, nowMs: Long): String {
        val route = when {
            t.hudOnly -> "PARKED – SILENT"
            t.routeRelevance == RouteRelevance.OFF_ROUTE_MUTED -> "OFF ROUTE"
            else -> "ON ROUTE"
        }
        return "${crowdShortLabel(t.subtype)} • ${reportAge(nowMs - t.firstSeenMs)} • $route"
    }

    /** A driver mute (not the Same-Road filter's) is on one of [threats]: the unmute hint applies. */
    fun hasUserMuted(threats: List<DetectedThreat>): Boolean =
        threats.any { it.isMuted && it.routeRelevance != RouteRelevance.OFF_ROUTE_MUTED }

    /**
     * The hint beside the feed header while a driver mute is on. A police aircraft is muted for as
     * long as it stays around, everything else for five minutes.
     */
    fun muteHint(threats: List<DetectedThreat>): String {
        val muted = threats.filter { it.isMuted && it.routeRelevance != RouteRelevance.OFF_ROUTE_MUTED }
        val aircraft = muted.count { it.category == ThreatCategory.POLICE_AIRCRAFT }
        return when {
            muted.isNotEmpty() && aircraft == muted.size -> "MUTED UNTIL IT LEAVES • TAP AGAIN TO UNMUTE"
            aircraft == 0 -> "MUTED 5 MIN • TAP AGAIN TO UNMUTE"
            else -> "MUTED • TAP AGAIN TO UNMUTE"
        }
    }

    /** Listed but silent: muted, locked out, off route, or shown without a callout. */
    fun isQuiet(t: DetectedThreat): Boolean =
        t.isMuted || t.isLockedOut || t.hudOnly || t.routeRelevance == RouteRelevance.OFF_ROUTE_MUTED

    /** Feed header: "ACTIVE SIGNALS (2)", or "ACTIVE SIGNALS (1) • 3 QUIET" when some are silent. */
    fun feedHeader(threats: List<DetectedThreat>): String {
        val quiet = threats.count { isQuiet(it) }
        val active = threats.size - quiet
        return if (quiet == 0) "ACTIVE SIGNALS ($active)" else "ACTIVE SIGNALS ($active) • $quiet QUIET"
    }

    /** Idle ARMED banner subtitle from the sources that are actually on: "BLE + Wi-Fi + Crowd + Air". */
    fun armedSourcesLabel(crowd: Boolean, r8: Boolean, air: Boolean, ble: Boolean = true, wifi: Boolean = true): String =
        buildList {
            if (ble) add("BLE")
            if (wifi) add("Wi-Fi")
            if (r8) add("R8")
            if (crowd) add("Crowd")
            if (air) add("Air")
        }.joinToString(" + ").ifEmpty { "No source" }

    private const val CROWD_NO_STREET = "Crowd report"
    private val CARDINALS = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
}
