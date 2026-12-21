package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RouteRelevance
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

    // Name-based test rules are marked custom: user rules are trusted as written, while built-in
    // name-only matches are downgraded one level (covered in DefaultSignatureCatalogTest).
    private val axonBleRule = SignatureRule(
        id = "axon-ble",
        label = "Axon Signal BLE",
        vendor = "Axon Enterprise",
        category = ThreatCategory.MOBILE_PATROL_BLE,
        baseConfidence = ConfidenceLevel.HIGH,
        ssidOrNameRegex = "(?i)^axon.*",
        isCustom = true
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
        ssidOrNameRegex = "(?i).*flock.*",
        isCustom = true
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

        val engine = ThreatFusionEngine(ewmaTauMs = 1_500.0)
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
        // Time-based EWMA: alpha = 1 - exp(-1000 / 1500) = 0.4866 -> -80 + 0.4866 * 20 = -70.27
        assertEquals(-70.27, snap2.activeThreats.first().smoothedRssi, 0.01)
        assertEquals(-60, snap2.activeThreats.first().peakRssi)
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
    fun expiresStaleBleThreatsAfter12SecondsAndEvaluatesQuietRide() {
        val engine = ThreatFusionEngine()
        val snap1 = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:BB:CC:11:22:33",
                nameOrSsid = "Flock-Camera-1",
                rssi = -70,
                source = SignalSource.BLE,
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

        // Heard at 8 MPH -> 20 s timeout, even after we pull away at 25 MPH (field regression:
        // accelerating from a light used to mass-expire BLE tracks at the 12 s highway timeout).
        val stillThere = engine.evaluate(
            settings = defaultSettings,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 25f,
            nowMs = 13_500L
        )
        assertEquals(1, stillThere.activeThreats.size)

        // At 21.5s (20.5s after lastSeenMs=1000) -> expired
        val snapExpired = engine.evaluate(
            settings = defaultSettings,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 25f,
            nowMs = 21_500L
        )
        assertTrue(snapExpired.activeThreats.isEmpty())
        assertNull(snapExpired.topThreat)
        assertFalse("Quiet ride should be inactive at 25 MPH >= 15 MPH", snapExpired.quietRideActive)
    }

    @Test
    fun wifiThreatsSurviveThrottledScanGapsButExpireAfter60Seconds() {
        val engine = ThreatFusionEngine()
        engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "AA:BB:CC:11:22:44",
                nameOrSsid = "Flock-Camera-2",
                rssi = -70,
                source = SignalSource.WIFI,
                timestampMs = 1_000L
            ),
            settings = defaultSettings,
            rules = testRules,
            lockouts = emptyList(),
            currentLat = null,
            currentLng = null,
            speedMph = 30f,
            nowMs = 1_000L
        )
        // A throttled phone scans Wi-Fi every 30 s: the camera must not blink out in between.
        val during = engine.evaluate(defaultSettings, emptyList(), null, null, 30f, nowMs = 31_000L)
        assertEquals(1, during.activeThreats.size)
        val after = engine.evaluate(defaultSettings, emptyList(), null, null, 30f, nowMs = 61_500L)
        assertTrue(after.activeThreats.isEmpty())
    }

    @Test
    fun quietRideNeedsAFreshGpsFix() {
        val engine = ThreatFusionEngine()
        val stale = engine.evaluate(defaultSettings, emptyList(), null, null, 0f, nowMs = 1_000L, gpsFresh = false)
        assertFalse("Speed 0 from a stale fix must not mute alerts", stale.quietRideActive)
        val fresh = engine.evaluate(defaultSettings, emptyList(), null, null, 0f, nowMs = 1_000L, gpsFresh = true)
        assertTrue(fresh.quietRideActive)
    }

    @Test
    fun trendUsesTimeNotSampleCountAndIgnoresJitter() {
        // Irregular packet timing (bursty BLE): a steady -70 dBm with +/-2 dB jitter stays STEADY.
        val engine = ThreatFusionEngine()
        val times = listOf(1_000L, 1_050L, 1_100L, 2_400L, 2_450L, 3_900L, 4_000L, 4_900L)
        val rssis = listOf(-70, -72, -68, -71, -69, -70, -72, -68)
        var snap: FusionSnapshot? = null
        times.zip(rssis).forEach { (t, r) ->
            snap = engine.processObservation(
                RawSignalObservation("AA:BB:CC:00:00:09", "Axon-Signal", r, SignalSource.BLE, timestampMs = t),
                defaultSettings, testRules, emptyList(), null, null, 40f, nowMs = t
            )
        }
        assertEquals(ApproachTrend.STEADY, snap!!.activeThreats.first().trend)
    }

    @Test
    fun duplicateAndOutOfOrderPacketsAreIgnored() {
        val engine = ThreatFusionEngine()
        val obs = RawSignalObservation("AA:BB:CC:00:00:0A", "Axon-Signal", -60, SignalSource.BLE, timestampMs = 5_000L)
        assertEquals(ObservationOutcome.NEW_THREAT, engine.ingest(obs, defaultSettings, testRules, null, null))
        assertEquals(ObservationOutcome.IGNORED, engine.ingest(obs, defaultSettings, testRules, null, null))
        assertEquals(
            ObservationOutcome.IGNORED,
            engine.ingest(obs.copy(timestampMs = 4_000L, rssi = -40), defaultSettings, testRules, null, null)
        )
        assertEquals(
            ObservationOutcome.UPDATED,
            engine.ingest(obs.copy(timestampMs = 6_000L, rssi = -58), defaultSettings, testRules, null, null)
        )
        val snap = engine.evaluate(defaultSettings, emptyList(), null, null, 40f, nowMs = 6_000L)
        assertEquals(-58, snap.activeThreats.first().peakRssi)
    }

    @Test
    fun lockoutsFailOpenWithoutPosition() {
        val engine = ThreatFusionEngine()
        val lockout = LockoutEntry(1L, "00:30:44:AA:BB:CD", "Home", 37.7749, -122.4194, 150.0)
        val snap = engine.processObservation(
            RawSignalObservation("00:30:44:AA:BB:CD", null, -55, SignalSource.WIFI, timestampMs = 1_000L),
            defaultSettings, testRules, listOf(lockout), currentLat = null, currentLng = null,
            speedMph = 30f, nowMs = 1_000L
        )
        assertFalse("Unknown position: alert rather than silently suppress", snap.activeThreats.first().isLockedOut)
    }

    @Test
    fun crowdAlertsRankBelowEqualRfThreats() {
        val now = 1_000L
        val rf = com.sentinelr8.domain.model.DetectedThreat(
            id = "rf", macOrId = "rf", displayName = "rf", vendor = "v",
            category = ThreatCategory.MOBILE_PATROL_ROUTER, confidence = ConfidenceLevel.MEDIUM,
            source = SignalSource.WIFI, rawRssi = -80, smoothedRssi = -80.0, signalBars = 3,
            trend = ApproachTrend.STEADY, firstSeenMs = now, lastSeenMs = now
        )
        val waze = rf.copy(id = "waze", macOrId = "waze", category = ThreatCategory.CROWD_POLICE,
            source = SignalSource.CROWD, signalBars = 6, trend = ApproachTrend.RECEDING)
        val sorted = listOf(waze, rf).sortedWith(ThreatFusionEngine.THREAT_PRIORITY_COMPARATOR)
        assertEquals("rf", sorted.first().id)
        val withMuted = listOf(rf.copy(isMuted = true), waze).sortedWith(ThreatFusionEngine.HUD_DISPLAY_COMPARATOR)
        assertEquals("waze", withMuted.first().id)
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

        // LOW MDT alone -> LOW (built-in-style name-only rule: LOW cannot drop further)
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

        // Axon BLE co-occurs within 10s -> LOW MDT boosted one level to MEDIUM (boosts never skip a level)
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
            ConfidenceLevel.MEDIUM,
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

    @Test
    fun offRouteCrowdReportNeverBecomesTopThreatButOnRouteOneDoes() {
        val now = 1_000L
        val crowd = DetectedThreat(
            id = "CROWD:waze:1", macOrId = "CROWD:waze:1", displayName = "Police Hiding · I-405 S", vendor = "I-405 S",
            category = ThreatCategory.CROWD_POLICE, confidence = ConfidenceLevel.HIGH,
            source = SignalSource.CROWD, rawRssi = -50, smoothedRssi = -50.0, signalBars = 8,
            trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now
        )
        val offRoute = crowd.copy(isMuted = true, routeRelevance = RouteRelevance.OFF_ROUTE_MUTED)
        val engine = ThreatFusionEngine()
        val snap = engine.evaluate(defaultSettings, emptyList(), 47.6, -122.2, 60f, crowdAlerts = listOf(offRoute), nowMs = now)
        assertNull("Off-route crowd report must not be the top threat", snap.topThreat)

        // Even if something upstream dropped isMuted, the route verdict alone keeps it out.
        val leaked = offRoute.copy(isMuted = false)
        assertNull(engine.evaluate(defaultSettings, emptyList(), 47.6, -122.2, 60f, crowdAlerts = listOf(leaked), nowMs = now).topThreat)

        val onRoute = crowd.copy(id = "CROWD:waze:2", macOrId = "CROWD:waze:2", routeRelevance = RouteRelevance.ON_ROUTE)
        val both = engine.evaluate(defaultSettings, emptyList(), 47.6, -122.2, 60f, crowdAlerts = listOf(offRoute, onRoute), nowMs = now)
        assertEquals("CROWD:waze:2", both.topThreat?.id)
    }

    @Test
    fun fleetNamedRouterIsListedButNeverTopUnlessPatrolBleCorroborates() {
        val rules = com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRules
        val engine = ThreatFusionEngine()
        // Field SSID "ABCFD" (fire apparatus) on a Cradlepoint OUI.
        engine.ingest(
            RawSignalObservation(macOrId = "00:30:44:00:00:01", nameOrSsid = "ABCFD", rssi = -70,
                source = SignalSource.WIFI, timestampMs = 1_000L),
            defaultSettings, rules, 10.0, 20.0, speedMph = 30f
        )
        val alone = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_500L)
        val router = alone.activeThreats.single()
        assertTrue("Listed for the HUD", router.hudOnly)
        assertEquals(ConfidenceLevel.LOW, router.confidence)
        assertNull("Never the alerting top threat", alone.topThreat)

        // An Axon BLE unit (company 0x034D) heard within the co-occurrence window lifts it.
        engine.ingest(
            RawSignalObservation(macOrId = "00:25:DF:00:00:02", nameOrSsid = null, rssi = -75,
                source = SignalSource.BLE, manufacturerIds = listOf(0x034D), timestampMs = 2_000L),
            defaultSettings, rules, 10.0, 20.0, speedMph = 30f
        )
        val withAxon = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 2_500L)
        val lifted = withAxon.activeThreats.first { it.source == SignalSource.WIFI }
        assertFalse(lifted.hudOnly)
        assertEquals(ConfidenceLevel.MEDIUM, lifted.confidence)
    }

    private fun wifi(mac: String, rssi: Int, ts: Long, ssid: String? = "R920-a1b") =
        RawSignalObservation(macOrId = mac, nameOrSsid = ssid, rssi = rssi, source = SignalSource.WIFI, timestampMs = ts)

    @Test
    fun radiosOfOneRouterAreOneTrackButNeighbouringUnitsAreNot() {
        // Field regression: one dual-band router (BSSIDs ..:34 / ..:35) alerted and logged twice.
        val engine = ThreatFusionEngine()
        assertEquals(ObservationOutcome.NEW_THREAT,
            engine.ingest(wifi("00:30:44:00:A1:34", -70, 1_000), defaultSettings, testRules, 10.0, 20.0, 30f))
        assertEquals(ObservationOutcome.UPDATED,
            engine.ingest(wifi("00:30:44:00:A1:35", -78, 1_200, "R920-a1b-5g"), defaultSettings, testRules, 10.0, 20.0, 30f))
        // Same vendor block, different unit (last octet high nibble differs).
        assertEquals(ObservationOutcome.NEW_THREAT,
            engine.ingest(wifi("00:30:44:00:A1:F4", -80, 1_300), defaultSettings, testRules, 10.0, 20.0, 30f))
        val snap = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_500L)
        assertEquals(2, snap.activeThreats.size)
        val merged = snap.activeThreats.first { it.macOrId == "00:30:44:00:A1:34" }
        assertEquals(2, merged.radioCount)
        assertEquals("Primary radio's SSID kept", "R920-a1b", merged.observedName)
    }

    @Test
    fun siblingRadioJoinsTheRssiSeriesAtTheLearnedOffset() {
        val engine = ThreatFusionEngine()
        // The 5 GHz radio runs ~8 dB below the 2.4 GHz one; interleaved it must not look like a sawtooth.
        var ts = 1_000L
        repeat(4) {
            engine.ingest(wifi("00:30:44:00:A1:34", -70, ts), defaultSettings, testRules, 10.0, 20.0, 0f)
            engine.ingest(wifi("00:30:44:00:A1:35", -78, ts + 500, "R920-a1b-5g"), defaultSettings, testRules, 10.0, 20.0, 0f)
            ts += 4_000
        }
        val t = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 0f, nowMs = ts).activeThreats.single()
        assertEquals(-70, t.rawRssi)
        assertEquals(-70.0, t.smoothedRssi, 1.0)
        assertEquals(-70, t.peakRssi)
    }

    @Test
    fun aTrackHeardAgainWithinTheGraceIsResumedNotRecreated() {
        val engine = ThreatFusionEngine()
        engine.ingest(wifi("00:30:44:00:A1:34", -70, 1_000), defaultSettings, testRules, 10.0, 20.0, 30f)
        // Moving-router timeout (25 s at speed) passes: dropped from the list.
        assertTrue(engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 40_000L).activeThreats.isEmpty())
        val outcome = engine.ingest(wifi("00:30:44:00:A1:34", -66, 45_000), defaultSettings, testRules, 10.0, 20.0, 30f, nowMs = 45_000L)
        assertEquals(ObservationOutcome.REACQUIRED, outcome)
        val t = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 45_500L).activeThreats.single()
        assertEquals("Same encounter: first seen is kept", 1_000L, t.firstSeenMs)
        assertEquals("WIFI:00:30:44:00:A1:34", t.id)

        // Past the grace it is a new track.
        engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 45_500L + 25_001L + ThreatFusionEngine.DORMANT_GRACE_MS + 1)
        val later = 45_500L + 25_001L + ThreatFusionEngine.DORMANT_GRACE_MS + 2
        assertEquals(ObservationOutcome.NEW_THREAT,
            engine.ingest(wifi("00:30:44:00:A1:34", -66, later), defaultSettings, testRules, 10.0, 20.0, 30f, nowMs = later))
    }

    @Test
    fun singleWeakBlePacketIsHudOnlyUntilASecondPacketConfirmsIt() {
        // Field regression (Dec 17): one Axon packet at -93 dBm from a passing truck voiced a HIGH alert.
        val engine = ThreatFusionEngine()
        fun axon(rssi: Int, ts: Long) = RawSignalObservation(macOrId = "AA:BB:CC:00:00:01", nameOrSsid = "Axon-Body-4",
            rssi = rssi, source = SignalSource.BLE, timestampMs = ts)
        engine.ingest(axon(-93, 1_000), defaultSettings, testRules, 10.0, 20.0, 30f)
        val one = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_100L)
        assertTrue(one.activeThreats.single().hudOnly)
        assertNull(one.topThreat)

        engine.ingest(axon(-92, 3_000), defaultSettings, testRules, 10.0, 20.0, 30f)
        val two = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 3_100L)
        assertFalse(two.activeThreats.single().hudOnly)
        assertNotNull(two.topThreat)

        // A strong first packet alerts at once.
        val e2 = ThreatFusionEngine()
        e2.ingest(axon(-80, 1_000), defaultSettings, testRules, 10.0, 20.0, 30f)
        assertNotNull(e2.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_100L).topThreat)
    }

    @Test
    fun weakBlePacketsTooFarApartStayUnconfirmed() {
        val engine = ThreatFusionEngine()
        fun axon(ts: Long) = RawSignalObservation(macOrId = "AA:BB:CC:00:00:01", nameOrSsid = "Axon-Body-4",
            rssi = -94, source = SignalSource.BLE, timestampMs = ts)
        engine.ingest(axon(1_000), defaultSettings, testRules, 10.0, 20.0, 5f)
        engine.ingest(axon(9_000), defaultSettings, testRules, 10.0, 20.0, 5f)
        assertTrue(engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 5f, nowMs = 9_100L).activeThreats.single().hudOnly)
    }

    @Test
    fun peakSpeedIsTheSpeedWhenThePeakArrived() {
        val engine = ThreatFusionEngine()
        engine.ingest(wifi("00:30:44:00:A1:34", -80, 1_000), defaultSettings, testRules, 10.0, 20.0, 55f)
        engine.ingest(wifi("00:30:44:00:A1:34", -60, 3_000), defaultSettings, testRules, 10.0, 20.0, 48f)
        engine.ingest(wifi("00:30:44:00:A1:34", -75, 5_000), defaultSettings, testRules, 10.0, 20.0, 10f)
        val t = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 10f, nowMs = 5_100L).activeThreats.single()
        assertEquals(48f, t.peakSpeedMph!!, 0.01f)
    }

    @Test
    fun anSsidMarkedNotPoliceNeverAlertsAgainAndTheTrackIsDropped() {
        // Field regression (Dec 17): charter/commuter bus routers alerted as patrol routers.
        val rules = com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRules
        val engine = ThreatFusionEngine()
        val obs = RawSignalObservation(macOrId = "00:30:44:00:00:61", nameOrSsid = "R920-c3d", rssi = -70,
            source = SignalSource.WIFI, timestampMs = 1_000L)
        engine.ingest(obs, defaultSettings, rules, 10.0, 20.0, 30f)
        val before = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_100L).activeThreats.single()
        engine.forgetTrack(before.id)
        assertTrue(engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_200L).activeThreats.isEmpty())

        val muted = defaultSettings.copy(civilianSsids = setOf(com.sentinelr8.domain.signatures.CivilianSsidFilter.normalizeUserSsid(" r920-C3D ")))
        assertEquals(ObservationOutcome.IGNORED, engine.ingest(obs.copy(timestampMs = 2_000L), muted, rules, 10.0, 20.0, 30f))
        assertEquals("Other names still alert", ObservationOutcome.NEW_THREAT,
            engine.ingest(obs.copy(macOrId = "00:30:44:00:00:F1", nameOrSsid = null, timestampMs = 2_000L), muted, rules, 10.0, 20.0, 30f))
    }

    @Test
    fun fireEmsRoutersAreFlaggedAndVoicedOnlyWhenEnabled() {
        val rules = com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRules
        val obs = RawSignalObservation(macOrId = "00:30:44:00:00:71", nameOrSsid = "ABCFD", rssi = -70,
            source = SignalSource.WIFI, timestampMs = 1_000L)
        val engine = ThreatFusionEngine()
        engine.ingest(obs, defaultSettings, rules, 10.0, 20.0, 30f)
        val off = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_100L).activeThreats.single()
        assertTrue(off.emergencyServices)
        assertTrue(off.hudOnly)
        val on = engine.evaluate(defaultSettings.copy(voiceEmergencyRouters = true), emptyList(), 10.0, 20.0, 30f, nowMs = 1_200L)
            .activeThreats.single()
        assertFalse(on.hudOnly)
    }

    @Test
    fun aLearnedFixedRouterIsSilentNearItsSpotOnly() {
        val engine = ThreatFusionEngine()
        val spots = listOf(FixedRouterSpot(FixedRouterLearner.deviceKey("00:30:44:00:A1:34"), 10.0, 20.0, 3))
        engine.ingest(wifi("00:30:44:00:A1:34", -70, 1_000), defaultSettings, testRules, 10.0, 20.0, 0f)
        val here = engine.evaluate(defaultSettings, emptyList(), 10.0, 20.0, 0f, nowMs = 1_100L, fixedRouters = spots)
        assertTrue(here.activeThreats.single().likelyFixed)
        assertNull(here.topThreat)
        val elsewhere = engine.evaluate(defaultSettings, emptyList(), 10.1, 20.0, 0f, nowMs = 1_200L, fixedRouters = spots)
        assertFalse(elsewhere.activeThreats.single().likelyFixed)
        assertNotNull(elsewhere.topThreat)
    }

    @Test
    fun axonWifiExpiresAt25sWhileMovingAndActiveWifiMembersExcludeLockedOut() {
        val rules = com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRules
        assertEquals(
            ThreatFusionEngine.WIFI_MOBILE_ROUTER_STALE_TIMEOUT_MS,
            ThreatFusionEngine.staleTimeoutMs(SignalSource.WIFI, 35f, ThreatCategory.MOBILE_PATROL_BLE)
        )
        assertEquals(
            ThreatFusionEngine.WIFI_STALE_TIMEOUT_MS,
            ThreatFusionEngine.staleTimeoutMs(SignalSource.WIFI, 35f, ThreatCategory.FIXED_ALPR)
        )

        val engine = ThreatFusionEngine()
        engine.ingest(wifi("00:30:44:00:A1:34", -70, 1_000L), defaultSettings, rules, 37.0, -122.0, 30f)
        engine.ingest(wifi("00:30:44:00:A1:35", -78, 1_200L, "R920-a1b-5g"), defaultSettings, rules, 37.0, -122.0, 30f)
        engine.ingest(wifi("00:30:44:00:B2:44", -72, 1_400L, "R920-b24"), defaultSettings, rules, 37.0, -122.0, 30f)
        val lockouts = listOf(LockoutEntry(1L, "00:30:44:00:B2:44", "Locked", 37.0, -122.0, 150.0))
        engine.evaluate(defaultSettings, lockouts, 37.0, -122.0, 30f, nowMs = 1_500L)

        assertEquals(setOf("00:30:44:00:A1:34", "00:30:44:00:A1:35"), engine.activeWifiTrackMemberMacs())
    }
}

