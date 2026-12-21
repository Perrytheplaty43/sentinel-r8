package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SightingAccumulatorTest {

    private fun threat(peak: Int, peakLat: Double, id: String = "AA:BB", source: SignalSource = SignalSource.BLE) = DetectedThreat(
        id = id, macOrId = id, displayName = "Axon Signal", vendor = "Axon",
        category = ThreatCategory.MOBILE_PATROL_BLE, confidence = ConfidenceLevel.HIGH, source = source,
        rawRssi = peak - 5, smoothedRssi = peak - 5.0, signalBars = 5, trend = ApproachTrend.STEADY,
        firstSeenMs = 0, lastSeenMs = 0, latitude = 37.0, longitude = -122.0,
        peakRssi = peak, peakLatitude = peakLat, peakLongitude = -122.0,
        observedName = "Axon-Body-4", ruleId = "axon_signal_ble", matchEvidence = "NAME 'Axon-Body-4'"
    )

    @Test
    fun writesOneRecordPerEncounterWithPeakValues() {
        val acc = SightingAccumulator()
        assertTrue(acc.onTick(listOf(threat(-80, 37.0)), 1_000, 37.0, -122.0, 50f).isEmpty())
        assertTrue(acc.onTick(listOf(threat(-62, 37.001)), 2_000, 37.001, -122.0, 45f).isEmpty())
        assertTrue(acc.onTick(listOf(threat(-62, 37.001)), 3_000, 37.002, -122.0, 40f).isEmpty())
        val out = acc.onTick(emptyList(), 4_000, 37.003, -122.0, 40f)
        assertEquals(1, out.size)
        val r = out.single()
        assertEquals(-62, r.peakRssi)
        assertEquals(37.001, r.latitude!!, 1e-9)
        assertEquals("Speed when the peak was seen", 45f, r.speedMph, 0.01f)
        assertEquals("Axon-Body-4", r.observedName)
        assertEquals("axon_signal_ble", r.ruleId)
        assertEquals("NAME 'Axon-Body-4'", r.matchEvidence)
    }

    @Test
    fun longEncountersAreCheckpointedEveryMinuteAndFlushedOnStop() {
        val acc = SightingAccumulator(windowMs = 60_000)
        acc.onTick(listOf(threat(-70, 37.0)), 0, 37.0, -122.0, 0f)
        assertEquals(1, acc.onTick(listOf(threat(-70, 37.0)), 60_000, 37.0, -122.0, 0f).size)
        assertTrue(acc.onTick(listOf(threat(-70, 37.0)), 61_000, 37.0, -122.0, 0f).isEmpty())
        // A stronger peak after the checkpoint is new information: flushed on stop.
        acc.onTick(listOf(threat(-60, 37.001)), 62_000, 37.001, -122.0, 0f)
        assertEquals(1, acc.flushAll(63_000, 37.0, -122.0).size)
        assertTrue(acc.flushAll(64_000, 37.0, -122.0).isEmpty())
    }

    @Test
    fun unchangedEncounterIsNotWrittenTwiceAfterACheckpoint() {
        // Field data (Dec 16-17): every 60 s checkpoint was followed by an identical end row.
        val acc = SightingAccumulator(windowMs = 60_000)
        acc.onTick(listOf(threat(-64, 37.0)), 0, 37.0, -122.0, 30f)
        assertEquals(1, acc.onTick(listOf(threat(-64, 37.0)), 60_000, 37.0, -122.0, 30f).size)
        assertTrue("Identical checkpoint skipped", acc.onTick(listOf(threat(-64, 37.0)), 120_000, 37.0, -122.0, 30f).isEmpty())
        assertTrue("Identical end row skipped", acc.onTick(emptyList(), 121_000, 37.0, -122.0, 30f).isEmpty())
        assertTrue(acc.flushAll(122_000, 37.0, -122.0).isEmpty())
    }

    @Test
    fun testAlertsAndCrowdReportsAreNotLogged() {
        val acc = SightingAccumulator()
        acc.onTick(listOf(threat(-50, 37.0, id = "TEST:AXON"), threat(-50, 37.0, id = "WAZE:1", source = SignalSource.CROWD)), 0, null, null, 0f)
        assertTrue(acc.onTick(emptyList(), 1_000, null, null, 0f).isEmpty())
    }

    @Test
    fun speedAtPeakComesFromTheEngineWhenKnown() {
        val acc = SightingAccumulator()
        acc.onTick(listOf(threat(-62, 37.0).copy(peakSpeedMph = 52f)), 1_000, 37.0, -122.0, 20f)
        val r = acc.onTick(emptyList(), 2_000, 37.0, -122.0, 20f).single()
        assertEquals(52f, r.speedMph, 0.01f)
    }

    @Test
    fun aTrackThatDropsOutAndReturnsDoesNotLogTheSameRowAgain() {
        // Field regression: identical rows logged seconds apart when a track flickered off and on.
        val acc = SightingAccumulator()
        acc.onTick(listOf(threat(-64, 37.0)), 0, 37.0, -122.0, 30f)
        assertEquals(1, acc.onTick(emptyList(), 1_000, 37.0, -122.0, 30f).size)
        acc.onTick(listOf(threat(-64, 37.0)), 5_000, 37.0, -122.0, 30f)
        assertTrue(acc.onTick(emptyList(), 6_000, 37.0, -122.0, 30f).isEmpty())
        // A stronger return is new information.
        acc.onTick(listOf(threat(-55, 37.001)), 7_000, 37.0, -122.0, 30f)
        assertEquals(1, acc.onTick(emptyList(), 8_000, 37.0, -122.0, 30f).size)
    }

    @Test
    fun persistsHighestConfidenceDirectionSeenDuringEncounterNotFinalUnknown() {
        val acc = SightingAccumulator()
        val ahead = threat(-72, 37.0, source = SignalSource.WIFI).copy(
            direction = com.sentinelr8.domain.model.DirectionEstimate(
                relative = com.sentinelr8.domain.model.RelativeDirection.AHEAD,
                source = com.sentinelr8.domain.model.DirectionSource.KINEMATIC_RF,
                angularUncertaintyDeg = 45.0,
                confidence = 0.72f
            )
        )
        val beside = ahead.copy(
            peakRssi = -60,
            peakLatitude = 37.001,
            direction = ahead.direction.copy(
                relative = com.sentinelr8.domain.model.RelativeDirection.BEHIND,
                confidence = 0.55f
            )
        )
        val finalUnknown = beside.copy(
            direction = com.sentinelr8.domain.model.DirectionEstimate.NONE
        )
        acc.onTick(listOf(ahead), 1_000, 37.0, -122.0, 35f)
        acc.onTick(listOf(beside), 2_000, 37.001, -122.0, 35f)
        acc.onTick(listOf(finalUnknown), 3_000, 37.002, -122.0, 5f)
        val flushed = acc.onTick(emptyList(), 4_000, 37.003, -122.0, 0f).single()
        assertEquals("AHEAD", flushed.directionClass)
    }
}

