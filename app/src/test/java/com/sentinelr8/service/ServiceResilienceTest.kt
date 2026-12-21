package com.sentinelr8.service

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ServiceResilienceTest {

    @Test
    fun guardedIterationSwallowsFailureSoTheLoopCarriesOn() {
        var handled = 0
        for (i in 0 until 5) {
            val ok = runGuarded("test", "iteration $i") {
                if (i == 2) throw IllegalStateException("bad packet")
                handled++
            }
            assertEquals(i != 2, ok)
        }
        // The packet that failed is dropped; every packet after it is still processed.
        assertEquals(4, handled)
    }

    @Test
    fun guardedIterationNeverSwallowsCancellation() {
        try {
            runGuarded("test", "cancelled") { throw CancellationException("stop") }
            fail("Cancellation must propagate so Stop can end the loop")
        } catch (_: CancellationException) {
            // expected
        }
    }

    @Test
    fun guardedIterationSupportsEarlyReturnFromTheBlock() {
        var reached = false
        val ok = runGuarded("test", "early return") {
            if (true) return@runGuarded
            reached = true
        }
        assertTrue(ok)
        assertFalse(reached)
    }

    @Test
    fun scopeWithLoggingHandlerSurvivesAFailedCoroutine() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + loggingExceptionHandler("test"))
        try {
            scope.launch { throw IllegalStateException("boom") }.join()
            var ranAfter = false
            scope.launch { ranAfter = true }.join()
            assertTrue("Sibling coroutines keep running after one fails", ranAfter)
        } finally {
            scope.cancel()
        }
    }

    private fun threat(source: SignalSource) = DetectedThreat(
        id = "X", macOrId = "X", displayName = "X", vendor = "X",
        category = ThreatCategory.MOBILE_PATROL_ROUTER, confidence = ConfidenceLevel.MEDIUM,
        source = source, rawRssi = -60, smoothedRssi = -60.0, signalBars = 4,
        trend = ApproachTrend.STEADY, firstSeenMs = 0, lastSeenMs = 0
    )

    @Test
    fun onlyRadioThreatsCanBeLockedOutFromTheNotificationOrTile() {
        assertTrue(ScanNotificationText.canLockOut(threat(SignalSource.WIFI)))
        assertTrue(ScanNotificationText.canLockOut(threat(SignalSource.BLE)))
        assertFalse(ScanNotificationText.canLockOut(threat(SignalSource.CROWD)))
        assertFalse(ScanNotificationText.canLockOut(threat(SignalSource.LOCAL_MAP)))
        assertFalse(ScanNotificationText.canLockOut(threat(SignalSource.UNIDEN_R8)))
        assertFalse(ScanNotificationText.canLockOut(threat(SignalSource.ADSB)))
    }

    @Test
    fun crowdAlertsWithoutGpsExpireAfterTheReportRetention() {
        val now = 1_000_000L
        val fresh = threat(SignalSource.CROWD).copy(id = "fresh", lastSeenMs = now - 10_000)
        val edge = threat(SignalSource.CROWD).copy(id = "edge", lastSeenMs = now - 150_000)
        val stale = threat(SignalSource.CROWD).copy(id = "stale", lastSeenMs = now - 150_001)
        val slightlyAhead = threat(SignalSource.CROWD).copy(id = "ahead", lastSeenMs = now + 5_000)
        val future = threat(SignalSource.CROWD).copy(id = "future", lastSeenMs = now + 120_000)
        val kept = expireUnprojectedCrowdAlerts(listOf(fresh, edge, stale, slightlyAhead, future), now)
        assertEquals(listOf("fresh", "edge", "ahead"), kept.map { it.id })
    }

    @Test
    fun aFailureRepeatingEveryPacketIsLoggedOncePerInterval() {
        GuardedFailureLog.resetForTest()
        val e = IllegalStateException("bad")
        assertTrue(GuardedFailureLog.report("t", "ingest", e, nowMs = 0L))
        assertFalse(GuardedFailureLog.report("t", "ingest", e, nowMs = 5L))
        assertFalse(GuardedFailureLog.report("t", "ingest", e, nowMs = 9_999L))
        assertTrue("Another kind of failure is not held back", GuardedFailureLog.report("t", "tick", e, nowMs = 10L))
        assertTrue(GuardedFailureLog.report("t", "ingest", e, nowMs = GuardedFailureLog.INTERVAL_MS))
    }

    @Test
    fun aircraftAlertsWithoutGpsExpireWithTheirAdsbPositions() {
        val now = 1_000_000L
        val ttl = com.sentinelr8.engine.aircraft.AircraftProjector.DEFAULT_CACHE_TTL_MS
        val fresh = threat(SignalSource.ADSB).copy(id = "fresh", lastSeenMs = now - 20_000)
        val stale = threat(SignalSource.ADSB).copy(id = "stale", lastSeenMs = now - ttl - 1)
        assertEquals(listOf("fresh"), expireUnprojectedAircraftAlerts(listOf(fresh, stale), now).map { it.id })
    }
}
