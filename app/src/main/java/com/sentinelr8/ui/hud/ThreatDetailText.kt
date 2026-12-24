package com.sentinelr8.ui.hud

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.engine.cameras.CameraMap
import com.sentinelr8.engine.intelligence.AlertInsights
import com.sentinelr8.engine.intelligence.EquipmentKind
import com.sentinelr8.engine.intelligence.PatrolCarPrivacy
import com.sentinelr8.service.LiveUpdateChip
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Rows of the alert detail sheet (label, value). Pure Kotlin, unit tested. */
object ThreatDetailText {

    fun rows(
        threat: DetectedThreat,
        state: SentinelHudState,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<Pair<String, String>> = buildList {
        val rf = threat.source == SignalSource.BLE || threat.source == SignalSource.WIFI
        add("Confidence" to threat.confidence.name)
        threat.matchEvidence?.takeIf { it.isNotBlank() }?.let { add("Why" to it) }
        threat.observedName?.takeIf { it.isNotBlank() }?.let { add("Heard as" to it) }
        if (rf) {
            add("Radio" to "${threat.source.name} ${PatrolCarPrivacy.screenId(threat.macOrId, threat.category)}" + if (threat.radioCount > 1) " (+${threat.radioCount - 1} more)" else "")
            if (!threat.rangeHidden) add("Signal" to "${threat.rawRssi} dBm now • peak ${threat.peakRssi} dBm")
        }
        threat.r8FrequencyGhz?.let { add("Frequency" to String.format(Locale.US, "%.3f GHz", it)) }
        add(
            "Movement" to when {
                threat.passed -> "Passed"
                threat.pacingForMs != null -> HudStatusText.pacingLabel(threat.pacingForMs).lowercase(Locale.US)
                    .replaceFirstChar { it.uppercase() } + " (travelling with you)"
                threat.isOrbiting -> "Circling"
                threat.trend == ApproachTrend.APPROACHING -> "Getting closer"
                threat.trend == ApproachTrend.RECEDING -> "Moving away"
                else -> "Holding steady"
            }
        )
        if (threat.rangeHidden) add("Distance" to "Shown above ${PatrolCarPrivacy.MIN_RANGE_MPH.toInt()} mph")
        else distanceText(threat)?.let { add("Distance" to it) }
        directionText(threat.direction.relative)?.let { add("Direction" to it) }
        threat.altitudeFeet?.let { add("Altitude" to String.format(Locale.US, "%,d ft", it)) }
        listOfNotNull(threat.registration, threat.aircraftType).takeIf { it.isNotEmpty() }?.let {
            add("Aircraft" to it.joinToString(" · "))
        }
        if (rf) {
            when (AlertInsights.kindOf(threat)) {
                EquipmentKind.VEHICLE -> add("Fitted to" to "A car")
                EquipmentKind.WORN -> add(
                    "Fitted to" to if (threat.id in state.onFootIds) "An officer (no car equipment heard: maybe on foot)" else "An officer"
                )
                EquipmentKind.UNKNOWN -> Unit
            }
            val clock = SimpleDateFormat("h:mm a", Locale.US).apply { this.timeZone = timeZone }
            add("First heard" to "${clock.format(Date(threat.firstSeenMs))} (${ago(nowMs - threat.firstSeenMs)})")
            if (state.settings.seenBeforeEnabled) {
                add("Seen before" to (state.seenBefore[threat.id]?.let { AlertInsights.seenBadge(it, timeZone).lowercase(Locale.US).replaceFirstChar { c -> c.uppercase() } } ?: "Not in the log"))
            }
        }
        if (threat.isLockedOut) add("Status" to "Locked out here")
        else if (threat.isMuted) add("Status" to "Muted")
        else if (threat.hudOnly) add("Status" to "Shown, not voiced")
        // Sound switched off for this type (planes by default), or a camera from the public map.
        else if (state.settings.isSoundOff(threat.category) ||
            (CameraMap.isMapCamera(threat) && !state.settings.cameraMapSoundEnabled)
        ) add("Status" to "Shown, not voiced")
    }

    /** "450 ft" when exact or calibrated, "150 ft – 0.2 mi" when only a range is honest. */
    fun distanceText(threat: DetectedThreat): String? {
        val e = threat.distanceEstimate ?: return null
        if (!e.meters.isFinite()) return null
        if (e.isExact || (!e.coarse && e.maxMeters - e.minMeters < e.meters * 0.5)) return "~" + LiveUpdateChip.shortDistance(e.meters)
        if (!e.minMeters.isFinite() || !e.maxMeters.isFinite()) return null
        return LiveUpdateChip.shortDistance(e.minMeters) + " – " + LiveUpdateChip.shortDistance(e.maxMeters)
    }

    private fun directionText(relative: RelativeDirection): String? = when (relative) {
        RelativeDirection.AHEAD -> "Ahead"
        RelativeDirection.AHEAD_LEFT -> "Ahead, left"
        RelativeDirection.AHEAD_RIGHT -> "Ahead, right"
        RelativeDirection.BESIDE -> "Beside you"
        RelativeDirection.BEHIND -> "Behind"
        RelativeDirection.PACING -> "Moving with you"
        RelativeDirection.UNKNOWN -> null
    }

    fun ago(ms: Long): String {
        val s = (ms / 1000L).coerceAtLeast(0L)
        return when {
            s < 60 -> "${s}s ago"
            s < 3600 -> "${s / 60} min ago"
            else -> "${s / 3600} h ${s % 3600 / 60} min ago"
        }
    }
}
