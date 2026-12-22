package com.sentinelr8.engine.readiness

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.engine.location.GpsFreshness
import com.sentinelr8.ui.hud.HudStatusText
import com.sentinelr8.ui.hud.PillLevel
import java.util.Locale

/** One part of the system the driver relies on. Only parts that are turned on are checked. */
enum class ReadinessPart(
    /** Short label on the HUD card. */
    val label: String,
    /** Spoken when it comes up after the start check ("GPS locked"). */
    val spokenReady: String,
    /** Spoken in the start check when it is not up yet ("no GPS yet"). */
    val spokenMissing: String
) {
    RF("RF", "scanners running", "radio scanning is not running"),
    GPS("GPS", "GPS locked", "no GPS yet"),
    R8("R8", "R8 connected", "R8 not connected"),
    CROWD("CROWD", "crowd reports online", "crowd reports offline"),
    AIR("AIR", "aircraft online", "aircraft offline")
}

data class PartStatus(val part: ReadinessPart, val ready: Boolean, /** Why not, for the card ("no fix yet"). */ val problem: String? = null)

data class Readiness(
    val parts: List<PartStatus>,
    /** Master Mute, Visual Only or zero volume: alerts are on screen only. */
    val audioSilenced: Boolean
) {
    val missing: List<PartStatus> get() = parts.filter { !it.ready }
    val allReady: Boolean get() = parts.all { it.ready }
}

/**
 * Whether what the driver turned on is actually working: the scanners, a GPS fix, the R8 link, the
 * SABRE crowd plugin and the ADS-B feed. Read from the HUD state, judged exactly as the HUD chips
 * judge it ([HudStatusText]), so the voice, the card and the chips always agree.
 */
object ReadinessCheck {

    fun evaluate(state: SentinelHudState, nowMs: Long): Readiness {
        val settings = state.settings
        val parts = buildList {
            add(
                when {
                    !state.locationServicesEnabled -> PartStatus(ReadinessPart.RF, false, "Location is off")
                    !state.bleActive -> PartStatus(ReadinessPart.RF, false, "Bluetooth scan off")
                    !state.wifiActive || state.wifiScanningOff -> PartStatus(ReadinessPart.RF, false, "Wi-Fi scan off")
                    else -> PartStatus(ReadinessPart.RF, true)
                }
            )
            add(
                when {
                    GpsFreshness.isFresh(state.locationTimestampMs, nowMs) -> PartStatus(ReadinessPart.GPS, true)
                    !state.locationServicesEnabled -> PartStatus(ReadinessPart.GPS, false, "Location is off")
                    state.locationTimestampMs == null -> PartStatus(ReadinessPart.GPS, false, "no fix yet")
                    else -> PartStatus(ReadinessPart.GPS, false, "signal lost")
                }
            )
            if (settings.unidenR8Enabled) {
                val pill = HudStatusText.r8Pill(true, state.unidenR8Status)
                val ok = pill.level == PillLevel.OK
                add(PartStatus(ReadinessPart.R8, ok, pillProblem(pill.label, "R8").takeUnless { ok }))
            }
            if (settings.crowdEnabled) {
                val ok = state.crowdState == CrowdLinkState.OK
                val problem = when (state.crowdState) {
                    CrowdLinkState.NO_PLUGIN -> "${Edition.CROWD_PLUGIN} not installed"
                    CrowdLinkState.AWAITING_APPROVAL -> "${Edition.CROWD_PLUGIN} awaiting approval"
                    CrowdLinkState.ERROR -> "${Edition.CROWD_PLUGIN} error"
                    else -> "connecting"
                }
                add(PartStatus(ReadinessPart.CROWD, ok, problem.takeUnless { ok }))
            }
            if (settings.adsbEnabled) {
                val pill = HudStatusText.airPill(true, state.adsbStatus)
                val ok = pill.level == PillLevel.OK
                add(PartStatus(ReadinessPart.AIR, ok, pillProblem(pill.label, "AIR").takeUnless { ok }))
            }
        }
        val silenced = settings.masterMuted || settings.audioMode == AudioMode.VISUAL_ONLY || settings.alertVolume <= 0.01f
        return Readiness(parts, silenced)
    }

    /** "R8 SEARCHING" -> "searching"; null for a healthy pill. */
    private fun pillProblem(pillText: String, prefix: String): String {
        val rest = pillText.removePrefix(prefix).trim().lowercase(Locale.US)
        return rest.ifEmpty { "starting" }
    }

    /** The one sentence spoken after START. */
    fun summaryPhrase(readiness: Readiness): String {
        val missing = readiness.missing
        if (missing.isEmpty()) return "${Edition.SHORT_NAME} ready. All systems online."
        return "${Edition.SHORT_NAME} armed, but " + joinNaturally(missing.map { it.part.spokenMissing }) + "."
    }

    /** Spoken when parts that were missing at the start check come up ("GPS locked and R8 connected"). */
    fun cameUpPhrase(parts: Collection<ReadinessPart>): String {
        val phrase = joinNaturally(parts.sortedBy { it.ordinal }.map { it.spokenReady })
        return phrase.replaceFirstChar { it.uppercase(Locale.US) } + "."
    }

    private fun joinNaturally(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        2 -> "${items[0]} and ${items[1]}"
        else -> items.dropLast(1).joinToString(", ") + ", and " + items.last()
    }
}

/** Outcome of asking the audio engine to say a status line. */
enum class StatusSpeech {
    SPOKEN,
    /** Something else is being said, or a threat is being announced: try again shortly. */
    BUSY,
    /** Voice is off (Master Mute, Visual Only, tones only, zero volume, call, no TTS): skip it. */
    SILENCED
}

/**
 * Decides what the readiness voice says while scanning:
 *  - one sentence a few seconds after START: as soon as everything is up (at least [earlyMs] in),
 *    or at [settleMs] with whatever is still missing;
 *  - afterwards, each part that was missing is announced once when it has been up for
 *    [stableMs] ("GPS locked"), for [followUpWindowMs] after START. Nothing is said when a part
 *    goes down later: the HUD chips show that, and a drive must not fill with status chatter.
 * A line that cannot be spoken yet (an alert is playing) waits up to [retryMs], then is dropped:
 * a threat callout always wins.
 */
class ReadinessAnnouncer(
    private val earlyMs: Long = 3_000L,
    private val settleMs: Long = 10_000L,
    private val stableMs: Long = 3_000L,
    private val followUpWindowMs: Long = 5 * 60_000L,
    private val retryMs: Long = 20_000L
) {
    private var startedAtMs: Long? = null
    private var summaryDone = false
    private val awaited = LinkedHashSet<ReadinessPart>()
    private val readySince = HashMap<ReadinessPart, Long>()
    private var pending: String? = null
    private var pendingSinceMs = 0L

    @Synchronized
    fun onScanStarted(nowMs: Long) {
        reset()
        startedAtMs = nowMs
    }

    @Synchronized
    fun reset() {
        startedAtMs = null
        summaryDone = false
        awaited.clear()
        readySince.clear()
        pending = null
    }

    /** Called once per scan tick; [speak] is only called when there is something to say. */
    @Synchronized
    fun onTick(readiness: Readiness, nowMs: Long, speak: (String) -> StatusSpeech) {
        val start = startedAtMs ?: return
        val elapsed = nowMs - start
        if (!summaryDone) {
            if ((elapsed >= earlyMs && readiness.allReady) || elapsed >= settleMs) {
                summaryDone = true
                queue(ReadinessCheck.summaryPhrase(readiness), nowMs)
                readiness.missing.mapTo(awaited) { it.part }
            }
        } else if (awaited.isNotEmpty() && pending == null) {
            // Held while an earlier line is still waiting to be spoken, so none is lost.
            if (elapsed > followUpWindowMs) {
                awaited.clear()
            } else {
                val byPart = readiness.parts.associateBy { it.part }
                val cameUp = mutableListOf<ReadinessPart>()
                for (part in awaited) {
                    // A part turned off meanwhile (R8 link switched off) is no longer awaited.
                    val status = byPart[part]
                    if (status == null) {
                        readySince.remove(part)
                        continue
                    }
                    if (status.ready) {
                        val since = readySince.getOrPut(part) { nowMs }
                        if (nowMs - since >= stableMs) cameUp += part
                    } else {
                        readySince.remove(part)
                    }
                }
                awaited.retainAll { it in byPart }
                if (cameUp.isNotEmpty()) {
                    awaited.removeAll(cameUp.toSet())
                    cameUp.forEach { readySince.remove(it) }
                    queue(ReadinessCheck.cameUpPhrase(cameUp), nowMs)
                }
            }
        }
        val phrase = pending ?: return
        if (nowMs - pendingSinceMs > retryMs) {
            pending = null
            return
        }
        when (speak(phrase)) {
            StatusSpeech.SPOKEN, StatusSpeech.SILENCED -> pending = null
            StatusSpeech.BUSY -> Unit
        }
    }

    /** A new line replaces one still waiting: only the latest state is worth saying. */
    private fun queue(phrase: String, nowMs: Long) {
        pending = phrase
        pendingSinceMs = nowMs
    }
}
