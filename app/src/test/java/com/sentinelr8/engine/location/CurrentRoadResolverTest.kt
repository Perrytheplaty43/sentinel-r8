package com.sentinelr8.engine.location

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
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
        r.onLocation(lat, lng, nowMs = 0L, speedMph = 55f)
        runCurrent()
        assertEquals(1, fake.calls)
        // In flight: further fixes never queue another lookup.
        r.onLocation(lat + 300 * dLat, lng, nowMs = 1_000L, speedMph = 55f)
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

    // Neutral synthetic position and road names for the Dec 16-17 regressions below.
    private val nLat = 10.0
    private val nLng = 20.0

    @Test
    fun aHighwayAmongSeveralGeocoderResultsWinsOnlyAtSpeed() {
        // Field regression: on a freeway the single nearest result was the street on the overpass.
        val candidates = listOf("Main St" to "100", "Frontage Rd" to null, null to "I-80")
        assertEquals("I-80", CurrentRoadResolver.pickRoadNameFrom(
            candidates.map { (t, f) -> RoadCandidate(t, f, null) }, speedMph = 55f
        ))
        // Below 35 mph (parallel city arterial or overpass), do not snap to candidates [1..4].
        assertEquals("Main St", CurrentRoadResolver.pickRoadNameFrom(
            candidates.map { (t, f) -> RoadCandidate(t, f, null) }, speedMph = 20f
        ))
        // Candidate [0] itself being a highway is always honored (e.g. stop-and-go freeway traffic).
        assertEquals("I-80", CurrentRoadResolver.pickRoadNameFrom(
            listOf(RoadCandidate(null, "I-80", null), RoadCandidate("Main St", "100", null)), speedMph = 5f
        ))
        assertEquals("Main St", CurrentRoadResolver.pickRoadName(listOf("Main St" to "100", "Oak Ave" to "7")))
        assertNull(CurrentRoadResolver.pickRoadName(emptyList()))
    }

    @Test
    fun aChangeOfRoadNeedsTwoLookupsToAgree() = runTest {
        val fake = FakeLookup()
        val r = resolver(fake)
        suspend fun answer(road: String?, atMs: Long, step: Int, speedMph: Float = 30f) {
            fake.next = CompletableDeferred()
            r.onLocation(nLat + step * 300 * dLat, nLng, nowMs = atMs, speedMph = speedMph)
            runCurrent()
            fake.next.complete(Result.success(road))
            runCurrent()
        }
        answer("I-80", 0L, 0, speedMph = 55f)
        assertEquals("First answer is taken at once", "I-80", r.currentRoad.value)
        answer("Main St", 10_000L, 1)
        assertEquals("One overpass answer does not switch roads", "I-80", r.currentRoad.value)
        answer("I-80", 20_000L, 2)
        assertEquals("I-80", r.currentRoad.value)
        answer("Main St", 30_000L, 3)
        answer("Main St", 40_000L, 4)
        assertEquals("Two in a row do", "Main St", r.currentRoad.value)
    }

    @Test
    fun theHighwayIsReadFromTheAddressLineWhenOtherFieldsNameLocalStreets() {
        // Field regression: on interstates the road under the speed readout jumped between local
        // streets; the Geocoder named the interstate only in the formatted address line.
        val candidates = listOf(
            RoadCandidate("Main St", "120", "120 Main St, Springfield, ST 00000"),
            RoadCandidate(null, null, "I-80, Springfield, ST 00000")
        )
        assertEquals("I-80", CurrentRoadResolver.pickRoadNameFrom(candidates, speedMph = 55f))
    }

    @Test
    fun atFreewaySpeedTheInterstateIsKeptAgainstAlternatingLocalStreets() = runTest {
        val fake = FakeLookup()
        val r = resolver(fake)
        var step = 0
        suspend fun answer(road: String?, speed: Float) {
            step++
            fake.next = CompletableDeferred()
            r.onLocation(nLat + step * 300 * dLat, nLng, nowMs = step * 10_000L, speedMph = speed)
            runCurrent()
            fake.next.complete(Result.success(road))
            runCurrent()
        }
        answer("Oak Ave", 65f)
        assertNull("At speed, a first local answer is not flashed", r.currentRoad.value)
        answer("I-80", 65f)
        assertEquals("I-80", r.currentRoad.value)
        for (local in listOf("Main St", "Oak Ave", "Main St", "Elm St", "Main St", "Main St")) {
            answer(local, 65f)
            assertEquals("Stray answers never replace the interstate", "I-80", r.currentRoad.value)
            answer("I-80", 65f)
        }
        // Really exited: three agreeing answers.
        answer("Main St", 50f)
        answer("Main St", 50f)
        assertEquals("I-80", r.currentRoad.value)
        answer("Main St", 50f)
        assertEquals("Main St", r.currentRoad.value)
    }

    @Test
    fun emptyGeocoderAnswerNeverWipesAValidNonStaleRoad() = runTest {
        val fake = FakeLookup()
        val r = resolver(fake)
        suspend fun answer(road: String?, atMs: Long, step: Int, speed: Float = 25f) {
            fake.next = CompletableDeferred()
            r.onLocation(nLat + step * 300 * dLat, nLng, nowMs = atMs, speedMph = speed)
            runCurrent()
            fake.next.complete(Result.success(road))
            runCurrent()
        }
        answer("Main St", 0L, 0, speed = 25f)
        assertEquals("Main St", r.currentRoad.value)
        repeat(4) { i ->
            answer(null, (i + 1) * 10_000L, i + 1, speed = 25f)
            assertEquals("Empty geocoder answers keep Main St", "Main St", r.currentRoad.value)
        }
    }

    @Test
    fun agreementRules() {
        assertEquals(1, RoadAgreement.lookupsNeeded(null, "Main St", 20f))
        assertEquals(2, RoadAgreement.lookupsNeeded(null, "I-80", 20f))
        assertEquals(2, RoadAgreement.lookupsNeeded(null, "Main St", 60f))
        assertEquals(1, RoadAgreement.lookupsNeeded(null, "I-80", 60f))
        assertEquals(3, RoadAgreement.lookupsNeeded("I-80", "Main St", 60f))
        assertEquals(3, RoadAgreement.lookupsNeeded("I-80", null, 60f))
        assertEquals(2, RoadAgreement.lookupsNeeded("I-80", "I-90", 60f))
        assertEquals(2, RoadAgreement.lookupsNeeded("I-80", "Main St", 30f))
    }

    @Test
    fun anotherSpellingOfTheCurrentRoadConfirmsItAndSpellingsOfANewRoadAgree() = runTest {
        val fake = FakeLookup()
        val r = resolver(fake)
        var step = 0
        suspend fun answer(road: String?, speed: Float = 25f) {
            step++
            fake.next = CompletableDeferred()
            r.onLocation(nLat + step * 300 * dLat, nLng, nowMs = step * 10_000L, speedMph = speed)
            runCurrent()
            fake.next.complete(Result.success(road))
            runCurrent()
        }
        answer("Oak Ave")
        assertEquals("Oak Ave", r.currentRoad.value)
        answer("Oak Avenue")
        assertEquals("Same road, display kept", "Oak Ave", r.currentRoad.value)
        answer("Main St")
        answer("Main Street")
        assertEquals("Two spellings of the new road agree", "Main Street", r.currentRoad.value)
        assertTrue(RoadAgreement.sameRoad("I-405", "Interstate 405 N"))
        assertFalse("Opposite carriageways differ", RoadAgreement.sameRoad("I-405 N", "I-405 S"))
        assertFalse(RoadAgreement.sameRoad("Main St", "Main Ave"))
        assertFalse(RoadAgreement.sameRoad("Main St", null))
    }

    @Test
    fun aLookupThatNeverReturnsIsAbandonedAndItsLateAnswerIgnored() = runTest {
        val answers = listOf(CompletableDeferred<Result<String?>>(), CompletableDeferred<Result<String?>>())
        var calls = 0
        // Ignores cancellation, like a blocking Geocoder call that outlives its timeout.
        val r = CurrentRoadResolver(backgroundScope, RoadLookup { _, _ ->
            val i = calls++
            withContext(NonCancellable) { answers[i].await() }
        })
        r.onLocation(nLat, nLng, nowMs = 0L)
        runCurrent()
        r.onLocation(nLat + 300 * dLat, nLng, nowMs = 10_000L)
        runCurrent()
        assertEquals("Still waiting: no second lookup", 1, calls)
        r.onLocation(nLat + 600 * dLat, nLng, nowMs = CurrentRoadResolver.STUCK_LOOKUP_MS + 1_000L)
        runCurrent()
        assertEquals("Stuck lookup abandoned, a new one started", 2, calls)
        assertEquals(1, r.lookupsFailed)
        answers[1].complete(Result.success("Oak Ave"))
        runCurrent()
        assertEquals("Oak Ave", r.currentRoad.value)
        answers[0].complete(Result.success("Elm St"))
        runCurrent()
        assertEquals("The abandoned lookup's late answer is dropped", "Oak Ave", r.currentRoad.value)
    }

    @Test
    fun aRoadIsKeptWhileParkedWithFreshFixesAndExpiresWhenFixesStop() = runTest {
        val fake = FakeLookup()
        val r = resolver(fake)
        r.onLocation(nLat, nLng, nowMs = 0L)
        runCurrent()
        fake.next.complete(Result.success("Main St"))
        runCurrent()
        // A long red light: fixes keep arriving at the same spot well past the 90 s age limit.
        for (t in 10_000L..200_000L step 10_000L) {
            r.onLocation(nLat + 3 * dLat, nLng, nowMs = t)
            assertEquals("Parked at $t ms", "Main St", r.currentRoad.value)
        }
        assertEquals("No geocoder traffic while parked", 1, fake.calls)
        // Fixes stop (garage, tunnel): age expires it again.
        r.expireIfStale(nowMs = 215_000L)
        assertNull(r.currentRoad.value)
    }

    @Test
    fun policyParkedOnlyWithFreshFixesNearTheResolvedPoint() {
        assertFalse(policy.isStale(200_000L, lat, lng, 0L, lat, lng, lastFixMs = 195_000L))
        assertTrue("Fixes stopped", policy.isStale(200_000L, lat, lng, 0L, lat, lng, lastFixMs = 150_000L))
        assertTrue("Moved away", policy.isStale(200_000L, lat + 80 * dLat, lng, 0L, lat, lng, lastFixMs = 199_000L))
        assertTrue("Too far, however recent", policy.isStale(1_000L, lat + 2_100 * dLat, lng, 0L, lat, lng, lastFixMs = 1_000L))
    }
}
