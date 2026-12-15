package com.sentinelr8.engine.r8

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class UnidenR8PacketParserTest {

    @Test
    fun parsesAsciiCsvKaFrontAlert() {
        val bytes = "KA,34.712,F,6".toByteArray(StandardCharsets.US_ASCII)
        val threats = UnidenR8PacketParser.parse(bytes, nowMs = 1_000L)
        assertEquals(1, threats.size)
        val t = threats.first()
        assertEquals("r8_KA_34.712", t.id)
        assertEquals("R8:KA", t.macOrId)
        assertEquals("R8 Ka 34.712 GHz", t.displayName)
        assertEquals("Uniden R8", t.vendor)
        assertEquals(ThreatCategory.RADAR_BAND, t.category)
        assertEquals(ConfidenceLevel.HIGH, t.confidence)
        assertEquals(SignalSource.UNIDEN_R8, t.source)
        assertEquals(-95 + 6 * 7, t.rawRssi)
        assertEquals((-95 + 6 * 7).toDouble(), t.smoothedRssi, 0.001)
        assertEquals(6, t.signalBars)
        assertEquals(ApproachTrend.APPROACHING, t.trend)
        assertEquals(RelativeDirection.AHEAD, t.direction.relative)
        assertEquals(DirectionSource.UNIDEN_R8, t.direction.source)
        assertEquals(35.0, t.direction.angularUncertaintyDeg, 0.001)
        assertEquals(0.95f, t.direction.confidence, 0.001f)
    }

    @Test
    fun parsesAsciiCsvRearSideAndLaserAlerts() {
        val multi = "K,24.150,R,4\nX,10.525,S,3\nLASER,0,F,8"
        val threats = UnidenR8PacketParser.parseText(multi, nowMs = 2_000L)
        assertEquals(3, threats.size)

        val k = threats[0]
        assertEquals("r8_K_24.150", k.id)
        assertEquals(RelativeDirection.BEHIND, k.direction.relative)
        assertEquals(ApproachTrend.RECEDING, k.trend)
        assertEquals(4, k.signalBars)

        val x = threats[1]
        assertEquals("r8_X_10.525", x.id)
        assertEquals(RelativeDirection.BESIDE, x.direction.relative)
        assertEquals(ApproachTrend.STEADY, x.trend)
        assertEquals(3, x.signalBars)

        val laser = threats[2]
        assertEquals("r8_LASER_0", laser.id)
        assertEquals("R8 Laser", laser.displayName)
        assertEquals(RelativeDirection.AHEAD, laser.direction.relative)
        assertEquals(8, laser.signalBars)
    }

    @Test
    fun ignoresClearOrZeroBarFrames() {
        assertTrue(UnidenR8PacketParser.parseText("CLEAR,0,F,0").isEmpty())
        assertTrue(UnidenR8PacketParser.parseText("KA,34.712,F,0").isEmpty())
        assertTrue(UnidenR8PacketParser.parse(ByteArray(0)).isEmpty())
    }

    @Test
    fun parsesBinaryR8wlinkFrames() {
        // Sync 0xAA 0x55 + Ka (3) 34712 MHz (0x87 0x98) Front ('F') 7 bars
        // + K (2) 24150 MHz (0x5E 0x56) Rear (0x03) 5 bars
        val packet = byteArrayOf(
            0xAA.toByte(), 0x55.toByte(),
            0x03, 0x87.toByte(), 0x98.toByte(), 'F'.code.toByte(), 0x07,
            0x02, 0x5E, 0x56, 0x03, 0x05
        )
        val threats = UnidenR8PacketParser.parse(packet, nowMs = 3_000L)
        assertEquals(2, threats.size)

        val ka = threats[0]
        assertEquals("r8_KA_34.712", ka.id)
        assertEquals("R8 Ka 34.712 GHz", ka.displayName)
        assertEquals(RelativeDirection.AHEAD, ka.direction.relative)
        assertEquals(7, ka.signalBars)

        val k = threats[1]
        assertEquals("r8_K_24.150", k.id)
        assertEquals("R8 K 24.150 GHz", k.displayName)
        assertEquals(RelativeDirection.BEHIND, k.direction.relative)
        assertEquals(5, k.signalBars)
    }

    @Test
    fun clampsSignalBarsAndHandlesRawBinaryRecord() {
        // Raw 5-byte Laser (4), freq 0, Side ('S'), bars 12 -> clamped to 8
        val raw = byteArrayOf(0x04, 0x00, 0x00, 'S'.code.toByte(), 0x0C)
        val threats = UnidenR8PacketParser.parse(raw, nowMs = 4_000L)
        assertEquals(1, threats.size)
        val laser = threats.first()
        assertEquals("r8_LASER_0", laser.id)
        assertEquals(RelativeDirection.BESIDE, laser.direction.relative)
        assertEquals(8, laser.signalBars)
    }

    @Test
    fun fragmentOfSplitNotificationIsInvalidAndNeverInventsABand() {
        // "KA,34.712,F,6;K,24.150,R,4" split at the default 20-byte ATT payload.
        val full = "KA,34.712,F,6;K,24.150,R,4".toByteArray(StandardCharsets.US_ASCII)
        val head = UnidenR8PacketParser.parseFrame(full.copyOfRange(0, 20), nowMs = 1L)
        assertTrue(head.isValid)
        assertEquals(listOf("r8_KA_34.712"), head.alerts.map { it.id })

        val tail = UnidenR8PacketParser.parseFrame(full.copyOfRange(20, full.size), nowMs = 2L)
        assertFalse("tail fragment '50,R,4' must not parse as band '50'", tail.isValid)
        assertTrue(tail.alerts.isEmpty())

        val truncated = UnidenR8PacketParser.parseFrame("K,24.150,R".toByteArray(StandardCharsets.US_ASCII))
        assertFalse("truncated record must not act as an all-clear", truncated.isValid)
    }

    @Test
    fun explicitClearIsValidButUnknownBandsAreNot() {
        val clear = UnidenR8PacketParser.parseFrame("CLEAR,0,F,0".toByteArray(StandardCharsets.US_ASCII))
        assertTrue(clear.isValid)
        assertTrue(clear.alerts.isEmpty())
        val junk = UnidenR8PacketParser.parseFrame("FOO,1.0,F,5".toByteArray(StandardCharsets.US_ASCII))
        assertFalse(junk.isValid)
        val badBinary = UnidenR8PacketParser.parseFrame(byteArrayOf(0x09, 0x00, 0x00, 0x01, 0x05))
        assertFalse(badBinary.isValid)
    }

    @Test
    fun duplicateBandFrequencyAlertsAreDedupedKeepingStrongest() {
        // Duplicate ids would crash the HUD's keyed LazyColumn.
        val threats = UnidenR8PacketParser.parseText("K,0,F,3;K,0,R,6")
        assertEquals(1, threats.size)
        assertEquals(6, threats.first().signalBars)
        assertEquals(threats.map { it.id }.toSet().size, threats.size)
    }

    @Test
    fun deviceNameMatchingIsStrict() {
        assertTrue(UnidenR8BleClient.isLikelyR8Name("R8"))
        assertTrue(UnidenR8BleClient.isLikelyR8Name("R8w 1234"))
        assertTrue(UnidenR8BleClient.isLikelyR8Name("Uniden R8"))
        assertTrue(UnidenR8BleClient.isLikelyR8Name("UNIDEN-RADAR"))
        assertFalse(UnidenR8BleClient.isLikelyR8Name("HR8000 Heart"))
        assertFalse(UnidenR8BleClient.isLikelyR8Name("Pixel Buds R80"))
    }
}
