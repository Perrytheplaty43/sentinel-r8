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
    fun matchesAxonBleByShortOrFullServiceUuid() {
        val obs = RawSignalObservation(
            macOrId = "12:34:56:78:9A:BC",
            nameOrSsid = null,
            rssi = -70,
            source = SignalSource.BLE,
            serviceUuids = listOf("0000fe61-0000-1000-8000-00805f9b34fb")
        )
        val match = SignatureMatcher.match(obs, defaultRules)
        assertNotNull(match)
        assertEquals("axon_signal_ble", match?.id)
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
    fun matchesFlockSafetyAlprByOuiAndSsid() {
        val ouiObs = RawSignalObservation(
            macOrId = "58:8E:81:01:02:03",
            nameOrSsid = "",
            rssi = -68,
            source = SignalSource.WIFI
        )
        val ouiMatch = SignatureMatcher.match(ouiObs, defaultRules)
        assertNotNull(ouiMatch)
        assertEquals("flock_safety_alpr", ouiMatch?.id)
        assertEquals(ThreatCategory.FIXED_ALPR, ouiMatch?.category)

        val bleObs = RawSignalObservation(
            macOrId = "DE:AD:BE:EF:00:01",
            nameOrSsid = "FS-8A9B2C",
            rssi = -75,
            source = SignalSource.BLE
        )
        val bleMatch = SignatureMatcher.match(bleObs, defaultRules)
        assertNotNull(bleMatch)
        assertEquals("flock_safety_alpr", bleMatch?.id)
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
        val motoMfg = RawSignalObservation(
            macOrId = "6E:11:22:33:44:55",
            nameOrSsid = null,
            rssi = -73,
            source = SignalSource.BLE,
            manufacturerIds = listOf(0x04EC)
        )
        assertEquals("motorola_apx_watchguard_ble", SignatureMatcher.match(motoMfg, defaultRules)?.id)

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
}
