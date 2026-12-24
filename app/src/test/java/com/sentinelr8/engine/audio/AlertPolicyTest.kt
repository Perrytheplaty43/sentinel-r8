package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyTest {

    private fun threat(
        bars: Int = 3,
        trend: ApproachTrend = ApproachTrend.STEADY,
        conf: ConfidenceLevel = ConfidenceLevel.MEDIUM,
        category: ThreatCategory = ThreatCategory.MOBILE_PATROL_ROUTER,
        direction: DirectionEstimate = DirectionEstimate.NONE
    ) = DetectedThreat(
        id = "t1", macOrId = "t1", displayName = "Cradlepoint", vendor = "v",
        category = category, confidence = conf, source = SignalSource.WIFI,
        rawRssi = -80, smoothedRssi = -80.0, signalBars = bars, trend = trend,
        firstSeenMs = 0, lastSeenMs = 0, direction = direction
    )

    @Test
    fun announcesOncePerEncounterThenOnlyOnEscalation() {
        val p = AlertPolicy()
        assertTrue(p.shouldAnnounce(threat(), 0))
        p.markAnnounced(threat(), 0)
        assertFalse("Same threat, same strength: no repeat", p.shouldAnnounce(threat(bars = 4), 15_000))
        assertTrue("+2 bars is an escalation", p.shouldAnnounce(threat(bars = 5), 20_000))
        p.markAnnounced(threat(bars = 5), 20_000)
        assertFalse("Never more often than every 10 s", p.shouldAnnounce(threat(bars = 8), 25_000))
        assertTrue(p.shouldAnnounce(threat(bars = 8), 31_000))
    }

    @Test
    fun becomingApproachingOrMoreConfidentReannounces() {
        val p = AlertPolicy()
        p.markAnnounced(threat(), 0)
        assertTrue(p.shouldAnnounce(threat(trend = ApproachTrend.APPROACHING), 12_000))
        val q = AlertPolicy()
        q.markAnnounced(threat(), 0)
        assertTrue(q.shouldAnnounce(threat(conf = ConfidenceLevel.HIGH), 12_000))
    }

    @Test
    fun newEncounterAfterAGapIsAnnouncedAgain() {
        val p = AlertPolicy()
        p.markAnnounced(threat(), 0)
        p.shouldAnnounce(threat(), 30_000)
        assertTrue("Gone for over a minute: a new encounter", p.shouldAnnounce(threat(), 95_000))
    }

    @Test
    fun steadyThreatStopsBeepingAfter30Seconds() {
        val p = AlertPolicy()
        p.markAnnounced(threat(), 0)
        assertTrue(p.beepsAllowed(threat(), 10_000))
        assertFalse("A parked router should not beep forever", p.beepsAllowed(threat(), 45_000))
        assertTrue(p.beepsAllowed(threat(trend = ApproachTrend.APPROACHING), 46_000))
    }

    @Test
    fun behindDirectionSuppressesGeigerBeeps() {
        val p = AlertPolicy()
        val behind = threat(
            bars = 6,
            trend = ApproachTrend.APPROACHING,
            direction = DirectionEstimate(RelativeDirection.BEHIND, DirectionSource.KINEMATIC_RF, confidence = 0.8f)
        )
        p.markAnnounced(behind, 0)
        assertFalse("Threats behind the car must never emit Geiger beeps", p.beepsAllowed(behind, 1_000))
    }

    @Test
    fun highConfidencePatrolAllowsSingleAheadToBesideTransitionAfter4Seconds() {
        val p = AlertPolicy()
        val ahead = threat(
            bars = 5,
            conf = ConfidenceLevel.HIGH,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            direction = DirectionEstimate(RelativeDirection.AHEAD, DirectionSource.KINEMATIC_RF, confidence = 0.85f)
        )
        val beside = ahead.copy(
            direction = DirectionEstimate(RelativeDirection.BESIDE, DirectionSource.KINEMATIC_RF, confidence = 0.85f)
        )

        assertTrue(p.shouldAnnounce(ahead, 0))
        p.markAnnounced(ahead, 0)

        assertFalse("Too soon after initial callout (< 4s)", p.shouldAnnounce(beside, 3_500))
        assertTrue("HIGH patrol AHEAD -> BESIDE should announce passing after 4s", p.shouldAnnounce(beside, 4_500))
        p.markAnnounced(beside, 4_500)

        // Should only fire ONCE per encounter even if it oscillates back to AHEAD -> BESIDE
        assertFalse("Passing transition must not repeat", p.shouldAnnounce(beside, 9_000))
    }

    @Test
    fun mediumConfidenceOrFixedAlprDoesNotTriggerEarlyPassingTransition() {
        val p = AlertPolicy()
        val alprAhead = threat(
            bars = 5,
            conf = ConfidenceLevel.HIGH,
            category = ThreatCategory.FIXED_ALPR,
            direction = DirectionEstimate(RelativeDirection.AHEAD, DirectionSource.EXACT_GPS, confidence = 0.95f)
        )
        val alprBeside = alprAhead.copy(
            direction = DirectionEstimate(RelativeDirection.BESIDE, DirectionSource.EXACT_GPS, confidence = 0.95f)
        )
        p.markAnnounced(alprAhead, 0)
        assertFalse(p.shouldAnnounce(alprBeside, 5_000))
    }

    @Test
    fun offRouteCrowdReportsNeverAnnounceOrBeep() {
        val p = AlertPolicy()
        val crowd = threat(bars = 6, trend = ApproachTrend.APPROACHING, category = ThreatCategory.CROWD_POLICE)
            .copy(source = SignalSource.CROWD, routeRelevance = RouteRelevance.OFF_ROUTE_MUTED, isMuted = true)
        assertTrue(AlertPolicy.isRouteSuppressed(crowd))
        assertFalse(p.shouldAnnounce(crowd, 0))
        assertFalse(p.beepsAllowed(crowd, 0))
        val onRoute = crowd.copy(routeRelevance = RouteRelevance.ON_ROUTE, isMuted = false)
        assertFalse(AlertPolicy.isRouteSuppressed(onRoute))
        // Non-fast-path crowd reports require 3 consecutive 1 s ON_ROUTE ticks before voicing or beeping.
        assertFalse("Tick 1 waits for onset debounce", p.shouldAnnounce(onRoute, 1_000))
        assertFalse("No Geiger beeps during debounce", p.beepsAllowed(onRoute, 1_000))
        assertFalse("Tick 2 waits for onset debounce", p.shouldAnnounce(onRoute, 2_000))
        assertTrue("Tick 3 confirms and announces", p.shouldAnnounce(onRoute, 3_000))
        p.markAnnounced(onRoute, 3_000)

        // Repeated blips while staying visible as OFF_ROUTE_MUTED for >60 s must not re-announce.
        assertFalse(p.shouldAnnounce(crowd, 40_000))
        assertFalse(p.shouldAnnounce(crowd, 75_000))
        assertFalse(p.shouldAnnounce(onRoute, 76_000))
    }

    @Test
    fun highConfidenceAheadCrowdReportAnnouncesImmediatelyOnTickOne() {
        val p = AlertPolicy()
        val fastPath = threat(
            bars = 6,
            trend = ApproachTrend.APPROACHING,
            conf = ConfidenceLevel.HIGH,
            category = ThreatCategory.CROWD_POLICE,
            direction = DirectionEstimate(RelativeDirection.AHEAD, DirectionSource.EXACT_GPS, confidence = 0.95f)
        ).copy(source = SignalSource.CROWD, routeRelevance = RouteRelevance.ON_ROUTE, isMuted = false)
        assertTrue(AlertPolicy.isCrowdFastPath(fastPath))
        assertTrue("Fast-path crowd report fires immediately", p.shouldAnnounce(fastPath, 0))
    }

    @Test
    fun transientSuppressedTickResetsCrowdOnsetStreak() {
        val p = AlertPolicy()
        val onRoute = threat(bars = 5, trend = ApproachTrend.STEADY, category = ThreatCategory.CROWD_POLICE)
            .copy(source = SignalSource.CROWD, routeRelevance = RouteRelevance.ON_ROUTE, isMuted = false)
        val offRoute = onRoute.copy(routeRelevance = RouteRelevance.OFF_ROUTE_MUTED, isMuted = true)
        assertFalse(p.shouldAnnounce(onRoute, 0))
        assertFalse(p.shouldAnnounce(onRoute, 1_000))
        assertFalse(p.shouldAnnounce(offRoute, 2_000))
        assertFalse("Streak reset after off-route dip", p.shouldAnnounce(onRoute, 3_000))
        assertFalse(p.shouldAnnounce(onRoute, 4_000))
        assertTrue(p.shouldAnnounce(onRoute, 5_000))
    }

    @Test
    fun flickeringBarsAndTrendDoNotReannounceEveryTenSeconds() {
        // A re-announcement made while the signal had dipped used to lower the bar for the next
        // one: 6 bars, then "approaching" at 2 bars, then 4 bars counted as +2 again, and so on.
        val p = AlertPolicy()
        p.markAnnounced(threat(bars = 6), 0)
        val dipApproaching = threat(bars = 2, trend = ApproachTrend.APPROACHING)
        assertTrue(p.shouldAnnounce(dipApproaching, 12_000))
        p.markAnnounced(dipApproaching, 12_000)
        assertFalse("4 bars is not above the 6 already announced", p.shouldAnnounce(threat(bars = 4), 24_000))
        assertTrue("8 bars is", p.shouldAnnounce(threat(bars = 8), 36_000))
    }

    @Test
    fun confidenceThatDropsAndRecoversIsNotAnEscalation() {
        val p = AlertPolicy()
        p.markAnnounced(threat(conf = ConfidenceLevel.HIGH), 0)
        val dip = threat(conf = ConfidenceLevel.LOW, trend = ApproachTrend.APPROACHING)
        assertTrue(p.shouldAnnounce(dip, 12_000))
        p.markAnnounced(dip, 12_000)
        assertFalse("HIGH was already announced", p.shouldAnnounce(threat(conf = ConfidenceLevel.HIGH), 24_000))
    }

    @Test
    fun faintChirpOnlyRouterGetsNoGeigerTrain() {
        val p = AlertPolicy()
        val faint = threat().copy(smoothedRssi = -90.0)
        p.markAnnounced(faint, 0)
        assertFalse("One chirp, no beeps after it", p.beepsAllowed(faint, 1_000))
        assertTrue("Approaching: voiced and beeps", p.beepsAllowed(faint.copy(trend = ApproachTrend.APPROACHING), 2_000))
    }

    @Test
    fun aChirpOnlyRouterIsNeverSpokenAsLost() {
        val p = AlertPolicy()
        val faint = threat().copy(smoothedRssi = -90.0)
        p.markAnnounced(faint, 0)
        assertTrue("It was never voiced", p.takeLost(emptySet(), 46_000).isEmpty())

        val q = AlertPolicy()
        q.markAnnounced(faint, 0)
        q.markAnnounced(threat().copy(smoothedRssi = -70.0, signalBars = 5), 12_000)
        assertEquals("Voiced once it got stronger", 1, q.takeLost(emptySet(), 60_000).size)
    }

    @Test
    fun aWallClockStepBackDoesNotStallCooldownsOrTheBeepCutoff() {
        val p = AlertPolicy()
        p.markAnnounced(threat(bars = 3), 1_000_000)
        assertFalse(p.shouldAnnounce(threat(bars = 3), 1_005_000))
        // Network time correction: the clock jumps back ten minutes.
        assertFalse("Still inside the 10 s floor", p.shouldAnnounce(threat(bars = 5), 410_000))
        assertTrue("10 s of real time later the escalation is announced", p.shouldAnnounce(threat(bars = 5), 416_000))

        val q = AlertPolicy()
        q.markAnnounced(threat(), 1_000_000)
        assertTrue(q.beepsAllowed(threat(), 400_000))
        assertFalse("Steady for 35 s of real time: beeps stop", q.beepsAllowed(threat(), 435_000))
    }

    @Test
    fun aPlaneThatDropsOutForAMinuteIsTheSamePlaneWhenItReturns() {
        // Field (Dec 23): two aircraft came back after 62 s, 77 s and 623 s off the feed and were
        // each announced as new.
        val p = AlertPolicy()
        val plane = threat(category = ThreatCategory.POLICE_AIRCRAFT, conf = ConfidenceLevel.HIGH)
        assertTrue(p.shouldAnnounce(plane, 0))
        p.markAnnounced(plane, 0)
        p.shouldAnnounce(plane, 30_000)
        assertFalse("back after 77 s", p.shouldAnnounce(plane, 107_000))
        assertFalse("back after another 623 s", p.shouldAnnounce(plane, 730_000))
        assertTrue("gone for over a quarter of an hour: a new visit", p.shouldAnnounce(plane, 730_000 + 16 * 60_000L))
        // A patrol router still starts a new encounter after one minute.
        val q = AlertPolicy()
        q.markAnnounced(threat(), 0)
        assertTrue(q.shouldAnnounce(threat(), 77_000))
    }
}
