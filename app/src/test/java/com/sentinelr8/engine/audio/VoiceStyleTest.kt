package com.sentinelr8.engine.audio

import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.VoiceVerbosity
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceStyleTest {
    @Test
    fun defaultWordingIsUnchanged() {
        assertEquals("${VoicePreview.LABEL} ahead, about 450 feet", VoicePreview.phrase(VoiceStyle.DEFAULT))
        assertEquals(VoiceStyle.DEFAULT, VoiceStyle.of(SentinelSettings()))
    }

    @Test
    fun briefMetricAndNameOnly() {
        assertEquals("${VoicePreview.LABEL} ahead", VoicePreview.phrase(VoiceStyle(VoiceVerbosity.BRIEF)))
        assertEquals("${VoicePreview.LABEL} ahead, about 125 meters", VoicePreview.phrase(VoiceStyle(metric = true)))
        assertEquals("${VoicePreview.LABEL}", VoicePreview.phrase(VoiceStyle(VoiceVerbosity.NAME_ONLY)))
    }

    @Test
    fun androidAutoUsesFullWordingOnlyWhenTheModeIsOn() {
        val brief = SentinelSettings(voiceVerbosity = VoiceVerbosity.BRIEF)
        assertEquals(VoiceVerbosity.BRIEF, VoiceStyle.of(brief, projecting = true).verbosity)
        assertEquals(VoiceVerbosity.FULL, VoiceStyle.of(brief.copy(androidAutoModeEnabled = true), projecting = true).verbosity)
        assertEquals(VoiceVerbosity.BRIEF, VoiceStyle.of(brief.copy(androidAutoModeEnabled = true), projecting = false).verbosity)
    }
}
