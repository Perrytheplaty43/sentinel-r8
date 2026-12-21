package com.sentinelr8.engine.r8

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class R8EncountersTest {
    private fun r8(band: String, ghz: Double?, bars: Int = 3) = DetectedThreat(
        id = "r8_${band}_$ghz", macOrId = "R8:$band", displayName = "R8 $band", vendor = "Uniden R8",
        category = ThreatCategory.RADAR_BAND, confidence = ConfidenceLevel.HIGH, source = SignalSource.UNIDEN_R8,
        rawRssi = -80, smoothedRssi = -80.0, signalBars = bars, trend = ApproachTrend.STEADY,
        firstSeenMs = 0, lastSeenMs = 0, r8FrequencyGhz = ghz
    )

    @Test
    fun aDriftingFrequencyIsOneEncounterAndAGapEndsIt() {
        val t = R8EncounterTracker()
        assertTrue(t.update(listOf(r8("KA", 34.700)), 0, 1.0, 2.0, 90f, 50f).isEmpty())
        assertTrue(t.update(listOf(r8("KA", 34.706, bars = 6)), 2_000, 1.1, 2.0, 90f, 50f).isEmpty())
        assertTrue(t.update(emptyList(), 15_000, null, null, null, 50f).isEmpty())
        val closed = t.update(emptyList(), 22_001, null, null, null, 50f)
        assertEquals(1, closed.size)
        assertEquals(6, closed.single().peakBars)
        assertEquals("Position is where it started", 1.0, closed.single().latitude!!, 0.0)
        assertEquals(2_000L, closed.single().endMs)
    }

    @Test
    fun twoFrequenciesAreTwoEncountersAndStopFlushes() {
        val t = R8EncounterTracker()
        t.update(listOf(r8("K", 24.150), r8("K", 24.199)), 0, 1.0, 2.0, null, 0f)
        assertEquals(2, t.flush().size)
        assertTrue(t.flush().isEmpty())
    }

    @Test
    fun voltageOnlyFromPlainText() {
        assertEquals(12.4, R8TelemetryDecoder.voltageOf("12.4V".toByteArray())!!, 1e-9)
        assertEquals(14.1, R8TelemetryDecoder.voltageOf("RDrptVOLT:14.1".toByteArray())!!, 1e-9)
        assertNull("Out of a car's range", R8TelemetryDecoder.voltageOf("3.3V".toByteArray()))
        assertNull("Binary", R8TelemetryDecoder.voltageOf(byteArrayOf(0x01, 0x7C, 0x12, 0x40)))
        assertNull("A frequency is not a voltage", R8TelemetryDecoder.voltageOf("24.150".toByteArray()))
        assertNull("Not volts", R8TelemetryDecoder.voltageOf("12.4VA".toByteArray()))
    }
}
