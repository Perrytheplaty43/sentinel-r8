package com.sentinelr8.engine.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechFocusGateTest {

    private var acquired = 0
    private var released = 0
    private var grant = true
    private fun gate() = SpeechFocusGate(acquireFocus = { acquired++; grant }, releaseFocus = { released++ })

    @Test
    fun overlappingCalloutsShareOneFocusReferenceAndReleaseItOnce() {
        // Field bug: a second threat announced during a long first sentence took a second focus
        // reference that was never released, so music stayed ducked until scanning stopped.
        val g = gate()
        g.reserve()
        g.begin("a", flush = false)
        g.reserve()
        g.begin("b", flush = false)
        assertEquals("One reference for both", 1, acquired)
        assertFalse("First finished, second still speaking", g.end("a"))
        assertEquals(0, released)
        assertTrue(g.holdsAudioFocus)
        assertTrue("Last one ends: idle", g.end("b"))
        assertEquals(1, released)
        assertFalse(g.holdsAudioFocus)
        assertTrue(g.isIdle)
    }

    @Test
    fun aFlushingCalloutReplacesQueuedOnesAndLateCallbacksAreIgnored() {
        val g = gate()
        g.begin("old", flush = false)
        g.begin("urgent", flush = true)
        assertFalse("The engine reports the interrupted utterance late", g.end("old"))
        assertEquals(0, released)
        assertTrue(g.end("urgent"))
        assertEquals(1, acquired)
        assertEquals(1, released)
        assertTrue("A repeated callback changes nothing", g.end("urgent"))
        assertEquals(1, released)
    }

    @Test
    fun aScheduledCalloutKeepsTheGateBusyUntilSpokenOrAbandoned() {
        val g = gate()
        g.reserve()
        assertFalse(g.isIdle)
        assertEquals("Focus is taken when speech starts, not when it is scheduled", 0, acquired)
        assertTrue(g.abandonReservation())
        assertEquals(0, released)

        g.begin("a", flush = false)
        g.reserve()
        assertFalse("Another callout is on its way", g.end("a"))
        assertEquals(0, released)
        assertTrue(g.abandonReservation())
        assertEquals(1, released)
    }

    @Test
    fun endAllDropsEverythingAndTheNextCalloutStartsClean() {
        val g = gate()
        g.reserve()
        g.begin("a", flush = false)
        g.begin("b", flush = false)
        g.reserve()
        g.endAll()
        assertTrue(g.isIdle)
        assertEquals(1, released)
        g.endAll()
        assertEquals("Nothing to release twice", 1, released)

        g.begin("c", flush = false)
        assertEquals(2, acquired)
        assertTrue(g.end("c"))
        assertEquals(2, released)
    }

    @Test
    fun soleUtteranceIsReportedOnlyWhenNothingElseIsQueuedOrScheduled() {
        val g = gate()
        assertEquals(null, g.soleUtteranceId())
        g.begin("a", flush = false)
        assertEquals("a", g.soleUtteranceId())
        g.reserve()
        assertEquals("Another callout is scheduled", null, g.soleUtteranceId())
        g.begin("b", flush = false)
        assertEquals("Two utterances queued", null, g.soleUtteranceId())
        g.end("a")
        assertEquals("b", g.soleUtteranceId())
    }

    @Test
    fun deniedFocusIsNeverReleasedAndIsRequestedAgainNextTime() {
        val g = gate()
        grant = false
        g.begin("a", flush = false)
        assertFalse(g.holdsAudioFocus)
        assertTrue(g.end("a"))
        assertEquals(0, released)
        grant = true
        g.begin("b", flush = false)
        assertEquals(2, acquired)
        assertTrue(g.holdsAudioFocus)
    }
}
