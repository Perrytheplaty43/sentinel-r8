package com.sentinelr8.engine.diagnostics

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RawRfCaptureTest {

    private fun ble(ts: Long, mac: String = "00:25:DF:11:22:33", rssi: Int = -60) = RawBleRecord(
        tsMs = ts, address = mac, rssi = rssi, name = "Axon Body 4", isRandomAddress = false,
        txPowerDbm = -8, primaryPhy = 1, connectable = true,
        serviceUuids = listOf("0000FE6C-0000-1000-8000-00805F9B34FB"),
        manufacturerData = listOf(0x034D to byteArrayOf(0x01, 0x7F, 0xAB.toByte())),
        serviceData = emptyList(),
        rawAdvertisement = byteArrayOf(0x02, 0x01, 0x06, 0x00, 0x00)
    )

    private fun wifi(ts: Long, ssid: String? = "Shuttle WiFi", rssi: Int = -66) = RawWifiRecord(
        tsMs = ts, address = "50:13:9D:0D:D9:F4", rssi = rssi, ssid = ssid, frequencyMhz = 5180,
        channelWidth = 1, capabilities = "[WPA2-PSK-CCMP][ESS]",
        informationElements = listOf(
            RawVendorIe(221, 0, byteArrayOf(0x00, 0x50, 0xF2.toByte(), 0x02, 0x01)),
            RawVendorIe(0, 0, "Shuttle WiFi".toByteArray())
        )
    )

    @Test
    fun recorderKeepsOnlyTheRetentionWindowAndCap() {
        val rec = RawRfRecorder(retentionMs = 20_000L, maxRecords = 5)
        rec.add(ble(0))
        rec.add(ble(10_000))
        rec.add(ble(25_000))
        assertEquals("0 ms record is older than 20 s at t=25 s", 2, rec.size())
        repeat(10) { rec.add(ble(26_000L + it)) }
        assertEquals(5, rec.size())
        assertEquals(5, rec.snapshot(nowMs = 26_009L, windowMs = 15_000L).size)
        assertTrue(rec.snapshot(nowMs = 60_000L, windowMs = 15_000L).isEmpty())
    }

    @Test
    fun snapshotIsTheLast45SecondsOldestFirst() {
        // Drivers tap Capture well after the car passed: the default window is 45 s (was 15 s).
        val rec = RawRfRecorder()
        rec.add(wifi(3_000))
        rec.add(ble(1_000))
        rec.add(ble(47_000))
        val snap = rec.snapshot(nowMs = 47_000L)
        assertEquals(listOf(3_000L, 47_000L), snap.map { it.tsMs })
    }

    @Test
    fun defaultRetentionHoldsAFullWindowForACaptureTappedLate() {
        assertEquals(45_000L, RawRfRecorder.DEFAULT_CAPTURE_WINDOW_MS)
        assertEquals(60_000L, RawRfRecorder.DEFAULT_RETENTION_MS)
        val rec = RawRfRecorder()
        rec.add(ble(10_000))
        // The pass was 40 s before the tap, and a newer packet has arrived since: still captured.
        rec.add(ble(50_000))
        assertEquals(listOf(10_000L, 50_000L), rec.snapshot(nowMs = 50_000L).map { it.tsMs })
        // Past retention (60 s) the old packet is dropped when the next one arrives.
        rec.add(ble(70_001))
        assertEquals(listOf(50_000L, 70_001L), rec.snapshot(nowMs = 70_001L, windowMs = 60_001L).map { it.tsMs })
    }

    @Test
    fun captureFileHasEveryFieldNeededForGroundTruth() {
        val text = RawRfCaptureFormatter.format(
            records = listOf(ble(1_000), wifi(2_000)),
            context = CaptureContext(
                capturedAtMs = 3_000L, windowMs = 15_000L, latitude = 37.775, longitude = -122.419,
                speedMph = 43.8f, headingDegrees = 180f, appVersion = "1.0.0"
            ),
            ruleMatcher = { r -> if (r is RawBleRecord) "axon_signal_ble (OUI 00:25:DF)" else "filtered-civilian-ssid (sierra_airlink_router)" }
        )
        val lines = text.lines()
        assertTrue(lines[0].startsWith("# ${Edition.APP_NAME} raw RF capture"))
        assertTrue(text.contains("position=37.775000,-122.419000"))
        assertTrue(text.contains("ble_packets=1 ble_devices=1 wifi_results=1 wifi_bssids=1"))
        assertTrue("Summary sorted by peak RSSI", text.indexOf("# BLE 00:25:DF:11:22:33") < text.indexOf("# WIFI 50:13:9D:0D:D9:F4"))

        val header = lines.indexOf(RawRfCaptureFormatter.CSV_HEADER)
        assertTrue(header > 0)
        val bleRow = lines[header + 1]
        assertTrue(bleRow, bleRow.startsWith("BLE,1970-01-01T00:00:01.000Z,2000,00:25:DF:11:22:33,Axon Body 4,-60,"))
        assertTrue("Manufacturer id + hex bytes", bleRow.contains("0x034D=017FAB"))
        assertTrue("Raw advertisement with zero padding trimmed", bleRow.contains(",020106,"))
        assertTrue(bleRow.contains("0000FE6C-0000-1000-8000-00805F9B34FB"))
        assertTrue(bleRow.endsWith("axon_signal_ble (OUI 00:25:DF)"))

        val wifiRow = lines[header + 2]
        assertTrue(wifiRow, wifiRow.startsWith("WIFI,1970-01-01T00:00:02.000Z,1000,50:13:9D:0D:D9:F4,Shuttle WiFi,-66,5180,"))
        assertTrue("Vendor IE split into OUI + payload", wifiRow.contains("221:00:50:F2=0201"))
        assertTrue(wifiRow.contains("filtered-civilian-ssid"))
    }

    @Test
    fun csvCellsGuardFormulasButNotNumbers() {
        assertEquals("-66", RawRfCaptureFormatter.csvCell("-66"))
        assertEquals("'=cmd()", RawRfCaptureFormatter.csvCell("=cmd()"))
        assertEquals("\"a,b\"", RawRfCaptureFormatter.csvCell("a,b"))
        assertEquals("'-bad", RawRfCaptureFormatter.csvCell("-bad"))
    }

    @Test
    fun ieFormattingAndHex() {
        assertEquals("0A0BFF", RawRfCaptureFormatter.hex(byteArrayOf(0x0A, 0x0B, 0xFF.toByte())))
        assertEquals("255.35=01", RawRfCaptureFormatter.formatIe(RawVendorIe(255, 35, byteArrayOf(0x01))))
        assertEquals(2, RawRfCaptureFormatter.trimTrailingZeros(byteArrayOf(1, 2, 0, 0)).size)
    }

    @Test
    fun trimTrailingZerosPreservesLegitimateZeroPayloadBytesInsideTlv() {
        // Length=0x09, AD type=0xFF, 8 payload bytes ending in 0x00, 0x00 (must be preserved).
        val pktWithTrailingPayloadZeros = byteArrayOf(
            0x09, 0xFF.toByte(), 0x38, 0x8D.toByte(), 0x3D, 0xF1.toByte(), 0x0F, 0xE6.toByte(), 0x00, 0x00
        )
        assertEquals(
            "09FF388D3DF10FE60000",
            RawRfCaptureFormatter.hex(RawRfCaptureFormatter.trimTrailingZeros(pktWithTrailingPayloadZeros))
        )
        // Same TLV followed by real 0x00 padding bytes: only the padding is stripped.
        val pktWithZeroPadding = pktWithTrailingPayloadZeros + byteArrayOf(0x00, 0x00, 0x00)
        assertEquals(
            "09FF388D3DF10FE60000",
            RawRfCaptureFormatter.hex(RawRfCaptureFormatter.trimTrailingZeros(pktWithZeroPadding))
        )
        // Two valid TLVs where the first has an internal zero, followed by padding.
        val multiTlv = byteArrayOf(0x02, 0x01, 0x06, 0x03, 0xFF.toByte(), 0x4C, 0x00, 0x00, 0x00)
        assertEquals(
            "02010603FF4C00",
            RawRfCaptureFormatter.hex(RawRfCaptureFormatter.trimTrailingZeros(multiTlv))
        )
        // Truncated final TLV keeps all bytes rather than chopping trailing zeros.
        val truncated = byteArrayOf(0x05, 0xFF.toByte(), 0x01, 0x00)
        assertEquals(
            "05FF0100",
            RawRfCaptureFormatter.hex(RawRfCaptureFormatter.trimTrailingZeros(truncated))
        )
    }

    @Test
    fun formatAnnotatesUserCivilianSsidsWhenMatcherReturnsNull() {
        val text = RawRfCaptureFormatter.format(
            records = listOf(wifi(2_000, ssid = "Shuttle WiFi")),
            context = CaptureContext(
                capturedAtMs = 3_000L, windowMs = 15_000L, latitude = 37.775, longitude = -122.419,
                speedMph = 12f, headingDegrees = 90f, appVersion = "1.0.0"
            ),
            ruleMatcher = { null },
            userCivilianSsids = setOf("shuttle wifi")
        )
        assertTrue(text, text.contains("filtered-civilian-ssid (user)"))
    }

    @Test
    fun driveLogCrowdAndAdsbLinesIncludeDiagnostics() {
        val crowd = DriveLogFormat.crowdLine(
            nowMs = 0L,
            status = "SABRE Plus · Live · 1/3 On-Route",
            alertCount = 3,
            lat = 37.77495,
            lon = -122.41945,
            road = "US-101;NB",
            headingDeg = 355.4f,
            speedMph = 62.3f,
            onRouteCount = 1,
            onRouteDetails = "id1:US-101:hdg=350:1200m:ON_ROUTE"
        )
        assertEquals(DriveLogFormat.HEADER.split(",").size, crowd.split(",").size)
        assertTrue(crowd, crowd.contains(",CROWD,"))
        assertTrue(crowd, crowd.contains("status=SABRE Plus · Live · 1/3 On-Route;alerts=3"))
        assertTrue(crowd, crowd.contains("road=US-101 NB;hdg=355;spd=62.3;on_route=1"))
        assertTrue(crowd, crowd.contains("on_route_alerts=id1:US-101:hdg=350:1200m:ON_ROUTE"))

        val adsb = DriveLogFormat.adsbLine(
            nowMs = 0L,
            status = "ADS-B OK",
            usableCount = 18,
            matchedCount = 1,
            endpoint = "https://api.adsb.lol",
            matchedDetails = "A1B2C3:C206:2400ft",
            lat = 37.77495,
            lon = -122.41945
        )
        assertEquals(DriveLogFormat.HEADER.split(",").size, adsb.split(",").size)
        assertTrue(adsb, adsb.contains(",ADSB,"))
        assertTrue(adsb, adsb.contains("status=ADS-B OK;usable=18;matched=1;ep=https://api.adsb.lol;ac=A1B2C3:C206:2400ft"))
    }

    @Test
    fun driveLogLinesAndThrottle() {
        val obs = RawSignalObservation(
            macOrId = "00:30:44:B2:23:41", nameOrSsid = "H&R Block IoT", rssi = -64, source = SignalSource.WIFI,
            frequencyMhz = 2437, timestampMs = 0L
        )
        val line = DriveLogFormat.observationLine(obs, 37.77495, -122.41945, 16.2f, null)
        assertEquals("1970-01-01T00:00:00.000Z,WIFI,00:30:44:B2:23:41,H&R Block IoT,-64,2437,37.774950,-122.419450,16.2,,", line)
        assertEquals(DriveLogFormat.HEADER.split(",").size, line.split(",").size)
        assertTrue(DriveLogFormat.crowdLine(0L, "No SABRE plugin installed", 0, null, null).endsWith("status=No SABRE plugin installed;alerts=0"))
        assertTrue(Regex("drive-[0-9]{8}\\.csv").matches(DriveLogFormat.fileNameFor(0L)))

        val throttle = DriveLogThrottle(minIntervalMs = 1_000L)
        assertTrue(throttle.allow("A", 0))
        assertFalse(throttle.allow("A", 500))
        assertTrue(throttle.allow("B", 500))
        assertTrue(throttle.allow("A", 1_000))
    }

    @Test
    fun summaryLinesCannotSmuggleAFormulaCellOrBreakTheLine() {
        val evil = "x,=HYPERLINK(\"http://e\"),\"q\r\nnext"
        val text = RawRfCaptureFormatter.format(
            records = listOf(ble(1_000).copy(name = evil)),
            context = CaptureContext(
                capturedAtMs = 3_000L, windowMs = 15_000L, latitude = null, longitude = null,
                speedMph = 0f, headingDegrees = 0f, appVersion = "1.0.0", note = "a,b\rc"
            )
        )
        val summary = text.lines().filter { it.startsWith("# ") }
        val deviceLine = summary.single { it.startsWith("# BLE ") }
        assertFalse(deviceLine, deviceLine.contains(','))
        assertFalse(deviceLine, deviceLine.contains('"'))
        assertTrue(summary.any { it == "# note=a b c" })
        // The CSV row itself still carries the exact name, quoted and formula-guarded.
        assertTrue(text.contains(RawRfCaptureFormatter.csvCell(evil)))
    }

    @Test
    fun r8RawLinesCarryHexAndPrintableAscii() {
        val line = DriveLogFormat.r8RawLine(0L, "rx", "alerts", byteArrayOf(0x41, 0x00, 0x7F, 0xFF.toByte(), 0x2C))
        assertEquals("1970-01-01T00:00:00.000Z,R8,alerts,,,,,,,,\"dir=rx;hex=41007FFF2C;ascii=A...,\"", line)
    }

    @Test
    fun headerExplainsAnEmptyScreenOffCapture() {
        // Field regression: three Dec 16-17 captures had 0 BLE packets and nothing said why.
        val text = RawRfCaptureFormatter.format(
            records = emptyList(),
            context = CaptureContext(
                capturedAtMs = 3_000L, windowMs = 15_000L, latitude = null, longitude = null,
                speedMph = 0f, headingDegrees = 0f, appVersion = "1.0.0",
                screenOn = false, bleScanning = true, bleFilteredMode = true,
                wifiScanning = true, wifiThrottled = false, wifiScanCount = 42L
            )
        )
        assertTrue(text, text.contains("# scanner screen=off ble=on ble_mode=screen-off-filtered ble_packets_per_s=0.0 wifi=on wifi_throttled=off wifi_scans_total=42"))
    }
}

