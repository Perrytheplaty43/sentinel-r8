package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.r8.R8EncounterTracker
import java.util.Locale
import kotlin.math.roundToInt

/**
 * R8 + patrol corroboration (opt-in): a Ka or laser alert from the R8 while a patrol radio is
 * live is the strongest sign of enforcement either device can give. Returns the ids of the R8
 * alerts and the patrol units that confirm each other (pure, unit tested).
 */
object EnforcementCorroboration {
    const val WINDOW_MS = 30_000L
    const val MAX_DISTANCE_M = 300.0

    fun corroboratedIds(threats: List<DetectedThreat>): Set<String> {
        val r8 = threats.filter {
            it.source == SignalSource.UNIDEN_R8 && !it.isLockedOut && !it.id.startsWith("TEST:") &&
                R8EncounterTracker.isEnforcementBand(R8EncounterTracker.bandOf(it))
        }
        if (r8.isEmpty()) return emptySet()
        val patrol = threats.filter(::isLivePatrol)
        if (patrol.isEmpty()) return emptySet()
        return (r8.map { it.id } + patrol.map { it.id }).toSet()
    }

    fun isLivePatrol(t: DetectedThreat): Boolean {
        if (t.isLockedOut || t.likelyFixed || t.silentForMs > WINDOW_MS || t.id.startsWith("TEST:")) return false
        if (t.source != SignalSource.BLE && t.source != SignalSource.WIFI) return false
        val ok = when (t.category) {
            ThreatCategory.MOBILE_PATROL_BLE -> t.confidence == ConfidenceLevel.HIGH
            ThreatCategory.MOBILE_PATROL_ROUTER -> t.confidence != ConfidenceLevel.LOW
            else -> false
        }
        if (!ok) return false
        // A measured distance that is clearly far away rules it out; an unknown one does not.
        val est = t.distanceEstimate
        return est == null || !(est.isExact || !est.coarse) || est.meters <= MAX_DISTANCE_M
    }

    fun phrase(r8: DetectedThreat): String =
        if (R8EncounterTracker.bandOf(r8) == "LASER") "Laser with patrol signal." else "Ka with patrol signal."
}

/** What a finished patrol encounter came to (end-of-encounter recap, opt-in). */
data class EncounterRecap(
    val name: String,
    val closestMeters: Double?,
    val durationMs: Long,
    val endedAtMs: Long,
    val passed: Boolean
) {
    fun text(zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String = buildList {
        add("LAST: " + name.uppercase(Locale.US))
        closestMeters?.let { add("CLOSEST ~" + AlertInsights.spokenDistance(it).uppercase(Locale.US)) }
        add(if (durationMs < 60_000L) "${(durationMs / 1000).coerceAtLeast(1)} S" else "${(durationMs / 60_000.0).roundToInt()} MIN")
        add(
            java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.US)
                .format(java.time.Instant.ofEpochMilli(endedAtMs).atZone(zone))
        )
    }.joinToString(" • ")
}

/** Follows announceable patrol units and reports each one once it is gone (pure, unit tested). */
class EncounterRecapTracker {
    private class Track(var name: String, val firstMs: Long, var lastMs: Long, var closest: Double?, var passed: Boolean)
    private val tracks = HashMap<String, Track>()

    fun update(active: List<DetectedThreat>, nowMs: Long): List<EncounterRecap> {
        val ids = HashSet<String>()
        for (t in active) {
            if (!qualifies(t)) continue
            ids += t.id
            val tr = tracks.getOrPut(t.id) { Track(t.spokenLabel ?: t.displayName, t.firstSeenMs, t.lastSeenMs, null, false) }
            tr.lastMs = maxOf(tr.lastMs, t.lastSeenMs)
            tr.passed = tr.passed || t.passed
            val est = t.distanceEstimate
            if (est != null && (est.isExact || !est.coarse) && est.meters.isFinite() && est.meters >= 0) {
                tr.closest = minOf(tr.closest ?: Double.MAX_VALUE, est.meters)
            }
        }
        val ended = tracks.filterKeys { it !in ids }
        ended.keys.forEach { tracks.remove(it) }
        return ended.values
            .filter { it.lastMs - it.firstMs >= MIN_DURATION_MS }
            .map { EncounterRecap(it.name, it.closest, it.lastMs - it.firstMs, nowMs, it.passed) }
    }

    fun reset() = tracks.clear()

    private fun qualifies(t: DetectedThreat): Boolean =
        (t.category == ThreatCategory.MOBILE_PATROL_BLE || t.category == ThreatCategory.MOBILE_PATROL_ROUTER) &&
            (t.source == SignalSource.BLE || t.source == SignalSource.WIFI) &&
            t.confidence != ConfidenceLevel.LOW && !t.isLockedOut && !t.hudOnly && !t.likelyFixed &&
            !t.id.startsWith("TEST:")

    companion object {
        const val MIN_DURATION_MS = 5_000L
        const val SHOW_MS = 90_000L
    }
}

/** Compact signal trace stored on a sighting: "t0|s:rssi,s:rssi,..." (seconds after t0). */
object RssiTrace {
    const val MAX_POINTS = 120

    fun encode(history: List<Pair<Long, Int>>): String? {
        if (history.size < 2) return null
        val pts = if (history.size <= MAX_POINTS) history else {
            val step = history.size.toDouble() / MAX_POINTS
            List(MAX_POINTS) { history[(it * step).toInt()] }
        }
        val t0 = pts.first().first
        return t0.toString() + "|" + pts.joinToString(",") { "${(it.first - t0) / 1000}:${it.second}" }
    }

    fun decode(s: String?): List<Pair<Long, Int>> {
        if (s.isNullOrBlank()) return emptyList()
        val bar = s.indexOf('|')
        if (bar <= 0) return emptyList()
        val t0 = s.substring(0, bar).toLongOrNull() ?: return emptyList()
        return s.substring(bar + 1).split(',').mapNotNull { part ->
            val c = part.indexOf(':')
            if (c <= 0) return@mapNotNull null
            val sec = part.substring(0, c).toLongOrNull() ?: return@mapNotNull null
            val rssi = part.substring(c + 1).toIntOrNull() ?: return@mapNotNull null
            t0 + sec * 1000 to rssi
        }
    }
}
