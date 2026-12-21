package com.sentinelr8.service

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickStatusTest {

    private val axon = DetectedThreat(
        id = "a", macOrId = "m", displayName = "Axon Body", vendor = "Axon",
        category = ThreatCategory.MOBILE_PATROL_BLE, confidence = ConfidenceLevel.HIGH, source = SignalSource.BLE,
        rawRssi = -60, smoothedRssi = -60.0, signalBars = 6, trend = ApproachTrend.APPROACHING,
        firstSeenMs = 0L, lastSeenMs = 0L,
        distanceEstimate = DistanceEstimate(137.0, 100.0, 180.0, true, DirectionSource.EXACT_GPS)
    )

    @Test
    fun offArmedAndAlert() {
        assertEquals(QuickStatus.View(QuickStatus.Level.OFF, "Off", "Tap START to scan", "START"), QuickStatus.of(SentinelHudState()))
        val armed = SentinelHudState(isScanning = true)
        assertEquals("Armed", QuickStatus.of(armed).headline)
        assertEquals("STOP", QuickStatus.of(armed).action)
        assertEquals("Armed · muted", QuickStatus.of(armed.copy(settings = SentinelSettings(masterMuted = true))).headline)
        val alert = QuickStatus.of(armed.copy(topThreat = axon))
        assertEquals(QuickStatus.Level.ALERT, alert.level)
        assertEquals("Axon Body · 450 ft", alert.detail)
        assertEquals("450 ft", QuickStatus.tileSubtitle(armed.copy(topThreat = axon)))
    }

    @Test
    fun silencedEntriesDoNotShowAsAlerts() {
        val state = SentinelHudState(isScanning = true, topThreat = axon.copy(isLockedOut = true))
        assertEquals(QuickStatus.Level.ARMED, QuickStatus.of(state).level)
        assertEquals("Scanning", QuickStatus.tileSubtitle(state))
        assertEquals(QuickStatus.Level.ARMED, QuickStatus.of(state.copy(topThreat = axon.copy(isMuted = true))).level)
    }
}
