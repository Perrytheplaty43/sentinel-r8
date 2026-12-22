package com.sentinelr8.ui.overlay

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.OverlayMode
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.intelligence.AreaActivityMonitor
import com.sentinelr8.engine.r8.R8MuteCodes
import java.util.Locale
import kotlin.math.roundToInt

/** Everything the floating mini-HUD draws, already formatted. Plain data so it diffs cheaply. */
data class OverlayDisplayModel(
    val arrowGlyph: String,
    /** "RF", "GPS", "R8" or "AIR". */
    val sourceTag: String,
    /** Border / arrow / badge color, packed ARGB. */
    val accentArgb: Int,
    /** Category badge, e.g. "PATROL BLE"; "ARMED" when there is no alert. */
    val badge: String,
    val title: String,
    /** Distance plus altitude / speed / sub-label, e.g. "1.2 mi · 2,400 ft · 95 kt". */
    val secondary: String,
    /** 0..8 lit segments. */
    val signalBars: Int,
    /** Mute button shows its "muted" state. */
    val isMuted: Boolean,
    /** True when a threat is shown (mute targets it), false for the armed / all-clear card. */
    val isAlert: Boolean,
    /** Id passed to the per-threat mute, null for the all-clear card. */
    val threatId: String?
)

/**
 * Pure logic for the floating mini-HUD: when it pops out, where it may sit and what it says.
 * No Android types, so it is fully covered by JVM unit tests.
 */
object FloatingOverlayPolicy {

    val ALL_CLEAR_TITLE = if (Edition.GUIDES_NEW_USERS) "LISTENING" else "ARMED — ALL CLEAR"

    // Mirrors SentinelColors (Compose) as raw ARGB so this file stays Android-free.
    const val ARGB_PATROL_CRIMSON = 0xFFFF2A3B.toInt()
    const val ARGB_ROUTER_AMBER = 0xFFFFB020.toInt()
    const val ARGB_FIXED_ALPR_CYAN = 0xFF00E5FF.toInt()
    const val ARGB_CROWD_BLUE = 0xFF3B82F6.toInt()
    const val ARGB_RADAR_MAGENTA = 0xFFFF3DF0.toInt()
    const val ARGB_AVIATION_VIOLET = 0xFFB794F6.toInt()
    const val ARGB_CUSTOM_PURPLE = 0xFFA855F7.toInt()
    const val ARGB_ARMED_GREEN = 0xFF22C55E.toInt()

    fun shouldShowOverlay(
        mode: OverlayMode,
        hasPermission: Boolean,
        isScanning: Boolean,
        appInForeground: Boolean,
        topThreat: DetectedThreat?,
        areaActivity: Boolean = false
    ): Boolean {
        if (!hasPermission || !isScanning || appInForeground || mode == OverlayMode.OFF) return false
        return when (mode) {
            OverlayMode.ALWAYS_WHILE_SCANNING -> true
            OverlayMode.ALERTS_ONLY -> areaActivity || topThreat != null &&
                !topThreat.isMuted &&
                !topThreat.isLockedOut &&
                topThreat.routeRelevance != RouteRelevance.OFF_ROUTE_MUTED
            OverlayMode.OFF -> false
        }
    }

    /** Keeps the whole view on screen; a view larger than the screen pins to the top-left. */
    fun clampOverlayPosition(x: Int, y: Int, viewW: Int, viewH: Int, screenW: Int, screenH: Int): Pair<Int, Int> {
        val maxX = (screenW - viewW).coerceAtLeast(0)
        val maxY = (screenH - viewH).coerceAtLeast(0)
        return x.coerceIn(0, maxX) to y.coerceIn(0, maxY)
    }

    fun formatOverlayContent(hudState: SentinelHudState): OverlayDisplayModel {
        val threat = hudState.topThreat
        val masterMuted = hudState.settings.masterMuted
        if (threat == null) {
            return OverlayDisplayModel(
                arrowGlyph = "•",
                sourceTag = "RF",
                accentArgb = if (hudState.areaActivity) ARGB_PATROL_CRIMSON else ARGB_ARMED_GREEN,
                badge = if (hudState.areaActivity) "AREA" else "ARMED",
                title = if (hudState.areaActivity) AreaActivityMonitor.PHRASE.uppercase(Locale.US) else ALL_CLEAR_TITLE,
                secondary = "SCANNING · ${hudState.speedMph.roundToInt()} mph",
                signalBars = 0,
                isMuted = masterMuted,
                isAlert = false,
                threatId = null
            )
        }
        return OverlayDisplayModel(
            arrowGlyph = arrowGlyph(threat.direction.relative),
            sourceTag = sourceTag(threat),
            accentArgb = categoryArgb(threat.category),
            badge = categoryBadge(threat.category),
            title = threat.displayName,
            secondary = secondaryLine(threat),
            signalBars = threat.signalBars.coerceIn(0, 8),
            // Also MUTED when the R8 itself muted this alert (its button, auto-mute or Quiet Ride).
            isMuted = threat.isMuted || masterMuted ||
                (threat.source == SignalSource.UNIDEN_R8 && R8MuteCodes.isHardwareMuted(threat.r8MuteCode)),
            isAlert = true,
            // The key Sentinel's mute uses: the radio id, or band plus frequency for an R8 alert.
            threatId = com.sentinelr8.engine.intelligence.ThreatFusionEngine.muteKey(threat)
        )
    }

    fun arrowGlyph(rel: RelativeDirection): String = when (rel) {
        RelativeDirection.AHEAD -> "▲"
        RelativeDirection.AHEAD_LEFT -> "↖"
        RelativeDirection.AHEAD_RIGHT -> "↗"
        RelativeDirection.BESIDE -> "◀▶"
        RelativeDirection.BEHIND -> "▼"
        RelativeDirection.PACING -> "↕"
        RelativeDirection.UNKNOWN -> "•"
    }

    fun sourceTag(threat: DetectedThreat): String {
        if (threat.source == SignalSource.ADSB) return "AIR"
        return when (threat.direction.source) {
            DirectionSource.EXACT_GPS -> "GPS"
            DirectionSource.UNIDEN_R8 -> "R8"
            DirectionSource.KINEMATIC_RF, DirectionSource.DUAL_NODE_ARRAY -> "RF"
            DirectionSource.NONE -> when (threat.source) {
                SignalSource.CROWD, SignalSource.LOCAL_MAP -> "GPS"
                SignalSource.UNIDEN_R8 -> "R8"
                SignalSource.ADSB -> "AIR"
                SignalSource.BLE, SignalSource.WIFI -> "RF"
            }
        }
    }

    fun categoryArgb(category: ThreatCategory): Int = when (category) {
        ThreatCategory.MOBILE_PATROL_BLE -> ARGB_PATROL_CRIMSON
        ThreatCategory.MOBILE_PATROL_ROUTER -> ARGB_ROUTER_AMBER
        ThreatCategory.FIXED_ALPR -> ARGB_FIXED_ALPR_CYAN
        ThreatCategory.CROWD_POLICE -> ARGB_CROWD_BLUE
        ThreatCategory.RADAR_BAND -> ARGB_RADAR_MAGENTA
        ThreatCategory.POLICE_AIRCRAFT -> ARGB_AVIATION_VIOLET
        ThreatCategory.CUSTOM -> ARGB_CUSTOM_PURPLE
    }

    fun categoryBadge(category: ThreatCategory): String = when (category) {
        ThreatCategory.MOBILE_PATROL_BLE -> "PATROL BLE"
        ThreatCategory.MOBILE_PATROL_ROUTER -> "PATROL ROUTER"
        ThreatCategory.FIXED_ALPR -> "FIXED ALPR"
        ThreatCategory.CROWD_POLICE -> "CROWD POLICE"
        ThreatCategory.RADAR_BAND -> "R8 RADAR"
        ThreatCategory.POLICE_AIRCRAFT -> "POLICE AIR"
        ThreatCategory.CUSTOM -> "CUSTOM RF"
    }

    private fun secondaryLine(threat: DetectedThreat): String {
        val parts = mutableListOf<String>()
        val distance = threat.distanceEstimate?.formatDisplay()
            ?: threat.distanceMeters?.let {
                DistanceEstimate(it, it, it, isExact = true, source = DirectionSource.NONE).formatDisplay()
            }
        distance?.let(parts::add)
        when (threat.source) {
            SignalSource.ADSB -> {
                threat.altitudeFeet?.let { parts += String.format(Locale.US, "%,d ft", it) }
                threat.groundSpeedKnots?.let { parts += "$it kt" }
                if (threat.isOrbiting) parts += "ORBITING"
            }
            SignalSource.CROWD, SignalSource.LOCAL_MAP ->
                threat.subtype?.takeIf { it.isNotBlank() }?.let(parts::add)
            else -> {
                threat.subtype?.takeIf { it.isNotBlank() }?.let(parts::add)
                    ?: threat.vendor.takeIf { it.isNotBlank() }?.let(parts::add)
            }
        }
        return parts.joinToString(" · ").ifEmpty { "—" }
    }
}
