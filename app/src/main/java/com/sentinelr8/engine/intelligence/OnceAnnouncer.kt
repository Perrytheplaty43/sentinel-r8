package com.sentinelr8.engine.intelligence

import com.sentinelr8.engine.readiness.StatusSpeech

/**
 * Says a phrase once per key, again only after [rearmMs]. A phrase the speech engine is too busy
 * for is retried on later ticks, and dropped after [expiryMs] (an old warning is worse than none).
 */
class OnceAnnouncer(private val rearmMs: Long, private val expiryMs: Long = Long.MAX_VALUE) {
    private val saidAt = HashMap<Any, Long>()
    private var pending: String? = null
    private var pendingSinceMs = 0L

    fun onKey(key: Any, phrase: String, nowMs: Long) {
        saidAt.entries.removeAll { nowMs - it.value > rearmMs }
        if (saidAt.containsKey(key)) return
        saidAt[key] = nowMs
        pending = phrase
        pendingSinceMs = nowMs
    }

    fun tick(nowMs: Long, speak: (String) -> StatusSpeech) {
        val phrase = pending ?: return
        if (nowMs - pendingSinceMs > expiryMs) {
            pending = null
            return
        }
        if (speak(phrase) != StatusSpeech.BUSY) pending = null
    }

    fun reset() {
        saidAt.clear()
        pending = null
    }
}
