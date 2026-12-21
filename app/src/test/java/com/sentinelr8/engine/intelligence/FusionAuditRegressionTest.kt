package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fusion audit (Dec 21): pass latch, sibling-radio consistency, known-site co-fusion. Synthetic MACs. */
class FusionAuditRegressionTest {

    private val settings = SentinelSettings(minRssiThreshold = -98)

    private val routerRule = SignatureRule(
        id = "test_router", label = "Test Mobile Router", vendor = "Test",
        category = ThreatCategory.MOBILE_PATROL_ROUTER, baseConfidence = ConfidenceLevel.MEDIUM,
        ouiPrefixes = listOf("00:30:44"), allowedSources = setOf(SignalSource.WIFI), isCustom = true
    )
    private val flockRule = SignatureRule(
        id = "test_flock", label = "Flock Safety ALPR", vendor = "Flock Safety",
        category = ThreatCategory.FIXED_ALPR, baseConfidence = ConfidenceLevel.HIGH,
        ouiPrefixes = listOf("B4:1E:52"), isCustom = true
    )

    private fun wifi(mac: String, rssi: Int, ts: Long, ssid: String? = null) =
        RawSignalObservation(macOrId = mac, nameOrSsid = ssid, rssi = rssi, source = SignalSource.WIFI, timestampMs = ts)

    private fun sample(tsMs: Long, rssi: Int) = RfSample(tsMs, rssi, null, null, 27f, 0f, true)

    // ------------------------------------------------------------------ PASSED

    @Test
    fun aPassStaysPassedWhenWeStopAtALightAndClearsWhenTheSignalReturns() {
        val engine = ThreatFusionEngine()
        val mac = "00:30:44:AA:BB:CC"
        listOf(0L to -84, 3_500L to -74, 7_000L to -66, 10_500L to -78, 14_000L to -86).forEach { (t, r) ->
            engine.ingest(wifi(mac, r, t), settings, listOf(routerRule), 47.68, -122.18, speedMph = 43f, headingValid = true)
        }
        fun passed(now: Long, speed: Float, gpsFresh: Boolean = true) =
            engine.evaluate(settings, emptyList(), 47.68, -122.18, speed, nowMs = now, gpsFresh = gpsFresh)
                .activeThreats.single().passed

        assertTrue(passed(14_000L, 43f))
        assertTrue("Stopped at a light after the pass: still passed (beeps stay off)", passed(15_000L, 0f))
        assertTrue("A GPS blip does not undo the pass", passed(16_000L, 43f, gpsFresh = false))

        // The signal climbs back toward the peak: a new approach, no longer passed.
        engine.ingest(wifi(mac, -68, 17_500L), settings, listOf(routerRule), 47.68, -122.18, speedMph = 0f)
        assertFalse(passed(17_500L, 0f))
    }

    @Test
    fun aWifiPassNeedsTwoScansBelowThePeakNotTwoRadiosOfOneScan() {
        // Peak, then ONE scan in which both radios of the router report low: one fade, not a pass.
        val oneScan = listOf(sample(0, -80), sample(3_500, -66), sample(7_000, -80), sample(7_100, -82))
        assertFalse(ThreatFusionEngine.isPassed(oneScan, SignalSource.WIFI, 43f, gpsFresh = true))
        val twoScans = oneScan + sample(10_500, -83)
        assertTrue(ThreatFusionEngine.isPassed(twoScans, SignalSource.WIFI, 43f, gpsFresh = true))
    }

    @Test
    fun tailSamplesForBurstsGroupsOneScanTogether() {
        assertEquals(2, ThreatFusionEngine.tailSamplesForBursts(listOf(0L, 3_500L, 7_000L), 2))
        assertEquals(4, ThreatFusionEngine.tailSamplesForBursts(listOf(0L, 200L, 3_500L, 3_700L), 2))
        assertEquals(-1, ThreatFusionEngine.tailSamplesForBursts(listOf(0L, 200L), 2))
        assertEquals(-1, ThreatFusionEngine.tailSamplesForBursts(emptyList(), 1))
    }

    // ------------------------------------------------------------------ sibling radios

    @Test
    fun aFleetNamedSiblingRadioDoesNotFlipAnAlertingRouterToHudOnly() {
        val rules = com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRules
        val engine = ThreatFusionEngine()
        // Primary radio: hidden SSID (alerts). Sibling radio of the same unit: a fleet name (HUD-only).
        engine.ingest(wifi("00:30:44:00:A1:34", -70, 1_000L), settings, rules, 10.0, 20.0, 30f)
        val before = engine.evaluate(settings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_100L).activeThreats.single()
        assertFalse(before.hudOnly)

        engine.ingest(wifi("00:30:44:00:A1:35", -76, 1_200L, ssid = "Zorblax7"), settings, rules, 10.0, 20.0, 30f)
        val after = engine.evaluate(settings, emptyList(), 10.0, 20.0, 30f, nowMs = 1_300L)
        val t = after.activeThreats.single()
        assertEquals(2, t.radioCount)
        assertFalse("Whichever radio was scanned last must not decide", t.hudOnly)
        assertEquals(before.confidence, t.confidence)
        assertNotNull(after.topThreat)
    }

    @Test
    fun aLockoutOnOneRadioCoversItsSiblingOnALaterDrive() {
        val engine = ThreatFusionEngine()
        val lockouts = listOf(LockoutEntry(1L, "00:30:44:00:A1:34", "Shop router", 37.0, -122.0, 150.0))
        // This drive only the 5 GHz radio (..:35) is heard first.
        engine.ingest(wifi("00:30:44:00:A1:35", -70, 1_000L), settings, listOf(routerRule), 37.0, -122.0, 30f)
        // Another unit from the same vendor block is not covered.
        engine.ingest(wifi("00:30:44:00:A1:F4", -75, 1_000L), settings, listOf(routerRule), 37.0, -122.0, 30f)
        val snap = engine.evaluate(settings, lockouts, 37.0, -122.0, 30f, nowMs = 1_100L)
        assertTrue(snap.activeThreats.first { it.macOrId == "00:30:44:00:A1:35" }.isLockedOut)
        assertFalse(snap.activeThreats.first { it.macOrId == "00:30:44:00:A1:F4" }.isLockedOut)
        assertEquals("00:30:44:00:A1:F4", snap.topThreat?.macOrId)
        assertEquals(setOf("00:30:44:00:A1:F4"), engine.activeWifiTrackMemberMacs())
    }

    // ------------------------------------------------------------------ known sites

    @Test
    fun aWifiSiteLearnedOnASiblingRadioIsCoFusedNotDuplicated() {
        val lat = 37.7749
        val lon = -122.4194
        val site = KnownSite("B4:1E:52:00:A1:34", "Flock Safety ALPR", "Flock Safety", ThreatCategory.FIXED_ALPR,
            lat + 0.0009, lon, 3, -60)
        val engine = ThreatFusionEngine()
        engine.ingest(wifi("B4:1E:52:00:A1:35", -62, 1_000L), settings, listOf(flockRule), lat, lon, 40f,
            headingDegrees = 0f, headingValid = true)
        val snap = engine.evaluate(settings, emptyList(), lat, lon, 40f, nowMs = 1_100L,
            headingDegrees = 0f, headingValid = true, knownSites = listOf(site))
        assertTrue("No second LOCAL_MAP alert for the same camera", snap.activeThreats.none { it.source == SignalSource.LOCAL_MAP })
        val t = snap.activeThreats.single()
        assertEquals(DirectionSource.EXACT_GPS, t.direction.source)
        assertEquals(RelativeDirection.AHEAD, t.direction.relative)
    }

    @Test
    fun theNearestOfSeveralSitesForOneMacIsCoFused() {
        val lat = 37.7749
        val lon = -122.4194
        val mac = "B4:1E:52:11:22:33"
        val near = KnownSite(mac, "Flock Safety ALPR", "Flock Safety", ThreatCategory.FIXED_ALPR, lat + 0.0009, lon, 3, -60)
        val far = near.copy(latitude = lat + 0.05)
        val engine = ThreatFusionEngine()
        engine.ingest(
            RawSignalObservation(macOrId = mac, nameOrSsid = null, rssi = -62, source = SignalSource.BLE, timestampMs = 1_000L),
            settings, listOf(flockRule), lat, lon, 40f, headingDegrees = 0f, headingValid = true
        )
        val snap = engine.evaluate(settings, emptyList(), lat, lon, 40f, nowMs = 1_100L,
            headingDegrees = 0f, headingValid = true, knownSites = listOf(near, far))
        val t = snap.activeThreats.single()
        assertEquals(SignalSource.BLE, t.source)
        assertEquals(DirectionSource.EXACT_GPS, t.direction.source)
        assertEquals(100.0, t.distanceMeters!!, 5.0)
    }

    private fun wifiRow(mac: String, rssi: Int, lat: Double, ts: Long) = SightingRecord(
        macOrId = mac, label = "Flock Safety ALPR", vendor = "Flock Safety", category = ThreatCategory.FIXED_ALPR,
        confidence = ConfidenceLevel.HIGH, source = SignalSource.WIFI, peakRssi = rssi,
        latitude = lat, longitude = -122.4194, speedMph = 35f, timestampMs = ts
    )

    @Test
    fun siteRowsSplitAcrossTheRadiosOfOneCameraMakeOneSite() {
        val day1 = 1_700_000_000_000L
        val rows = listOf(
            wifiRow("B4:1E:52:00:A1:34", -90, 37.7750, day1),
            wifiRow("b4:1e:52:00:a1:35", -91, 37.7751, day1 + 86_400_000L)
        )
        val site = KnownSiteIndex.build(rows, emptyList()).single()
        assertEquals(2, site.sightingCount)
        assertEquals("Stable id: the lowest radio address", "B4:1E:52:00:A1:34", site.macOrId)

        val lockedOnOtherRadio = listOf(LockoutEntry(1L, "B4:1E:52:00:A1:34", "Cam", 37.7750, -122.4194, 150.0))
        assertTrue(KnownSiteIndex.build(rows, lockedOnOtherRadio).isEmpty())
    }

    @Test
    fun nanBearingIsUnknownNotBehind() {
        assertEquals(RelativeDirection.UNKNOWN, KnownSiteIndex.relativeDirectionFromBearing(Double.NaN))
        assertEquals(1, ThreatFusionEngine.rssiToSignalBars(Double.NaN))
    }

    @Test
    fun aKnownSiteAheadStaysAheadWhileStoppedAtALightUsingTheRetainedHeading() {
        val engine = ThreatFusionEngine()
        // ~400 m north of the car: beyond the 150 m "passing" range, so it needs a heading to show.
        val site = KnownSite("B4:1E:52:01:02:03", "Flock Safety ALPR", "Flock Safety", ThreatCategory.FIXED_ALPR,
            47.68 + 0.0036, -122.18, 3, -65)
        fun localMap(retained: Float?) = engine.evaluate(settings, emptyList(), 47.68, -122.18, 0f, nowMs = 1_000L,
            headingDegrees = 0f, headingValid = false, knownSites = listOf(site), retainedHeadingDegrees = retained)
            .activeThreats.filter { it.source == SignalSource.LOCAL_MAP }

        assertTrue("No heading at all: a far site cannot be placed ahead", localMap(null).isEmpty())
        val stopped = localMap(0f)
        assertEquals(1, stopped.size)
        assertEquals(RelativeDirection.AHEAD, stopped.single().direction.relative)
    }

    @Test
    fun aHiddenSiblingRadioLiftsAFleetNamedRouterToAlertingWhicheverRadioIsHeardFirst() {
        val rules = com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRules
        fun verdict(firstNamed: Boolean): Boolean {
            val engine = ThreatFusionEngine()
            val named = wifi("00:30:44:00:A1:34", -70, 1_000L, ssid = "E110-1b3")
            val hidden = wifi("00:30:44:00:A1:35", -70, 1_200L, ssid = null)
            val order = if (firstNamed) listOf(named, hidden.copy(timestampMs = 1_200L)) else listOf(hidden.copy(timestampMs = 1_000L), named.copy(timestampMs = 1_200L))
            order.forEach { engine.ingest(it, settings, rules, 47.68, -122.18, speedMph = 30f, headingValid = true) }
            return engine.evaluate(settings, emptyList(), 47.68, -122.18, 30f, nowMs = 1_300L).activeThreats.single().hudOnly
        }
        assertFalse("Fleet-named radio heard first, hidden sibling second", verdict(firstNamed = true))
        assertFalse("Hidden radio heard first, fleet-named sibling second", verdict(firstNamed = false))
    }

    @Test
    fun aPassedUnitThatTurnsAndClosesInAgainIsNoLongerPassed() {
        val engine = ThreatFusionEngine()
        val mac = "00:30:44:AA:BB:DD"
        listOf(0L to -70, 3_500L to -60, 7_000L to -50, 10_500L to -62, 14_000L to -72).forEach { (t, r) ->
            engine.ingest(wifi(mac, r, t), settings, listOf(routerRule), 47.68, -122.18, speedMph = 43f, headingValid = true)
        }
        fun state(now: Long) = engine.evaluate(settings, emptyList(), 47.68, -122.18, 43f, nowMs = now).activeThreats.single()
        assertTrue(state(14_000L).passed)
        // It turns and follows: a steady climb for longer than the 30 s Wi-Fi trend window, always
        // more than 8 dB under the -50 close-pass peak (so only the new approach can clear it).
        var t = 17_500L
        for (r in listOf(-72, -71, -70, -69, -68, -67, -66, -65, -64, -63, -62, -61)) {
            engine.ingest(wifi(mac, r, t), settings, listOf(routerRule), 47.68, -122.18, speedMph = 43f, headingValid = true)
            state(t)
            t += 3_500L
        }
        val now = state(t - 3_500L)
        assertEquals(com.sentinelr8.domain.model.ApproachTrend.APPROACHING, now.trend)
        assertFalse("Closing in again: the old pass no longer holds", now.passed)
    }

    @Test
    fun rightAfterARealPassTheApproachStillInTheTrendWindowDoesNotClearIt() {
        val engine = ThreatFusionEngine()
        val mac = "00:30:44:AA:BB:EE"
        val passed = mutableListOf<Boolean>()
        listOf(0L to -80, 3_500L to -72, 7_000L to -64, 10_500L to -56, 14_000L to -50, 17_500L to -60, 21_000L to -66, 24_500L to -70).forEach { (t, r) ->
            engine.ingest(wifi(mac, r, t), settings, listOf(routerRule), 47.68, -122.18, speedMph = 43f, headingValid = true)
            passed += engine.evaluate(settings, emptyList(), 47.68, -122.18, 43f, nowMs = t).activeThreats.single().passed
        }
        // Once PASSED it stays PASSED for the rest of this departure.
        val first = passed.indexOf(true)
        assertTrue("The pass is detected", first >= 0)
        assertTrue(passed.drop(first).all { it })
    }
}
