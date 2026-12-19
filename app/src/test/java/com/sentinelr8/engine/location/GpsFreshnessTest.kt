package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsFreshnessTest {

    private val fix = 1_000_000L

    @Test
    fun aFixIsLiveForTenSeconds() {
        assertTrue(GpsFreshness.isFresh(fix, fix))
        assertTrue(GpsFreshness.isFresh(fix, fix + GpsFreshness.FRESH_MS))
        assertFalse(GpsFreshness.isFresh(fix, fix + GpsFreshness.FRESH_MS + 1))
        assertFalse(GpsFreshness.isStale(fix, fix + GpsFreshness.FRESH_MS))
        assertTrue(GpsFreshness.isStale(fix, fix + GpsFreshness.FRESH_MS + 1))
    }

    @Test
    fun beforeTheFirstFixNothingIsUsableAndNothingIsCalledStale() {
        assertNull(GpsFreshness.ageMs(null, fix))
        assertFalse(GpsFreshness.isFresh(null, fix))
        assertFalse("No fix yet is 'acquiring', not 'lost'", GpsFreshness.isStale(null, fix))
        assertFalse(GpsFreshness.isPositionUsable(null, fix))
        assertFalse(GpsFreshness.isHeadingUsable(true, null, fix))
    }

    @Test
    fun thePositionOutlivesTheHeadingButOnlyForTheGracePeriod() {
        // In a tunnel: the heading goes after 10 s, distances from the last position after 2 min.
        val inTunnel = fix + 30_000L
        assertFalse(GpsFreshness.isHeadingUsable(true, fix, inTunnel))
        assertTrue(GpsFreshness.isPositionUsable(fix, inTunnel))
        assertTrue(GpsFreshness.isPositionUsable(fix, fix + GpsFreshness.POSITION_GRACE_MS))
        assertFalse(GpsFreshness.isPositionUsable(fix, fix + GpsFreshness.POSITION_GRACE_MS + 1))
    }

    @Test
    fun aHeadingNeedsBothAValidCourseAndAFreshFix() {
        assertTrue(GpsFreshness.isHeadingUsable(true, fix, fix + 2_000L))
        assertFalse(GpsFreshness.isHeadingUsable(false, fix, fix + 2_000L))
    }

    @Test
    fun aClockThatStepsBackwardsDoesNotMakeAFixLookOld() {
        assertEquals(0L, GpsFreshness.ageMs(fix, fix - 5_000L))
        assertTrue(GpsFreshness.isFresh(fix, fix - 5_000L))
    }

    @Test
    fun roadLookupsAreSpacedFurtherApartAtHighwaySpeed() {
        val p = RoadQueryPolicy()
        assertEquals("Stopped: base distance", p.requeryDistanceM, p.requeryDistanceFor(0f), 0.001)
        assertEquals("Town speed: base distance", p.requeryDistanceM, p.requeryDistanceFor(25f), 0.001)
        val highway = p.requeryDistanceFor(70f)
        assertTrue("70 mph: ten seconds of travel", highway > 305.0 && highway < 320.0)
        assertEquals("Capped", 450.0, p.requeryDistanceFor(150f), 0.001)
        assertEquals(p.requeryDistanceM, p.requeryDistanceFor(-5f), 0.001)

        // 300 m north of the last query, 5 s later: a lookup in town, not yet on the highway.
        val lat0 = 10.0
        val lng0 = 20.0
        val lat1 = lat0 + 300.0 / 111_320.0
        assertTrue(p.shouldQuery(5_000L, lat1, lng0, 0L, lat0, lng0, lastQueryFailed = false, speedMph = 25f))
        assertFalse(p.shouldQuery(5_000L, lat1, lng0, 0L, lat0, lng0, lastQueryFailed = false, speedMph = 70f))
        assertTrue("Default speed keeps the old behaviour", p.shouldQuery(5_000L, lat1, lng0, 0L, lat0, lng0, false))
    }
}
