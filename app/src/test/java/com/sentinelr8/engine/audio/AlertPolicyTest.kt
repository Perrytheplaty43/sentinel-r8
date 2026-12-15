package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyTest {

    private fun threat(bars: Int = 3, trend: ApproachTrend = ApproachTrend.STEADY, conf: ConfidenceLevel = ConfidenceLevel.MEDIUM) =
        DetectedThreat(
            id = "t1", macOrId = "t1", displayName = "Cradlepoint", vendor = "v",
            category = ThreatCategory.MOBILE_PATROL_ROUTER, confidence = conf, source = SignalSource.WIFI,
            rawRssi = -80, smoothedRssi = -80.0, signalBars = bars, trend = trend, firstSeenMs = 0, lastSeenMs = 0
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
}
