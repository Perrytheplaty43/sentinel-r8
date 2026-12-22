package com.sentinelr8.ui.hud

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HudCrowdTextTest {

    private val now = 1_800_000_000_000L

    private fun crowd(
        street: String? = "I-405 N Exp Toll Ln",
        subtype: String? = "POLICE_HIDING",
        ageMs: Long = 4 * 60_000L,
        route: RouteRelevance = RouteRelevance.ON_ROUTE,
        hudOnly: Boolean = false,
        muted: Boolean = route == RouteRelevance.OFF_ROUTE_MUTED
    ) = DetectedThreat(
        id = "CROWD:waze:alert-123",
        macOrId = "CROWD:waze:alert-123",
        displayName = "Police Hiding · ${street ?: ""}",
        vendor = street ?: "Crowd report",
        category = ThreatCategory.CROWD_POLICE,
        confidence = ConfidenceLevel.MEDIUM,
        source = SignalSource.CROWD,
        rawRssi = -60,
        smoothedRssi = -60.0,
        signalBars = 5,
        trend = ApproachTrend.STEADY,
        firstSeenMs = now - ageMs,
        lastSeenMs = now,
        isMuted = muted,
        subtype = subtype,
        routeRelevance = route,
        hudOnly = hudOnly
    )

    private fun rf(muted: Boolean = false, lockedOut: Boolean = false) = DetectedThreat(
        id = "AA:BB:CC:DD:EE:FF",
        macOrId = "AA:BB:CC:DD:EE:FF",
        displayName = "Axon Body Camera",
        vendor = "Axon",
        category = ThreatCategory.MOBILE_PATROL_BLE,
        confidence = ConfidenceLevel.HIGH,
        source = SignalSource.BLE,
        rawRssi = -70,
        smoothedRssi = -70.0,
        signalBars = 4,
        trend = ApproachTrend.APPROACHING,
        firstSeenMs = now,
        lastSeenMs = now,
        isLockedOut = lockedOut,
        isMuted = muted
    )

    @Test
    fun crowdTitleLeadsWithTheStreet() {
        assertEquals("I-405 N Exp Toll Ln", HudStatusText.crowdTitle(crowd()))
        assertEquals("Police Hiding", HudStatusText.crowdTitle(crowd(street = null)))
        assertEquals("Police Visible", HudStatusText.crowdTitle(crowd(street = "  ", subtype = "POLICE_VISIBLE")))
        assertEquals("Police Reported", HudStatusText.crowdTitle(crowd(street = null, subtype = null)))
    }

    @Test
    fun crowdSubtitleNeverShowsInternalIds() {
        assertEquals("HIDING • 4 min ago • ON ROUTE", HudStatusText.crowdSubtitle(crowd(), now))
        assertEquals(
            "VISIBLE • just now • OFF ROUTE",
            HudStatusText.crowdSubtitle(crowd(subtype = "POLICE_VISIBLE", ageMs = 20_000L, route = RouteRelevance.OFF_ROUTE_MUTED), now)
        )
        assertEquals(
            "SPEED CAM • 2 h ago • PARKED – SILENT",
            HudStatusText.crowdSubtitle(crowd(subtype = "POLICE_WITH_MOBILE_CAMERA", ageMs = 125 * 60_000L, hudOnly = true), now)
        )
        assertEquals("POLICE • 4 min ago • ON ROUTE", HudStatusText.crowdSubtitle(crowd(subtype = "POLICE"), now))
        assertFalse(HudStatusText.crowdSubtitle(crowd(), now).contains("CROWD:"))
    }

    @Test
    fun crowdLabelIsReadable() {
        assertEquals("Police Hiding", HudStatusText.crowdLabel("POLICE_HIDING"))
        assertEquals("Police Hiding", HudStatusText.crowdLabel("Police Hiding"))
        assertEquals("Mobile Speed Camera", HudStatusText.crowdLabel("POLICE_WITH_MOBILE_CAMERA"))
        assertEquals("Police Reported", HudStatusText.crowdLabel(null))
    }

    @Test
    fun reportAgeIsShort() {
        assertEquals("just now", HudStatusText.reportAge(59_000L))
        assertEquals("just now", HudStatusText.reportAge(-5_000L))
        assertEquals("1 min ago", HudStatusText.reportAge(60_000L))
        assertEquals("59 min ago", HudStatusText.reportAge(59 * 60_000L + 59_000L))
        assertEquals("1 h ago", HudStatusText.reportAge(60 * 60_000L))
    }

    @Test
    fun unmuteHintOnlyForDriverMutes() {
        assertFalse(HudStatusText.hasUserMuted(emptyList()))
        assertFalse(HudStatusText.hasUserMuted(listOf(rf(), crowd())))
        assertFalse(
            "The Same-Road filter's mute cannot be undone by a tap",
            HudStatusText.hasUserMuted(listOf(crowd(route = RouteRelevance.OFF_ROUTE_MUTED)))
        )
        assertTrue(HudStatusText.hasUserMuted(listOf(crowd(muted = true))))
        assertTrue(HudStatusText.hasUserMuted(listOf(rf(muted = true))))
    }

    @Test
    fun feedHeaderCountsOnlyLiveAlertsAsActive() {
        assertEquals("ACTIVE SIGNALS (0)", HudStatusText.feedHeader(emptyList()))
        assertEquals("ACTIVE SIGNALS (2)", HudStatusText.feedHeader(listOf(rf(), crowd())))
        assertEquals(
            "ACTIVE SIGNALS (1) • 4 QUIET",
            HudStatusText.feedHeader(
                listOf(
                    rf(),
                    rf(muted = true),
                    rf(lockedOut = true),
                    crowd(route = RouteRelevance.OFF_ROUTE_MUTED),
                    crowd(hudOnly = true)
                )
            )
        )
    }

    @Test
    fun armedSourcesFollowSettings() {
        assertEquals("BLE + Wi-Fi", HudStatusText.armedSourcesLabel(crowd = false, r8 = false, air = false))
        assertEquals("BLE + Wi-Fi + Crowd + Air", HudStatusText.armedSourcesLabel(crowd = true, r8 = false, air = true))
        assertEquals("a source that is switched off is not called active", "Air",
            HudStatusText.armedSourcesLabel(crowd = false, r8 = false, air = true, ble = false, wifi = false))
        assertEquals("BLE + Wi-Fi + R8 + Crowd + Air", HudStatusText.armedSourcesLabel(crowd = true, r8 = true, air = true))
    }
}
