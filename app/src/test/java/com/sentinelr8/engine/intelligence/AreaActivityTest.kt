package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.domain.signatures.SignatureMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaActivityTest {
    private val rules = DefaultSignatureCatalog.defaultRules

    private fun ble(mac: String = "7A:00:00:00:00:01", name: String? = null, mfg: Int? = null, uuid: String? = null, ts: Long = 0L) =
        RawSignalObservation(
            macOrId = mac, nameOrSsid = name, rssi = -60, source = SignalSource.BLE,
            serviceUuids = listOfNotNull(uuid), manufacturerIds = listOfNotNull(mfg), timestampMs = ts
        )
    private fun wifi(mac: String, name: String?) =
        RawSignalObservation(macOrId = mac, nameOrSsid = name, rssi = -60, source = SignalSource.WIFI, timestampMs = 0L)

    private fun carried(obs: RawSignalObservation, using: List<SignatureRule> = rules): Boolean {
        val match = SignatureMatcher.matchDetailed(obs, using) ?: error("no rule matches $obs")
        return CarriedDevices.mayBeCarried(obs, match.rule)
    }

    @Test
    fun bodyCamerasSidearmsAndTasersAreCarried() {
        assertTrue(carried(ble(name = "Axon-Body-4")))
        assertTrue(carried(ble(name = "AB4-X6031234")))
        assertTrue(carried(ble(name = "Signal Sidearm")))
        assertTrue(carried(ble(name = "TASER 7")))
        assertTrue(carried(ble(name = "BodyWorn 12")))
        assertTrue(carried(ble(name = "MOTO V300")))
        assertTrue(carried(ble(name = "APX 8000")))
        assertTrue(carried(ble(name = "FirstVu HD")))
        assertTrue(carried(wifi("AA:BB:CC:00:00:01", "BC-04-A1B2C3")))
        assertTrue(carried(wifi("AA:BB:CC:00:00:01", "BodyWorn-Dock")))
    }

    @Test
    fun aMakerOfBothKindsIsCarriedUnlessTheNameProvesOtherwise() {
        assertTrue("address block only", carried(ble(mac = "00:25:DF:12:34:56")))
        assertTrue("company id only", carried(ble(mfg = 0x034D)))
        assertTrue("service only", carried(ble(uuid = "FE6B")))
        assertFalse(carried(ble(mac = "00:25:DF:12:34:56", name = "Axon Fleet 3")))
        assertFalse(carried(ble(name = "Signal Vehicle")))
    }

    @Test
    fun carEquipmentRoutersAndCamerasAreNotCarried() {
        assertFalse(carried(ble(mac = "1C:82:59:D0:00:01")))
        assertFalse(carried(ble(name = "Whelen CenCom")))
        assertFalse(carried(wifi("00:30:44:11:22:33", null)))
        assertFalse(carried(wifi("B4:1E:52:11:22:33", null)))
    }

    /** A new patrol BLE rule must be placed on one side on purpose, not slip through as a car. */
    @Test
    fun everyPatrolBleRuleIsClassified() {
        val vehicleOnly = setOf("radar_lightbar_ble")
        rules.filter { it.category == ThreatCategory.MOBILE_PATROL_BLE && it.id !in vehicleOnly }.forEach { rule ->
            assertTrue(rule.id, CarriedDevices.mayBeCarried(ble(), rule))
        }
    }

    /** Portable radios and body cameras under rules that mostly find cars. */
    @Test
    fun portableRadiosAndGetacBodyCamerasAreCarried() {
        assertTrue(carried(wifi("00:04:7D:11:22:33", null)))
        assertTrue(carried(ble(mac = "4C:CC:34:11:22:33")))
        for (name in listOf("MOTOTRBO R7", "APX-WiFi", "Astro 25")) assertTrue(name, carried(ble(name = name)))
        assertTrue(carried(ble(name = "Getac-BC-04")))
        assertFalse(carried(wifi("00:04:7D:11:22:33", "MotoPatrol-12")))
        assertFalse(carried(wifi("7A:00:00:00:00:02", "Getac-MDT-12")))
    }

    @Test
    fun aCustomRuleIsNoWayAround() {
        fun custom(oui: String? = null, regex: String? = null) = SignatureRule(
            id = "mine", label = "Mine", vendor = "", category = ThreatCategory.CUSTOM,
            baseConfidence = ConfidenceLevel.HIGH, ouiPrefixes = listOfNotNull(oui), ssidOrNameRegex = regex, isCustom = true
        )
        assertTrue(carried(ble(mac = "00:25:DF:12:34:56"), listOf(custom(oui = "00:25:DF"))))
        assertTrue(carried(ble(name = "Jones BWC"), listOf(custom(regex = "Jones"))))
        assertFalse(carried(ble(mac = "AA:BB:CC:12:34:56"), listOf(custom(oui = "AA:BB:CC"))))
    }

    @Test
    fun aHeldBackRadioNeverBecomesATrack() {
        val signals = mutableListOf<Long>()
        val engine = ThreatFusionEngine(
            areaOnly = { obs, match -> CarriedDevices.mayBeCarried(obs, match.rule) },
            onAreaSignal = { ts, _ -> signals += ts }
        )
        val settings = SentinelSettings()
        for (t in 1L..5L) {
            engine.ingest(ble(name = "Axon-Body-4", ts = t * 1000), settings, rules, 47.0, -122.0, speedMph = 40f)
        }
        assertEquals(5, signals.size)
        val snap = engine.evaluate(settings = settings, lockouts = emptyList(), currentLat = 47.0, currentLng = -122.0, speedMph = 40f, nowMs = 5_000L)
        assertTrue(snap.activeThreats.isEmpty())
    }

    // ---------------------------------------------------------------- the notice

    private val lat = 47.0
    private val lng = -122.0
    /** About 1,110 m per 0.01 degree of latitude. */
    private fun AreaActivityMonitor.at(ms: Long, speed: Float = 40f, dLat: Double = 0.0, conf: ConfidenceLevel = ConfidenceLevel.HIGH, fresh: Boolean = true) =
        onSignal(ms, conf, speed, fresh, lat + dLat, lng, ms)

    @Test
    fun twoPacketsAtDrivingSpeedGiveOneNoticeOfFixedLength() {
        val m = AreaActivityMonitor()
        assertFalse(m.at(0))
        assertTrue(m.at(1_000))
        for (t in 2_000L..60_000L step 1_000L) assertFalse("still heard at $t", m.at(t))
        assertTrue(m.isShowing(20_000))
        assertFalse("ends although the signal goes on", m.isShowing(22_000))
    }

    @Test
    fun nothingOnFootOrWithoutAPosition() {
        val m = AreaActivityMonitor()
        for (t in 0L..30_000L step 1_000L) assertFalse(m.at(t, speed = 6f))
        for (t in 31_000L..60_000L step 1_000L) assertFalse(m.at(t, fresh = false))
        assertFalse(m.isShowing(60_000))
        assertFalse("slow packets do not count toward the first driving one", m.at(61_000))
    }

    @Test
    fun circlingTheBlockGivesNothingMore() {
        val m = AreaActivityMonitor()
        m.at(0); assertTrue(m.at(1_000))
        for (lap in 1..8) {
            val t = lap * 180_000L
            m.at(t, dLat = 0.003); assertFalse("lap $lap", m.at(t + 1_000, dLat = 0.003))
        }
        m.at(600_000L * 3, dLat = 0.02)
        assertTrue("a different area", m.at(600_000L * 3 + 1_000, dLat = 0.02))
    }

    @Test
    fun weakGuessesAndRepeatedCachedResultsDoNotCount() {
        val m = AreaActivityMonitor()
        for (t in 0L..5_000L step 1_000L) assertFalse(m.at(t, conf = ConfidenceLevel.LOW))
        assertFalse(m.onSignal(10_000, ConfidenceLevel.HIGH, 40f, true, lat, lng, 10_000))
        assertFalse("same packet again", m.onSignal(10_000, ConfidenceLevel.HIGH, 40f, true, lat, lng, 12_000))
    }

    @Test
    fun theWordsSayNothingAboutAPersonOrADevice() {
        assertEquals("Police activity nearby", AreaActivityMonitor.PHRASE)
        val labels = CarriedDevices.inCarLabels(rules).joinToString { it.label + " " + it.spokenLabel }.lowercase()
        listOf("body", "sidearm", "taser", "worn").forEach { assertFalse(it, it in labels) }
    }
}
