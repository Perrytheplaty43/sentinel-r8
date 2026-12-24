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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Field, 23 December 2026: two police aircraft were in range for 81 minutes and the app spoke a
 * plane alert 15 times. A tapped mute lasted 5 minutes and the plane was then announced again as
 * new. The owner asked for planes to be shown without sound unless he switches the sound on.
 */
class AircraftSoundAndMuteTest {

    private val t0 = 1_000_000L
    private val minute = 60_000L

    private fun plane(id: String = "ADSB:TEST01") = DetectedThreat(
        id = id, macOrId = id, displayName = "Police helicopter", vendor = "State patrol",
        category = ThreatCategory.POLICE_AIRCRAFT, confidence = ConfidenceLevel.HIGH,
        source = SignalSource.ADSB, rawRssi = -60, smoothedRssi = -60.0, signalBars = 5,
        trend = ApproachTrend.STEADY, firstSeenMs = t0, lastSeenMs = t0, distanceMeters = 6_000.0
    )

    private val report = DetectedThreat(
        id = "CROWD:test:1", macOrId = "CROWD:test:1", displayName = "Police reported ahead", vendor = "Crowd",
        category = ThreatCategory.CROWD_POLICE, confidence = ConfidenceLevel.HIGH,
        source = SignalSource.CROWD, rawRssi = -50, smoothedRssi = -50.0, signalBars = 5,
        trend = ApproachTrend.APPROACHING, firstSeenMs = t0, lastSeenMs = t0,
        routeRelevance = RouteRelevance.ON_ROUTE
    )

    private fun evaluate(
        engine: ThreatFusionEngine,
        nowMs: Long,
        planes: List<DetectedThreat> = emptyList(),
        reports: List<DetectedThreat> = emptyList(),
        settings: SentinelSettings = SentinelSettings()
    ) = engine.evaluate(settings, emptyList(), 10.0, 20.0, 50f, crowdAlerts = reports, nowMs = nowMs, aircraftAlerts = planes)

    @Test
    fun aPlaneIsShownButNotSoundedUntilItsSoundIsSwitchedOn() {
        val quiet = evaluate(ThreatFusionEngine(), t0, planes = listOf(plane()))
        assertEquals("still on screen", 1, quiet.aircraftAlerts.size)
        assertEquals("and still the main alert on the screen", plane().id, quiet.topThreat?.id)
        assertNull("nothing to sound", quiet.topAudibleThreat)

        val loud = evaluate(ThreatFusionEngine(), t0, planes = listOf(plane()), settings = SentinelSettings(aircraftSoundEnabled = true))
        assertEquals(plane().id, loud.topAudibleThreat?.id)
    }

    @Test
    fun aSilentPlaneDoesNotKeepAReportFromSounding() {
        val snap = evaluate(ThreatFusionEngine(), t0, planes = listOf(plane()), reports = listOf(report))
        assertEquals(report.id, snap.topAudibleThreat?.id)
        assertEquals("what sounds is also what the screen leads with", report.id, snap.topThreat?.id)
        // With its sound on, the plane outranks a report, as it did before.
        val loud = evaluate(
            ThreatFusionEngine(), t0, planes = listOf(plane()), reports = listOf(report),
            settings = SentinelSettings(aircraftSoundEnabled = true)
        )
        assertEquals(plane().id, loud.topThreat?.id)
    }

    @Test
    fun soundForPlanesIsOffByDefaultAndTheOlderSilenceListStillCounts() {
        assertTrue(SentinelSettings().isSoundOff(ThreatCategory.POLICE_AIRCRAFT))
        assertFalse(SentinelSettings(aircraftSoundEnabled = true).isSoundOff(ThreatCategory.POLICE_AIRCRAFT))
        assertTrue(
            SentinelSettings(aircraftSoundEnabled = true, silencedCategories = setOf(ThreatCategory.POLICE_AIRCRAFT))
                .isSoundOff(ThreatCategory.POLICE_AIRCRAFT)
        )
        // Nothing else changes by default.
        for (c in ThreatCategory.values()) {
            if (c != ThreatCategory.POLICE_AIRCRAFT) assertFalse(c.name, SentinelSettings().isSoundOff(c))
        }
        assertTrue(SentinelSettings(silencedCategories = setOf(ThreatCategory.FIXED_ALPR)).isSoundOff(ThreatCategory.FIXED_ALPR))
    }

    @Test
    fun aMutedPlaneStaysMutedForAsLongAsItIsAround() {
        val engine = ThreatFusionEngine()
        val loud = SentinelSettings(aircraftSoundEnabled = true)
        engine.muteWhileAround(plane().macOrId, nowMs = t0)
        for (m in 0..81) {
            val snap = evaluate(engine, t0 + m * minute, planes = listOf(plane()), settings = loud)
            assertTrue("minute $m", snap.aircraftAlerts.single().isMuted)
            assertNull("minute $m", snap.topAudibleThreat)
            assertNull("minute $m", snap.topThreat)
        }
    }

    @Test
    fun theMuteHoldsThroughAShortAbsenceAndEndsOnceThePlaneHasLeft() {
        val engine = ThreatFusionEngine()
        engine.muteWhileAround(plane().macOrId, nowMs = t0)
        evaluate(engine, t0, planes = listOf(plane()))
        // Off the feed for ten minutes, as at the edge of the search radius.
        for (m in 1..10) evaluate(engine, t0 + m * minute)
        assertTrue(evaluate(engine, t0 + 11 * minute, planes = listOf(plane())).aircraftAlerts.single().isMuted)
        // Gone for longer than the linger time: the next visit is a new one.
        var t = t0 + 11 * minute
        repeat(21) { t += minute; evaluate(engine, t) }
        assertFalse(evaluate(engine, t + minute, planes = listOf(plane())).aircraftAlerts.single().isMuted)
    }

    @Test
    fun aSecondTapUnmutesAndAnotherPlaneIsNotMuted() {
        val engine = ThreatFusionEngine()
        engine.muteWhileAround(plane().macOrId, nowMs = t0)
        val other = plane("ADSB:TEST02")
        val both = evaluate(engine, t0, planes = listOf(plane(), other)).aircraftAlerts
        assertTrue(both.first { it.id == plane().id }.isMuted)
        assertFalse(both.first { it.id == other.id }.isMuted)
        assertTrue(engine.isMuted(plane().macOrId, t0))

        engine.unmuteThreat(plane().macOrId)
        assertFalse(evaluate(engine, t0 + 1_000L, planes = listOf(plane())).aircraftAlerts.single().isMuted)
    }

    @Test
    fun everythingElseIsStillMutedForFiveMinutes() {
        val engine = ThreatFusionEngine()
        engine.muteThreatTemporarily(report.macOrId, nowMs = t0)
        assertTrue(evaluate(engine, t0 + 4 * minute, reports = listOf(report)).crowdAlerts.single().isMuted)
        assertFalse(evaluate(engine, t0 + 6 * minute, reports = listOf(report)).crowdAlerts.single().isMuted)
    }
}
