package com.sentinelr8.engine.intelligence

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.audio.AlertPolicy
import com.sentinelr8.engine.readiness.StatusSpeech
import com.sentinelr8.engine.location.GeoMath
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** What a patrol radio is fitted to: the car, or the officer. */
enum class EquipmentKind { VEHICLE, WORN, UNKNOWN }

/** Several police units together, or one car with officers out of it. */
data class SceneInfo(val units: Int, val officers: Int)

/** Earlier encounters with this exact radio, from the sightings log. */
data class SeenBefore(val encounters: Int, val lastMs: Long, val lastLat: Double?, val lastLng: Double?)

/**
 * Extra information about alerts (all optional): equipment kind, scenes, officers on foot, earlier
 * encounters, and a full spoken description. Pure Kotlin, unit tested.
 */
object AlertInsights {

    private val VEHICLE_RULES = setOf("radar_lightbar_ble", "panasonic_toughbook_mdt", "getac_mdt")
    private val AXON_VEHICLE_NAME = Regex("(?i)(vehicle|fleet|outpost)")
    private val AXON_WORN_NAME = Regex("(?i)(body|^ab[234]|sidearm|taser|bwc|flex)")

    /**
     * Without [tracksCarried] the rules match in-car equipment only (see [CarriedDevices]), so
     * nothing is ever called worn: no text in that edition may point at an officer.
     */
    fun kindOf(
        threat: DetectedThreat,
        tracksCarried: Boolean = Edition.TRACKS_CARRIED_DEVICES
    ): EquipmentKind = when {
        threat.category == ThreatCategory.MOBILE_PATROL_ROUTER -> EquipmentKind.VEHICLE
        threat.ruleId in VEHICLE_RULES -> EquipmentKind.VEHICLE
        threat.ruleId == "utility_bodyworn_ble" -> if (tracksCarried) EquipmentKind.WORN else EquipmentKind.VEHICLE
        threat.ruleId == "axon_signal_ble" -> {
            val name = threat.observedName.orEmpty()
            when {
                AXON_VEHICLE_NAME.containsMatchIn(name) -> EquipmentKind.VEHICLE
                tracksCarried && AXON_WORN_NAME.containsMatchIn(name) -> EquipmentKind.WORN
                else -> EquipmentKind.UNKNOWN
            }
        }
        else -> EquipmentKind.UNKNOWN
    }

    /** Group of same-type car equipment: two radios of one group are two cars. */
    private fun vehicleGroup(threat: DetectedThreat): String = when {
        threat.category == ThreatCategory.MOBILE_PATROL_ROUTER && threat.ruleId !in VEHICLE_RULES -> "router"
        else -> threat.ruleId ?: "other"
    }

    /** Heard now, not silenced, not behind us, not riding along: counts toward a scene. */
    private fun isPresent(t: DetectedThreat): Boolean =
        (t.source == SignalSource.BLE || t.source == SignalSource.WIFI) &&
            !t.isLockedOut && !t.isMuted && !t.hudOnly && !t.likelyFixed && !t.passed &&
            t.pacingForMs == null && !t.isStale && !AlertPolicy.isRouteSuppressed(t)

    /**
     * A scene: two or more cars (two radios of the same kind of car equipment, e.g. two patrol
     * routers), or one car with two officers' worn devices around it. Null otherwise.
     */
    fun scene(threats: List<DetectedThreat>): SceneInfo? {
        val present = threats.filter(::isPresent)
        val vehicles = present.filter { kindOf(it) == EquipmentKind.VEHICLE }
        val units = vehicles.groupBy(::vehicleGroup).values.maxOfOrNull { it.size } ?: 0
        val officers = present.count { kindOf(it) == EquipmentKind.WORN }
        return if (units >= 2 || (units >= 1 && officers >= 2)) SceneInfo(units, officers) else null
    }

    /** Worn devices heard for a while with no car equipment anywhere near: maybe an officer on foot. */
    fun onFootIds(threats: List<DetectedThreat>): Set<String> {
        val present = threats.filter(::isPresent)
        if (present.any { kindOf(it) == EquipmentKind.VEHICLE }) return emptySet()
        return present
            .filter { kindOf(it) == EquipmentKind.WORN && it.lastSeenMs - it.firstSeenMs >= ON_FOOT_MIN_HEARD_MS }
            .map { it.id }
            .toSet()
    }

    const val ON_FOOT_MIN_HEARD_MS = 20_000L

    /** Sightings closer together than this are one encounter. */
    const val ENCOUNTER_GAP_MS = 30 * 60_000L

    /** Sightings rows (time, lat, lng), any order, all from before the current encounter. */
    fun summarize(rows: List<Triple<Long, Double?, Double?>>): SeenBefore? {
        if (rows.isEmpty()) return null
        val sorted = rows.sortedBy { it.first }
        var encounters = 1
        for (i in 1 until sorted.size) {
            if (sorted[i].first - sorted[i - 1].first > ENCOUNTER_GAP_MS) encounters++
        }
        val last = sorted.last()
        val located = sorted.lastOrNull { it.second != null && it.third != null }
        return SeenBefore(encounters, last.first, located?.second, located?.third)
    }

    /** "SEEN 3× • LAST DEC 16" */
    fun seenBadge(seen: SeenBefore, timeZone: TimeZone = TimeZone.getDefault()): String =
        "SEEN ${seen.encounters}× • LAST " + dayFormat(timeZone).format(Date(seen.lastMs)).uppercase(Locale.US)

    private fun dayFormat(timeZone: TimeZone) =
        SimpleDateFormat("MMM d", Locale.US).apply { this.timeZone = timeZone }

    /** Full spoken description of [threat] (the "What is it?" button). */
    fun describe(
        threat: DetectedThreat?,
        isScanning: Boolean,
        nowMs: Long,
        seen: SeenBefore? = null,
        onFoot: Boolean = false,
        scene: SceneInfo? = null,
        currentLat: Double? = null,
        currentLng: Double? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (!isScanning) return "${Edition.SHORT_NAME} is not scanning."
        if (threat == null) return "No alerts. All clear."
        val parts = mutableListOf<String>()
        parts += (threat.spokenLabel?.takeIf { it.isNotBlank() } ?: threat.displayName).trimEnd('.') + "."
        if (threat.source == SignalSource.UNIDEN_R8) {
            threat.r8FrequencyGhz?.let { parts += String.format(Locale.US, "%.3f gigahertz.", it) }
        } else {
            parts += when (threat.confidence) {
                ConfidenceLevel.HIGH -> "High confidence."
                ConfidenceLevel.MEDIUM -> "Medium confidence."
                ConfidenceLevel.LOW -> "Low confidence."
            }
        }
        val pacing = threat.pacingForMs
        parts += when {
            threat.passed -> "Already passed."
            pacing != null -> "Pacing you for ${spokenDuration(pacing)}."
            threat.isOrbiting -> "Circling."
            threat.trend == ApproachTrend.APPROACHING -> "Getting closer."
            threat.trend == ApproachTrend.RECEDING -> "Moving away."
            else -> "Holding steady."
        }
        val estimate = threat.distanceEstimate
        val where = directionWord(threat.direction.relative)
        if (estimate != null && (estimate.isExact || !estimate.coarse) && estimate.meters.isFinite()) {
            parts += "About ${spokenDistance(estimate.meters)}" + (where?.let { " $it" } ?: "") + "."
        } else if (where != null) {
            parts += "Somewhere $where."
        }
        threat.altitudeFeet?.let { parts += String.format(Locale.US, "At %,d feet.", (it / 100.0).roundToInt() * 100) }
        if (onFoot) parts += "Possibly an officer on foot."
        scene?.let { parts += sceneSentence(it) }
        if (threat.source != SignalSource.ADSB && threat.source != SignalSource.CROWD) {
            parts += "First heard ${spokenDuration(nowMs - threat.firstSeenMs)} ago."
        }
        seen?.let { s ->
            val times = if (s.encounters == 1) "once" else "${s.encounters} times"
            val day = SimpleDateFormat("MMMM d", Locale.US).apply { this.timeZone = timeZone }.format(Date(s.lastMs))
            val far = if (s.lastLat != null && s.lastLng != null && currentLat != null && currentLng != null) {
                val m = GeoMath.distanceMeters(currentLat, currentLng, s.lastLat, s.lastLng)
                if (m < 400.0) ", right around here" else ", ${spokenDistance(m)} from here"
            } else {
                ""
            }
            parts += "Seen $times before, last on $day$far."
        }
        return parts.joinToString(" ")
    }

    fun sceneSentence(scene: SceneInfo): String = when {
        scene.units >= 2 -> "Police scene ahead, ${scene.units} units."
        else -> "Police scene ahead, officers out of the car."
    }

    private fun directionWord(relative: RelativeDirection): String? = when (relative) {
        RelativeDirection.AHEAD -> "ahead"
        RelativeDirection.AHEAD_LEFT -> "ahead on the left"
        RelativeDirection.AHEAD_RIGHT -> "ahead on the right"
        RelativeDirection.BESIDE -> "beside you"
        RelativeDirection.BEHIND -> "behind"
        RelativeDirection.PACING, RelativeDirection.UNKNOWN -> null
    }

    /** "450 feet", "0.4 miles", "12 miles". */
    fun spokenDistance(meters: Double): String {
        val feet = meters * 3.28084
        val miles = meters / 1609.344
        return when {
            miles < 0.1 -> "${((feet / 50.0).roundToInt() * 50).coerceAtLeast(50)} feet"
            miles < 10.0 -> String.format(Locale.US, "%.1f miles", miles)
            else -> "${miles.roundToInt()} miles"
        }
    }

    /** "40 seconds", "1 minute", "3 minutes". */
    fun spokenDuration(ms: Long): String {
        val s = (ms / 1000L).coerceAtLeast(0L)
        return when {
            s < 60 -> "${(s / 10 * 10).coerceAtLeast(5)} seconds"
            s < 120 -> "1 minute"
            else -> "${s / 60} minutes"
        }
    }
}

/** Says a scene once when it forms; again only after it has been gone for [REARM_MS]. */
class SceneAnnouncer {
    private var announced = false
    private var goneSinceMs: Long? = null
    private var pending: String? = null

    fun onScene(scene: SceneInfo?, nowMs: Long) {
        if (scene != null) {
            goneSinceMs = null
            if (!announced) {
                announced = true
                pending = AlertInsights.sceneSentence(scene)
            }
        } else if (announced) {
            val since = goneSinceMs ?: nowMs.also { goneSinceMs = it }
            if (nowMs - since >= REARM_MS) {
                announced = false
                goneSinceMs = null
            }
        }
    }

    fun tick(speak: (String) -> StatusSpeech) {
        val phrase = pending ?: return
        if (speak(phrase) != StatusSpeech.BUSY) pending = null
    }

    fun reset() {
        announced = false
        goneSinceMs = null
        pending = null
    }

    companion object {
        const val REARM_MS = 60_000L
    }
}
