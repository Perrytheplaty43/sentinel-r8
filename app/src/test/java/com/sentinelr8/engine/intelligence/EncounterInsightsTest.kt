package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class EncounterInsightsTest {
    private fun t(
        id: String, cat: ThreatCategory, src: SignalSource, conf: ConfidenceLevel = ConfidenceLevel.HIGH,
        mac: String = id, meters: Double? = null, first: Long = 0, last: Long = 0
    ) = DetectedThreat(
        id = id, macOrId = mac, displayName = id, vendor = "v", category = cat, confidence = conf, source = src,
        rawRssi = -60, smoothedRssi = -60.0, signalBars = 4, trend = ApproachTrend.STEADY, firstSeenMs = first, lastSeenMs = last,
        distanceEstimate = meters?.let { DistanceEstimate(it, it, it, true, DirectionSource.EXACT_GPS) }
    )
    private val ka = t("r8ka", ThreatCategory.RADAR_BAND, SignalSource.UNIDEN_R8, mac = "R8:KA")
    private val k = t("r8k", ThreatCategory.RADAR_BAND, SignalSource.UNIDEN_R8, mac = "R8:K")
    private val axon = t("axon", ThreatCategory.MOBILE_PATROL_BLE, SignalSource.BLE)

    @Test
    fun kaWithAPatrolUnitIsConfirmed() {
        assertEquals(setOf("r8ka", "axon"), EnforcementCorroboration.corroboratedIds(listOf(ka, axon)))
        assertTrue("K is not enforcement", EnforcementCorroboration.corroboratedIds(listOf(k, axon)).isEmpty())
        assertTrue("Ka alone", EnforcementCorroboration.corroboratedIds(listOf(ka)).isEmpty())
        assertTrue("A fixed router", EnforcementCorroboration.corroboratedIds(listOf(ka,
            t("r", ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, ConfidenceLevel.MEDIUM).copy(likelyFixed = true))).isEmpty())
        assertTrue("Measured 2 km away", EnforcementCorroboration.corroboratedIds(listOf(ka, axon.copy(
            distanceEstimate = DistanceEstimate(2_000.0, 2_000.0, 2_000.0, true, DirectionSource.EXACT_GPS)))).isEmpty())
        assertEquals("Ka with patrol signal.", EnforcementCorroboration.phrase(ka))
    }

    @Test
    fun recapWhenAPatrolUnitIsGone() {
        val tr = EncounterRecapTracker()
        assertTrue(tr.update(listOf(axon.copy(lastSeenMs = 10_000, distanceEstimate = DistanceEstimate(120.0, 120.0, 120.0, true, DirectionSource.EXACT_GPS))), 10_000).isEmpty())
        tr.update(listOf(axon.copy(lastSeenMs = 130_000, distanceEstimate = DistanceEstimate(46.0, 46.0, 46.0, true, DirectionSource.EXACT_GPS))), 130_000)
        val recap = tr.update(emptyList(), 140_000).single()
        assertEquals(46.0, recap.closestMeters!!, 0.0)
        assertEquals(130_000L, recap.durationMs)
        assertTrue(recap.text(ZoneId.of("UTC")).startsWith("LAST: AXON • CLOSEST ~150 FEET • 2 MIN"))
        // A blip shorter than 5 s, and ALPR, give no recap.
        tr.update(listOf(axon.copy(id = "b", lastSeenMs = 2_000), t("alpr", ThreatCategory.FIXED_ALPR, SignalSource.BLE, last = 60_000)), 2_000)
        assertTrue(tr.update(emptyList(), 70_000).isEmpty())
    }

    @Test
    fun traceRoundTripsAndIsCapped() {
        val h = (0 until 300).map { 1_000_000L + it * 2_000L to -90 + it % 40 }
        val s = RssiTrace.encode(h)!!
        val back = RssiTrace.decode(s)
        assertEquals(RssiTrace.MAX_POINTS, back.size)
        assertEquals(h.first(), back.first())
        assertTrue(RssiTrace.decode("garbage").isEmpty())
        assertTrue(RssiTrace.decode(null).isEmpty())
    }
}
