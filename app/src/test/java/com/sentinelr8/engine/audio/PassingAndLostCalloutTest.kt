package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PassingAndLostCalloutTest {

    private fun router(
        passed: Boolean = false,
        conf: ConfidenceLevel = ConfidenceLevel.MEDIUM,
        id: String = "WIFI:00:30:44:AA:BB:CC",
        source: SignalSource = SignalSource.WIFI,
        category: ThreatCategory = ThreatCategory.MOBILE_PATROL_ROUTER,
        distance: DistanceEstimate? = null,
        direction: DirectionEstimate = DirectionEstimate.NONE
    ) = DetectedThreat(
        id = id, macOrId = id, displayName = "Cradlepoint Mobile Router", vendor = "Cradlepoint",
        category = category, confidence = conf, source = source,
        rawRssi = -70, smoothedRssi = -70.0, signalBars = 4, trend = ApproachTrend.STEADY,
        firstSeenMs = 0, lastSeenMs = 0, spokenLabel = "Patrol router", passed = passed,
        distanceEstimate = distance, direction = direction
    )

    @Test
    fun mediumRouterGetsOnePassingCalloutWithoutAnyDirection() {
        val p = AlertPolicy()
        p.markAnnounced(router(), 0)
        assertFalse(p.shouldAnnounce(router(), 6_000))
        assertTrue("Peak-then-drop re-announces a MEDIUM router", p.shouldAnnounce(router(passed = true), 6_000))
        p.markAnnounced(router(passed = true), 6_000)
        assertFalse("Only once per encounter", p.shouldAnnounce(router(passed = true), 20_000))
    }

    @Test
    fun passingNeedsAtLeastMediumAndAPatrolCategory() {
        val low = AlertPolicy()
        low.markAnnounced(router(conf = ConfidenceLevel.LOW), 0)
        assertFalse(low.shouldAnnounce(router(conf = ConfidenceLevel.LOW, passed = true), 6_000))

        val alpr = AlertPolicy()
        alpr.markAnnounced(router(category = ThreatCategory.FIXED_ALPR), 0)
        assertFalse(alpr.shouldAnnounce(router(category = ThreatCategory.FIXED_ALPR, passed = true), 6_000))
    }

    @Test
    fun beepsStopOncePassed() {
        val p = AlertPolicy()
        assertTrue(p.beepsAllowed(router(), 0))
        assertFalse(p.beepsAllowed(router(passed = true), 1_000))
    }

    @Test
    fun passedCalloutText() {
        assertEquals("Patrol router passed", SentinelAudioEngine.buildSpokenCallout(router(passed = true)))
        assertEquals("Patrol router signal lost", SentinelAudioEngine.buildLostCallout(router()))
    }

    @Test
    fun coarseWifiDistanceIsSpokenAsABand() {
        val mid = DistanceEstimate(50.0, 25.0, 100.0, isExact = false, source = DirectionSource.KINEMATIC_RF, coarse = true)
        val ahead = DirectionEstimate(relative = RelativeDirection.AHEAD, source = DirectionSource.KINEMATIC_RF, confidence = 0.9f)
        assertEquals("Patrol router ahead, within 300 feet", SentinelAudioEngine.buildSpokenCallout(router(distance = mid, direction = ahead)))
        val far = mid.copy(meters = 200.0)
        assertEquals("Patrol router ahead", SentinelAudioEngine.buildSpokenCallout(router(distance = far, direction = ahead)))
    }

    @Test
    fun lostIsReportedOnceForAnnouncedRfPatrolTracks() {
        val p = AlertPolicy()
        val t = router()
        p.markAnnounced(t, 0)
        assertTrue(p.takeLost(setOf(t.id), 1_000).isEmpty())
        val lost = p.takeLost(emptySet(), 30_000)
        assertEquals(listOf(t.id), lost.map { it.id })
        assertTrue("Only once", p.takeLost(emptySet(), 31_000).isEmpty())
    }

    @Test
    fun reacquiredTrackIsAnnouncedAgainAfterLost() {
        val p = AlertPolicy()
        val t = router()
        p.markAnnounced(t, 0)
        p.takeLost(emptySet(), 30_000)
        assertTrue("Vanished then came back -> announce again", p.shouldAnnounce(t, 35_000))
    }

    @Test
    fun crowdAndUnannouncedTracksAreNeverLost() {
        val p = AlertPolicy()
        val waze = router(id = "WAZE:1", source = SignalSource.CROWD, category = ThreatCategory.CROWD_POLICE)
        p.markAnnounced(waze, 0)
        assertTrue(p.takeLost(emptySet(), 10_000).isEmpty())

        val p2 = AlertPolicy()
        p2.shouldAnnounce(router(), 0) // seen but never announced
        assertTrue(p2.takeLost(emptySet(), 10_000).isEmpty())
    }
}
