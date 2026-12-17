package com.sentinelr8.domain.signatures

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures are the exact SSIDs / BSSIDs from the Dec 16 2026 Pixel 10a sightings table. */
class CivilianSsidFilterTest {

    private val rules = DefaultSignatureCatalog.defaultRules

    private fun wifi(mac: String, ssid: String?) = RawSignalObservation(
        macOrId = mac, nameOrSsid = ssid, rssi = -70, source = SignalSource.WIFI, timestampMs = 0L
    )

    @Test
    fun fieldDriveCivilianSsidsAreRecognized() {
        assertTrue(CivilianSsidFilter.isCivilian("Shuttle WiFi"))
        assertTrue(CivilianSsidFilter.isCivilian("GLPOS"))
        assertTrue(CivilianSsidFilter.isCivilian("H&R Block IoT"))
    }

    @Test
    fun requestedDenylistWordsAreRecognized() {
        listOf(
            "Metro Bus 4471", "KCM-Transit", "Starbucks", "Guest-WiFi", "Public WiFi", "FreeWiFi",
            "POS-Terminal-2", "Kiosk_12", "ATM 0042", "Retail Ops", "Store 1122", "ShopNet", "IoT",
            "Truck 18", "RV-Park", "Camper WiFi", "BusWiFi", "Bus42", "MPOS"
        ).forEach { assertTrue(it, CivilianSsidFilter.isCivilian(it)) }
    }

    @Test
    fun policeAndRouterDefaultSsidsAreNeverCivilian() {
        listOf(
            null, "", "IBR900-a1b", "MP70-4f2", "MDT-1234", "Springfield PD", "SpringfieldPD", "WSP-Unit-12",
            "Public Safety Net", "Patrol Bus Ops", "Sheriff Guest", "Cradlepoint", "R1900-5G-c3d"
        ).forEach { assertFalse(it.toString(), CivilianSsidFilter.isCivilian(it)) }
    }

    @Test
    fun shortWordsNeedAWholeToken() {
        assertFalse("'bus' inside Business", CivilianSsidFilter.isCivilian("Business-Net"))
        assertFalse("'rv' inside Server", CivilianSsidFilter.isCivilian("Server Room"))
        assertFalse("'atm' inside Atmos", CivilianSsidFilter.isCivilian("Atmosphere"))
        assertFalse("'pos' inside Possum", CivilianSsidFilter.isCivilian("Possum Lodge"))
        assertEquals(listOf("shuttle", "wi", "fi"), CivilianSsidFilter.tokenize("ShuttleWiFi"))
        assertEquals(listOf("bus", "42"), CivilianSsidFilter.tokenize("Bus42"))
    }

    @Test
    fun matcherDropsOuiOnlyGenericRouterHitsWithCivilianSsid() {
        // Sierra AirLink 50:13:9D "Shuttle WiFi" and Peplink D4:13:F8 "GLPOS".
        assertNull(SignatureMatcher.matchDetailed(wifi("50:13:9D:0D:D9:F4", "Shuttle WiFi"), rules))
        assertNull(SignatureMatcher.matchDetailed(wifi("D4:13:F8:CF:B7:2D", "GLPOS"), rules))
        assertNull(SignatureMatcher.matchDetailed(wifi("00:30:44:B2:23:41", "H&R Block IoT"), rules))
    }

    @Test
    fun matcherStillAlertsOnHiddenOrNeutralSsids() {
        val hidden = SignatureMatcher.matchDetailed(wifi("50:13:9D:0D:D9:F4", null), rules)
        assertNotNull(hidden)
        assertEquals("sierra_airlink_router", hidden!!.rule.id)
        assertEquals(ConfidenceLevel.MEDIUM, hidden.effectiveConfidence)

        assertEquals("peplink_router", SignatureMatcher.matchDetailed(wifi("D4:13:F8:CF:B7:2D", "Unit 14"), rules)?.rule?.id)
        assertEquals("cradlepoint_router", SignatureMatcher.matchDetailed(wifi("00:30:44:B2:23:41", "Springfield PD Bus"), rules)?.rule?.id)
    }

    @Test
    fun customRulesAreNeverFilteredBySsid() {
        val custom = SignatureRule(
            id = "my-shuttle-watch",
            label = "Shuttle watch",
            vendor = "me",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("50:13:9D"),
            isCustom = true
        )
        assertEquals("my-shuttle-watch", SignatureMatcher.matchDetailed(wifi("50:13:9D:0D:D9:F4", "Shuttle WiFi"), listOf(custom))?.rule?.id)
    }
}
