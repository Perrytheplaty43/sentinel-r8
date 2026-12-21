package com.sentinelr8.engine.audio

/**
 * Tracks the spoken callouts that are scheduled or playing and holds exactly one audio-focus
 * reference for all of them (pure Kotlin, unit tested).
 *
 * Two callouts can overlap: a second threat is announced while a long first sentence is still
 * being spoken. Each one used to take its own focus reference while a single flag released only
 * one, so the count never returned to zero and music stayed ducked until scanning stopped.
 *
 *  - [reserve] when a callout is scheduled (its chime plays first), [begin] when it is handed to
 *    the speech engine, [end] when the engine reports it finished, failed or was interrupted.
 *  - Focus is acquired by the first callout and released when the last one ends.
 *  - A flushing callout replaces everything queued before it; late callbacks for the replaced
 *    utterances are ignored.
 */
class SpeechFocusGate(
    private val acquireFocus: () -> Boolean,
    private val releaseFocus: () -> Unit
) {
    private val pending = LinkedHashSet<String>()
    private var reserved = 0
    private var holdsFocus = false

    /** Nothing is scheduled or being spoken. */
    val isIdle: Boolean
        @Synchronized get() = pending.isEmpty() && reserved == 0

    /** Whether this gate currently holds its one focus reference. */
    val holdsAudioFocus: Boolean
        @Synchronized get() = holdsFocus

    /**
     * The one utterance being spoken when nothing else is queued or scheduled, else null. Lets a
     * dismissal stop the sentence about that threat without dropping a callout for another one.
     */
    @Synchronized
    fun soleUtteranceId(): String? = if (reserved == 0 && pending.size == 1) pending.first() else null

    /** A callout has been scheduled and will reach [begin] or [abandonReservation] shortly. */
    @Synchronized
    fun reserve() {
        reserved++
    }

    /** The scheduled callout is not going to be spoken. Returns true when the gate is now idle. */
    @Synchronized
    fun abandonReservation(): Boolean {
        if (reserved > 0) reserved--
        return settle()
    }

    /** The callout [utteranceId] is being handed to the speech engine. */
    @Synchronized
    fun begin(utteranceId: String, flush: Boolean) {
        if (reserved > 0) reserved--
        if (flush) pending.clear()
        pending.add(utteranceId)
        if (!holdsFocus) holdsFocus = acquireFocus()
    }

    /** The speech engine is done with [utteranceId]. Returns true when the gate is now idle. */
    @Synchronized
    fun end(utteranceId: String): Boolean {
        pending.remove(utteranceId)
        return settle()
    }

    /** Speech was stopped outright: forget everything and drop focus. */
    @Synchronized
    fun endAll() {
        pending.clear()
        reserved = 0
        settle()
    }

    private fun settle(): Boolean {
        if (pending.isNotEmpty() || reserved > 0) return false
        if (holdsFocus) {
            holdsFocus = false
            releaseFocus()
        }
        return true
    }
}
