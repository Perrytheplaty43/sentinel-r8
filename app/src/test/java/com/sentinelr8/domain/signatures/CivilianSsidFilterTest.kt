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
        assertNull(SignatureMatcher.matchDetailed(wifi("50:13:9D:00:00:F4", "Shuttle WiFi"), rules))
        assertNull(SignatureMatcher.matchDetailed(wifi("D4:13:F8:00:00:2D", "GLPOS"), rules))
        assertNull(SignatureMatcher.matchDetailed(wifi("00:30:44:00:00:41", "H&R Block IoT"), rules))
    }

    @Test
    fun matcherStillAlertsOnHiddenOrNeutralSsids() {
        val hidden = SignatureMatcher.matchDetailed(wifi("50:13:9D:00:00:F4", null), rules)
        assertNotNull(hidden)
        assertEquals("sierra_airlink_router", hidden!!.rule.id)
        assertEquals(ConfidenceLevel.MEDIUM, hidden.effectiveConfidence)

        assertEquals("peplink_router", SignatureMatcher.matchDetailed(wifi("D4:13:F8:00:00:2D", "Unit 14"), rules)?.rule?.id)
        assertEquals("cradlepoint_router", SignatureMatcher.matchDetailed(wifi("00:30:44:00:00:41", "Springfield PD Bus"), rules)?.rule?.id)
    }

    /** Each router SSID class seen in the Dec 16-17 field alerts (synthetic BSSIDs; identifying names replaced). */
    @Test
    fun dec17FieldRouterAlertsAreClassified() {
        // Buses and transit: dropped.
        assertNull(SignatureMatcher.matchDetailed(wifi("10:56:CA:00:00:01", "XBUS"), rules))
        assertNull(SignatureMatcher.matchDetailed(wifi("D4:13:F8:00:00:02", "RIDEwifi"), rules))

        // Fire apparatus and ambulances: HUD only, LOW, labelled as such.
        listOf("00:30:44:00:00:03" to "ABCFD", "00:30:44:00:00:04" to "GMREPCR").forEach { (mac, ssid) ->
            val m = SignatureMatcher.matchDetailed(wifi(mac, ssid), rules)
            assertNotNull(ssid, m)
            assertTrue(ssid, m!!.hudOnly)
            assertEquals(ssid, ConfidenceLevel.LOW, m.effectiveConfidence)
            assertEquals(SignatureMatcher.EMERGENCY_ROUTER_LABEL, m.rule.label)
            assertEquals("cradlepoint_router", m.rule.id)
        }

        // Other configured names: a fleet router, HUD only.
        listOf(
            "D4:13:F8:00:00:05" to "rc",
            "00:30:44:00:00:06" to "XY_ABC_private",
            "D4:13:F8:00:00:07" to "AB1234 (XYZ-RELAY-CLIENT-0000)"
        ).forEach { (mac, ssid) ->
            val m = SignatureMatcher.matchDetailed(wifi(mac, ssid), rules)!!
            assertTrue(ssid, m.hudOnly)
            assertEquals(ssid, ConfidenceLevel.LOW, m.effectiveConfidence)
            assertTrue(ssid, m.rule.label.contains("Fleet Router"))
        }

        // Hidden, factory-default and police SSIDs still alert at MEDIUM.
        listOf(
            "00:30:44:00:00:08" to null,
            "00:30:44:00:00:09" to "R920-a1b",
            "00:30:44:00:00:0A" to "R920-a1b-5g",
            "D4:13:F8:00:00:0B" to "PEPLINK_1A2B",
            "00:30:44:00:00:0C" to "SPD Unit 4",
            "00:30:44:00:00:0D" to "BPD-12",
            "00:30:44:00:00:0E" to "KCSO 221"
        ).forEach { (mac, ssid) ->
            val m = SignatureMatcher.matchDetailed(wifi(mac, ssid), rules)
            assertNotNull(ssid.toString(), m)
            assertFalse(ssid.toString(), m!!.hudOnly)
            assertEquals(ssid.toString(), ConfidenceLevel.MEDIUM, m.effectiveConfidence)
        }
    }

    @Test
    fun classifyCoversRunOnsWithoutHittingOrdinaryWords() {
        assertEquals(RouterSsidClass.CIVILIAN, CivilianSsidFilter.classify("XBUS"))
        assertEquals(RouterSsidClass.CIVILIAN, CivilianSsidFilter.classify("MyBus"))
        assertEquals(RouterSsidClass.EMERGENCY_SERVICES, CivilianSsidFilter.classify("ABCFD"))
        assertEquals(RouterSsidClass.EMERGENCY_SERVICES, CivilianSsidFilter.classify("Medic 31"))
        assertEquals(RouterSsidClass.POLICE, CivilianSsidFilter.classify("LAPD-Car-7"))
        assertEquals(RouterSsidClass.POLICE, CivilianSsidFilter.classify("WSP 1234"))
        assertEquals(RouterSsidClass.HIDDEN, CivilianSsidFilter.classify("  "))
        assertEquals(RouterSsidClass.DEFAULT_MODEL, CivilianSsidFilter.classify("IBR900-a1b", isDefaultModelName = true))
        assertEquals(RouterSsidClass.OTHER_NAMED, CivilianSsidFilter.classify("Business-Net"))
        assertEquals(RouterSsidClass.OTHER_NAMED, CivilianSsidFilter.classify("Pride Net"))
        // 3-letter fire department codes (SFD, KFD, BFD, RFD).
        for (code in listOf("SFD", "KFD", "BFD-12", "RFD Engine 4")) {
            assertEquals(code, RouterSsidClass.EMERGENCY_SERVICES, CivilianSsidFilter.classify(code))
        }
    }

    @Test
    fun factoryNamesWhoseHexSuffixSpellsAWordStayFactoryNames() {
        // The MAC-derived suffix can spell "fd", "efd", "bfd" (fire department) or "CAFE" (civilian).
        listOf(
            "00:30:44:00:00:21" to "IBR900-bfd",
            "00:30:44:00:00:22" to "R920-1fd",
            "00:30:44:00:00:23" to "IBR900-efd-5g",
            "D4:13:F8:00:00:24" to "PEPLINK_CAFE",
            "D4:13:F8:00:00:25" to "PEPLINK_1FD2"
        ).forEach { (mac, ssid) ->
            val m = SignatureMatcher.matchDetailed(wifi(mac, ssid), rules)
            assertNotNull(ssid, m)
            assertFalse(ssid, m!!.hudOnly)
            assertEquals(ssid, ConfidenceLevel.MEDIUM, m.effectiveConfidence)
        }
        assertEquals(RouterSsidClass.DEFAULT_MODEL, CivilianSsidFilter.classify("IBR900-bfd", isDefaultModelName = true))
        // Real words next to a factory model still count, and non-factory fire codes are unchanged.
        assertNull(SignatureMatcher.matchDetailed(wifi("D4:13:F8:00:00:26", "PEPWAVE_Bus_12"), rules))
        assertEquals(RouterSsidClass.CIVILIAN, CivilianSsidFilter.classify("Cradlepoint Shuttle", isDefaultModelName = true))
        assertEquals(RouterSsidClass.EMERGENCY_SERVICES, CivilianSsidFilter.classify("ABCFD"))
    }

    @Test
    fun aTypedWordThatHappensToBeHexIsStillReadNextToAFactoryModel() {
        // Only '-'/'_'-joined, single-case hex words are MAC suffixes; "Cafe" typed by a person is a word.
        assertEquals(RouterSsidClass.CIVILIAN, CivilianSsidFilter.classify("Pepwave Cafe", isDefaultModelName = true))
        assertEquals(RouterSsidClass.CIVILIAN, CivilianSsidFilter.classify("Pepwave_Cafe", isDefaultModelName = true))
        assertEquals(RouterSsidClass.DEFAULT_MODEL, CivilianSsidFilter.classify("PEPLINK_CAFE", isDefaultModelName = true))
        assertEquals(RouterSsidClass.DEFAULT_MODEL, CivilianSsidFilter.classify("IBR900-efd-5g", isDefaultModelName = true))
    }

    @Test
    fun allNulSsidIsHiddenNotANamedFleetRouter() {
        // Some APs hide their name by broadcasting zeroed bytes; on Android 13+ that can arrive as NULs.
        val nul = "\u0000\u0000\u0000\u0000\u0000\u0000"
        assertEquals(RouterSsidClass.HIDDEN, CivilianSsidFilter.classify(nul))
        assertFalse(CivilianSsidFilter.isCivilian(nul))
        val m = SignatureMatcher.matchDetailed(wifi("00:30:44:00:00:27", nul), rules)
        assertNotNull(m)
        assertFalse(m!!.hudOnly)
        assertEquals(ConfidenceLevel.MEDIUM, m.effectiveConfidence)
    }

    @Test
    fun patrolNameOnAGenericRouterIsNotSilencedAsAFleetRouter() {
        // The OUI alone would make this a HUD-only fleet router; the SSID is patrol name evidence.
        val m = SignatureMatcher.matchDetailed(wifi("00:30:44:00:00:28", "Axon-Fleet-12"), rules)
        assertNotNull(m)
        assertFalse(m!!.hudOnly)
        assertEquals(ConfidenceLevel.MEDIUM, m.effectiveConfidence)
        // A plain fleet name on the same OUI is still HUD-only.
        assertTrue(SignatureMatcher.matchDetailed(wifi("00:30:44:00:00:29", "Ops-Net"), rules)!!.hudOnly)
    }

    @Test
    fun olderCorInVehicleRouterFactoryNamesAlert() {
        for (ssid in listOf("IBR1100-a1b", "IBR1150-3c4-5g")) {
            val m = SignatureMatcher.matchDetailed(wifi("00:30:44:00:00:2A", ssid), rules)
            assertNotNull(ssid, m)
            assertFalse(ssid, m!!.hudOnly)
            assertEquals(ssid, ConfidenceLevel.MEDIUM, m.effectiveConfidence)
        }
    }

    @Test
    fun marshalsAndConstablesArePoliceButTheStoreIsNot() {
        // Dec 21 2026: "SeaMuniMarshal-35097" on a Cradlepoint at 60 mph on I-5 was a HUD-only fleet router.
        listOf(
            "SeaMuniMarshal-35097", "SEAMUNIMARSHAL", "US Marshals 4", "USMARSHALS", "Marshal_12",
            "Court Marshall 3", "Constable Pct 4", "Pct4Constables"
        ).forEach { assertEquals(it, RouterSsidClass.POLICE, CivilianSsidFilter.classify(it)) }
        // The retailer and similar words are not police.
        assertEquals(RouterSsidClass.OTHER_NAMED, CivilianSsidFilter.classify("Marshalls"))
        assertEquals(RouterSsidClass.OTHER_NAMED, CivilianSsidFilter.classify("Marshalls-1234"))
        assertEquals(RouterSsidClass.OTHER_NAMED, CivilianSsidFilter.classify("Marshall's"))
        assertEquals(RouterSsidClass.OTHER_NAMED, CivilianSsidFilter.classify("Marshaling Yard"))
        assertEquals(RouterSsidClass.CIVILIAN, CivilianSsidFilter.classify("Marshalls Guest"))
        // A fire marshal is fire service.
        assertEquals(RouterSsidClass.EMERGENCY_SERVICES, CivilianSsidFilter.classify("FireMarshal-2"))
        assertEquals(RouterSsidClass.EMERGENCY_SERVICES, CivilianSsidFilter.classify("Fire Marshal"))

        val m = SignatureMatcher.matchDetailed(wifi("00:30:44:00:00:2B", "SeaMuniMarshal-35097"), rules)
        assertNotNull(m)
        assertFalse(m!!.hudOnly)
        assertEquals(ConfidenceLevel.MEDIUM, m.effectiveConfidence)
    }

    @Test
    fun apparatusRoutersAreEmergencyServicesByName() {
        // Dec 21 2026 fire apparatus routers: the word "apparatus" alone now classifies them.
        listOf("PSF-Apparatus", "EFD-Apparatus", "KCFD20-Mobile", "Apparatus 12").forEach {
            assertEquals(it, RouterSsidClass.EMERGENCY_SERVICES, CivilianSsidFilter.classify(it))
        }
        val m = SignatureMatcher.matchDetailed(wifi("00:30:44:00:00:2C", "PSF-Apparatus"), rules)
        assertNotNull(m)
        assertTrue(m!!.hudOnly)
        assertEquals(SignatureMatcher.EMERGENCY_ROUTER_LABEL, m.rule.label)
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
        assertEquals("my-shuttle-watch", SignatureMatcher.matchDetailed(wifi("50:13:9D:00:00:F4", "Shuttle WiFi"), listOf(custom))?.rule?.id)
    }
}
