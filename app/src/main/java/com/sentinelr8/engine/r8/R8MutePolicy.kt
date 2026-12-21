package com.sentinelr8.engine.r8

import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs

/**
 * The R8's own per-alert mute state, field 7 of each alert slot. Only 1 and 2 have been seen on
 * hardware (on an R8w); 3-6 come from the decompiled R/TACH app and are unconfirmed.
 */
object R8MuteCodes {
    const val NOT_MUTED = 1
    const val MUTED = 2
    const val MUTE_MEMORY = 3
    const val AUTO_MUTE_MEMORY = 4
    const val BLOCKED = 5
    const val QUIET_RIDE = 6

    val ALL = NOT_MUTED..QUIET_RIDE

    /** True when the R8 itself reports this alert muted, for any reason. */
    fun isHardwareMuted(code: Int?): Boolean = code != null && code in MUTED..QUIET_RIDE

    /** HUD badge for a hardware-muted alert, null when not muted or unknown. */
    fun badge(code: Int?): String? = when (code) {
        MUTED -> "MUTED ON R8"
        MUTE_MEMORY -> "R8 MUTE MEMORY"
        AUTO_MUTE_MEMORY -> "R8 AUTO-MUTE"
        BLOCKED -> "R8 BLOCKED"
        QUIET_RIDE -> "R8 QUIET RIDE"
        else -> null
    }
}

/**
 * Everything Sentinel may ever write to the R8's command characteristic: one payload, the Mute
 * request for the alert the R8 is sounding. There is deliberately no unmute, mute memory, mark or
 * settings command anywhere in the app, and no function that builds a command from parameters
 * (R8OutboundCommandTest fails the build if another `BTreq` string appears in the sources).
 */
object R8Commands {
    private const val MUTE_ALERT = "BTreqMUTE:1"

    /** A fresh copy each call, so no caller can alter the payload. */
    fun muteAlertPayload(): ByteArray = MUTE_ALERT.toByteArray(StandardCharsets.US_ASCII)

    private const val MUTE_CONFIRMATION = "RDrptMUTE:1=1"

    /**
     * The R8's report that the Mute request took effect, on the command-response characteristic.
     * One notification may carry several responses (`RDrespACK\r\nRDrptMUTE:1=1`): any line counts.
     */
    fun isMuteConfirmation(response: String): Boolean =
        response.split('\u0000', '\r', '\n').any { it.trim() == MUTE_CONFIRMATION }
}

enum class R8MuteTrigger {
    /** The driver tapped Mute on an R8 alert (HUD card or floating mini-HUD). */
    MANUAL_TAP,
    /** Master Mute was switched on with "Master Mute also mutes current R8 alert". */
    MASTER_MUTE,
    /** An R8 alert inside a Sentinel lockout, with "Auto-mute locked-out R8 alerts". */
    LOCKOUT
}

/** The alert the driver (or a lockout) wants muted. */
data class R8MuteTarget(val band: String, val frequencyGhz: Double?)

enum class R8MuteSkip(val label: String) {
    NOT_CONNECTED("R8 not connected"),
    NO_LIVE_FRAME("no fresh R8 alert frame"),
    LEGACY_FRAME_FORMAT("R8 frames carry no mute state"),
    TARGET_NOT_ACTIVE("that alert has ended on the R8"),
    TARGET_NOT_PRIORITY("the R8 is sounding a different alert"),
    ALREADY_MUTED_BY_R8("the R8 already muted it"),
    MUTE_STATE_UNKNOWN("R8 mute state unknown"),
    OTHER_BAND_ACTIVE("another band is alerting on the R8"),
    LASER_NOT_AUTO_MUTED("Laser is never auto-muted"),
    ALREADY_SENT("already sent for this alert"),
    RATE_LIMITED("sent one moments ago"),
    BUSY("a mute request is in progress"),
    ALERT_CHANGED("the R8 alert changed before sending"),
    WRITE_FAILED("Bluetooth write failed")
}

sealed interface R8MuteDecision {
    data class Send(val slot: UnidenR8PacketParser.R8Slot, val encounterKey: String) : R8MuteDecision
    data class Skip(val reason: R8MuteSkip) : R8MuteDecision
}

/**
 * Pure gates for the one-way mute (unit tested). Every doubt resolves to "don't send": the R8's own
 * mute, mute memory, auto-mute and Quiet Ride are never touched, a late tap never mutes the next
 * alert, and nothing is sent without a fresh slot-format frame that shows the target unmuted.
 */
object R8MutePolicy {
    /** A notification this recent is trusted as-is; older state is re-read before deciding. */
    const val MAX_FRAME_AGE_MS = 700L
    const val MIN_SEND_INTERVAL_MS = 3_000L
    const val CONFIRM_TIMEOUT_MS = 1_500L
    /** Same alert across frames: K-band readings drift by a few MHz. */
    const val FREQUENCY_TOLERANCE_GHZ = 0.015

    fun decide(
        target: R8MuteTarget,
        trigger: R8MuteTrigger,
        frame: UnidenR8PacketParser.R8Frame?,
        frameAgeMs: Long,
        nowMs: Long,
        lastSendMs: Long?,
        sentEncounterKeys: Set<String>,
        /** True for an alert already sent a Mute this encounter (see [R8MuteEncounters]). */
        alreadySent: (UnidenR8PacketParser.R8Slot) -> Boolean = { false }
    ): R8MuteDecision {
        if (frame == null || !frame.isValid || frameAgeMs < 0 || frameAgeMs > MAX_FRAME_AGE_MS) {
            return R8MuteDecision.Skip(R8MuteSkip.NO_LIVE_FRAME)
        }
        if (!frame.isSlotFormat) return R8MuteDecision.Skip(R8MuteSkip.LEGACY_FRAME_FORMAT)

        val active = frame.slots
        val priority = active.firstOrNull() ?: return R8MuteDecision.Skip(R8MuteSkip.TARGET_NOT_ACTIVE)
        if (!matches(priority, target)) {
            val reason = if (active.any { matches(it, target) }) R8MuteSkip.TARGET_NOT_PRIORITY else R8MuteSkip.TARGET_NOT_ACTIVE
            return R8MuteDecision.Skip(reason)
        }
        // The R8's own decision wins: a muted, remembered, auto-muted or Quiet Ride alert is left alone.
        if (active.any { R8MuteCodes.isHardwareMuted(it.muteCode) }) {
            return R8MuteDecision.Skip(R8MuteSkip.ALREADY_MUTED_BY_R8)
        }
        if (active.any { it.muteCode != R8MuteCodes.NOT_MUTED }) {
            return R8MuteDecision.Skip(R8MuteSkip.MUTE_STATE_UNKNOWN)
        }
        // The command mutes what the R8 is sounding, which could include a second band's alert.
        if (active.any { it.band != priority.band }) return R8MuteDecision.Skip(R8MuteSkip.OTHER_BAND_ACTIVE)
        if (trigger != R8MuteTrigger.MANUAL_TAP && priority.band == "LASER") {
            return R8MuteDecision.Skip(R8MuteSkip.LASER_NOT_AUTO_MUTED)
        }
        val key = encounterKey(priority)
        if (key in sentEncounterKeys || alreadySent(priority)) return R8MuteDecision.Skip(R8MuteSkip.ALREADY_SENT)
        if (lastSendMs != null && nowMs - lastSendMs in 0 until MIN_SEND_INTERVAL_MS) {
            return R8MuteDecision.Skip(R8MuteSkip.RATE_LIMITED)
        }
        return R8MuteDecision.Send(priority, key)
    }

    /**
     * Last check, made by the Bluetooth queue just before the write goes out (the decision may have
     * waited behind another GATT operation): true only while the newest frame is still the one the
     * decision rested on, or a newer one in which the policy would again send for the same alert.
     */
    fun stillValidAtWrite(
        target: R8MuteTarget,
        trigger: R8MuteTrigger,
        decision: R8MuteDecision.Send,
        decisionFrame: UnidenR8PacketParser.R8Frame,
        latestFrame: UnidenR8PacketParser.R8Frame?
    ): Boolean {
        if (latestFrame == null) return false
        if (latestFrame === decisionFrame) return true
        // A newer frame: decide again on it (it is fresher than the one already accepted). The
        // once-per-alert bookkeeping already holds this alert, so it is left out of the re-check.
        val again = decide(target, trigger, latestFrame, 0L, 0L, null, emptySet())
        return again is R8MuteDecision.Send &&
            again.slot.band == decision.slot.band &&
            matches(again.slot, R8MuteTarget(decision.slot.band, decision.slot.frequencyGhz))
    }

    /**
     * Of several alerts that all want muting (every locked-out R8 alert), the index of the one the
     * R8 is sounding now, its priority slot: the only one [decide] can accept. Falls back to the
     * first when the frame is unknown or names none of them, so [decide] still gets to say why not.
     * -1 for an empty list.
     */
    fun priorityTargetIndex(targets: List<R8MuteTarget>, frame: UnidenR8PacketParser.R8Frame?): Int {
        if (targets.isEmpty()) return -1
        val priority = frame?.takeIf { it.isValid && it.isSlotFormat }?.slots?.firstOrNull() ?: return 0
        val i = targets.indexOfFirst { matches(priority, it) }
        return if (i >= 0) i else 0
    }

    fun matches(slot: UnidenR8PacketParser.R8Slot, target: R8MuteTarget): Boolean {
        if (!slot.band.equals(target.band, ignoreCase = true)) return false
        val a = slot.frequencyGhz
        val b = target.frequencyGhz
        if (a == null || b == null) return a == null && b == null
        return abs(a - b) <= FREQUENCY_TOLERANCE_GHZ
    }

    /** One mute per alert encounter: band plus frequency to 10 MHz. */
    fun encounterKey(slot: UnidenR8PacketParser.R8Slot): String =
        slot.band + "@" + (slot.frequencyGhz?.let { String.format(Locale.US, "%.2f", it) } ?: "-")

    /** Was this slot confirmed muted by the R8 (field 7 moved to "muted")? */
    fun confirmsMute(frame: UnidenR8PacketParser.R8Frame, sent: UnidenR8PacketParser.R8Slot): Boolean =
        frame.isSlotFormat && frame.slots.any {
            it.band == sent.band && it.muteCode == R8MuteCodes.MUTED &&
                matches(it, R8MuteTarget(sent.band, sent.frequencyGhz))
        }
}

/**
 * The alerts already sent a Mute, so each gets at most one per encounter. Matched by band and
 * frequency within [R8MutePolicy.FREQUENCY_TOLERANCE_GHZ] and following the alert's drift, so a
 * K-band reading that wanders across a 10 MHz boundary is still the same alert. An entry ends only
 * after frames have shown its alert gone for longer than [graceMs]: a one-frame dropout is the same
 * encounter, while the alert coming back later is a new one that may be muted again. Thread-safe.
 */
class R8MuteEncounters(private val graceMs: Long = DEFAULT_GRACE_MS) {
    private class Entry(val band: String, var frequencyGhz: Double?, var absentSinceMs: Long?)

    private val entries = ArrayList<Entry>()

    /** Records [slot] as sent; the returned token can undo exactly this record ([forget]). */
    @Synchronized
    fun record(slot: UnidenR8PacketParser.R8Slot): Any =
        Entry(slot.band, slot.frequencyGhz, null).also { entries += it }

    /**
     * Undoes one [record]. Only for a write the Bluetooth queue refused before any byte went out
     * (the R8 alert had changed): a re-tap is then a first send, not a retry.
     */
    @Synchronized
    fun forget(token: Any) {
        entries.removeAll { it === token }
    }

    @Synchronized
    fun contains(slot: UnidenR8PacketParser.R8Slot, nowMs: Long): Boolean = entries.any { e ->
        val gone = e.absentSinceMs
        (gone == null || nowMs - gone <= graceMs) && matches(e, slot)
    }

    /** Follows each recorded alert through a new slot-format frame. */
    @Synchronized
    fun onFrame(frame: UnidenR8PacketParser.R8Frame, nowMs: Long) {
        if (!frame.isValid || !frame.isSlotFormat) return
        val iter = entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val gone = e.absentSinceMs
            val live = frame.slots.firstOrNull { matches(e, it) }
            when {
                // Gone for longer than the grace period: whatever shows now is a new encounter.
                gone != null && nowMs - gone > graceMs -> iter.remove()
                live != null -> {
                    e.frequencyGhz = live.frequencyGhz
                    e.absentSinceMs = null
                }
                gone == null -> e.absentSinceMs = nowMs
            }
        }
    }

    @Synchronized
    fun clear() = entries.clear()

    @Synchronized
    fun size(): Int = entries.size

    private fun matches(e: Entry, slot: UnidenR8PacketParser.R8Slot): Boolean =
        slot.band == e.band && R8MutePolicy.matches(slot, R8MuteTarget(e.band, e.frequencyGhz))

    companion object {
        const val DEFAULT_GRACE_MS = 3_000L
    }
}

/**
 * Lockout ids for R8 alerts. New lockouts are band plus frequency (`R8:K@24.150`), so locking out
 * a door opener at 24.150 GHz no longer silences every K-band alert in the radius. Older band-only
 * entries (`R8:K`) keep matching the whole band, as they always did.
 */
object R8LockoutKey {
    fun forAlert(macOrId: String, frequencyGhz: Double?): String =
        if (frequencyGhz != null && frequencyGhz > 0.0) {
            macOrId.uppercase(Locale.US) + "@" + String.format(Locale.US, "%.3f", frequencyGhz)
        } else {
            macOrId.uppercase(Locale.US)
        }

    fun matches(entryMacOrId: String, alertMacOrId: String, alertFrequencyGhz: Double?): Boolean {
        if (entryMacOrId.equals(alertMacOrId, ignoreCase = true)) return true
        val at = entryMacOrId.indexOf('@')
        if (at < 0) return false
        if (!entryMacOrId.substring(0, at).equals(alertMacOrId, ignoreCase = true)) return false
        val f = entryMacOrId.substring(at + 1).toDoubleOrNull() ?: return false
        return alertFrequencyGhz != null && abs(f - alertFrequencyGhz) <= R8MutePolicy.FREQUENCY_TOLERANCE_GHZ
    }
}
