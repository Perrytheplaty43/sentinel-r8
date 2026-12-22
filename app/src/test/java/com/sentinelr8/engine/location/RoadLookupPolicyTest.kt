package com.sentinelr8.engine.location

import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadLookupPolicyTest {
    private fun state(crowd: Boolean, link: CrowdLinkState, sameRoad: Boolean = true) =
        SentinelHudState(settings = SentinelSettings(crowdEnabled = crowd, crowdSameRoadOnly = sameRoad), crowdState = link)

    @Test
    fun theAddressServiceIsAskedOnlyWhenItsAnswerIsUsed() {
        for (link in CrowdLinkState.entries) {
            assertEquals(link.name, link == CrowdLinkState.OK, RoadLookupPolicy.wanted(state(true, link), onlyWhenUsed = true))
        }
        assertFalse(RoadLookupPolicy.wanted(state(true, CrowdLinkState.OK, sameRoad = false), onlyWhenUsed = true))
        assertFalse(RoadLookupPolicy.wanted(state(false, CrowdLinkState.OK), onlyWhenUsed = true))
    }

    @Test
    fun otherwiseCrowdBeingOnIsEnough() {
        assertTrue(RoadLookupPolicy.wanted(state(true, CrowdLinkState.NO_PLUGIN, sameRoad = false), onlyWhenUsed = false))
        assertFalse(RoadLookupPolicy.wanted(state(false, CrowdLinkState.OK), onlyWhenUsed = false))
    }
}
