package com.sentinelr8.ui.display

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.NightMode
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.engine.audio.AlertPolicy
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dash display care (optional, each part off by default): burn-in shift, night mode and alert
 * brightness boost. Pure Kotlin, unit tested; the Compose side is in DisplayCare.kt.
 */
object DisplayCarePolicy {

    /** Sun's centre this far below the horizon counts as night (standard sunset, refraction included). */
    const val NIGHT_SUN_ELEVATION_DEG = -0.833

    /** With no GPS fix yet: night from 19:00 to 07:00 local time. */
    const val FALLBACK_NIGHT_START_HOUR = 19
    const val FALLBACK_NIGHT_END_HOUR = 7

    fun isNight(
        mode: NightMode,
        lat: Double?,
        lon: Double?,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean = when (mode) {
        NightMode.OFF -> false
        NightMode.ALWAYS -> true
        NightMode.AUTO -> if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
            solarElevationDeg(lat, lon, nowMs) < NIGHT_SUN_ELEVATION_DEG
        } else {
            val hour = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
            hour >= FALLBACK_NIGHT_START_HOUR || hour < FALLBACK_NIGHT_END_HOUR
        }
    }

    /**
     * Sun elevation above the horizon in degrees (the Astronomical Almanac's low-precision formulas,
     * good to about 0.1 degree this century: plenty to tell day from night).
     */
    fun solarElevationDeg(latDeg: Double, lonDeg: Double, epochMs: Long): Double {
        val n = epochMs / 86_400_000.0 + 2_440_587.5 - 2_451_545.0 // days since J2000.0
        val meanLongitude = normalizeDeg(280.460 + 0.9856474 * n)
        val meanAnomaly = Math.toRadians(normalizeDeg(357.528 + 0.9856003 * n))
        val eclipticLongitude = Math.toRadians(
            meanLongitude + 1.915 * sin(meanAnomaly) + 0.020 * sin(2 * meanAnomaly)
        )
        val obliquity = Math.toRadians(23.439 - 0.0000004 * n)
        val rightAscension = atan2(cos(obliquity) * sin(eclipticLongitude), cos(eclipticLongitude))
        val declination = asin(sin(obliquity) * sin(eclipticLongitude))
        val gmstHours = (18.697374558 + 24.06570982441908 * n).mod(24.0)
        val hourAngle = Math.toRadians(gmstHours * 15.0 + lonDeg) - rightAscension
        val lat = Math.toRadians(latDeg)
        val elevation = asin(sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hourAngle))
        return Math.toDegrees(elevation)
    }

    private fun normalizeDeg(deg: Double): Double = deg.mod(360.0)

    /** Burn-in shift: one step a minute around a 3x3 loop, so no pixel lights the same HUD edge for long. */
    const val SHIFT_STEP_MS = 60_000L
    private val SHIFT_PATH = listOf(
        0 to 0, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1
    )

    /** Unit offset (-1..1 on each axis) for [nowMs]; multiply by the shift radius. */
    fun shiftAt(nowMs: Long): Pair<Int, Int> =
        SHIFT_PATH[(Math.floorDiv(nowMs, SHIFT_STEP_MS).mod(SHIFT_PATH.size.toLong())).toInt()]

    /** Alert boost holds this long after the alert clears, so a flickering alert does not strobe the screen. */
    const val BOOST_HOLD_MS = 10_000L

    /**
     * Worth full brightness: a live HIGH-confidence alert, or any live R8 alert (the band and
     * frequency must be readable in sun). Never what the driver silenced.
     */
    fun isStrongAlert(top: DetectedThreat?): Boolean {
        if (top == null) return false
        if (top.isLockedOut || top.isMuted || top.hudOnly || AlertPolicy.isRouteSuppressed(top)) return false
        return top.confidence == ConfidenceLevel.HIGH || top.source == SignalSource.UNIDEN_R8
    }
}
