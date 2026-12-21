package com.sentinelr8.replay

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.engine.audio.AlertPolicy
import com.sentinelr8.engine.audio.SentinelAudioEngine
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import com.sentinelr8.engine.location.GeoMath
import java.io.File
import java.time.Instant

/** One BLE / Wi-Fi row of a drive log, with the car's fix at that moment. */
data class ReplayRow(val obs: RawSignalObservation, val lat: Double?, val lng: Double?, val speedMph: Float)

/** What the engines would have said: one entry per callout. */
data class ReplayCallout(val timeMs: Long, val threatId: String, val phrase: String)

data class ReplayResult(val rows: Int, val callouts: List<ReplayCallout>, val maxActive: Int)

/**
 * Replays a Sentinel drive log (files/drive_logs/drive-*.csv) through [ThreatFusionEngine] and
 * [AlertPolicy] on the log's own clock, evaluating once per second like the scan tick. Test-only.
 */
object DriveLogReplayer {
    fun parse(lines: Sequence<String>): List<ReplayRow> = lines.drop(1).mapNotNull { line ->
        val c = splitCsv(line)
        if (c.size < 11) return@mapNotNull null
        val source = when (c[1]) {
            "BLE" -> SignalSource.BLE
            "WIFI" -> SignalSource.WIFI
            else -> return@mapNotNull null
        }
        val ts = runCatching { Instant.parse(c[0]).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
        val rssi = c[4].toIntOrNull() ?: return@mapNotNull null
        val extra = c[10].split(';')
        fun field(key: String) = extra.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')
        ReplayRow(
            obs = RawSignalObservation(
                macOrId = c[2],
                nameOrSsid = c[3].removePrefix("'").ifEmpty { null },
                rssi = rssi,
                source = source,
                serviceUuids = field("uuids")?.split(' ')?.filter { it.isNotBlank() }.orEmpty(),
                manufacturerIds = field("mfg")?.split(' ')?.mapNotNull { it.removePrefix("0x").toIntOrNull(16) }.orEmpty(),
                frequencyMhz = c[5].toIntOrNull(),
                timestampMs = ts,
                isRandomAddress = "random" in extra,
                txPowerDbm = field("tx")?.toIntOrNull()
            ),
            lat = c[6].toDoubleOrNull(),
            lng = c[7].toDoubleOrNull(),
            speedMph = c[8].toFloatOrNull() ?: 0f
        )
    }.toList()

    fun replay(rows: List<ReplayRow>, settings: SentinelSettings = SentinelSettings()): ReplayResult {
        val engine = ThreatFusionEngine()
        val policy = AlertPolicy()
        val rules = DefaultSignatureCatalog.defaultRules
        val callouts = mutableListOf<ReplayCallout>()
        var lastTick = Long.MIN_VALUE
        var heading = 0f
        var headingValid = false
        var lastFix: Pair<Double, Double>? = null
        var lat: Double? = null
        var lng: Double? = null
        var speed = 0f
        var maxActive = 0
        fun tick(now: Long) {
            val snap = engine.evaluate(
                settings = settings, lockouts = emptyList(), currentLat = lat, currentLng = lng, speedMph = speed,
                nowMs = now, headingDegrees = heading, headingValid = headingValid
            )
            maxActive = maxOf(maxActive, snap.activeThreats.size)
            val top: DetectedThreat = snap.topAudibleThreat ?: return
            if (policy.shouldAnnounce(top, now)) {
                policy.markAnnounced(top, now)
                callouts += ReplayCallout(now, top.id, SentinelAudioEngine.buildSpokenCallout(top))
            }
        }
        for (row in rows.sortedBy { it.obs.timestampMs }) {
            val t = row.obs.timestampMs
            if (lastTick == Long.MIN_VALUE) lastTick = t
            while (t - lastTick >= 1_000L) {
                lastTick += 1_000L
                tick(lastTick)
            }
            if (row.lat != null && row.lng != null) {
                val prev = lastFix
                if (prev != null && row.speedMph > 3f &&
                    GeoMath.distanceMeters(prev.first, prev.second, row.lat, row.lng) >= 10.0
                ) {
                    heading = GeoMath.bearingDegrees(prev.first, prev.second, row.lat, row.lng).toFloat()
                    headingValid = true
                    lastFix = row.lat to row.lng
                } else if (prev == null) {
                    lastFix = row.lat to row.lng
                }
                if (row.speedMph <= 3f) headingValid = false
                lat = row.lat
                lng = row.lng
                speed = row.speedMph
            }
            engine.ingest(row.obs, settings, rules, lat, lng, speed, heading, headingValid)
        }
        return ReplayResult(rows.size, callouts, maxActive)
    }

    fun replayFile(file: File): ReplayResult = file.bufferedReader().useLines { replay(parse(it)) }

    /** RFC 4180 cells as [com.sentinelr8.engine.diagnostics.RawRfCaptureFormatter.csvCell] writes them. */
    fun splitCsv(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                quoted && ch == '"' && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> { out += sb.toString(); sb.clear() }
                else -> sb.append(ch)
            }
            i++
        }
        out += sb.toString()
        return out
    }
}
