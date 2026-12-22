package com.sentinelr8.engine.r8

import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import java.util.Locale
import kotlin.math.abs

/** One R8 alert from first to last frame. Position and heading are where it started. */
data class R8Encounter(
    val startMs: Long,
    val endMs: Long,
    val band: String,
    val frequencyGhz: Double?,
    val peakBars: Int,
    val latitude: Double?,
    val longitude: Double?,
    val headingDeg: Float?,
    val speedMph: Float,
    val corroborated: Boolean
)

/**
 * Groups the R8's per-frame alerts into encounters (pure, unit tested): same band, frequency
 * within [FREQ_TOLERANCE_GHZ], no gap of [GAP_MS]. A frequency that drifts a few MHz is still one alert.
 */
class R8EncounterTracker {
    private class Open(var e: R8Encounter, var lastMs: Long)
    private val open = mutableListOf<Open>()

    fun update(
        alerts: List<DetectedThreat>,
        nowMs: Long,
        lat: Double?,
        lng: Double?,
        headingDeg: Float?,
        speedMph: Float,
        corroboratedIds: Set<String> = emptySet()
    ): List<R8Encounter> {
        for (a in alerts) {
            if (a.source != SignalSource.UNIDEN_R8 || a.id.startsWith("TEST:")) continue
            val band = bandOf(a)
            val ghz = a.r8FrequencyGhz?.takeIf { it.isFinite() && it > 0 }
            val match = open.firstOrNull { o ->
                o.e.band == band && (
                    (o.e.frequencyGhz == null && ghz == null) ||
                        (o.e.frequencyGhz != null && ghz != null && abs(o.e.frequencyGhz!! - ghz) <= FREQ_TOLERANCE_GHZ)
                    )
            }
            val confirmed = a.id in corroboratedIds
            if (match != null) {
                match.lastMs = nowMs
                match.e = match.e.copy(
                    endMs = nowMs,
                    peakBars = maxOf(match.e.peakBars, a.signalBars),
                    corroborated = match.e.corroborated || confirmed
                )
            } else {
                open += Open(
                    R8Encounter(
                        startMs = nowMs, endMs = nowMs, band = band, frequencyGhz = ghz, peakBars = a.signalBars,
                        latitude = lat, longitude = lng, headingDeg = headingDeg, speedMph = speedMph, corroborated = confirmed
                    ),
                    nowMs
                )
            }
        }
        val closed = open.filter { nowMs - it.lastMs >= GAP_MS }
        open.removeAll(closed)
        return closed.map { it.e }
    }

    /** Scanning stopped: everything still open is finished. */
    fun flush(): List<R8Encounter> = open.map { it.e }.also { open.clear() }

    companion object {
        const val GAP_MS = 20_000L
        const val FREQ_TOLERANCE_GHZ = 0.010

        fun bandOf(a: DetectedThreat): String = a.macOrId.removePrefix("R8:").uppercase(Locale.US)

        /** Bands that mean a speed measurement is happening (not X / K door openers). */
        fun isEnforcementBand(band: String): Boolean = band.uppercase(Locale.US) in setOf("KA", "LASER")
    }
}

/**
 * R8 telemetry, as seen on a real R8 (Dec 21 2026 drive log, ~13.7k frames at ~1 Hz), is ASCII
 * with five `&`-separated parts: `V&CAM&GPS&X&N`, e.g. `14.1&0&SW,0,101,C&0&77`.
 * - V: car voltage `dd.d`, no unit (seen 11.4-15.1).
 * - CAM: `0`, or `<TYPE>,<feet>,<n>` for a camera ahead (e.g. `REDLIGHT,958,0`).
 * - GPS: `<8-point heading>,<mph>,<altitude ft>,C|D` (C = fix, D = no fix).
 * - X, N: not understood (N is mostly 10; possibly a satellite count).
 * The older guessed spellings ("12.4V", "VOLT:12.4") are still accepted. Anything else gives null,
 * so a misread format shows nothing rather than a wrong figure.
 */
object R8TelemetryDecoder {
    private val SUFFIX = Regex("""(?<![\d.])(\d{1,2}\.\d{1,2})\s*V(?![A-Za-z])""")
    private val PREFIX = Regex("""(?i)(?:VOLT|VBAT|BATT?|VIN)\s*[:=]?\s*(\d{1,2}\.\d{1,2})(?![\d])""")
    private val PLAIN_VOLTS = Regex("""^\d{1,2}\.\d$""")

    data class Frame(
        val volts: Double?,
        /** Camera type ahead (e.g. REDLIGHT) and its distance in feet, or null. */
        val cameraType: String?,
        val cameraFeet: Int?,
        val gpsHeading: String?,
        val gpsMph: Int?,
        val gpsAltitudeFt: Int?,
        val gpsFix: Boolean
    )

    /** Parses the five-part `V&CAM&GPS&X&N` frame, or null when [bytes] is not one. */
    fun parse(bytes: ByteArray): Frame? {
        val text = asciiOrNull(bytes) ?: return null
        val parts = text.trim().split('&')
        if (parts.size != 5) return null
        val volts = parts[0].trim().takeIf { PLAIN_VOLTS.matches(it) }?.toDoubleOrNull()?.takeIf { it in 9.0..16.5 }
        val cam = parts[1].trim().takeIf { it != "0" && it.isNotEmpty() }?.split(',')
        val gps = parts[2].trim().split(',').takeIf { it.size == 4 }
        return Frame(
            volts = volts,
            cameraType = cam?.getOrNull(0)?.takeIf { it.isNotBlank() },
            cameraFeet = cam?.getOrNull(1)?.toIntOrNull(),
            gpsHeading = gps?.get(0)?.takeIf { it != "0" },
            gpsMph = gps?.get(1)?.toIntOrNull(),
            gpsAltitudeFt = gps?.get(2)?.toIntOrNull(),
            gpsFix = gps?.get(3) == "C"
        )
    }

    fun voltageOf(bytes: ByteArray): Double? {
        parse(bytes)?.volts?.let { return it }
        val text = asciiOrNull(bytes) ?: return null
        val v = (PREFIX.find(text) ?: SUFFIX.find(text))?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        return v.takeIf { it in 9.0..16.5 }
    }

    private fun asciiOrNull(bytes: ByteArray): String? {
        if (bytes.isEmpty() || bytes.size > 64) return null
        if (bytes.any { val c = it.toInt() and 0xFF; c != 0 && (c < 0x20 || c > 0x7E) && c != 0x0D && c != 0x0A }) return null
        return String(bytes.filter { it.toInt() != 0 }.toByteArray(), Charsets.US_ASCII)
    }
}
