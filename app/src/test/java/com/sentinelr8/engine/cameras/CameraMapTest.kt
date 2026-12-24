package com.sentinelr8.engine.cameras

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.intelligence.KnownSite
import com.sentinelr8.engine.intelligence.KnownSiteIndex
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Positions here are made up (open sea). One degree of latitude is 111,320 m. */
class CameraMapTest {

    private val lat0 = 10.0
    private val lon0 = 20.0
    private fun north(meters: Double) = lat0 + meters / 111_320.0

    @Test
    fun findsOnlyTheCamerasNearTheCar() {
        val map = CameraMap(
            listOf(
                MapCamera(1, north(500.0), lon0),
                MapCamera(2, north(1_900.0), lon0),
                MapCamera(3, north(2_600.0), lon0),
                MapCamera(4, lat0 + 3.0, lon0 + 3.0)
            )
        )
        assertEquals(4, map.size)
        val near = map.sitesNear(lat0, lon0)
        assertEquals(setOf("OSM:1", "OSM:2"), near.map { it.macOrId }.toSet())
        assertTrue(near.all { it.category == ThreatCategory.FIXED_ALPR && !it.weak })
        assertTrue(CameraMap(emptyList()).sitesNear(lat0, lon0).isEmpty())
    }

    @Test
    fun aCameraAheadBecomesAnAlertWithDirectionAndDistance() {
        val map = CameraMap(listOf(MapCamera(7, north(400.0), lon0, facing = listOf(180f), operator = "City police")))
        val alerts = KnownSiteIndex.projectNearby(map.sitesNear(lat0, lon0), lat0, lon0, headingDeg = 0f, headingValid = true, nowMs = 1L)
        val a = alerts.single()
        assertEquals(SignalSource.LOCAL_MAP, a.source)
        assertEquals("LOCAL_MAP:OSM:7", a.id)
        assertEquals(RelativeDirection.AHEAD, a.direction.relative)
        assertEquals(400.0, a.distanceMeters!!, 5.0)
        assertEquals("one listing that this phone has not checked", ConfidenceLevel.MEDIUM, a.confidence)
        assertEquals("City police", a.vendor)
        assertEquals("Public map (OpenStreetMap), faces S", a.matchEvidence)
        assertFalse(a.hudOnly)
        assertTrue(CameraMap.isMapCamera(a))
    }

    @Test
    fun aCameraBehindOrFarOffTheRoadIsNotAnAlert() {
        val behind = CameraMap(listOf(MapCamera(1, north(-400.0), lon0)))
        assertTrue(KnownSiteIndex.projectNearby(behind.sitesNear(lat0, lon0), lat0, lon0, 0f, true, 1L).isEmpty())
        val far = CameraMap(listOf(MapCamera(2, north(1_500.0), lon0)))
        assertTrue(KnownSiteIndex.projectNearby(far.sitesNear(lat0, lon0), lat0, lon0, 0f, true, 1L).isEmpty())
    }

    @Test
    fun twoCamerasOnOnePoleAreOneEntry() {
        val map = CameraMap(
            listOf(
                MapCamera(1, north(300.0), lon0, facing = listOf(0f)),
                MapCamera(2, north(308.0), lon0, facing = listOf(180f)),
                MapCamera(3, north(700.0), lon0)
            )
        )
        assertEquals(2, map.size)
        val sites = map.sitesNear(lat0, lon0)
        assertEquals(2, sites.size)
        val pole = sites.first { it.macOrId == "OSM:1" }
        assertEquals("Plate cameras (2)", pole.label)
        assertEquals("Public map (OpenStreetMap)", pole.evidence)
    }

    @Test
    fun aCameraThePhoneLearnedByItselfIsNotListedTwice() {
        val map = CameraMap(listOf(MapCamera(1, north(300.0), lon0), MapCamera(2, north(900.0), lon0)))
        val learned = KnownSite("B4:1E:52:00:00:01", "Camera", "Vendor", ThreatCategory.FIXED_ALPR, north(330.0), lon0, sightingCount = 2, peakRssi = -70)
        assertEquals(listOf("OSM:2"), map.sitesNear(lat0, lon0, learned = listOf(learned)).map { it.macOrId })
        // A spot built only from a low-confidence hint is no reason to drop the map's camera.
        assertEquals(2, map.sitesNear(lat0, lon0, learned = listOf(learned.copy(weak = true))).size)
    }

    @Test
    fun aMapCameraIsShownButNotSoundedUnlessItsSoundIsOn() {
        val sites = CameraMap(listOf(MapCamera(1, north(300.0), lon0))).sitesNear(lat0, lon0)
        fun snapshot(settings: SentinelSettings) = ThreatFusionEngine().evaluate(
            settings, emptyList(), lat0, lon0, 40f, nowMs = 1_000L, headingDegrees = 0f, headingValid = true, knownSites = sites
        )
        val quiet = snapshot(SentinelSettings(cameraMapEnabled = true))
        assertEquals("on screen", 1, quiet.activeThreats.count { CameraMap.isMapCamera(it) })
        assertTrue("as the main alert, with its direction and distance", CameraMap.isMapCamera(quiet.topThreat!!))
        assertNull("not sounded", quiet.topAudibleThreat)

        val loud = snapshot(SentinelSettings(cameraMapEnabled = true, cameraMapSoundEnabled = true))
        assertTrue(CameraMap.isMapCamera(loud.topAudibleThreat!!))
        // The ALPR switch under "Sound for" silences map cameras too.
        val typeOff = snapshot(SentinelSettings(cameraMapSoundEnabled = true, silencedCategories = setOf(ThreatCategory.FIXED_ALPR)))
        assertNull(typeOff.topAudibleThreat)
    }

    @Test
    fun readsDirectionsAsTheMapWritesThem() {
        assertEquals(listOf(225f), CameraMap.parseFacing("225"))
        assertEquals(listOf(225f), CameraMap.parseFacing("sw"))
        assertEquals(listOf(22.5f), CameraMap.parseFacing("NNE"))
        assertEquals(listOf(270f), CameraMap.parseFacing("-90"))
        assertEquals(listOf(10f), CameraMap.parseFacing("370"))
        assertEquals("a sweep: its middle", listOf(135f), CameraMap.parseFacing("90-180"))
        assertEquals("a sweep through north", listOf(0.5f), CameraMap.parseFacing("338-23"))
        assertEquals(listOf(180f, 0f), CameraMap.parseFacing("180;0"))
        assertEquals(listOf(82f, 153f, 239f), CameraMap.parseFacing("82;153;239"))
        assertEquals(listOf(145f, 187f), CameraMap.parseFacing("110-180;152-222"))
        assertEquals("the same value twice is one", listOf(95f), CameraMap.parseFacing("95, 95"))
        assertEquals(listOf(19f), CameraMap.parseFacing("19;"))
        assertTrue("a full circle is no direction", CameraMap.parseFacing("0-360").isEmpty())
        assertTrue(CameraMap.parseFacing("forward").isEmpty())
        assertTrue(CameraMap.parseFacing("disabled!").isEmpty())
        assertTrue(CameraMap.parseFacing("").isEmpty())
        assertTrue(CameraMap.parseFacing(null).isEmpty())
        assertEquals("N", CameraMap.compassWord(350f))
        assertEquals("SW", CameraMap.compassWord(225f))
        assertEquals("Public map (OpenStreetMap), faces S and N", CameraMap.evidence(MapCamera(1, lat0, lon0, facing = listOf(180f, 0f))))
        assertEquals("Public map (OpenStreetMap)", CameraMap.evidence(MapCamera(1, lat0, lon0)))
    }

    @Test
    fun badPositionsAreDropped() {
        val map = CameraMap(listOf(MapCamera(1, Double.NaN, lon0), MapCamera(2, 95.0, lon0), MapCamera(3, north(100.0), lon0)))
        assertEquals(1, map.size)
    }

    @Test
    fun atMostThreeMapCamerasAreShownAtOnceTheNearestOnes() {
        // A town centre: eight cameras on the road ahead, 100 m apart.
        val map = CameraMap((1..8).map { MapCamera(it.toLong(), north(it * 100.0), lon0) })
        val all = KnownSiteIndex.projectNearby(map.sitesNear(lat0, lon0), lat0, lon0, 0f, true, 1L)
        assertEquals(8, all.size)
        assertEquals(setOf("OSM:1", "OSM:2", "OSM:3"), CameraMap.nearestOnly(all).map { it.macOrId }.toSet())

        val learned = KnownSite("B4:1E:52:00:00:09", "Camera", "Vendor", ThreatCategory.FIXED_ALPR, north(650.0), lon0, sightingCount = 2, peakRssi = -70)
        val snap = ThreatFusionEngine().evaluate(
            SentinelSettings(cameraMapEnabled = true), emptyList(), lat0, lon0, 40f, nowMs = 1_000L,
            headingDegrees = 0f, headingValid = true, knownSites = map.sitesNear(lat0, lon0, listOf(learned)) + learned
        )
        assertEquals("three from the map", 3, snap.activeThreats.count { CameraMap.isMapCamera(it) })
        assertEquals("and the one the phone learned itself", 1, snap.activeThreats.count { !CameraMap.isMapCamera(it) })
        assertEquals("which is the one that sounds", "LOCAL_MAP:B4:1E:52:00:00:09", snap.topAudibleThreat?.id)
        assertEquals("and the one the screen leads with, though three map cameras are nearer", snap.topAudibleThreat?.id, snap.topThreat?.id)
    }
}
