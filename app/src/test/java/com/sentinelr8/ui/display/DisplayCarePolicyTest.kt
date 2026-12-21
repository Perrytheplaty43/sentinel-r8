package com.sentinelr8.ui.display

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.NightMode
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayCarePolicyTest {

    private fun t(iso: String) = Instant.parse(iso).toEpochMilli()
    private val seattleLat = 47.6062
    private val seattleLon = -122.3321

    @Test
    fun sunElevationMatchesKnownPositions() {
        // Winter solstice, Seattle: noon sun ~19 degrees up, midnight ~66 down.
        assertEquals(18.96, DisplayCarePolicy.solarElevationDeg(seattleLat, seattleLon, t("2026-12-21T20:12:00Z")), 0.5)
        assertEquals(-65.8, DisplayCarePolicy.solarElevationDeg(seattleLat, seattleLon, t("2026-12-22T08:12:00Z")), 0.5)
        // Equinox noon on the equator: nearly overhead.
        assertTrue(DisplayCarePolicy.solarElevationDeg(0.0, 0.0, t("2026-03-20T12:07:00Z")) > 88.0)
    }

    @Test
    fun autoNightFollowsSunsetAtTheCarsPosition() {
        // Seattle sunset on Dec 21 is about 16:20 PST (00:20 UTC).
        assertFalse(DisplayCarePolicy.isNight(NightMode.AUTO, seattleLat, seattleLon, t("2026-12-21T23:30:00Z")))
        assertTrue(DisplayCarePolicy.isNight(NightMode.AUTO, seattleLat, seattleLon, t("2026-12-22T01:30:00Z")))
        assertFalse(DisplayCarePolicy.isNight(NightMode.OFF, seattleLat, seattleLon, t("2026-12-22T01:30:00Z")))
        assertTrue(DisplayCarePolicy.isNight(NightMode.ALWAYS, seattleLat, seattleLon, t("2026-12-21T20:12:00Z")))
    }

    @Test
    fun withoutAFixNightIsSevenToSevenLocalTime() {
        val utc = TimeZone.getTimeZone("UTC")
        assertTrue(DisplayCarePolicy.isNight(NightMode.AUTO, null, null, t("2026-12-21T20:00:00Z"), utc))
        assertTrue(DisplayCarePolicy.isNight(NightMode.AUTO, null, null, t("2026-12-21T06:59:00Z"), utc))
        assertFalse(DisplayCarePolicy.isNight(NightMode.AUTO, null, null, t("2026-12-21T12:00:00Z"), utc))
    }

    @Test
    fun burnInShiftWalksALoopAndComesBack() {
        assertEquals(0 to 0, DisplayCarePolicy.shiftAt(0L))
        assertEquals(1 to 0, DisplayCarePolicy.shiftAt(DisplayCarePolicy.SHIFT_STEP_MS))
        assertEquals(0 to 0, DisplayCarePolicy.shiftAt(9 * DisplayCarePolicy.SHIFT_STEP_MS))
        val seen = (0 until 9).map { DisplayCarePolicy.shiftAt(it * DisplayCarePolicy.SHIFT_STEP_MS) }.toSet()
        assertEquals(9, seen.size)
        assertTrue(seen.all { (x, y) -> x in -1..1 && y in -1..1 })
    }

    private fun threat(confidence: ConfidenceLevel, source: SignalSource = SignalSource.BLE) = DetectedThreat(
        id = "t", macOrId = "m", displayName = "x", vendor = "v",
        category = if (source == SignalSource.UNIDEN_R8) ThreatCategory.RADAR_BAND else ThreatCategory.MOBILE_PATROL_BLE,
        confidence = confidence, source = source, rawRssi = -60, smoothedRssi = -60.0, signalBars = 5,
        trend = ApproachTrend.APPROACHING, firstSeenMs = 0L, lastSeenMs = 0L
    )

    @Test
    fun boostOnlyForStrongLiveAlerts() {
        assertTrue(DisplayCarePolicy.isStrongAlert(threat(ConfidenceLevel.HIGH)))
        assertTrue(DisplayCarePolicy.isStrongAlert(threat(ConfidenceLevel.LOW, SignalSource.UNIDEN_R8)))
        assertFalse(DisplayCarePolicy.isStrongAlert(threat(ConfidenceLevel.MEDIUM)))
        assertFalse(DisplayCarePolicy.isStrongAlert(threat(ConfidenceLevel.HIGH).copy(isMuted = true)))
        assertFalse(DisplayCarePolicy.isStrongAlert(null))
    }
}
