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
        assertEquals(1, acc.flushAll(62_000, 37.0, -122.0).size)
        assertTrue(acc.flushAll(63_000, 37.0, -122.0).isEmpty())
    }

    @Test
    fun testAlertsAndCrowdReportsAreNotLogged() {
        val acc = SightingAccumulator()
        acc.onTick(listOf(threat(-50, 37.0, id = "TEST:AXON"), threat(-50, 37.0, id = "WAZE:1", source = SignalSource.CROWD)), 0, null, null, 0f)
        assertTrue(acc.onTick(emptyList(), 1_000, null, null, 0f).isEmpty())
    }
}
