package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.VoiceVerbosity

/** How callouts are worded: [DEFAULT] is exactly the original wording. */
data class VoiceStyle(val verbosity: VoiceVerbosity = VoiceVerbosity.FULL, val metric: Boolean = false) {
    companion object {
        val DEFAULT = VoiceStyle()

        /** Android Auto mode: the phone is out of sight, so the full wording is always used. */
        fun of(settings: SentinelSettings, projecting: Boolean = false): VoiceStyle = VoiceStyle(
            verbosity = if (projecting && settings.androidAutoModeEnabled) VoiceVerbosity.FULL else settings.voiceVerbosity,
            metric = settings.spokenMetric
        )
    }
}

/** The sentence Setup > Voice > PREVIEW says, built by the real callout code. */
object VoicePreview {
    /** An alert this edition can really give. */
    val LABEL = if (com.sentinelr8.Edition.TRACKS_CARRIED_DEVICES) "Axon body camera" else "Patrol car router"

    fun phrase(style: VoiceStyle): String = SentinelAudioEngine.buildSpokenCallout(
        com.sentinelr8.domain.model.DetectedThreat(
            id = "preview",
            macOrId = "preview",
            displayName = LABEL,
            vendor = "",
            category = com.sentinelr8.domain.model.ThreatCategory.MOBILE_PATROL_BLE,
            confidence = com.sentinelr8.domain.model.ConfidenceLevel.HIGH,
            source = com.sentinelr8.domain.model.SignalSource.BLE,
            rawRssi = -62,
            smoothedRssi = -62.0,
            signalBars = 5,
            trend = com.sentinelr8.domain.model.ApproachTrend.APPROACHING,
            firstSeenMs = 0L,
            lastSeenMs = 0L,
            spokenLabel = LABEL,
            direction = com.sentinelr8.domain.model.DirectionEstimate(
                relative = com.sentinelr8.domain.model.RelativeDirection.AHEAD,
                source = com.sentinelr8.domain.model.DirectionSource.KINEMATIC_RF,
                confidence = 0.9f
            ),
            distanceEstimate = com.sentinelr8.domain.model.DistanceEstimate(
                meters = 137.0, minMeters = 100.0, maxMeters = 180.0, isExact = false,
                source = com.sentinelr8.domain.model.DirectionSource.KINEMATIC_RF
            )
        ),
        style
    )
}
