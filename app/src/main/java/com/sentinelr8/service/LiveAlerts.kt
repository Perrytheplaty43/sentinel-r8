package com.sentinelr8.service

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.audio.AlertPolicy
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Android 16+ Live Update chip (optional): while an alert is live, the scan notification is promoted
 * and the status bar shows a short chip next to the clock. Pure Kotlin, unit tested.
 */
object LiveUpdateChip {

    /** Only alerts worth glancing at: not locked out, muted or HUD-only (those are quiet on purpose). */
    fun chipFor(top: DetectedThreat?, settings: SentinelSettings): String? {
        if (!settings.liveUpdateChipEnabled || top == null) return null
        if (top.isLockedOut || top.isMuted || top.hudOnly || AlertPolicy.isRouteSuppressed(top)) return null
        return text(top)
    }

    /**
     * About seven characters fit in the chip: the distance when it is a real figure ("0.4 mi",
     * "450 ft"), otherwise what it is ("PATROL", "AIR"). The status-bar icon says it is Sentinel.
     */
    fun text(top: DetectedThreat): String {
        // An R8 alert has no distance; its band and frequency are what the driver acts on.
        if (top.category == ThreatCategory.RADAR_BAND) {
            val ghz = top.r8FrequencyGhz
            return when {
                ghz != null && ghz.isFinite() && ghz > 0 -> {
                    val band = when {
                        ghz < 12.0 -> "X"
                        ghz < 25.0 -> "K"
                        else -> "Ka"
                    }
                    String.format(Locale.US, "%s %.2f", band, ghz)
                }
                top.displayName.contains("laser", ignoreCase = true) -> "LASER"
                else -> "RADAR"
            }
        }
        val estimate = top.distanceEstimate
        if (estimate != null && (estimate.isExact || !estimate.coarse) && estimate.meters.isFinite() && estimate.meters >= 0) {
            return shortDistance(estimate.meters)
        }
        return when (top.category) {
            ThreatCategory.MOBILE_PATROL_BLE, ThreatCategory.MOBILE_PATROL_ROUTER -> "PATROL"
            ThreatCategory.FIXED_ALPR -> "ALPR"
            ThreatCategory.CROWD_POLICE -> "POLICE"
            ThreatCategory.RADAR_BAND -> "RADAR"
            ThreatCategory.POLICE_AIRCRAFT -> "AIR"
            ThreatCategory.CUSTOM -> "ALERT"
        }
    }

    /** Feet in 50 ft steps under 0.1 mi, then miles with one decimal (whole miles from 10). */
    fun shortDistance(meters: Double): String {
        val feet = meters * 3.28084
        val miles = meters / 1609.344
        return when {
            miles < 0.1 -> "${((feet / 50.0).roundToInt() * 50).coerceAtLeast(50)} ft"
            miles < 10.0 -> String.format(Locale.US, "%.1f mi", miles)
            else -> "${miles.roundToInt()} mi"
        }
    }
}

/**
 * Watch buzz (optional): a separate, vibrating notification for strong patrol alerts, which Wear OS
 * mirrors to the watch. Once per encounter (re-armed after [REBUZZ_MS]), at most one every
 * [MIN_SPACING_MS], and only for what the phone would also voice.
 */
class WatchBuzzPolicy {
    private val lastBuzzById = HashMap<String, Long>()
    private var lastBuzzMs = Long.MIN_VALUE / 2

    @Synchronized
    fun shouldBuzz(threat: DetectedThreat?, settings: SentinelSettings, nowMs: Long): Boolean {
        if (!settings.watchBuzzEnabled || threat == null) return false
        if (settings.masterMuted) return false
        if (!qualifies(threat)) return false
        if (nowMs - lastBuzzMs < MIN_SPACING_MS) return false
        val last = lastBuzzById[threat.id]
        if (last != null && nowMs - last < REBUZZ_MS) return false
        lastBuzzById[threat.id] = nowMs
        lastBuzzMs = nowMs
        lastBuzzById.entries.removeAll { nowMs - it.value > REBUZZ_MS }
        return true
    }

    @Synchronized
    fun reset() {
        lastBuzzById.clear()
        lastBuzzMs = Long.MIN_VALUE / 2
    }

    companion object {
        const val MIN_SPACING_MS = 20_000L
        const val REBUZZ_MS = 10 * 60_000L

        /** High-confidence police near the car; never what the phone keeps quiet, never the R8's own alerts. */
        fun qualifies(threat: DetectedThreat): Boolean =
            threat.confidence == ConfidenceLevel.HIGH &&
                !threat.isLockedOut && !threat.isMuted && !threat.hudOnly &&
                !AlertPolicy.isRouteSuppressed(threat) &&
                threat.source != SignalSource.UNIDEN_R8 &&
                threat.category != ThreatCategory.FIXED_ALPR &&
                !(threat.category == ThreatCategory.CROWD_POLICE && threat.trend == ApproachTrend.RECEDING)
    }
}
