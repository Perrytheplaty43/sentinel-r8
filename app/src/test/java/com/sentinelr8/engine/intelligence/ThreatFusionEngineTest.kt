package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreatFusionEngineTest {

    private val axonBleRule = SignatureRule(
        id = "axon-ble",
        label = "Axon Signal BLE",
        vendor = "Axon Enterprise",
        category = ThreatCategory.MOBILE_PATROL_BLE,
        baseConfidence = ConfidenceLevel.HIGH,
        ssidOrNameRegex = "(?i)^axon.*"
    )

    private val cradlepointRule = SignatureRule(
        id = "cradlepoint-wifi",
        label = "Cradlepoint Patrol Router",
        vendor = "Cradlepoint",
        category = ThreatCategory.MOBILE_PATROL_ROUTER,
        baseConfidence = ConfidenceLevel.MEDIUM,
        ouiPrefixes = listOf("00:30:44")
    )

    private val flockAlprRule = SignatureRule(
        id = "flock-alpr",
        label = "Flock Safety ALPR",
        vendor = "Flock Safety",
        category = ThreatCategory.FIXED_ALPR,
        baseConfidence = ConfidenceLevel.LOW,
        ssidOrNameRegex = "(?i).*flock.*"
    )

    private val testRules = listOf(axonBleRule, cradlepointRule, flockAlprRule)
    private val defaultSettings = SentinelSettings(
        quietRideEnabled = true,
        quietRideMph = 15,
        minRssiThreshold = -98
    )

    @Test
    fun ewmaSmoothingAndSignalBarsMapping() {
        assertEquals(-98, SentinelSettings().minRssiThreshold)
        assertEquals(1, ThreatFusionEngine.rssiToSignalBars(-98.0))
        assertEquals(1, ThreatFusionEngine.rssiToSignalBars(-110.0))
        assertEquals(8, ThreatFusionEngine.rssiToSignalBars(-40.0))
        assertEquals(8, ThreatFusionEngine.rssiToSignalBars(-25.0))
        val midBars = ThreatFusionEngine.rssiToSignalBars(-69.0)
        assertTrue("Expected mid bars between 4 and 5, got $midBars", midBars in 4..5)

        val engine = ThreatFusionEngine(ewmaAlpha = 0.35)
        val snap1 = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:BB:CC:DD:EE:01",
                nameOrSsid = "Axon-Body-4",
                rssi = -80,
                source = SignalSource.BLE,
                timestampMs = 1_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = 37.7749,
            currentLng = -122.4194,
            speedMph = 35f,
            nowMs = 1_000L
        )
        assertEquals(-80.0, snap1.activeThreats.first().smoothedRssi, 0.01)

        val snap2 = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:BB:CC:DD:EE:01",
                nameOrSsid = "Axon-Body-4",
                rssi = -60,
                source = SignalSource.BLE,
                timestampMs = 2_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = 37.7749,
            currentLng = -122.4194,
            speedMph = 35f,
            nowMs = 2_000L
        )
        // 0.35 * (-60) + 0.65 * (-80) = -21 - 52 = -73.0
        assertEquals(-73.0, snap2.activeThreats.first().smoothedRssi, 0.01)
    }

    @Test
    fun detectsApproachingRecedingAndSteadyTrends() {
        val engine = ThreatFusionEngine()
        val approachingRssis = listOf(-85, -83, -76, -70)
        var snap: FusionSnapshot? = null
        approachingRssis.forEachIndexed { idx, rssi ->
            snap = engine.processObservation(
                observation = RawSignalObservation(
                    macOrId = "AA:BB:CC:00:00:01",
                    nameOrSsid = "Axon-Signal",
                    rssi = rssi,
                    source = SignalSource.BLE,
                    timestampMs = (idx + 1) * 1_000L
                ),
                settings = defaultSettings,
                rules = testRules,
                lockouts = emptyList(),
                currentLat = null,
                currentLng = null,
                speedMph = 40f,
                nowMs = (idx + 1) * 1_000L
            )
        }
        assertEquals(ApproachTrend.APPROACHING, snap!!.activeThreats.first().trend)

        val recedingEngine = ThreatFusionEngine()
        val recedingRssis = listOf(-55, -58, -68, -74)
        var recSnap: FusionSnapshot? = null
        recedingRssis.forEachIndexed { idx, rssi ->
            recSnap = recedingEngine.processObservation(
                observation = RawSignalObservation(
                    macOrId = "AA:BB:CC:00:00:02",
                    nameOrSsid = "Axon-Signal",
                    rssi = rssi,
                    source = SignalSource.BLE,
                    timestampMs = (idx + 1) * 1_000L
                ),
                settings = defaultSettings,
                rules = testRules,
                lockouts = emptyList(),
                currentLat = null,
                currentLng = null,
                speedMph = 40f,
                nowMs = (idx + 1) * 1_000L
            )
        }
        assertEquals(ApproachTrend.RECEDING, recSnap!!.activeThreats.first().trend)
    }

    @Test
    fun boostsRouterConfidenceWhenCoOccurringWithPatrolBleWithin10Seconds() {
        val engine = ThreatFusionEngine()

        // First: router alone -> MEDIUM
        val routerOnly = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "00:30:44:11:22:33",
                nameOrSsid = "Unit-42",
                rssi = -65,
                source = SignalSource.WIFI,
                timestampMs = 10_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 45f,
            nowMs = 10_000L
        )
        assertEquals(ConfidenceLevel.MEDIUM, routerOnly.activeThreats.first().confidence)

        // Second: Axon BLE arrives 4 seconds later -> router boosted to HIGH
        val boosted = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:11:22:33:44:55",
                nameOrSsid = "Axon-Fleet",
                rssi = -62,
                source = SignalSource.BLE,
                timestampMs = 14_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 45f,
            nowMs = 14_000L
        )
        val routerThreat = boosted.activeThreats.first { it.category == ThreatCategory.MOBILE_PATROL_ROUTER }
        assertEquals(ConfidenceLevel.HIGH, routerThreat.confidence)
    }

    @Test
    fun appliesGpsLockoutAndExcludesLockedOutFromTopThreat() {
        val engine = ThreatFusionEngine()
        val lockout = LockoutEntry(
            id = 1L,
            macOrId = "00:30:44:AA:BB:CC",
            label = "Station Router",
            latitude = 37.7749,
            longitude = -122.4194,
            radiusMeters = 150.0
        )

        // Within ~11m of lockout -> locked out
        val insideSnap = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "00:30:44:AA:BB:CC",
                nameOrSsid = "Cradlepoint",
                rssi = -55,
                source = SignalSource.WIFI,
                timestampMs = 1_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = listOf(lockout),
            currentLat = 37.7750,
            currentLng = -122.4194,
            speedMph = 30f,
            nowMs = 1_000L
        )
        assertTrue(insideSnap.activeThreats.first().isLockedOut)
        assertNull(insideSnap.topThreat)

        // Far away (~5km north) -> NOT locked out
        val outsideSnap = engine.evaluate(
            settings = defaultSettings,
            lockouts = listOf(lockout),
            currentLat = 37.8200,
            currentLng = -122.4194,
            speedMph = 30f,
            nowMs = 2_000L
        )
        assertFalse(outsideSnap.activeThreats.first().isLockedOut)
        assertNotNull(outsideSnap.topThreat)
    }

    @Test
    fun expiresStaleThreatsAfter12SecondsAndEvaluatesQuietRide() {
        val engine = ThreatFusionEngine()
        val snap1 = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:BB:CC:11:22:33",
                nameOrSsid = "Flock-Camera-1",
                rssi = -70,
                source = SignalSource.WIFI,
                timestampMs = 1_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 8f,
            nowMs = 1_000L
        )
        assertEquals(1, snap1.activeThreats.size)
        assertTrue("Quiet ride should be active at 8 MPH < 15 MPH", snap1.quietRideActive)

        // At 13.5s (12.5s after lastSeenMs=1000) -> expired
        val snapExpired = engine.evaluate(
            settings = defaultSettings,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 25f,
            nowMs = 13_500L
        )
        assertTrue(snapExpired.activeThreats.isEmpty())
        assertNull(snapExpired.topThreat)
        assertFalse("Quiet ride should be inactive at 25 MPH >= 15 MPH", snapExpired.quietRideActive)
    }

    @Test
    fun prioritizesHighConfidenceAndSkipsMutedThreats() {
        val engine = ThreatFusionEngine()
        engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "11:22:33:44:55:66",
                nameOrSsid = "Flock-1",
                rssi = -45, // Strongest RSSI, but LOW confidence
                source = SignalSource.WIFI,
                timestampMs = 1_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 45f,
            nowMs = 1_000L
        )
        val snap = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:BB:CC:DD:EE:FF",
                nameOrSsid = "Axon-Body-3",
                rssi = -75, // Weaker RSSI, but HIGH confidence
                source = SignalSource.BLE,
                timestampMs = 2_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 45f,
            nowMs = 2_000L
        )
        assertEquals("AA:BB:CC:DD:EE:FF", snap.topThreat?.macOrId)

        // Mute the Axon threat -> topThreat falls back to Flock
        engine.muteThreatTemporarily("AA:BB:CC:DD:EE:FF", nowMs = 2_500L)
        val afterMute = engine.evaluate(
            settings = defaultSettings,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 45f,
            nowMs = 2_600L
        )
        assertEquals("11:22:33:44:55:66", afterMute.topThreat?.macOrId)
    }

    @Test
    fun detectsHighwayEdgeSignalsAtMinus98DbmAndRejectsMinus99Dbm() {
        val engine = ThreatFusionEngine()
        val highwaySettings = SentinelSettings()

        val tooWeak = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:BB:CC:99:00:01",
                nameOrSsid = "Axon-Body-4",
                rssi = -99,
                source = SignalSource.BLE,
                timestampMs = 1_000L
            ),
            settings = highwaySettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 75f,
            nowMs = 1_000L
        )
        assertTrue(tooWeak.activeThreats.isEmpty())

        val edgeHit = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:BB:CC:98:00:02",
                nameOrSsid = "Axon-Body-4",
                rssi = -98,
                source = SignalSource.BLE,
                timestampMs = 2_000L
            ),
            settings = highwaySettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 75f,
            nowMs = 2_000L
        )
        assertEquals(1, edgeHit.activeThreats.size)
        assertEquals(1, edgeHit.activeThreats.first().signalBars)
    }

    @Test
    fun boostsLowMdtWithPatrolBleAndMediumAlprWithColocatedAlpr() {
        val engine = ThreatFusionEngine()
        val mdtRule = SignatureRule(
            id = "toughbook-mdt",
            label = "Panasonic Toughbook MDT",
            vendor = "Panasonic",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ssidOrNameRegex = "(?i)^toughbook.*"
        )
        val flockBatteryRule = SignatureRule(
            id = "flock-battery",
            label = "Flock Ext Battery",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.MEDIUM,
            bleManufacturerIds = listOf(0x09C8),
            allowedSources = setOf(SignalSource.BLE)
        )
        val flockWifiRule = SignatureRule(
            id = "flock-wifi",
            label = "Flock Safety ALPR",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("B4:1E:52")
        )
        val rules = listOf(axonBleRule, mdtRule, flockBatteryRule, flockWifiRule)

        // LOW MDT alone -> LOW
        val mdtOnly = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "10:20:30:40:50:60",
                nameOrSsid = "Toughbook-55",
                rssi = -78,
                source = SignalSource.WIFI,
                timestampMs = 1_000L
            ),
            settings = defaultSettings,
            rules = rules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 60f,
            nowMs = 1_000L
        )
        assertEquals(ConfidenceLevel.LOW, mdtOnly.activeThreats.first().confidence)

        // Axon BLE co-occurs within 10s -> LOW MDT boosted to HIGH
        val mdtBoosted = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:11:22:33:44:55",
                nameOrSsid = "Axon-Body-4",
                rssi = -72,
                source = SignalSource.BLE,
                timestampMs = 4_000L
            ),
            settings = defaultSettings,
            rules = rules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 60f,
            nowMs = 4_000L
        )
        assertEquals(
            ConfidenceLevel.HIGH,
            mdtBoosted.activeThreats.first { it.macOrId == "10:20:30:40:50:60" }.confidence
        )

        // MEDIUM Flock Battery BLE alone -> MEDIUM (does not self-boost)
        val batteryAlone = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "DE:AD:BE:EF:00:10",
                nameOrSsid = null,
                rssi = -80,
                source = SignalSource.BLE,
                manufacturerIds = listOf(0x09C8),
                timestampMs = 20_000L
            ),
            settings = defaultSettings,
            rules = rules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 45f,
            nowMs = 20_000L
        )
        assertEquals(
            ConfidenceLevel.MEDIUM,
            batteryAlone.activeThreats.first { it.macOrId == "DE:AD:BE:EF:00:10" }.confidence
        )

        // Co-located Flock Wi-Fi within 10s -> MEDIUM Flock Battery BLE promoted to HIGH
        val batteryBoosted = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "B4:1E:52:AA:BB:CC",
                nameOrSsid = null,
                rssi = -72,
                source = SignalSource.WIFI,
                timestampMs = 23_000L
            ),
            settings = defaultSettings,
            rules = rules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 45f,
            nowMs = 23_000L
        )
        assertEquals(
            ConfidenceLevel.HIGH,
            batteryBoosted.activeThreats.first { it.macOrId == "DE:AD:BE:EF:00:10" }.confidence
        )
    }
}
