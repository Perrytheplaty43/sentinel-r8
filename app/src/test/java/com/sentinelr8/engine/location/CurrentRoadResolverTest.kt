package com.sentinelr8.engine.location

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrentRoadResolverTest {

    private val lat = 47.6101
    private val lng = -122.1880
    /** ~1 m of latitude. */
    private val dLat = 1.0 / 111_195.0

    private val policy = RoadQueryPolicy()

    @Test
    fun policyQueriesFirstTimeAfter250mOrAfter15sWhenMoving() {
        assertTrue(policy.shouldQuery(0L, lat, lng, null, null, null, false))
        assertFalse(policy.shouldQuery(5_000L, lat + 100 * dLat, lng, 0L, lat, lng, false))
        assertTrue(policy.shouldQuery(5_000L, lat + 260 * dLat, lng, 0L, lat, lng, false))
        assertTrue(policy.shouldQuery(15_000L, lat + 100 * dLat, lng, 0L, lat, lng, false))
        assertFalse("Parked: no timed re-query", policy.shouldQuery(60_000L, lat + 5 * dLat, lng, 0L, lat, lng, false))
        assertTrue("Last query failed: retry on the timer", policy.shouldQuery(15_000L, lat, lng, 0L, lat, lng, true))
        assertFalse(policy.shouldQuery(10_000L, lat, lng, 0L, lat, lng, true))
    }

    @Test
    fun policyStaleAfter90sOr2km() {
        assertFalse(policy.isStale(60_000L, lat, lng, 0L, lat, lng))
        assertTrue(policy.isStale(90_001L, lat, lng, 0L, lat, lng))
        assertTrue(policy.isStale(10_000L, lat + 2_100 * dLat, lng, 0L, lat, lng))
        assertFalse(policy.isStale(10_000L, null, null, 0L, lat, lng))
    }

    @Test
    fun pickRoadNamePrefersHighwayFeatureName() {
        assertEquals("I-405", CurrentRoadResolver.pickRoadName(null, "I-405"))
        assertEquals("I-405", CurrentRoadResolver.pickRoadName("116th Ave NE", "I-405"))
        assertEquals("NE 8th St", CurrentRoadResolver.pickRoadName("NE 8th St", "10500"))
        assertNull(CurrentRoadResolver.pickRoadName(" ", "Bellevue Square"))
    }

    private class FakeLookup : RoadLookup {
        var calls = 0
        var next: CompletableDeferred<Result<String?>> = CompletableDeferred()
        override suspend fun lookup(latitude: Double, longitude: Double): Result<String?> {
            calls++
            return next.await()
        }
    }

    private fun TestScope.resolver(fake: FakeLookup) = CurrentRoadResolver(backgroundScope, fake)

    @Test
    fun resolvesAsynchronouslyOneQueryAtATimeAndKeepsRoadOnFailure() = runTest {
        val fake = FakeLookup()
        val r = resolver(fake)
        r.onLocation(lat, lng, nowMs = 0L)
        runCurrent()
        assertEquals(1, fake.calls)
        // In flight: further fixes never queue another lookup.
        r.onLocation(lat + 300 * dLat, lng, nowMs = 1_000L)
        runCurrent()
        assertEquals(1, fake.calls)
        assertNull(r.currentRoad.value)

        fake.next.complete(Result.success("Interstate 405"))
        runCurrent()
        assertEquals("Interstate 405", r.currentRoad.value)

        // Offline: the lookup fails, the last road stays until it goes stale.
        fake.next = CompletableDeferred()
        r.onLocation(lat + 300 * dLat, lng, nowMs = 2_000L)
        runCurrent()
        assertEquals(2, fake.calls)
        fake.next.complete(Result.failure(java.io.IOException("offline")))
        runCurrent()
        assertEquals("Interstate 405", r.currentRoad.value)

        r.expireIfStale(nowMs = 91_000L)
        assertNull(r.currentRoad.value)
    }

    @Test
    fun movingFarWithoutAFreshAnswerClearsTheRoad() = runTest {
        val fake = FakeLookup()
        val r = resolver(fake)
        r.onLocation(lat, lng, nowMs = 0L)
        runCurrent()
        fake.next.complete(Result.success("NE 8th St"))
        runCurrent()
        assertEquals("NE 8th St", r.currentRoad.value)

        fake.next = CompletableDeferred()   // next lookup never answers
        r.onLocation(lat + 2_100 * dLat, lng, nowMs = 30_000L)
        assertNull(r.currentRoad.value)
    }

    @Test
    fun aLookupThatThrowsDegradesToNull() = runTest {
        val r = CurrentRoadResolver(backgroundScope, RoadLookup { _, _ -> throw IllegalStateException("grpc failed") })
        r.onLocation(lat, lng, nowMs = 0L)
        runCurrent()
        assertNull(r.currentRoad.value)
        // And it retries on the timer, not on every fix.
        r.onLocation(lat, lng, nowMs = 15_000L)
        runCurrent()
    }
}
