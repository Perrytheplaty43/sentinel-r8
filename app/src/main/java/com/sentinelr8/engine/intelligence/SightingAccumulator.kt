package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory

/**
 * Turns the live threat list into sighting log records (pure Kotlin, unit tested).
 *
 * One record is written per encounter when it ends, plus one per [windowMs] for long encounters.
 * Each record carries the encounter's strongest RSSI, the position and speed at that peak, the
 * over-the-air name, the matched rule and the match evidence.
 */
class SightingAccumulator(
    private val windowMs: Long = 60_000L
) {
    private class Pending(
        var windowStartMs: Long,
        var threat: DetectedThreat,
        var bestPeak: Int,
        var speedAtPeak: Float,
        var dirty: Boolean = true
    )

    private val pending = LinkedHashMap<String, Pending>()

    fun onTick(
        threats: List<DetectedThreat>,
        nowMs: Long,
        currentLat: Double?,
        currentLng: Double?,
        speedMph: Float
    ): List<SightingRecord> {
        val out = mutableListOf<SightingRecord>()
        val active = threats.filter { isLoggable(it) }
        val activeIds = HashSet<String>(active.size * 2)

        for (t in active) {
            activeIds += t.id
            val p = pending[t.id]
            if (p == null) {
                pending[t.id] = Pending(windowStartMs = nowMs, threat = t, bestPeak = t.peakRssi, speedAtPeak = speedMph)
                continue
            }
            if (t.peakRssi > p.bestPeak) {
                p.bestPeak = t.peakRssi
                p.speedAtPeak = speedMph
            }
            p.threat = t
            p.dirty = true
            if (nowMs - p.windowStartMs >= windowMs) {
                out += toRecord(p, nowMs, currentLat, currentLng)
                p.windowStartMs = nowMs
                p.dirty = false
            }
        }

        val it = pending.entries.iterator()
        while (it.hasNext()) {
            val (id, p) = it.next()
            if (id !in activeIds) {
                if (p.dirty) out += toRecord(p, nowMs, currentLat, currentLng)
                it.remove()
            }
        }
        return out
    }

    /** Flushes every open encounter (scanning stopped). */
    fun flushAll(nowMs: Long, currentLat: Double?, currentLng: Double?): List<SightingRecord> {
        val out = pending.values.filter { it.dirty }.map { toRecord(it, nowMs, currentLat, currentLng) }
        pending.clear()
        return out
    }

    private fun isLoggable(t: DetectedThreat): Boolean =
        !t.isLockedOut &&
            !t.id.startsWith("TEST:") &&
            t.source != SignalSource.CROWD &&
            t.source != SignalSource.LOCAL_MAP &&
            t.source != SignalSource.UNIDEN_R8 &&
            // Aircraft are not fixed RF sites: logging them would feed KnownSiteIndex nonsense positions.
            t.source != SignalSource.ADSB &&
            t.category != ThreatCategory.POLICE_AIRCRAFT

    private fun toRecord(p: Pending, nowMs: Long, currentLat: Double?, currentLng: Double?): SightingRecord {
        val t = p.threat
        return SightingRecord(
            macOrId = t.macOrId,
            label = t.displayName,
            vendor = t.vendor,
            category = t.category,
            confidence = t.confidence,
            source = t.source,
            peakRssi = maxOf(p.bestPeak, t.peakRssi),
            latitude = t.peakLatitude ?: t.latitude ?: currentLat,
            longitude = t.peakLongitude ?: t.longitude ?: currentLng,
            speedMph = p.speedAtPeak,
            timestampMs = nowMs,
            observedName = t.observedName,
            ruleId = t.ruleId,
            matchEvidence = t.matchEvidence
        )
    }
}
