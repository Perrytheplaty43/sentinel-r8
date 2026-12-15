package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.RelativeDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class DirectionStabilizerTest {

    private fun est(rel: RelativeDirection, fast: Boolean = false, conf: Float = 0.55f) =
        DirectionEstimate(relative = rel, source = DirectionSource.KINEMATIC_RF, confidence = conf, isFastClosing = fast)

    @Test
    fun singleEvaluationBlipIsSuppressed() {
        val s = DirectionStabilizer()
        assertEquals(RelativeDirection.UNKNOWN, s.update(est(RelativeDirection.BEHIND), 1_000L).relative)
        assertEquals(RelativeDirection.UNKNOWN, s.update(DirectionEstimate.NONE, 2_000L).relative)
        assertEquals(RelativeDirection.UNKNOWN, s.update(est(RelativeDirection.AHEAD), 3_000L).relative)
    }

    @Test
    fun persistentClassIsAdoptedAfterConfirmWindow() {
        val s = DirectionStabilizer()
        assertEquals(RelativeDirection.UNKNOWN, s.update(est(RelativeDirection.AHEAD), 1_000L).relative)
        assertEquals(RelativeDirection.AHEAD, s.update(est(RelativeDirection.AHEAD), 2_000L).relative)
    }

    @Test
    fun strongEstimateIsAdoptedImmediatelyOnlyFromBlank() {
        val s = DirectionStabilizer()
        assertEquals(RelativeDirection.AHEAD, s.update(est(RelativeDirection.AHEAD, conf = 0.8f), 1_000L).relative)
        // ...but replacing an existing class still needs confirmation.
        assertEquals(RelativeDirection.UNKNOWN, s.update(est(RelativeDirection.BEHIND, conf = 0.8f), 2_000L).relative)
        assertEquals(RelativeDirection.BEHIND, s.update(est(RelativeDirection.BEHIND, conf = 0.8f), 3_000L).relative)
    }

    @Test
    fun fastClosingIsAdoptedImmediately() {
        val s = DirectionStabilizer()
        val shown = s.update(est(RelativeDirection.AHEAD, fast = true), 1_000L)
        assertEquals(RelativeDirection.AHEAD, shown.relative)
        assertEquals(true, shown.isFastClosing)
    }

    @Test
    fun confirmedClassIsHeldThroughBriefDropoutsAndChallengers() {
        val s = DirectionStabilizer(confirmMs = 900L, holdMs = 3_000L)
        s.update(est(RelativeDirection.AHEAD), 0L)
        s.update(est(RelativeDirection.AHEAD), 1_000L)
        // UNKNOWN dropout: held
        assertEquals(RelativeDirection.AHEAD, s.update(DirectionEstimate.NONE, 2_000L).relative)
        // Contradicting challenger: display blanks rather than asserting the stale class
        assertEquals(RelativeDirection.UNKNOWN, s.update(est(RelativeDirection.BEHIND), 3_000L).relative)
        // Challenger persists >= confirmMs: switches
        assertEquals(RelativeDirection.BEHIND, s.update(est(RelativeDirection.BEHIND), 4_000L).relative)
    }

    @Test
    fun oneOffChallengerDoesNotEraseConfirmedClass() {
        val s = DirectionStabilizer()
        s.update(est(RelativeDirection.AHEAD), 0L)
        s.update(est(RelativeDirection.AHEAD), 1_000L)
        assertEquals(RelativeDirection.UNKNOWN, s.update(est(RelativeDirection.BEHIND), 1_500L).relative)
        assertEquals(RelativeDirection.AHEAD, s.update(est(RelativeDirection.AHEAD), 2_000L).relative)
    }

    @Test
    fun holdShrinksWithSpeed() {
        // 40 m of travel at 25 m/s = 1.6 s hold.
        val s = DirectionStabilizer()
        s.update(est(RelativeDirection.AHEAD), 0L, 25f)
        s.update(est(RelativeDirection.AHEAD), 1_000L, 25f)
        assertEquals(RelativeDirection.AHEAD, s.update(DirectionEstimate.NONE, 2_500L, 25f).relative)
        assertEquals(RelativeDirection.UNKNOWN, s.update(DirectionEstimate.NONE, 2_700L, 25f).relative)
    }

    @Test
    fun heldClassDecaysAfterHoldWindow() {
        val s = DirectionStabilizer(confirmMs = 900L, holdMs = 3_000L)
        s.update(est(RelativeDirection.BESIDE), 0L)
        s.update(est(RelativeDirection.BESIDE), 1_000L)
        assertEquals(RelativeDirection.BESIDE, s.update(DirectionEstimate.NONE, 3_900L).relative)
        assertEquals(RelativeDirection.UNKNOWN, s.update(DirectionEstimate.NONE, 4_100L).relative)
    }
}
