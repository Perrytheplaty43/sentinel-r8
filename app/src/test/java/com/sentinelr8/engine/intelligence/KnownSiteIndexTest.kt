package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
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

class KnownSiteIndexTest {

    private fun sighting(
        mac: String,
        category: ThreatCategory,
        peakRssi: Int,
        lat: Double,
        lon: Double,
        tsMs: Long
    ) = SightingRecord(
        macOrId = mac,
        label = "Flock ALPR",
        vendor = "Flock Safety",
        category = category,
        confidence = ConfidenceLevel.HIGH,
        source = SignalSource.BLE,
        peakRssi = peakRssi,
        latitude = lat,
        longitude = lon,
        speedMph = 35f,
        timestampMs = tsMs
    )

    @Test
    fun buildQualifiesFixedAlprAndCustomWithPeakRssiCentroidAndLockoutExclusion() {
        val day1 = 1_700_000_000_000L
        val day2 = day1 + 86_400_000L

        val records = listOf(
            // Single strong FIXED_ALPR (-78 >= -85) -> qualifies
            sighting("B4:1E:52:00:00:01", ThreatCategory.FIXED_ALPR, -78, 37.7750, -122.4194, day1),
            // Single weak FIXED_ALPR (-92 < -85) -> does NOT qualify
            sighting("B4:1E:52:00:00:02", ThreatCategory.FIXED_ALPR, -92, 37.7760, -122.4194, day1),
            // Two weak FIXED_ALPR sightings within 75 m -> qualifies, centroid pulled toward stronger one
            sighting("B4:1E:52:00:00:03", ThreatCategory.FIXED_ALPR, -90, 37.7770, -122.4194, day1),
            sighting("B4:1E:52:00:00:03", ThreatCategory.FIXED_ALPR, -60, 37.7774, -122.4194, day1 + 5_000L),
            // Two CUSTOM sightings on the SAME day -> does NOT qualify
            sighting("AA:BB:CC:00:00:04", ThreatCategory.CUSTOM, -65, 37.7780, -122.4194, day1),
            sighting("AA:BB:CC:00:00:04", ThreatCategory.CUSTOM, -62, 37.7781, -122.4194, day1 + 3_600_000L),
            // Two CUSTOM sightings on DISTINCT days within 75 m -> qualifies
            sighting("AA:BB:CC:00:00:05", ThreatCategory.CUSTOM, -65, 37.7790, -122.4194, day1),
            sighting("AA:BB:CC:00:00:05", ThreatCategory.CUSTOM, -62, 37.7791, -122.4194, day2),
            // Locked-out FIXED_ALPR -> excluded
            sighting("B4:1E:52:00:00:06", ThreatCategory.FIXED_ALPR, -60, 37.7800, -122.4194, day1)
        )

        val lockouts = listOf(
            LockoutEntry(
                id = 1L,
                macOrId = "B4:1E:52:00:00:06",
                label = "Ignored Camera",
                latitude = 37.7800,
                longitude = -122.4194,
                radiusMeters = 150.0
            )
        )

        val sites = KnownSiteIndex.build(records, lockouts)
        val macs = sites.map { it.macOrId }.toSet()

        assertTrue("B4:1E:52:00:00:01" in macs)
        assertFalse("B4:1E:52:00:00:02" in macs)
        assertTrue("B4:1E:52:00:00:03" in macs)
        assertFalse("AA:BB:CC:00:00:04" in macs)
        assertTrue("AA:BB:CC:00:00:05" in macs)
        assertFalse("B4:1E:52:00:00:06" in macs)

        val weightedSite = sites.first { it.macOrId == "B4:1E:52:00:00:03" }
        assertTrue(
            "Peak-RSSI weighted centroid should be pulled very close to -60 dBm sighting at 37.7774",
            weightedSite.latitude > 37.77735
        )
    }

    @Test
    fun projectNearbyFiltersAheadAndPassingRangesWithExactGps() {
        val userLat = 37.7749
        val userLon = -122.4194
        // ~111.32 m per 0.001 deg lat
        val sites = listOf(
            // 500 m North (ahead when heading 0) -> included
            KnownSite("AA:01", "Ahead 500m", "Flock", ThreatCategory.FIXED_ALPR, userLat + 0.0045, userLon, 3, -65),
            // 1000 m North (> 800 m) -> excluded
            KnownSite("AA:02", "Too Far", "Flock", ThreatCategory.FIXED_ALPR, userLat + 0.0090, userLon, 3, -65),
            // 100 m South (behind, <= 150 m passing) -> included
            KnownSite("AA:03", "Passing Behind", "Flock", ThreatCategory.FIXED_ALPR, userLat - 0.0009, userLon, 2, -70),
            // 300 m South (behind, > 150 m) -> excluded
            KnownSite("AA:04", "Far Behind", "Flock", ThreatCategory.FIXED_ALPR, userLat - 0.0027, userLon, 2, -70)
        )

        val projected = KnownSiteIndex.projectNearby(
            sites = sites,
            lat = userLat,
            lon = userLon,
            headingDeg = 0f,
            headingValid = true,
            nowMs = 10_000L
        )
        assertEquals(listOf("AA:03", "AA:01"), projected.map { it.macOrId })

        val ahead = projected.first { it.macOrId == "AA:01" }
        assertEquals(SignalSource.LOCAL_MAP, ahead.source)
        assertEquals(DirectionSource.EXACT_GPS, ahead.direction.source)
        assertEquals(RelativeDirection.AHEAD, ahead.direction.relative)
        assertTrue(ahead.direction.hasExactBearing)
        assertNotNull(ahead.distanceEstimate)
        assertTrue(ahead.distanceEstimate!!.isExact)

        val behind = projected.first { it.macOrId == "AA:03" }
        assertEquals(RelativeDirection.BEHIND, behind.direction.relative)
        assertEquals(ApproachTrend.RECEDING, behind.trend)
    }

    @Test
    fun fusionEngineCoFusesLiveRfWithKnownSiteAndRanksUnidenR8High() {
        val engine = ThreatFusionEngine()
        val flockRule = SignatureRule(
            id = "flock",
            label = "Flock Safety ALPR",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("B4:1E:52")
        )
        val userLat = 37.7749
        val userLon = -122.4194
        val siteAhead100m = KnownSite(
            macOrId = "B4:1E:52:11:22:33",
            label = "Flock Safety ALPR",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            latitude = userLat + 0.0009,
            longitude = userLon,
            sightingCount = 4,
            peakRssi = -60
        )
        val otherSiteAhead500m = KnownSite(
            macOrId = "B4:1E:52:44:55:66",
            label = "Flock Ahead",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            latitude = userLat + 0.0045,
            longitude = userLon,
            sightingCount = 2,
            peakRssi = -72
        )

        val r8Alert = DetectedThreat(
            id = "R8:KA_34.7",
            macOrId = "R8:KA_34.7",
            displayName = "Ka 34.700 GHz",
            vendor = "Uniden R8",
            category = ThreatCategory.RADAR_BAND,
            confidence = ConfidenceLevel.HIGH,
            source = SignalSource.UNIDEN_R8,
            rawRssi = -55,
            smoothedRssi = -55.0,
            signalBars = 6,
            trend = ApproachTrend.APPROACHING,
            firstSeenMs = 1_000L,
            lastSeenMs = 1_000L,
            direction = DirectionEstimate(
                relative = RelativeDirection.AHEAD,
                source = DirectionSource.UNIDEN_R8,
                angularUncertaintyDeg = 30.0,
                confidence = 0.95f
            )
        )

        val snap = engine.processObservation(
            observation = RawSignalObservation(
                macOrId = "B4:1E:52:11:22:33",
                nameOrSsid = null,
                rssi = -62,
                source = SignalSource.BLE,
                timestampMs = 1_000L
            ),
            settings = SentinelSettings(),
            rules = listOf(flockRule),
            lockouts = emptyList(),
            currentLat = userLat,
            currentLng = userLon,
            speedMph = 45f,
            nowMs = 1_000L,
            headingDegrees = 0f,
            headingValid = true,
            knownSites = listOf(siteAhead100m, otherSiteAhead500m),
            r8Alerts = listOf(r8Alert)
        )

        // Live RF track for B4:1E:52:11:22:33 is co-fused (no duplicate LOCAL_MAP entry)
        val matchingMac = snap.activeThreats.filter { it.macOrId == "B4:1E:52:11:22:33" }
        assertEquals(1, matchingMac.size)
        val coFused = matchingMac.first()
        assertEquals(SignalSource.BLE, coFused.source)
        assertEquals(DirectionSource.EXACT_GPS, coFused.direction.source)
        assertEquals(RelativeDirection.AHEAD, coFused.direction.relative)
        assertTrue(coFused.distanceEstimate!!.isExact)

        // Un-fused site appears as LOCAL_MAP
        assertTrue(snap.activeThreats.any { it.macOrId == "B4:1E:52:44:55:66" && it.source == SignalSource.LOCAL_MAP })

        // Uniden R8 ranks at the top
        assertEquals("R8:KA_34.7", snap.topThreat?.id)
    }

    @Test
    fun ghostSitesFromRetiredRulesOrLegacyRowsAreNotProjected() {
        // Field regression (Dec 14 rows): an OUI later dropped from the Flock rule kept projecting a
        // "Flock camera" site. Synthetic coordinates and MACs.
        val rules = com.sentinelr8.domain.signatures.DefaultSignatureCatalog.defaultRules
        val t = 1_700_000_000_000L
        fun row(mac: String, ruleId: String?, evidence: String?, lat: Double) =
            sighting(mac, ThreatCategory.FIXED_ALPR, -70, lat, 20.0, t).copy(ruleId = ruleId, matchEvidence = evidence)

        val records = listOf(
            row("9C:53:22:00:00:01", "flock_safety_alpr", "OUI 9C:53:22", 10.000),   // OUI no longer in the rule
            row("B4:1E:52:00:00:02", null, null, 10.010),                             // legacy row, no rule id
            row("B4:1E:52:00:00:03", "no_such_rule", "OUI B4:1E:52", 10.020),         // rule removed
            row("B4:1E:52:00:00:04", "flock_safety_alpr", "OUI B4:1E:52", 10.030),    // still valid
            row("00:00:00:00:00:05", "flock_safety_alpr", "UUID E8CCBB38", 10.040)    // non-OUI evidence, valid rule
        )
        val macs = KnownSiteIndex.build(records, emptyList(), rules).map { it.macOrId }.toSet()
        assertEquals(setOf("B4:1E:52:00:00:04", "00:00:00:00:00:05"), macs)

        val disabled = rules.map { if (it.id == "flock_safety_alpr") it.copy(enabled = false) else it }
        assertTrue(KnownSiteIndex.build(records, emptyList(), disabled).isEmpty())
    }

    @Test
    fun buildKeepsMultipleDistinctClustersForSameMac() {
        val day1 = 1_700_000_000_000L
        val records = listOf(
            sighting("B4:1E:52:00:00:AA", ThreatCategory.FIXED_ALPR, -62, 37.7000, -122.4000, day1),
            sighting("B4:1E:52:00:00:AA", ThreatCategory.FIXED_ALPR, -70, 37.7100, -122.4000, day1 + 60_000L),
            sighting("B4:1E:52:00:00:AA", ThreatCategory.FIXED_ALPR, -92, 37.7200, -122.4000, day1 + 120_000L)
        )
        val sites = KnownSiteIndex.build(records, emptyList())
        assertEquals(2, sites.size)
        assertTrue(sites.any { kotlin.math.abs(it.latitude - 37.7000) < 1e-4 })
        assertTrue(sites.any { kotlin.math.abs(it.latitude - 37.7100) < 1e-4 })
    }

    @Test
    fun oneDeviceWithTwoNearbyClustersProjectsOnceAtTheNearestSpot() {
        val userLat = 37.7749
        val userLon = -122.4194
        val sites = listOf(
            KnownSite("B4:1E:52:AA:BB:CC", "Flock far", "Flock", ThreatCategory.FIXED_ALPR, userLat + 0.0060, userLon, 3, -65),
            KnownSite("B4:1E:52:AA:BB:CC", "Flock near", "Flock", ThreatCategory.FIXED_ALPR, userLat + 0.0020, userLon, 3, -65)
        )
        val projected = KnownSiteIndex.projectNearby(sites, userLat, userLon, 0f, true, 1_000L)
        assertEquals(1, projected.size)
        assertEquals("Flock near", projected.single().displayName)
        assertEquals(projected.map { it.id }.distinct().size, projected.size)
    }

    @Test
    fun aSpotBuiltOnlyFromALowConfidenceHintIsShownAndNeverSounded() {
        // Field (Dec 21-23): one second of the "possible battery" hint at -84 dBm became a
        // remembered spot that was announced by voice at medium confidence on every later pass.
        val day = 1_700_000_000_000L
        val hint = SignatureRule(
            id = "hint_rule", label = "Possible camera battery", vendor = "?", category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.LOW, bleManufacturerIds = listOf(0x09C8)
        )
        val sure = SignatureRule(
            id = "sure_rule", label = "Camera", vendor = "Vendor", category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH, ouiPrefixes = listOf("B4:1E:52")
        )
        val records = listOf(
            sighting("11:22:33:00:00:01", ThreatCategory.FIXED_ALPR, -84, 10.0000, 20.0, day).copy(ruleId = "hint_rule"),
            sighting("B4:1E:52:00:00:02", ThreatCategory.FIXED_ALPR, -70, 10.0200, 20.0, day).copy(ruleId = "sure_rule")
        )
        val sites = KnownSiteIndex.build(records, emptyList(), listOf(hint, sure))
        assertEquals(2, sites.size)
        assertTrue(sites.first { it.macOrId.startsWith("11:") }.weak)
        assertFalse(sites.first { it.macOrId.startsWith("B4:") }.weak)

        val south = 10.0 - 300.0 / 111_320.0
        val weakAlert = KnownSiteIndex.projectNearby(sites, south, 20.0, headingDeg = 0f, headingValid = true, nowMs = day).single()
        assertTrue("shown only", weakAlert.hudOnly)
        assertEquals(ConfidenceLevel.LOW, weakAlert.confidence)
        val snap = ThreatFusionEngine().evaluate(
            SentinelSettings(), emptyList(), south, 20.0, 40f, nowMs = day, headingDegrees = 0f, headingValid = true, knownSites = sites
        )
        assertEquals("still on screen", 1, snap.activeThreats.size)
        assertEquals(null, snap.topAudibleThreat)

        val nearSure = 10.02 - 300.0 / 111_320.0
        val sureAlert = KnownSiteIndex.projectNearby(sites, nearSure, 20.0, headingDeg = 0f, headingValid = true, nowMs = day).single()
        assertFalse(sureAlert.hudOnly)
        assertEquals(ConfidenceLevel.MEDIUM, sureAlert.confidence)
        // Without the rule list nothing is known about the rule, so nothing is called weak.
        assertFalse(KnownSiteIndex.build(records, emptyList()).any { it.weak })
    }
}
