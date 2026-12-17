package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.RangeBand
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regressions from the Dec 16 2026 drive: Wi-Fi routers held frozen for 60 s,
 * no direction ever shown for Wi-Fi, trend always STEADY, "~150 ft" from -88 dBm, no "passing".
 */
class FieldDriveRegressionTest {

    private val routerRule = SignatureRule(
        id = "test_router",
        label = "Test Mobile Router",
        vendor = "Test",
        category = ThreatCategory.MOBILE_PATROL_ROUTER,
        baseConfidence = ConfidenceLevel.MEDIUM,
        ouiPrefixes = listOf("00:30:44"),
        allowedSources = setOf(SignalSource.WIFI),
        isCustom = true
    )
    private val rules = listOf(routerRule)
    private val settings = SentinelSettings(minRssiThreshold = -98)
    private val mac = "00:30:44:AA:BB:CC"

    private fun wifiObs(tsMs: Long, rssi: Int, freq: Int = 5180) = RawSignalObservation(
        macOrId = mac, nameOrSsid = null, rssi = rssi, source = SignalSource.WIFI,
        frequencyMhz = freq, timestampMs = tsMs
    )

    private fun sample(tsMs: Long, rssi: Int, speedMps: Float = 27f) =
        RfSample(tsMs, rssi, null, null, speedMps, 0f, true)

    // ------------------------------------------------------------------ expiry & staleness

    @Test
    fun movingWifiRouterExpiresAfter25sNot60s() {
        assertEquals(25_000L, ThreatFusionEngine.staleTimeoutMs(SignalSource.WIFI, 40f, ThreatCategory.MOBILE_PATROL_ROUTER))
        assertEquals(60_000L, ThreatFusionEngine.staleTimeoutMs(SignalSource.WIFI, 2f, ThreatCategory.MOBILE_PATROL_ROUTER))
        assertEquals(60_000L, ThreatFusionEngine.staleTimeoutMs(SignalSource.WIFI, 40f, ThreatCategory.FIXED_ALPR))
        assertEquals(60_000L, ThreatFusionEngine.staleTimeoutMs(SignalSource.WIFI, 40f))

        val engine = ThreatFusionEngine()
        engine.ingest(wifiObs(0L, -70), settings, rules, 47.68, -122.18, speedMph = 43f, headingValid = true)
        fun eval(now: Long) = engine.evaluate(settings, emptyList(), 47.68, -122.18, 43f, nowMs = now, gpsFresh = true)

        val at10 = eval(10_000L).activeThreats.single()
        assertEquals(10_000L, at10.silentForMs)
        assertTrue("Silent 10 s: faded on the HUD", at10.isStale)
        assertFalse(eval(5_000L).activeThreats.single().isStale)
        assertEquals(1, eval(24_000L).activeThreats.size)
        assertTrue("Gone 25 s after the last scan at highway speed", eval(26_000L).activeThreats.isEmpty())
    }

    @Test
    fun oldCachedScanResultDoesNotCreateATrackThatExpiresImmediately() {
        val engine = ThreatFusionEngine()
        val outcome = engine.ingest(
            wifiObs(0L, -70), settings, rules, null, null, speedMph = 43f, nowMs = 30_000L
        )
        assertEquals(ObservationOutcome.IGNORED, outcome)
        val fresh = engine.ingest(wifiObs(28_000L, -70), settings, rules, null, null, speedMph = 43f, nowMs = 30_000L)
        assertEquals(ObservationOutcome.NEW_THREAT, fresh)
    }

    // ------------------------------------------------------------------ trend

    @Test
    fun wifiTrendResolvesWithin8sAtHighwaySpeed() {
        val engine = ThreatFusionEngine()
        // Scans every ~3.5 s while closing on a parked router.
        listOf(0L to -88, 3_500L to -82, 7_000L to -76, 10_500L to -70).forEach { (t, r) ->
            engine.ingest(wifiObs(t, r), settings, rules, null, null, speedMph = 60f)
        }
        val snap = engine.evaluate(settings, emptyList(), null, null, 60f, nowMs = 10_500L, gpsFresh = true)
        assertEquals(ApproachTrend.APPROACHING, snap.activeThreats.single().trend)
    }

    // ------------------------------------------------------------------ distance bands

    @Test
    fun uncalibratedWifiDistanceIsABandNotAFakeFeetFigure() {
        val est = RfDirectionEstimator.estimateDistance(
            smoothedRssi = -88.0,
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            source = SignalSource.WIFI,
            frequencyMhz = 5180
        )
        assertTrue(est.coarse)
        assertEquals(RangeBand.MID, est.band)
        assertEquals("100–300 ft", est.formatDisplay())

        val close = RfDirectionEstimator.estimateDistance(-50.0, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, frequencyMhz = 5180)
        assertEquals("NEAR", close.formatDisplay())
        val far = RfDirectionEstimator.estimateDistance(-97.0, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, frequencyMhz = 2437)
        assertEquals("FAR", far.formatDisplay())

        // BLE and TX-power-calibrated Wi-Fi keep a figure.
        assertFalse(RfDirectionEstimator.estimateDistance(-70.0, ThreatCategory.MOBILE_PATROL_BLE, SignalSource.BLE).coarse)
        assertFalse(
            RfDirectionEstimator.estimateDistance(-70.0, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, txPowerDbm = 20, frequencyMhz = 5180).coarse
        )
    }

    // ------------------------------------------------------------------ pass detection

    @Test
    fun peakThenDropMarksAPassWhileMoving() {
        val pass = listOf(sample(0, -84), sample(3_500, -74), sample(7_000, -66), sample(10_500, -78), sample(14_000, -86))
        assertTrue(ThreatFusionEngine.isPassed(pass, SignalSource.WIFI, 43f, gpsFresh = true))
        assertFalse("Not while parked", ThreatFusionEngine.isPassed(pass, SignalSource.WIFI, 3f, gpsFresh = true))
        assertFalse("Not without a trusted speed", ThreatFusionEngine.isPassed(pass, SignalSource.WIFI, 43f, gpsFresh = false))

        val stillClosing = listOf(sample(0, -84), sample(3_500, -78), sample(7_000, -70))
        assertFalse(ThreatFusionEngine.isPassed(stillClosing, SignalSource.WIFI, 43f, true))
        val oneDip = listOf(sample(0, -80), sample(3_500, -66), sample(7_000, -76), sample(10_500, -68))
        assertFalse("A single fade is not a pass", ThreatFusionEngine.isPassed(oneDip, SignalSource.WIFI, 43f, true))
        val weakPeak = listOf(sample(0, -92), sample(3_500, -88), sample(7_000, -97), sample(10_500, -98))
        assertFalse("A peak at the noise floor is not a pass", ThreatFusionEngine.isPassed(weakPeak, SignalSource.WIFI, 43f, true))
    }

    @Test
    fun fusionFlagsPassedOnTheThreat() {
        val engine = ThreatFusionEngine()
        listOf(0L to -84, 3_500L to -74, 7_000L to -66, 10_500L to -78, 14_000L to -86).forEach { (t, r) ->
            engine.ingest(wifiObs(t, r), settings, rules, 47.68, -122.18, speedMph = 43f, headingValid = true)
        }
        val t = engine.evaluate(settings, emptyList(), 47.68, -122.18, 43f, nowMs = 14_000L, gpsFresh = true).activeThreats.single()
        assertTrue(t.passed)
    }

    // ------------------------------------------------------------------ Wi-Fi direction

    @Test
    fun sparseWifiAtHighwaySpeedNowGetsALowConfidenceArc() {
        // Pixel 10a cadence: one result every ~3.5 s. Before the fix this was always NONE.
        val approaching = listOf(sample(0, -86), sample(3_500, -80), sample(7_000, -75), sample(10_500, -69))
        val est = RfDirectionEstimator.estimateDirection(
            samples = approaching,
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            source = SignalSource.WIFI,
            speedMph = 60f,
            gpsFresh = true,
            nowMs = 10_500L
        )
        assertEquals(RelativeDirection.AHEAD, est.relative)
        assertTrue("Below the 0.65 TTS direction threshold", est.confidence < 0.65f)
        assertTrue(est.hasSectorArc)

        val receding = listOf(sample(0, -66), sample(3_500, -72), sample(7_000, -79), sample(10_500, -85))
        val estR = RfDirectionEstimator.estimateDirection(receding, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, 60f, true, 10_500L)
        assertEquals(RelativeDirection.BEHIND, estR.relative)
    }

    @Test
    fun wifiTwoSampleWindowFallsBackInsteadOfAbstaining() {
        // Only two results inside the 18 s window but more history: the wider fallback is used.
        val samples = listOf(sample(0, -88), sample(6_000, -82), sample(22_000, -74), sample(26_000, -68))
        val est = RfDirectionEstimator.estimateDirection(samples, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, 60f, true, 26_000L)
        assertNotEquals(RelativeDirection.UNKNOWN, est.relative)
    }

    @Test
    fun wifiNearTheFloorOrFlatStillAbstains() {
        val floor = listOf(sample(0, -97), sample(3_500, -93), sample(7_000, -96), sample(10_500, -89))
        val estFloor = RfDirectionEstimator.estimateDirection(floor, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, 60f, true, 10_500L)
        assertEquals(RelativeDirection.UNKNOWN, estFloor.relative)

        val flat = listOf(sample(0, -75), sample(3_500, -77), sample(7_000, -74), sample(10_500, -76))
        val estFlat = RfDirectionEstimator.estimateDirection(flat, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, 60f, true, 10_500L)
        assertFalse(estFlat.relative == RelativeDirection.AHEAD || estFlat.relative == RelativeDirection.BEHIND)
    }

    @Test
    fun directionWindowIsPerSource() {
        assertEquals(RfDirectionEstimator.WIFI_WINDOW_SEC, RfDirectionEstimator.directionWindowSec(SignalSource.WIFI, 27f), 0.0)
        assertEquals(RfDirectionEstimator.adaptiveWindowSec(27f), RfDirectionEstimator.directionWindowSec(SignalSource.BLE, 27f), 0.0)
    }
}
