package com.sentinelr8.domain.signatures

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultSignatureCatalogTest {

    private val defaultRules = DefaultSignatureCatalog.defaultRules

    @Test
    fun matchesAxonBleByName() {
        val obs = RawSignalObservation(
            macOrId = "AA:BB:CC:11:22:33",
            nameOrSsid = "Axon Body 4-X99",
            rssi = -64,
            source = SignalSource.BLE
        )
        val match = SignatureMatcher.match(obs, defaultRules)
        assertNotNull(match)
        assertEquals("axon_signal_ble", match?.id)
        assertEquals(ThreatCategory.MOBILE_PATROL_BLE, match?.category)
        assertEquals(ConfidenceLevel.HIGH, match?.baseConfidence)
    }

    @Test
    fun matchesAxonBleByShort32BitAndFullServiceUuid() {
        val short16Obs = RawSignalObservation(
            macOrId = "12:34:56:78:9A:BC",
            nameOrSsid = null,
            rssi = -70,
            source = SignalSource.BLE,
            serviceUuids = listOf("0000fe6c-0000-1000-8000-00805f9b34fb")
        )
        assertEquals("axon_signal_ble", SignatureMatcher.match(short16Obs, defaultRules)?.id)

        val fc81Obs = RawSignalObservation(
            macOrId = "12:34:56:78:9A:BD",
            nameOrSsid = null,
            rssi = -72,
            source = SignalSource.BLE,
            serviceUuids = listOf("0000FC81-0000-1000-8000-00805F9B34FB")
        )
        assertEquals("axon_signal_ble", SignatureMatcher.match(fc81Obs, defaultRules)?.id)

        // 32-bit UUID expansion support
        val custom32Rule = SignatureRule(
            id = "custom_32bit_uuid",
            label = "Custom 32-bit UUID",
            vendor = "Test",
            category = ThreatCategory.CUSTOM,
            baseConfidence = ConfidenceLevel.HIGH,
            bleServiceUuids = listOf("12345678")
        )
        val obs32 = RawSignalObservation(
            macOrId = "12:34:56:78:9A:BE",
            nameOrSsid = null,
            rssi = -71,
            source = SignalSource.BLE,
            serviceUuids = listOf("12345678-0000-1000-8000-00805f9b34fb")
        )
        assertEquals("custom_32bit_uuid", SignatureMatcher.match(obs32, listOf(custom32Rule))?.id)
    }

    @Test
    fun matchesDualRadioAxonWifiByOuiAndRegex() {
        val axonWifiOui = RawSignalObservation(
            macOrId = "00:25:DF:11:22:33",
            nameOrSsid = null,
            rssi = -76,
            source = SignalSource.WIFI,
            frequencyMhz = 5180
        )
        val match = SignatureMatcher.match(axonWifiOui, defaultRules)
        assertNotNull(match)
        assertEquals("axon_signal_ble", match?.id)
        assertEquals(ConfidenceLevel.HIGH, match?.baseConfidence)

        val axonOutpost = RawSignalObservation(
            macOrId = "AA:BB:CC:11:22:34",
            nameOrSsid = "Axon-Outpost-04",
            rssi = -80,
            source = SignalSource.WIFI
        )
        assertEquals("axon_signal_ble", SignatureMatcher.match(axonOutpost, defaultRules)?.id)
    }

    @Test
    fun axonOfficeAndLabSsidsDoNotMatchButAxonHardwareStillDoes() {
        // Dec 21 2026: Axon corporate / lab APs on OUI 48:00:20 (also used by car-wash APs).
        listOf(
            "Axon_Guest", "Axon_Corp", "Axon_Corporate", "Axon_Open", "Axon_Dev", "Axon_VR_Test1",
            "AXON-GUEST", "Axon Office", "Axon_IoT", "Axon-Lab", "Axon_WiFi", "AxonTest", "Axon_Test"
        ).forEach { ssid ->
            for (source in listOf(SignalSource.WIFI, SignalSource.BLE)) {
                val hit = SignatureMatcher.match(
                    RawSignalObservation(macOrId = "48:00:20:12:34:56", nameOrSsid = ssid, rssi = -60, source = source),
                    defaultRules
                )
                assertNull("'$ssid' ($source) should not match, got ${hit?.id}", hit)
            }
        }
        // Real Axon units: OUI 00:25:DF with a hidden SSID, and the OUI wins even with an office name.
        assertEquals(
            "axon_signal_ble",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:25:DF:44:55:66", nameOrSsid = null, rssi = -70, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        assertEquals(
            "axon_signal_ble",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:25:DF:44:55:67", nameOrSsid = "", rssi = -70, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        assertEquals(
            "axon_signal_ble",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:25:DF:44:55:68", nameOrSsid = "Axon_Guest", rssi = -70, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        // Device names (not office words) still match by name, including ones that start with an
        // excluded short word.
        listOf("Axon Body 4-X99", "Axon-Fleet-12", "Axon_Device_7", "Axon-Openview", "Axon-12", "Axon").forEach { name ->
            assertEquals(
                name,
                "axon_signal_ble",
                SignatureMatcher.match(
                    RawSignalObservation(macOrId = "02:00:00:00:00:03", nameOrSsid = name, rssi = -60, source = SignalSource.BLE),
                    defaultRules
                )?.id
            )
        }
    }

    @Test
    fun matchesCradlepointWifiByOuiCaseInsensitive() {
        val obs = RawSignalObservation(
            macOrId = "00:30:44:ab:cd:ef",
            nameOrSsid = "HiddenUnit-12",
            rssi = -72,
            source = SignalSource.WIFI,
            frequencyMhz = 5180
        )
        val match = SignatureMatcher.match(obs, defaultRules)
        assertNotNull(match)
        assertEquals("cradlepoint_router", match?.id)
        assertEquals(ThreatCategory.MOBILE_PATROL_ROUTER, match?.category)
        assertEquals(ConfidenceLevel.MEDIUM, match?.baseConfidence)
    }

    @Test
    fun matchesFlockSafetyAlprByOuiUuidAndSsid() {
        val ouiObs = RawSignalObservation(
            macOrId = "B4:1E:52:01:02:03",
            nameOrSsid = "",
            rssi = -68,
            source = SignalSource.WIFI
        )
        val ouiMatch = SignatureMatcher.match(ouiObs, defaultRules)
        assertNotNull(ouiMatch)
        assertEquals("flock_safety_alpr", ouiMatch?.id)
        assertEquals(ThreatCategory.FIXED_ALPR, ouiMatch?.category)

        val uuidObs = RawSignalObservation(
            macOrId = "DE:AD:BE:EF:00:02",
            nameOrSsid = null,
            rssi = -74,
            source = SignalSource.BLE,
            serviceUuids = listOf("e8ccbb38-9532-46a8-9fe5-1814df172e6f")
        )
        assertEquals("flock_safety_alpr", SignatureMatcher.match(uuidObs, defaultRules)?.id)

        val bleObs = RawSignalObservation(
            macOrId = "DE:AD:BE:EF:00:01",
            nameOrSsid = "FS-8A9B2C",
            rssi = -75,
            source = SignalSource.BLE
        )
        val bleMatch = SignatureMatcher.match(bleObs, defaultRules)
        assertNotNull(bleMatch)
        assertEquals("flock_safety_alpr", bleMatch?.id)

        val flockBatteryMfg = RawSignalObservation(
            macOrId = "DE:AD:BE:EF:00:03",
            nameOrSsid = null,
            rssi = -81,
            source = SignalSource.BLE,
            manufacturerIds = listOf(0x09C8)
        )
        val batteryMatch = SignatureMatcher.match(flockBatteryMfg, defaultRules)
        assertNotNull(batteryMatch)
        assertEquals("flock_battery_ble", batteryMatch?.id)
        // 0x09C8 is registered to XUNTONG (a generic BLE module maker), not Flock: LOW on its own.
        assertEquals(ConfidenceLevel.LOW, batteryMatch?.baseConfidence)
        assertEquals(ThreatCategory.FIXED_ALPR, batteryMatch?.category)
    }

    @Test
    fun rejectsKnownFalsePositiveOuisUuidsAndManufacturerIds() {
        // Logitech FE61 UUID
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "AA:BB:CC:DD:EE:01",
                    nameOrSsid = null,
                    rssi = -60,
                    source = SignalSource.BLE,
                    serviceUuids = listOf("0000FE61-0000-1000-8000-00805F9B34FB")
                ),
                defaultRules
            )
        )
        // Android/Samsung Nearby UUID
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "AA:BB:CC:DD:EE:02",
                    nameOrSsid = null,
                    rssi = -60,
                    source = SignalSource.BLE,
                    serviceUuids = listOf("A49EAA15-CB06-495C-9F4F-BB80A90CDF00")
                ),
                defaultRules
            )
        )
        // Cambium 00:04:56 & Cisco 00:24:97
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "00:04:56:11:22:33",
                    nameOrSsid = "ISP-Backhaul",
                    rssi = -65,
                    source = SignalSource.WIFI
                ),
                defaultRules
            )
        )
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "00:24:97:11:22:33",
                    nameOrSsid = "Corp-Cisco-AP",
                    rssi = -65,
                    source = SignalSource.WIFI
                ),
                defaultRules
            )
        )
        // Tokyo Electron Device 0x04EC
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "6E:11:22:33:44:55",
                    nameOrSsid = null,
                    rssi = -73,
                    source = SignalSource.BLE,
                    manufacturerIds = listOf(0x04EC)
                ),
                defaultRules
            )
        )
        // WatchGuard commercial firewall 00:90:7F
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "00:90:7F:AA:BB:CC",
                    nameOrSsid = "Office-Guest",
                    rssi = -62,
                    source = SignalSource.WIFI
                ),
                defaultRules
            )
        )
        // iControl smart-home 00:1A:DD
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "00:1A:DD:11:22:33",
                    nameOrSsid = "HomeSecurity",
                    rssi = -68,
                    source = SignalSource.WIFI
                ),
                defaultRules
            )
        )
        // Silicon Labs IoT OUIs (previously false-positive Flock)
        for (mac in listOf("58:8E:81:01:02:03", "EC:1B:BD:01:02:03", "CC:CC:CC:01:02:03")) {
            assertNull(
                "Expected $mac to be rejected",
                SignatureMatcher.match(
                    RawSignalObservation(
                        macOrId = mac,
                        nameOrSsid = "",
                        rssi = -68,
                        source = SignalSource.WIFI
                    ),
                    defaultRules
                )
            )
        }
        // Consumer Panasonic TVs 00:80:45 & 08:00:23
        for (mac in listOf("00:80:45:11:22:33", "08:00:23:11:22:33")) {
            assertNull(
                "Expected $mac to be rejected",
                SignatureMatcher.match(
                    RawSignalObservation(
                        macOrId = mac,
                        nameOrSsid = "LivingRoom-TV",
                        rssi = -60,
                        source = SignalSource.WIFI
                    ),
                    defaultRules
                )
            )
        }
    }

    @Test
    fun matches28BitRadarLightbarAndNineStatePatrolSignatures() {
        // Stalker Radar 28-bit MA-M 1C:82:59:D
        assertEquals(
            "radar_lightbar_ble",
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "1C:82:59:D4:12:34",
                    nameOrSsid = null,
                    rssi = -78,
                    source = SignalSource.BLE
                ),
                defaultRules
            )?.id
        )
        // Non-matching nibble under 1C:82:59 should NOT match Stalker Radar
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "1C:82:59:A4:12:34",
                    nameOrSsid = null,
                    rssi = -78,
                    source = SignalSource.BLE
                ),
                defaultRules
            )
        )
        // Kustom Signals 28-bit MA-M 58:E8:76:C
        assertEquals(
            "radar_lightbar_ble",
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "58:E8:76:C1:22:33",
                    nameOrSsid = null,
                    rssi = -76,
                    source = SignalSource.WIFI
                ),
                defaultRules
            )?.id
        )
        // Federal Signal 28-bit MA-M 08:3C:03:0
        assertEquals(
            "radar_lightbar_ble",
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "08:3C:03:0F:AA:BB",
                    nameOrSsid = null,
                    rssi = -74,
                    source = SignalSource.BLE
                ),
                defaultRules
            )?.id
        )
        // WatchGuard Video LLC 00:1D:96
        assertEquals(
            "watchguard_video",
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "00:1D:96:11:22:33",
                    nameOrSsid = null,
                    rssi = -72,
                    source = SignalSource.WIFI
                ),
                defaultRules
            )?.id
        )
        // Verified Motorola Solutions OUI 4C:CC:34
        assertEquals(
            "motorola_solutions_wifi",
            SignatureMatcher.match(
                RawSignalObservation(
                    macOrId = "4C:CC:34:11:22:33",
                    nameOrSsid = null,
                    rssi = -75,
                    source = SignalSource.WIFI
                ),
                defaultRules
            )?.id
        )
        // Utility 00:16:ED, Digital Ally 00:23:BD, Safe Fleet/Safety Vision E4:1E:0A:B, Pro-Vision 9C:83:BF, i-PRO D4:2D:C5
        assertEquals(
            "utility_bodyworn_ble",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:16:ED:11:22:33", nameOrSsid = null, rssi = -75, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        assertEquals(
            "digital_ally_video",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:23:BD:11:22:33", nameOrSsid = null, rssi = -75, source = SignalSource.BLE),
                defaultRules
            )?.id
        )
        assertEquals(
            "safefleet_coban_video",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "E4:1E:0A:B1:22:33", nameOrSsid = null, rssi = -75, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        // 00:1B:C5:0B:4 is registered to "Coban Srl" (an unrelated company), so it must not match.
        assertNull(
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:1B:C5:0B:49:11", nameOrSsid = null, rssi = -75, source = SignalSource.WIFI),
                defaultRules
            )
        )
        assertEquals(
            "provision_video",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "9C:83:BF:11:22:33", nameOrSsid = null, rssi = -75, source = SignalSource.BLE),
                defaultRules
            )?.id
        )
        assertEquals(
            "ipro_arbitrator",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "D4:2D:C5:11:22:33", nameOrSsid = null, rssi = -75, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        // Peplink verified OUI, Digi, Genetec AutoVu, Leonardo ELSAG, Verkada
        assertEquals(
            "peplink_router",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "10:56:CA:11:22:33", nameOrSsid = null, rssi = -77, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        assertEquals(
            "digi_router",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:40:9D:11:22:33", nameOrSsid = null, rssi = -77, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        assertEquals(
            "genetec_autovu_alpr",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:50:C2:BE:71:23", nameOrSsid = null, rssi = -77, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        assertEquals(
            "leonardo_elsag_alpr",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "00:40:DE:11:22:33", nameOrSsid = null, rssi = -77, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
        assertEquals(
            "verkada_surveillance",
            SignatureMatcher.match(
                RawSignalObservation(macOrId = "E0:A7:00:11:22:33", nameOrSsid = null, rssi = -77, source = SignalSource.WIFI),
                defaultRules
            )?.id
        )
    }

    @Test
    fun ignoresBenignConsumerDevices() {
        val wifiObs = RawSignalObservation(
            macOrId = "AA:BB:CC:DD:EE:FF",
            nameOrSsid = "HomeMesh-5G",
            rssi = -55,
            source = SignalSource.WIFI
        )
        assertNull(SignatureMatcher.match(wifiObs, defaultRules))

        val bleObs = RawSignalObservation(
            macOrId = "11:22:33:44:55:66",
            nameOrSsid = "Pixel Buds Pro",
            rssi = -60,
            source = SignalSource.BLE
        )
        assertNull(SignatureMatcher.match(bleObs, defaultRules))
    }

    @Test
    fun respectsDisabledRulesAndSupportsCustomManufacturerId() {
        val customRule = SignatureRule(
            id = "custom_test_ble",
            label = "Custom Patrol Beacon",
            vendor = "Custom",
            category = ThreatCategory.CUSTOM,
            baseConfidence = ConfidenceLevel.HIGH,
            bleManufacturerIds = listOf(0x1337),
            isCustom = true,
            enabled = true
        )
        val obs = RawSignalObservation(
            macOrId = "01:02:03:04:05:06",
            nameOrSsid = null,
            rssi = -65,
            source = SignalSource.BLE,
            manufacturerIds = listOf(0x1337)
        )
        val matched = SignatureMatcher.match(obs, defaultRules + customRule)
        assertNotNull(matched)
        assertEquals("custom_test_ble", matched?.id)

        val disabled = SignatureMatcher.match(obs, defaultRules + customRule.copy(enabled = false))
        assertNull(disabled)
    }

    @Test
    fun matchesNamelessAxonByManufacturerIdServiceUuidAndOui() {
        val mfgObs = RawSignalObservation(
            macOrId = "7A:12:34:56:78:90", // randomized BLE MAC, no name
            nameOrSsid = null,
            rssi = -76,
            source = SignalSource.BLE,
            manufacturerIds = listOf(0x034D)
        )
        assertEquals("axon_signal_ble", SignatureMatcher.match(mfgObs, defaultRules)?.id)

        val fe6bObs = RawSignalObservation(
            macOrId = "7A:12:34:56:78:91",
            nameOrSsid = null,
            rssi = -78,
            source = SignalSource.BLE,
            serviceUuids = listOf("0000FE6B-0000-1000-8000-00805F9B34FB")
        )
        assertEquals("axon_signal_ble", SignatureMatcher.match(fe6bObs, defaultRules)?.id)

        val ouiObs = RawSignalObservation(
            macOrId = "00:25:DF:AA:BB:CC",
            nameOrSsid = null,
            rssi = -74,
            source = SignalSource.BLE
        )
        assertEquals("axon_signal_ble", SignatureMatcher.match(ouiObs, defaultRules)?.id)

        val bwcObs = RawSignalObservation(
            macOrId = "7A:12:34:56:78:92",
            nameOrSsid = "BWCDEVICE",
            rssi = -75,
            source = SignalSource.BLE
        )
        assertEquals("axon_signal_ble", SignatureMatcher.match(bwcObs, defaultRules)?.id)
    }

    @Test
    fun matchesExpandedPatrolAndFlockSignatures() {
        val flockOfficialOui = RawSignalObservation(
            macOrId = "B4:1E:52:11:22:33",
            nameOrSsid = "",
            rssi = -70,
            source = SignalSource.WIFI
        )
        assertEquals("flock_safety_alpr", SignatureMatcher.match(flockOfficialOui, defaultRules)?.id)

        val flockBattery = RawSignalObservation(
            macOrId = "DE:AD:BE:EF:11:22",
            nameOrSsid = "FS Ext Battery",
            rssi = -77,
            source = SignalSource.BLE
        )
        assertEquals("flock_safety_alpr", SignatureMatcher.match(flockBattery, defaultRules)?.id)

        val cradlepointNewOui = RawSignalObservation(
            macOrId = "00:E0:1C:44:55:66",
            nameOrSsid = null,
            rssi = -71,
            source = SignalSource.WIFI
        )
        assertEquals("cradlepoint_router", SignatureMatcher.match(cradlepointNewOui, defaultRules)?.id)

        val sierraNewOui = RawSignalObservation(
            macOrId = "84:DB:2F:77:88:99",
            nameOrSsid = null,
            rssi = -79,
            source = SignalSource.WIFI
        )
        assertEquals("sierra_airlink_router", SignatureMatcher.match(sierraNewOui, defaultRules)?.id)
    }

    @Test
    fun everydayNamesFromTheFieldDoNotMatch() {
        // Real-world names that matched the old unanchored regexes.
        val wifiNames = listOf(
            "HelpRequest", "Kelpr-Guest", "ALPRazolam", "Fleetwood RV", "FleetPass", "AB3 Speaker",
            "WatchGuard", "MDTechWiFi", "AmdTV", "R7000", "R6400 Home", "E1200", "Flocktown Cafe",
            "Penguin42", "Edge HD TV", "Focus H2", "SmartReach", "Coban HQ", "EVO HD Cam", "bc-03 bike",
            "NETGEAR38", "xfinitywifi", "DIRECT-roku-123", "Starbucks WiFi", "Tesla Model 3"
        )
        for (name in wifiNames) {
            for (source in listOf(SignalSource.WIFI, SignalSource.BLE)) {
                val hit = SignatureMatcher.match(
                    RawSignalObservation(macOrId = "02:00:00:00:00:01", nameOrSsid = name, rssi = -60, source = source),
                    defaultRules
                )
                assertNull("'$name' ($source) should not match, got ${hit?.id}", hit)
            }
        }
    }

    @Test
    fun builtInNameOnlyMatchesAreDowngradedAndEvidenceIsReported() {
        val obs = RawSignalObservation(macOrId = "02:00:00:00:00:02", nameOrSsid = "Axon-Body-4", rssi = -60, source = SignalSource.BLE)
        val result = SignatureMatcher.matchDetailed(obs, defaultRules)
        assertNotNull(result)
        assertEquals(com.sentinelr8.domain.model.MatchEvidence.NAME, result!!.evidence)
        assertEquals(
            SignatureMatcher.confidenceRank(result.rule.baseConfidence) - 1,
            SignatureMatcher.confidenceRank(result.effectiveConfidence)
        )

        val byMfg = SignatureMatcher.matchDetailed(
            obs.copy(nameOrSsid = null, manufacturerIds = listOf(0x034D)), defaultRules
        )
        assertEquals(com.sentinelr8.domain.model.MatchEvidence.MANUFACTURER_ID, byMfg?.evidence)
        assertEquals(byMfg?.rule?.baseConfidence, byMfg?.effectiveConfidence)
    }

    @Test
    fun ouiIsIgnoredForRandomBleAddresses() {
        val publicAddr = RawSignalObservation(macOrId = "00:30:44:11:22:33", nameOrSsid = null, rssi = -60, source = SignalSource.BLE)
        val randomAddr = publicAddr.copy(isRandomAddress = true)
        val rules = listOf(
            SignatureRule(
                id = "oui-rule", label = "OUI", vendor = "v", category = ThreatCategory.MOBILE_PATROL_ROUTER,
                baseConfidence = ConfidenceLevel.MEDIUM, ouiPrefixes = listOf("00:30:44")
            )
        )
        assertEquals("oui-rule", SignatureMatcher.match(publicAddr, rules)?.id)
        assertNull("A random address has no real OUI", SignatureMatcher.match(randomAddr, rules))
    }

    @Test
    fun validatesUserInput() {
        assertNull(SignatureMatcher.validateRegex("(?i)^unit[-_ ]?[0-9]+$"))
        assertNotNull(SignatureMatcher.validateRegex("(unclosed"))
        assertEquals("003044", SignatureMatcher.normalizeOuiPrefix("00:30:44"))
        assertEquals("E41E0AB", SignatureMatcher.normalizeOuiPrefix("e4-1e-0a-b"))
        assertNull(SignatureMatcher.normalizeOuiPrefix("00:30"))
        assertNull(SignatureMatcher.normalizeOuiPrefix("zz:zz:zz"))
    }

    @Test
    fun everyBuiltInRegexCompilesAndIdsAreUnique() {
        val ids = defaultRules.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(ids.toSet(), DefaultSignatureCatalog.defaultRuleIds)
        defaultRules.forEach { rule ->
            // Built-ins must compile; the conservative nested-repetition check is for user input only.
            rule.ssidOrNameRegex?.let { assertNull(rule.id, runCatching { Regex(it) }.exceptionOrNull()) }
        }
    }

    @Test
    fun cradlepointEnterpriseBranchModelsDowngradeToFleetWhileRuggedModelsStayMedium() {
        // Office/branch models (E110, E300, IBR200) should classify as OTHER_NAMED (LOW, hudOnly).
        for (ssid in listOf("E110-1b3", "E300-378-5g", "IBR200-328")) {
            val res = SignatureMatcher.matchDetailed(
                RawSignalObservation(macOrId = "00:30:44:00:00:10", nameOrSsid = ssid, rssi = -78, source = SignalSource.WIFI),
                defaultRules
            )
            assertNotNull(ssid, res)
            assertEquals(ssid, ConfidenceLevel.LOW, res!!.effectiveConfidence)
            assertEquals(ssid, true, res.hudOnly)
        }
        // Ruggedized vehicle models stay MEDIUM and audible.
        for (ssid in listOf("IBR600-a1b", "IBR900-fa6", "IBR1700-a1b", "R920-541", "R920-541-5g", "R1900-5G-c3d", "S700-123")) {
            val res = SignatureMatcher.matchDetailed(
                RawSignalObservation(macOrId = "00:30:44:00:00:20", nameOrSsid = ssid, rssi = -74, source = SignalSource.WIFI),
                defaultRules
            )
            assertNotNull(ssid, res)
            assertEquals(ssid, ConfidenceLevel.MEDIUM, res!!.effectiveConfidence)
            assertEquals(ssid, false, res.hudOnly)
        }
    }

    @Test
    fun userCivilianSsidsSuppressAllNonCustomPatrolRouterWifiRulesIncludingNameOnly() {
        val muted = setOf(
            CivilianSsidFilter.normalizeUserSsid("Patrol-WiFi"),
            CivilianSsidFilter.normalizeUserSsid("Toughbook-55"),
            CivilianSsidFilter.normalizeUserSsid("IBR900-fa6"),
            CivilianSsidFilter.normalizeUserSsid("Moto-Patrol-1")
        )
        val cases = listOf(
            RawSignalObservation("02:00:00:00:00:11", "Patrol-WiFi", -65, SignalSource.WIFI),
            RawSignalObservation("02:00:00:00:00:12", "Toughbook-55", -68, SignalSource.WIFI),
            RawSignalObservation("02:00:00:00:00:13", "IBR900-fa6", -70, SignalSource.WIFI),
            RawSignalObservation("4C:CC:34:00:00:14", "Moto-Patrol-1", -70, SignalSource.WIFI)
        )
        for (obs in cases) {
            assertNotNull("Should match before mute: ${obs.nameOrSsid}", SignatureMatcher.matchDetailed(obs, defaultRules))
            assertNull("Should suppress after mute: ${obs.nameOrSsid}", SignatureMatcher.matchDetailed(obs, defaultRules, muted))
        }
    }

    @Test
    fun nestedUnboundedRepetitionIsRejectedButOrdinaryPatternsPass() {
        listOf("(a+)+$", "(a*)*", "^(x|y+)*z", "((ab)+)+", "(\\w+){2,}", "([a-z]+)*\\d").forEach {
            assertNotNull("should reject $it", SignatureMatcher.validateRegex(it))
        }
        listOf(
            "(?i)^unit[-_ ]?[0-9]+$", "(ab)+", "(a+)?", "(a+){2}", "\\(a+\\)+", "[(a+)]+",
            "(?i)(patrol|sheriff)[ -]?\\d+", "^(IBR900|R920)-[0-9a-f]{3}$"
        ).forEach { assertNull("should accept $it", SignatureMatcher.validateRegex(it)) }
    }

    @Test
    fun aSavedCustomRuleWithNestedRepetitionIsNotRunButTheSamePatternBuiltInWould() {
        fun rule(custom: Boolean) = SignatureRule(
            id = if (custom) "custom_nested" else "builtin_like", label = "Nested", vendor = "Test",
            category = ThreatCategory.CUSTOM, baseConfidence = ConfidenceLevel.MEDIUM,
            ssidOrNameRegex = "^(unit-[0-9]+)+$", allowedSources = setOf(SignalSource.WIFI), isCustom = custom
        )
        val obs = RawSignalObservation(macOrId = "02:11:22:33:44:55", nameOrSsid = "unit-12", rssi = -60,
            source = SignalSource.WIFI, timestampMs = 1L)
        assertNull(SignatureMatcher.match(obs, listOf(rule(custom = true))))
        assertEquals("builtin_like", SignatureMatcher.match(obs, listOf(rule(custom = false)))?.id)
    }
}
