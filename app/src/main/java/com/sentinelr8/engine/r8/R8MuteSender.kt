package com.sentinelr8.engine.r8

import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * One-way R8 hardware mute: checks [R8MutePolicy] against a fresh R8 frame, sends the single Mute
 * payload at most once per alert, then waits for the R8 to confirm. Never retries, never unmutes.
 *
 * @param onLog drive-log notes (every decision a driver asked for, and every send).
 * @param onStatus short HUD status, or null to clear it.
 */
class R8MuteSender(
    private val client: UnidenR8BleClient,
    private val scope: CoroutineScope,
    private val onLog: (String) -> Unit,
    private val onStatus: (String?) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val busy = Mutex()
    private val stateLock = Any()
    private var lastSendMs: Long? = null
    private val sentEncounterKeys = HashSet<String>()
    private var lastAutoSkip: R8MuteSkip? = null
    private var frameJob: Job? = null
    private var clearStatusJob: Job? = null

    fun start() {
        if (frameJob?.isActive == true) return
        // An alert that ended may be muted again if it comes back as a new encounter.
        frameJob = scope.launch {
            client.frames.collect { frame ->
                if (!frame.isSlotFormat) return@collect
                val live = frame.slots.map { R8MutePolicy.encounterKey(it) }.toSet()
                synchronized(stateLock) { sentEncounterKeys.retainAll(live) }
            }
        }
    }

    fun stop() {
        frameJob?.cancel()
        frameJob = null
        clearStatusJob?.cancel()
        clearStatusJob = null
        synchronized(stateLock) {
            sentEncounterKeys.clear()
            lastSendMs = null
            lastAutoSkip = null
        }
        onStatus(null)
    }

    fun request(target: R8MuteTarget, trigger: R8MuteTrigger) {
        scope.launch { handle(target, trigger) }
    }

    private suspend fun handle(target: R8MuteTarget, trigger: R8MuteTrigger) {
        if (!busy.tryLock()) {
            skip(target, trigger, R8MuteSkip.BUSY)
            return
        }
        try {
            if (!client.isCommandReady) {
                skip(target, trigger, R8MuteSkip.NOT_CONNECTED)
                return
            }
            var snapshot = client.latestFrame()
            var nowMs = clock()
            if (snapshot == null || nowMs - snapshot.second > R8MutePolicy.MAX_FRAME_AGE_MS) {
                // The R8 notifies on change: re-read so the decision rests on what it shows now.
                snapshot = client.readAlertFrame()
                nowMs = clock()
            }
            val (lastSend, keys) = synchronized(stateLock) { lastSendMs to sentEncounterKeys.toSet() }
            val decision = R8MutePolicy.decide(
                target = target,
                trigger = trigger,
                frame = snapshot?.first,
                frameAgeMs = snapshot?.let { nowMs - it.second } ?: Long.MAX_VALUE,
                nowMs = nowMs,
                lastSendMs = lastSend,
                sentEncounterKeys = keys
            )
            when (decision) {
                is R8MuteDecision.Skip -> skip(target, trigger, decision.reason)
                is R8MuteDecision.Send -> send(decision, trigger, nowMs)
            }
        } finally {
            busy.unlock()
        }
    }

    private suspend fun send(decision: R8MuteDecision.Send, trigger: R8MuteTrigger, nowMs: Long) {
        val slot = decision.slot
        val label = describe(slot.band, slot.frequencyGhz)
        // Listen before writing so a fast reply is not missed.
        val confirmation = CompletableDeferred<String>()
        val listener = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val how = merge(
                client.commandResponses.filter { R8Commands.isMuteConfirmation(it) }.map { "RDrptMUTE" },
                client.frames.filter { R8MutePolicy.confirmsMute(it, slot) }.map { "alert frame" }
            ).first()
            confirmation.complete(how)
        }
        // Recorded before the write: whatever happens next, this alert never gets a second attempt.
        synchronized(stateLock) {
            lastSendMs = nowMs
            sentEncounterKeys += decision.encounterKey
            lastAutoSkip = null
        }
        val accepted = client.writeMuteAlert()
        if (!accepted) {
            listener.cancel()
            log("R8 MUTE $label ${trigger.name}: write failed")
            status("R8 not muted: ${R8MuteSkip.WRITE_FAILED.label}")
            return
        }
        log("R8 MUTE $label ${trigger.name}: sent")
        val how = withTimeoutOrNull(R8MutePolicy.CONFIRM_TIMEOUT_MS) { confirmation.await() }
        listener.cancel()
        if (how != null) {
            log("R8 MUTE $label: confirmed by $how")
            status("R8 muted: $label")
        } else {
            log("R8 MUTE $label: no confirmation in ${R8MutePolicy.CONFIRM_TIMEOUT_MS} ms (not retried)")
            status("R8 mute sent, unconfirmed")
        }
    }

    private fun skip(target: R8MuteTarget, trigger: R8MuteTrigger, reason: R8MuteSkip) {
        val label = describe(target.band, target.frequencyGhz)
        if (trigger == R8MuteTrigger.LOCKOUT) {
            // Called on every frame: log each new reason once, and never show routine ones.
            if (reason == R8MuteSkip.BUSY || reason == R8MuteSkip.ALREADY_SENT) return
            val isNew = synchronized(stateLock) {
                (lastAutoSkip != reason).also { lastAutoSkip = reason }
            }
            if (isNew) log("R8 MUTE $label LOCKOUT: not sent, ${reason.label}")
            return
        }
        log("R8 MUTE $label ${trigger.name}: not sent, ${reason.label}")
        status("R8 not muted: ${reason.label}")
    }

    private fun log(text: String) {
        Log.i(TAG, text)
        onLog(text)
    }

    private fun status(text: String) {
        onStatus(text)
        clearStatusJob?.cancel()
        clearStatusJob = scope.launch {
            delay(STATUS_VISIBLE_MS)
            onStatus(null)
        }
    }

    private fun describe(band: String, frequencyGhz: Double?): String =
        band + (frequencyGhz?.let { String.format(Locale.US, " %.3f", it) } ?: "")

    companion object {
        private const val TAG = "R8MuteSender"
        private const val STATUS_VISIBLE_MS = 8_000L
    }
}
