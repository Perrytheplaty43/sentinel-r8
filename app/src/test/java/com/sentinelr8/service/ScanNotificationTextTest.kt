package com.sentinelr8.service

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanNotificationTextTest {

    private fun router(rssi: Int, bars: Int = 4, trend: ApproachTrend = ApproachTrend.STEADY) = DetectedThreat(
        id = "WIFI:00:30:44:AA:BB:01", macOrId = "00:30:44:AA:BB:01", displayName = "Patrol Router",
        vendor = "Cradlepoint", category = ThreatCategory.MOBILE_PATROL_ROUTER,
        confidence = ConfidenceLevel.MEDIUM, source = SignalSource.WIFI, rawRssi = rssi,
        smoothedRssi = rssi.toDouble(), signalBars = bars, trend = trend, firstSeenMs = 0, lastSeenMs = 0
    )

    private fun aircraft(altitudeFt: Int, orbiting: Boolean = false) = router(-50).copy(
        id = "ADSB:abc123", macOrId = "ADSB:abc123", displayName = "Police Aircraft",
        category = ThreatCategory.POLICE_AIRCRAFT, source = SignalSource.ADSB,
        altitudeFeet = altitudeFt, isOrbiting = orbiting
    )

    @Test
    fun subtitleDoesNotChangeWithEveryPacketsSignalStrength() {
        // The notification is re-posted whenever its text changes; raw dBm changed it every second.
        val texts = (-90..-60).map { ScanNotificationText.alertSubtitle(router(it)) }.toSet()
        assertEquals(setOf("Bars 4/8 · STEADY"), texts)
        assertFalse(texts.single().contains("dBm"))
        assertEquals(
            ScanNotificationText.alertTitle(router(-90)),
            ScanNotificationText.alertTitle(router(-60))
        )
    }

    @Test
    fun subtitleChangesWhenTheSituationDoes() {
        val base = ScanNotificationText.alertSubtitle(router(-70))
        assertNotEquals(base, ScanNotificationText.alertSubtitle(router(-70, bars = 6)))
        assertNotEquals(base, ScanNotificationText.alertSubtitle(router(-70, trend = ApproachTrend.APPROACHING)))
        assertEquals("ALERT: Patrol Router (MEDIUM)", ScanNotificationText.alertTitle(router(-70)))
    }

    @Test
    fun aircraftAltitudeIsRoundedSoSmallChangesDoNotRepost() {
        assertEquals(
            ScanNotificationText.alertSubtitle(aircraft(1_210)),
            ScanNotificationText.alertSubtitle(aircraft(1_240))
        )
        assertEquals("1200 ft · STEADY", ScanNotificationText.alertSubtitle(aircraft(1_210)))
        assertTrue(ScanNotificationText.alertSubtitle(aircraft(1_800, orbiting = true)).endsWith("ORBITING"))
    }
}
