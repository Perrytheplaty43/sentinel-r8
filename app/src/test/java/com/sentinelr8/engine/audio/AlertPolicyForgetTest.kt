package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyForgetTest {

    private fun router(id: String) = DetectedThreat(
        id = id, macOrId = id, displayName = "Cradlepoint Mobile Router", vendor = "Cradlepoint",
        category = ThreatCategory.MOBILE_PATROL_ROUTER, confidence = ConfidenceLevel.MEDIUM,
        source = SignalSource.WIFI, rawRssi = -70, smoothedRssi = -70.0, signalBars = 4,
        trend = ApproachTrend.STEADY, firstSeenMs = 0, lastSeenMs = 0, spokenLabel = "Patrol router"
    )

    @Test
    fun aDismissedThreatIsNeverReportedLost() {
        // The driver muted it, locked it out or marked it "not police": no "signal lost" later.
        val p = AlertPolicy()
        val t = router("WIFI:00:30:44:AA:BB:01")
        p.markAnnounced(t, 0)
        p.forget(t.id)
        assertTrue(p.takeLost(emptySet(), 46_000).isEmpty())
        assertTrue(p.takeLost(emptySet(), 600_000).isEmpty())
    }

    @Test
    fun forgettingOneThreatLeavesTheOthersAlone() {
        val p = AlertPolicy()
        val dismissed = router("WIFI:00:30:44:AA:BB:01")
        val kept = router("WIFI:00:30:44:AA:BB:02")
        p.markAnnounced(dismissed, 0)
        p.markAnnounced(kept, 0)
        p.forget(dismissed.id)
        p.forget("WIFI:NEVER:SEEN")
        assertEquals(listOf(kept.id), p.takeLost(emptySet(), 46_000).map { it.id })
    }

    @Test
    fun aForgottenThreatThatComesBackIsANewEncounter() {
        val p = AlertPolicy()
        val t = router("WIFI:00:30:44:AA:BB:01")
        p.markAnnounced(t, 0)
        p.forget(t.id)
        assertTrue(p.shouldAnnounce(t, 1_000))
    }
}
