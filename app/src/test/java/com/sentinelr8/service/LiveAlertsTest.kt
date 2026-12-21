package com.sentinelr8.service

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveAlertsTest {

    private fun threat(
        id: String = "t1",
        category: ThreatCategory = ThreatCategory.MOBILE_PATROL_BLE,
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
        source: SignalSource = SignalSource.BLE,
        meters: Double? = null,
        exact: Boolean = false,
        coarse: Boolean = false
    ) = DetectedThreat(
        id = id,
        macOrId = "AA:BB:CC:DD:EE:FF",
        displayName = "Axon Body",
        vendor = "Axon",
        category = category,
        confidence = confidence,
        rawRssi = -60,
        smoothedRssi = -60.0,
        signalBars = 6,
        trend = ApproachTrend.APPROACHING,
        source = source,
        firstSeenMs = 0L,
        lastSeenMs = 0L,
        distanceEstimate = meters?.let { DistanceEstimate(it, it * 0.8, it * 1.2, exact, DirectionSource.KINEMATIC_RF, coarse) }
    )

    private val chipOn = SentinelSettings(liveUpdateChipEnabled = true)

    @Test
    fun chipIsOffByDefaultAndOnlyForLiveAlerts() {
        assertNull(LiveUpdateChip.chipFor(threat(), SentinelSettings()))
        assertNull(LiveUpdateChip.chipFor(null, chipOn))
        assertNull(LiveUpdateChip.chipFor(threat().copy(isLockedOut = true), chipOn))
        assertNull(LiveUpdateChip.chipFor(threat().copy(isMuted = true), chipOn))
        assertNull(LiveUpdateChip.chipFor(threat().copy(hudOnly = true), chipOn))
        assertEquals("PATROL", LiveUpdateChip.chipFor(threat(), chipOn))
    }

    @Test
    fun chipShowsARealDistanceOtherwiseWhatItIs() {
        assertEquals("0.4 mi", LiveUpdateChip.text(threat(meters = 650.0, exact = true)))
        assertEquals("450 ft", LiveUpdateChip.text(threat(meters = 137.0)))
        assertEquals("12 mi", LiveUpdateChip.text(threat(category = ThreatCategory.POLICE_AIRCRAFT, meters = 19_500.0)))
        // A coarse RSSI-only guess is not shown as a figure.
        assertEquals("PATROL", LiveUpdateChip.text(threat(meters = 60.0, coarse = true)))
        assertEquals("AIR", LiveUpdateChip.text(threat(category = ThreatCategory.POLICE_AIRCRAFT)))
        assertEquals("POLICE", LiveUpdateChip.text(threat(category = ThreatCategory.CROWD_POLICE)))
        assertEquals("50 ft", LiveUpdateChip.shortDistance(3.0))
        val r8 = threat(category = ThreatCategory.RADAR_BAND, source = SignalSource.UNIDEN_R8)
        assertEquals("Ka 34.71", LiveUpdateChip.text(r8.copy(r8FrequencyGhz = 34.712)))
        assertEquals("K 24.15", LiveUpdateChip.text(r8.copy(r8FrequencyGhz = 24.150)))
        assertEquals("X 10.53", LiveUpdateChip.text(r8.copy(r8FrequencyGhz = 10.525)))
        assertEquals("LASER", LiveUpdateChip.text(r8.copy(displayName = "R8 Laser")))
    }

    private val buzzOn = SentinelSettings(watchBuzzEnabled = true)

    @Test
    fun buzzIsOffByDefaultAndOncePerEncounter() {
        val p = WatchBuzzPolicy()
        assertFalse(p.shouldBuzz(threat(), SentinelSettings(), 0L))
        assertTrue(p.shouldBuzz(threat(), buzzOn, 0L))
        assertFalse("Same encounter", p.shouldBuzz(threat(), buzzOn, 60_000L))
        assertTrue("Re-armed later", p.shouldBuzz(threat(), buzzOn, WatchBuzzPolicy.REBUZZ_MS + 1L))
    }

    @Test
    fun buzzesAreSpacedAndOnlyForStrongPoliceAlerts() {
        val p = WatchBuzzPolicy()
        assertTrue(p.shouldBuzz(threat("a"), buzzOn, 0L))
        assertFalse("Too soon after another buzz", p.shouldBuzz(threat("b"), buzzOn, 5_000L))
        assertTrue(p.shouldBuzz(threat("b"), buzzOn, WatchBuzzPolicy.MIN_SPACING_MS))
        assertFalse(WatchBuzzPolicy.qualifies(threat(confidence = ConfidenceLevel.MEDIUM)))
        assertFalse(WatchBuzzPolicy.qualifies(threat(source = SignalSource.UNIDEN_R8, category = ThreatCategory.RADAR_BAND)))
        assertFalse(WatchBuzzPolicy.qualifies(threat(category = ThreatCategory.FIXED_ALPR)))
        assertFalse(WatchBuzzPolicy.qualifies(threat().copy(isLockedOut = true)))
        assertFalse("Master Mute", WatchBuzzPolicy().shouldBuzz(threat(), buzzOn.copy(masterMuted = true), 0L))
    }
}
