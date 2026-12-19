package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudibleThreatAndR8MuteTest {

    private val now = 10_000L
    private val settings = SentinelSettings()

    private fun r8(band: String, ghz: Double?) = DetectedThreat(
        id = "R8:${band}_$ghz", macOrId = "R8:$band", displayName = "$band $ghz GHz", vendor = "Uniden R8",
        category = ThreatCategory.RADAR_BAND, confidence = ConfidenceLevel.HIGH,
        source = SignalSource.UNIDEN_R8, rawRssi = -55, smoothedRssi = -55.0, signalBars = 6,
        trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now, r8FrequencyGhz = ghz
    )

    private val crowd = DetectedThreat(
        id = "CROWD:test:1", macOrId = "CROWD:test:1", displayName = "Police Reported Ahead", vendor = "Crowd",
        category = ThreatCategory.CROWD_POLICE, confidence = ConfidenceLevel.HIGH,
        source = SignalSource.CROWD, rawRssi = -50, smoothedRssi = -50.0, signalBars = 5,
        trend = ApproachTrend.APPROACHING, firstSeenMs = now, lastSeenMs = now,
        routeRelevance = RouteRelevance.ON_ROUTE
    )

    private fun evaluate(
        engine: ThreatFusionEngine,
        r8Alerts: List<DetectedThreat> = emptyList(),
        crowdAlerts: List<DetectedThreat> = emptyList()
    ) = engine.evaluate(settings, emptyList(), 10.0, 20.0, 50f, crowdAlerts = crowdAlerts, nowMs = now, r8Alerts = r8Alerts)

    @Test
    fun aLiveR8AlertDoesNotSilenceSentinelForOtherThreats() {
        // The R8 speaks for its own alerts, so Sentinel stays quiet for them. While one was on top,
        // a police report or patrol router that appeared was never announced at all.
        val snap = evaluate(ThreatFusionEngine(), r8Alerts = listOf(r8("KA", 34.7)), crowdAlerts = listOf(crowd))
        assertEquals("The HUD still shows the R8 alert on top", SignalSource.UNIDEN_R8, snap.topThreat?.source)
        assertEquals("Audio goes to the best threat that is not the R8's", crowd.id, snap.topAudibleThreat?.id)
    }

    @Test
    fun withOnlyR8AlertsThereIsNothingForSentinelToSay() {
        val snap = evaluate(ThreatFusionEngine(), r8Alerts = listOf(r8("KA", 34.7), r8("K", 24.15)))
        assertNotNull(snap.topThreat)
        assertNull(snap.topAudibleThreat)
    }

    @Test
    fun withoutTheR8TheAudibleThreatIsTheTopThreat() {
        val snap = evaluate(ThreatFusionEngine(), crowdAlerts = listOf(crowd))
        assertEquals(crowd.id, snap.topThreat?.id)
        assertEquals(snap.topThreat?.id, snap.topAudibleThreat?.id)

        val empty = evaluate(ThreatFusionEngine())
        assertNull(empty.topThreat)
        assertNull(empty.topAudibleThreat)
    }

    @Test
    fun anOffRouteReportIsNotAudibleEither() {
        val offRoute = crowd.copy(isMuted = true, routeRelevance = RouteRelevance.OFF_ROUTE_MUTED)
        val snap = evaluate(ThreatFusionEngine(), r8Alerts = listOf(r8("KA", 34.7)), crowdAlerts = listOf(offRoute))
        assertNull(snap.topAudibleThreat)
    }

    @Test
    fun mutingOneKaFrequencyLeavesAnotherKaSignalAudible() {
        // Mute was band-wide: silencing a known false Ka source also hid a real Ka gun.
        val engine = ThreatFusionEngine()
        val falseAlarm = r8("KA", 34.7)
        val realGun = r8("KA", 35.5)
        engine.muteThreatTemporarily(ThreatFusionEngine.muteKey(falseAlarm), nowMs = now)

        val shown = evaluate(engine, r8Alerts = listOf(falseAlarm, realGun)).activeThreats
            .filter { it.source == SignalSource.UNIDEN_R8 }
        assertEquals(2, shown.size)
        assertTrue(shown.first { it.r8FrequencyGhz == 34.7 }.isMuted)
        assertFalse(shown.first { it.r8FrequencyGhz == 35.5 }.isMuted)

        engine.unmuteThreat(ThreatFusionEngine.muteKey(falseAlarm))
        assertFalse(evaluate(engine, r8Alerts = listOf(falseAlarm)).activeThreats.single().isMuted)
    }

    @Test
    fun muteKeysAreFrequencySpecificForTheR8AndTheRadioIdOtherwise() {
        assertEquals("R8:KA@34.700", ThreatFusionEngine.muteKey(r8("KA", 34.7)))
        assertEquals("R8:KA@35.500", ThreatFusionEngine.muteKey(r8("KA", 35.5)))
        assertEquals("No frequency (laser): the band", "R8:LASER", ThreatFusionEngine.muteKey(r8("LASER", null)))
        assertEquals(crowd.macOrId, ThreatFusionEngine.muteKey(crowd))
    }
}
