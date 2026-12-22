package com.sentinelr8.engine.location

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.SentinelHudState

/**
 * When the phone's address service may be asked which road the car is on. The answer only filters
 * crowd reports, and the service gets the precise position, so an edition that
 * [Edition.ASKS_BEFORE_SHARING] asks only once a plug-in has answered and the road filter is on.
 */
object RoadLookupPolicy {
    fun wanted(state: SentinelHudState, onlyWhenUsed: Boolean = Edition.ASKS_BEFORE_SHARING): Boolean =
        state.settings.crowdEnabled &&
            (!onlyWhenUsed || (state.settings.crowdSameRoadOnly && state.crowdState == CrowdLinkState.OK))
}
