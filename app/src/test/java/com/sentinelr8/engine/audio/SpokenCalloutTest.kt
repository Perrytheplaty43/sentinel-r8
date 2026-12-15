package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenCalloutTest {

    private fun threat(
        name: String,
        category: ThreatCategory = ThreatCategory.MOBILE_PATROL_ROUTER,
        spoken: String? = null,
        trend: ApproachTrend = ApproachTrend.STEADY,
        distance: Double? = null,
        bars: Int = 3
    ) = DetectedThreat(
        id = "x", macOrId = "x", displayName = name, vendor = "v", category = category,
        confidence = ConfidenceLevel.MEDIUM, source = SignalSource.WIFI, rawRssi = -80, smoothedRssi = -80.0,
        signalBars = bars, trend = trend, firstSeenMs = 0, lastSeenMs = 0, distanceMeters = distance,
        spokenLabel = spoken, subtype = if (category == ThreatCategory.CROWD_POLICE) "POLICE_VISIBLE" else null
    )

    @Test
    fun speechNeverSaysSlashOrReadsParentheses() {
        val text = SentinelAudioEngine.spokenName(threat("WatchGuard / Motorola Video (MDT)"))
        assertFalse(text, text.contains("/"))
        assertFalse(text, text.contains("MDT"))
        assertEquals("WatchGuard or Motorola Video", text)
        assertEquals("Patrol video", SentinelAudioEngine.spokenName(threat("WatchGuard / Motorola Video", spoken = "Patrol video")))
    }

    @Test
    fun wazeReportsBehindAreNotCalledAhead() {
        val behind = threat("Police", ThreatCategory.CROWD_POLICE, trend = ApproachTrend.RECEDING, distance = 1609.344)
        assertEquals("Police reported 1.0 miles away", SentinelAudioEngine.buildSpokenCallout(behind))
        val ahead = behind.copy(trend = ApproachTrend.APPROACHING)
        assertEquals("Police reported 1.0 miles ahead", SentinelAudioEngine.buildSpokenCallout(ahead))
    }

    @Test
    fun beepsSpeedUpAsSignalGrowsAndTonesHaveTheRightLength() {
        val intervals = (1..8).map { SentinelAudioEngine.geigerIntervalForBars(it) }
        assertTrue(intervals.zipWithNext().all { (a, b) -> b < a })
        val pcm = SentinelAudioEngine.synthesizeSequence(listOf(880.0 to 100, 0.0 to 50))
        assertEquals((44_100 * 100) / 1000 + (44_100 * 50) / 1000, pcm.size)
    }
}
