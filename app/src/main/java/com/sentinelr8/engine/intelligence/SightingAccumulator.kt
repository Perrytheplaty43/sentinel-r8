package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RelativeDirection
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
    private val windowMs: Long = 60_000L,
    private val rememberMs: Long = 120_000L
) {
    private class Pending(
        var windowStartMs: Long,
        var threat: DetectedThreat,
        var bestPeak: Int,
        var speedAtPeak: Float,
        /** Strongest non-UNKNOWN direction seen during this encounter window. */
        var bestDirection: RelativeDirection = RelativeDirection.UNKNOWN,
        var bestDirectionConfidence: Float = -1f,
        /** Content of the last record written for this encounter; null until the first one. */
        var lastWrittenKey: RecordKey? = null
    )

    /**
     * What makes a record worth writing. A window checkpoint or end-of-encounter record identical
     * to the previous one is skipped: field data had every 60 s checkpoint followed by an identical
     * end row, so one pass counted twice (and qualified as a known fixed site on its own).
     */
    private data class RecordKey(
        val peakRssi: Int,
        val latitude: Double?,
        val longitude: Double?,
        val observedName: String?,
        val ruleId: String?,
        val matchEvidence: String?,
        val confidence: com.sentinelr8.domain.model.ConfidenceLevel,
        val label: String
    )

    private val pending = LinkedHashMap<String, Pending>()

    /**
     * Last record written per threat id, kept [rememberMs] after its encounter ends: a track that
     * drops out and comes straight back (same peak, same place) must not log the same row again.
     */
    private val recentlyWritten = LinkedHashMap<String, Pair<RecordKey, Long>>()

    // The tick loop and the stop path (flushAll) run on different threads.
    @Synchronized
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
                val remembered = recentlyWritten[t.id]?.takeIf { nowMs - it.second <= rememberMs }?.first
                pending[t.id] = Pending(
                    windowStartMs = nowMs, threat = t, bestPeak = t.peakRssi,
                    speedAtPeak = t.peakSpeedMph ?: speedMph, lastWrittenKey = remembered
                ).also { recordBestDirection(it, t) }
                continue
            }
            if (t.peakRssi > p.bestPeak) {
                p.bestPeak = t.peakRssi
                // The engine knows our speed when the peak packet arrived; the tick only knows now.
                p.speedAtPeak = t.peakSpeedMph ?: speedMph
            }
            recordBestDirection(p, t)
            p.threat = t
            if (nowMs - p.windowStartMs >= windowMs) {
                p.windowStartMs = nowMs
                emitIfChanged(p, nowMs, currentLat, currentLng)?.let { out += it }
            }
        }

        val it = pending.entries.iterator()
        while (it.hasNext()) {
            val (id, p) = it.next()
            if (id !in activeIds) {
                emitIfChanged(p, nowMs, currentLat, currentLng)?.let { out += it }
                p.lastWrittenKey?.let { key -> recentlyWritten[id] = key to nowMs }
                it.remove()
            }
        }
        val memIt = recentlyWritten.values.iterator()
        while (memIt.hasNext()) if (nowMs - memIt.next().second > rememberMs) memIt.remove()
        return out
    }

    /** Flushes every open encounter (scanning stopped). */
    @Synchronized
    fun flushAll(nowMs: Long, currentLat: Double?, currentLng: Double?): List<SightingRecord> {
        val out = pending.values.mapNotNull { emitIfChanged(it, nowMs, currentLat, currentLng) }
        pending.clear()
        recentlyWritten.clear()
        return out
    }

    private fun emitIfChanged(p: Pending, nowMs: Long, currentLat: Double?, currentLng: Double?): SightingRecord? {
        val record = toRecord(p, nowMs, currentLat, currentLng)
        val key = RecordKey(
            peakRssi = record.peakRssi,
            latitude = record.latitude,
            longitude = record.longitude,
            observedName = record.observedName,
            ruleId = record.ruleId,
            matchEvidence = record.matchEvidence,
            confidence = record.confidence,
            label = record.label
        )
        if (key == p.lastWrittenKey) return null
        p.lastWrittenKey = key
        return record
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

    private fun recordBestDirection(p: Pending, t: DetectedThreat) {
        if (t.source != SignalSource.BLE && t.source != SignalSource.WIFI) return
        val dir = t.direction.relative
        if (dir != RelativeDirection.UNKNOWN && t.direction.confidence > p.bestDirectionConfidence) {
            p.bestDirection = dir
            p.bestDirectionConfidence = t.direction.confidence
        }
    }

    private fun toRecord(p: Pending, nowMs: Long, currentLat: Double?, currentLng: Double?): SightingRecord {
        val t = p.threat
        val isRf = t.source == SignalSource.BLE || t.source == SignalSource.WIFI
        val resolvedDir = if (p.bestDirection != RelativeDirection.UNKNOWN) p.bestDirection else t.direction.relative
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
            matchEvidence = t.matchEvidence,
            directionClass = resolvedDir.name.takeIf { isRf },
            passed = t.passed.takeIf { isRf },
            rssiTrace = if (isRf) RssiTrace.encode(t.signalHistory) else null
        )
    }
}
