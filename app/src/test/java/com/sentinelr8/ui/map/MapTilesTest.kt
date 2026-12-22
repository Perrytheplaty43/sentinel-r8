package com.sentinelr8.ui.map

import com.sentinelr8.Edition
import com.sentinelr8.ui.settings.Licenses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MapTilesTest {
    @Test
    fun stadiaTilesAreAskedForOverHttpsWithTheKey() {
        assertEquals(
            "https://tiles.stadiamaps.com/tiles/alidade_smooth_dark/12/655/1430@2x.png?api_key=abc",
            MapTiles.stadiaUrl(12, 655, 1430, "abc")
        )
    }

    @Test
    fun attributionNamesEveryOwnerTheTermsAskFor() {
        assertEquals("\u00a9 Stadia Maps \u00a9 OpenMapTiles \u00a9 OpenStreetMap", MapAttribution.TEXT)
        assertTrue(MapAttribution.PARTS.all { it.second.startsWith("https://") })
    }

    @Test
    fun aBuildWithoutItsMapKeySaysSo() {
        assertEquals(!Edition.USES_STADIA_TILES || Edition.STADIA_API_KEY.isNotEmpty(), MapTiles.isConfigured)
        assertTrue(MapTiles.MAX_AGE_MS <= 30L * 24 * 60 * 60 * 1000)
    }

    @Test
    fun licensesCoverTheDataAndShipTheApacheText() {
        val data = Licenses.DATA.joinToString { it.title + it.text + it.links }
        listOf("OpenStreetMap", "Stadia", "OpenMapTiles", "adsb.lol", "plane-alert-db", "FAA", "ODbL 1.0")
            .forEach { assertTrue(it, it in data) }
        assertEquals(Edition.HAS_AIRCRAFT_FALLBACK, "airplanes.live" in data)
        val text = File("src/main/assets/" + Licenses.APACHE_ASSET).readText()
        assertTrue("END OF TERMS AND CONDITIONS" in text)
    }
}
