package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.RelativeDirection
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
        bars: Int = 3,
        subtype: String? = if (category == ThreatCategory.CROWD_POLICE) "POLICE_VISIBLE" else null,
        direction: DirectionEstimate = DirectionEstimate.NONE,
        distanceEstimate: DistanceEstimate? = null
    ) = DetectedThreat(
        id = "x", macOrId = "x", displayName = name, vendor = "v", category = category,
        confidence = ConfidenceLevel.MEDIUM, source = SignalSource.WIFI, rawRssi = -80, smoothedRssi = -80.0,
        signalBars = bars, trend = trend, firstSeenMs = 0, lastSeenMs = 0, distanceMeters = distance,
        spokenLabel = spoken, subtype = subtype, direction = direction, distanceEstimate = distanceEstimate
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

    @Test
    fun formatsCrispDirectionalCalloutsForHighConfidenceRfAndExactGps() {
        val axonAhead = threat(
            name = "Axon Signal Sidearm",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            spoken = "Axon signal",
            bars = 7,
            direction = DirectionEstimate(RelativeDirection.AHEAD, DirectionSource.KINEMATIC_RF, confidence = 0.85f),
            distanceEstimate = DistanceEstimate(45.0, 30.0, 65.0, isExact = false, source = DirectionSource.KINEMATIC_RF)
        )
        assertEquals("Axon signal ahead, about 150 feet", SentinelAudioEngine.buildSpokenCallout(axonAhead))

        val axonOncoming = axonAhead.copy(
            direction = DirectionEstimate(
                RelativeDirection.AHEAD,
                DirectionSource.KINEMATIC_RF,
                confidence = 0.90f,
                isFastClosing = true
            )
        )
        assertEquals("Axon signal oncoming", SentinelAudioEngine.buildSpokenCallout(axonOncoming))

        assertEquals(
            "Axon signal passing",
            SentinelAudioEngine.buildSpokenCallout(
                axonAhead.copy(direction = DirectionEstimate(RelativeDirection.BESIDE, DirectionSource.KINEMATIC_RF, confidence = 0.80f))
            )
        )
        assertEquals(
            "Axon signal behind",
            SentinelAudioEngine.buildSpokenCallout(
                axonAhead.copy(direction = DirectionEstimate(RelativeDirection.BEHIND, DirectionSource.KINEMATIC_RF, confidence = 0.80f))
            )
        )
        assertEquals(
            "Axon signal pacing",
            SentinelAudioEngine.buildSpokenCallout(
                axonAhead.copy(direction = DirectionEstimate(RelativeDirection.PACING, DirectionSource.KINEMATIC_RF, confidence = 0.80f))
            )
        )

        val flockExact = threat(
            name = "Flock Safety ALPR",
            category = ThreatCategory.FIXED_ALPR,
            spoken = "Flock camera",
            direction = DirectionEstimate(RelativeDirection.AHEAD, DirectionSource.EXACT_GPS, relativeBearingDeg = 5.0, angularUncertaintyDeg = 8.0, confidence = 0.95f),
            distanceEstimate = DistanceEstimate(122.0, 122.0, 122.0, isExact = true, source = DirectionSource.EXACT_GPS)
        )
        assertEquals("Flock camera ahead, 400 feet", SentinelAudioEngine.buildSpokenCallout(flockExact))

        val wazeHiding = threat(
            name = "Police",
            category = ThreatCategory.CROWD_POLICE,
            subtype = "POLICE_HIDING",
            distance = 1287.5,
            direction = DirectionEstimate(RelativeDirection.AHEAD, DirectionSource.EXACT_GPS, relativeBearingDeg = 3.0, angularUncertaintyDeg = 8.0, confidence = 0.95f),
            distanceEstimate = DistanceEstimate(1287.5, 1287.5, 1287.5, isExact = true, source = DirectionSource.EXACT_GPS)
        )
        assertEquals("Police hiding, 0.8 miles ahead", SentinelAudioEngine.buildSpokenCallout(wazeHiding))
    }

    @Test
    fun lowConfidenceDirectionFallsBackToConciseCallout() {
        val lowConf = threat(
            name = "Axon Signal Sidearm",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            spoken = "Axon signal",
            bars = 7,
            direction = DirectionEstimate(RelativeDirection.AHEAD, DirectionSource.KINEMATIC_RF, confidence = 0.40f)
        )
        assertEquals("Axon signal, strong", SentinelAudioEngine.buildSpokenCallout(lowConf))
    }

    @Test
    fun utteranceIdsCarryTheirThreatIdForDismissal() {
        val id = SentinelAudioEngine.utteranceIdFor("WIFI:00:30:44:AA:BB:CC")
        assertEquals("WIFI:00:30:44:AA:BB:CC", SentinelAudioEngine.threatIdOf(id))
        assertTrue("Unique per callout", id != SentinelAudioEngine.utteranceIdFor("WIFI:00:30:44:AA:BB:CC"))
        assertEquals("A '#' in the threat id survives", "A#B", SentinelAudioEngine.threatIdOf(SentinelAudioEngine.utteranceIdFor("A#B")))
        assertEquals(null, SentinelAudioEngine.threatIdOf(SentinelAudioEngine.utteranceIdFor(null)))
        assertEquals("Foreign ids are untagged", null, SentinelAudioEngine.threatIdOf("some-engine-id"))
    }
}
