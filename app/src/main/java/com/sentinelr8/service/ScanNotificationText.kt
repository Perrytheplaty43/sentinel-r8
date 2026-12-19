package com.sentinelr8.service

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource

/**
 * Text of the ongoing scan notification (pure Kotlin, unit tested).
 *
 * The notification is re-posted only when its text changes. The alert subtitle used to include the
 * raw RSSI, which moves on every packet, so during an alert it was rebuilt and re-posted about
 * once a second. It now carries only values that change when the situation does.
 */
object ScanNotificationText {

    fun alertTitle(top: DetectedThreat): String = "ALERT: ${top.displayName} (${top.confidence.name})"

    fun alertSubtitle(top: DetectedThreat): String =
        if (top.source == SignalSource.ADSB) {
            listOfNotNull(
                top.distanceEstimate?.formatDisplay(),
                top.altitudeFeet?.let { "${roundTo(it, ALTITUDE_STEP_FT)} ft" },
                if (top.isOrbiting) "ORBITING" else top.trend.name
            ).joinToString(" · ")
        } else {
            "Bars ${top.signalBars}/8 · ${top.trend.name}"
        }

    private fun roundTo(value: Int, step: Int): Int = Math.round(value.toDouble() / step).toInt() * step

    private const val ALTITUDE_STEP_FT = 100
}
