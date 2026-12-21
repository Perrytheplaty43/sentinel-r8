package com.sentinelr8.service

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.readiness.StatusSpeech
import com.sentinelr8.ui.hud.HudStatusText
import org.junit.Assert.assertEquals
import org.junit.Test

class PacingAnnouncerTest {

    private val unit = DetectedThreat(
        id = "u", macOrId = "m", displayName = "Axon Body", vendor = "Axon",
        category = ThreatCategory.MOBILE_PATROL_BLE, confidence = ConfidenceLevel.HIGH, source = SignalSource.BLE,
        rawRssi = -60, smoothedRssi = -60.0, signalBars = 6, trend = ApproachTrend.STEADY,
        firstSeenMs = 0L, lastSeenMs = 0L, pacingForMs = 95_000L
    )

    @Test
    fun saysItOncePerUnitAndAgainOnlyMuchLater() {
        val a = PacingAnnouncer()
        val said = mutableListOf<String>()
        val speak: (String) -> StatusSpeech = { said += it; StatusSpeech.SPOKEN }
        a.onThreats(listOf(unit.copy(pacingForMs = null)), 0L); a.tick(speak)
        a.onThreats(listOf(unit), 1_000L); a.tick(speak)
        a.onThreats(listOf(unit), 60_000L); a.tick(speak)
        assertEquals(1, said.size)
        a.onThreats(listOf(unit), 1_000L + PacingAnnouncer.REPEAT_MS + 1L); a.tick(speak)
        assertEquals(listOf(PacingAnnouncer.PHRASE, PacingAnnouncer.PHRASE), said)
    }

    @Test
    fun silencedUnitsStayQuietAndABusyVoiceRetries() {
        val a = PacingAnnouncer()
        var said = 0
        a.onThreats(listOf(unit.copy(isMuted = true), unit.copy(id = "x", hudOnly = true)), 0L)
        a.tick { said++; StatusSpeech.SPOKEN }
        assertEquals(0, said)
        a.onThreats(listOf(unit), 0L)
        a.tick { StatusSpeech.BUSY }
        a.tick { said++; StatusSpeech.SPOKEN }
        assertEquals(1, said)
    }

    @Test
    fun badgeLabel() {
        assertEquals("PACING 1:35", HudStatusText.pacingLabel(95_000L))
        assertEquals("PACING 12:05", HudStatusText.pacingLabel(725_000L))
    }
}
