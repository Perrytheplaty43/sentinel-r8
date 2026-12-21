package com.sentinelr8.service

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.engine.readiness.StatusSpeech

/**
 * Says "Patrol unit pacing you" once when a unit starts pacing (again for the same unit only after
 * [REPEAT_MS]). Muted, locked-out and HUD-only entries never speak. Pure Kotlin, unit tested.
 */
class PacingAnnouncer {
    private val announcedAt = HashMap<String, Long>()
    private var pending: String? = null

    fun onThreats(threats: List<DetectedThreat>, nowMs: Long) {
        announcedAt.entries.removeAll { nowMs - it.value > REPEAT_MS }
        for (t in threats) {
            if (t.pacingForMs == null || !QuickStatus.isLiveAlert(t)) continue
            if (announcedAt.containsKey(t.id)) continue
            announcedAt[t.id] = nowMs
            pending = PHRASE
        }
    }

    /** Tries the pending line; keeps it for the next tick while the voice is busy. */
    fun tick(speak: (String) -> StatusSpeech) {
        val phrase = pending ?: return
        if (speak(phrase) != StatusSpeech.BUSY) pending = null
    }

    fun reset() {
        announcedAt.clear()
        pending = null
    }

    companion object {
        const val PHRASE = "Patrol unit pacing you."
        const val REPEAT_MS = 10 * 60_000L
    }
}
