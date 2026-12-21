package com.sentinelr8.ui.overlay

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.OverlayMode
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.ui.overlay.FloatingOverlayPolicy.clampOverlayPosition
import com.sentinelr8.ui.overlay.FloatingOverlayPolicy.formatOverlayContent
import com.sentinelr8.ui.overlay.FloatingOverlayPolicy.shouldShowOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingOverlayPolicyTest {

    private fun threat(
        category: ThreatCategory = ThreatCategory.MOBILE_PATROL_BLE,
        source: SignalSource = SignalSource.BLE,
        isMuted: Boolean = false,
        isLockedOut: Boolean = false,
        routeRelevance: RouteRelevance = RouteRelevance.NOT_APPLICABLE,
        direction: DirectionEstimate = DirectionEstimate.NONE,
        distance: DistanceEstimate? = null,
        bars: Int = 5,
        subtype: String? = null,
        altitudeFeet: Int? = null,
        groundSpeedKnots: Int? = null,
        name: String = "Axon Body Cam",
        vendor: String = "Axon"
    ) = DetectedThreat(
        id = "t1",
        macOrId = "AA:BB:CC:DD:EE:FF",
        displayName = name,
        vendor = vendor,
        category = category,
        confidence = ConfidenceLevel.HIGH,
        source = source,
        rawRssi = -70,
        smoothedRssi = -70.0,
        signalBars = bars,
        trend = ApproachTrend.APPROACHING,
        firstSeenMs = 0L,
        lastSeenMs = 0L,
        isMuted = isMuted,
        isLockedOut = isLockedOut,
        routeRelevance = routeRelevance,
        direction = direction,
        distanceEstimate = distance,
        subtype = subtype,
        altitudeFeet = altitudeFeet,
        groundSpeedKnots = groundSpeedKnots
    )

    private fun show(
        mode: OverlayMode = OverlayMode.ALERTS_ONLY,
        perm: Boolean = true,
        scanning: Boolean = true,
        fg: Boolean = false,
        top: DetectedThreat? = threat()
    ) = shouldShowOverlay(mode, perm, scanning, fg, top)

    // --- visibility -------------------------------------------------------------------------

    @Test fun alertsOnly_showsForActiveThreat() = assertTrue(show())

    @Test fun alertsOnly_hiddenWithNoThreat() = assertFalse(show(top = null))

    @Test fun alertsOnly_hiddenForMutedOrLockedOut() {
        assertFalse(show(top = threat(isMuted = true)))
        assertFalse(show(top = threat(isLockedOut = true)))
    }

    @Test fun alertsOnly_offRouteCrowdReportDoesNotPopOut() {
        val offRoute = threat(category = ThreatCategory.CROWD_POLICE, source = SignalSource.CROWD,
            routeRelevance = RouteRelevance.OFF_ROUTE_MUTED)
        assertFalse(show(top = offRoute))
        val onRoute = offRoute.copy(routeRelevance = RouteRelevance.ON_ROUTE)
        assertTrue(show(top = onRoute))
    }

    @Test fun always_showsWhileScanningEvenWithoutThreat() {
        assertTrue(show(mode = OverlayMode.ALWAYS_WHILE_SCANNING, top = null))
        assertTrue(show(mode = OverlayMode.ALWAYS_WHILE_SCANNING, top = threat(isMuted = true)))
    }

    @Test fun appInForeground_hidesInEveryMode() {
        OverlayMode.entries.forEach { assertFalse(show(mode = it, fg = true)) }
    }

    @Test fun missingPermission_hidesInEveryMode() {
        OverlayMode.entries.forEach { assertFalse(show(mode = it, perm = false)) }
    }

    @Test fun notScanning_hides() {
        assertFalse(show(scanning = false))
        assertFalse(show(mode = OverlayMode.ALWAYS_WHILE_SCANNING, scanning = false))
    }

    @Test fun offMode_neverShows() = assertFalse(show(mode = OverlayMode.OFF))

    // --- clamping ---------------------------------------------------------------------------

    @Test fun clamp_insideBoundsUnchanged() =
        assertEquals(100 to 200, clampOverlayPosition(100, 200, 600, 180, 1080, 2400))

    @Test fun clamp_negativeAndOverflowPinnedToEdges() {
        assertEquals(0 to 0, clampOverlayPosition(-50, -10, 600, 180, 1080, 2400))
        assertEquals(480 to 2220, clampOverlayPosition(5000, 9000, 600, 180, 1080, 2400))
    }

    /** A spot saved in portrait is pulled back on screen in landscape (drag start re-clamps with it). */
    @Test fun clamp_portraitPositionAfterRotationToLandscape() =
        assertEquals(800 to 900, clampOverlayPosition(800, 2000, 660, 180, 2400, 1080))

    @Test fun clamp_viewLargerThanScreenPinsTopLeft() =
        assertEquals(0 to 0, clampOverlayPosition(30, 30, 2000, 3000, 1080, 2400))

    // --- formatting -------------------------------------------------------------------------

    @Test fun format_allClearWhenNoThreat() {
        val m = formatOverlayContent(SentinelHudState(isScanning = true, speedMph = 44.6f))
        assertEquals(FloatingOverlayPolicy.ALL_CLEAR_TITLE, m.title)
        assertEquals(FloatingOverlayPolicy.ARGB_ARMED_GREEN, m.accentArgb)
        assertEquals("•", m.arrowGlyph)
        assertEquals(0, m.signalBars)
        assertFalse(m.isAlert)
        assertNull(m.threatId)
        assertTrue(m.secondary.contains("45 mph"))
    }

    @Test fun format_allClearReflectsMasterMute() {
        val m = formatOverlayContent(SentinelHudState(settings = SentinelSettings(masterMuted = true)))
        assertTrue(m.isMuted)
    }

    @Test fun format_rfThreat() {
        val t = threat(
            direction = DirectionEstimate(relative = RelativeDirection.AHEAD_LEFT, source = DirectionSource.KINEMATIC_RF),
            distance = DistanceEstimate(120.0, 80.0, 160.0, isExact = false, source = DirectionSource.KINEMATIC_RF),
            bars = 11
        )
        val m = formatOverlayContent(SentinelHudState(topThreat = t))
        assertEquals("↖", m.arrowGlyph)
        assertEquals("RF", m.sourceTag)
        assertEquals("PATROL BLE", m.badge)
        assertEquals(FloatingOverlayPolicy.ARGB_PATROL_CRIMSON, m.accentArgb)
        assertEquals("Axon Body Cam", m.title)
        assertEquals("~350 ft · Axon", m.secondary)
        assertEquals(8, m.signalBars)
        assertTrue(m.isAlert)
        assertEquals("AA:BB:CC:DD:EE:FF", m.threatId)
    }

    @Test fun format_coarseRfShowsBand() {
        val t = threat(distance = DistanceEstimate(10.0, 5.0, 20.0, isExact = false,
            source = DirectionSource.NONE, coarse = true))
        assertTrue(formatOverlayContent(SentinelHudState(topThreat = t)).secondary.startsWith("NEAR"))
    }

    @Test fun format_aircraftShowsAltitudeAndSpeed() {
        val t = threat(
            category = ThreatCategory.POLICE_AIRCRAFT,
            source = SignalSource.ADSB,
            direction = DirectionEstimate(relative = RelativeDirection.AHEAD, source = DirectionSource.EXACT_GPS),
            distance = DistanceEstimate(1931.0, 1931.0, 1931.0, isExact = true, source = DirectionSource.EXACT_GPS),
            altitudeFeet = 2400,
            groundSpeedKnots = 95,
            name = "CHP H-30"
        )
        val m = formatOverlayContent(SentinelHudState(topThreat = t))
        assertEquals("AIR", m.sourceTag)
        assertEquals("▲", m.arrowGlyph)
        assertEquals("POLICE AIR", m.badge)
        assertEquals(FloatingOverlayPolicy.ARGB_AVIATION_VIOLET, m.accentArgb)
        assertEquals("1.2 mi · 2,400 ft · 95 kt", m.secondary)
    }

    @Test fun format_crowdShowsGpsTagAndSublabel() {
        val t = threat(
            category = ThreatCategory.CROWD_POLICE,
            source = SignalSource.CROWD,
            direction = DirectionEstimate(relative = RelativeDirection.BEHIND),
            distance = DistanceEstimate(805.0, 805.0, 805.0, isExact = true, source = DirectionSource.EXACT_GPS),
            subtype = "Speed trap",
            name = "Police reported"
        )
        val m = formatOverlayContent(SentinelHudState(topThreat = t))
        assertEquals("GPS", m.sourceTag)
        assertEquals("▼", m.arrowGlyph)
        assertEquals("CROWD POLICE", m.badge)
        assertEquals(FloatingOverlayPolicy.ARGB_CROWD_BLUE, m.accentArgb)
        assertEquals("0.5 mi · Speed trap", m.secondary)
    }

    @Test fun format_r8TagAndMutedState() {
        val t = threat(
            category = ThreatCategory.RADAR_BAND,
            source = SignalSource.UNIDEN_R8,
            direction = DirectionEstimate(relative = RelativeDirection.BESIDE, source = DirectionSource.UNIDEN_R8),
            isMuted = true
        )
        val m = formatOverlayContent(SentinelHudState(topThreat = t))
        assertEquals("R8", m.sourceTag)
        assertEquals("◀▶", m.arrowGlyph)
        assertTrue(m.isMuted)
    }
}
