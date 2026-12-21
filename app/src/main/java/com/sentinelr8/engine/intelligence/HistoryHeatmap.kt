package com.sentinelr8.engine.intelligence

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.floor

/** What a history point was. */
enum class HeatKind(val label: String) { PATROL("Patrol signals"), ALPR("ALPR cameras"), R8("R8 Ka/laser"), REPORT("Police reports") }

data class HeatPoint(val latitude: Double, val longitude: Double, val timestampMs: Long, val kind: HeatKind)

/** Which history to show. */
enum class HeatTime { ANY, THIS_HOUR, WEEKDAYS, WEEKENDS }

data class HeatCell(
    val minLat: Double,
    val minLng: Double,
    val maxLat: Double,
    val maxLng: Double,
    /** Separate occasions (one per kind per [HistoryHeatmap.OCCASION_GAP_MS]) in this cell. */
    val count: Int,
    val summary: String
)

/**
 * Bins months of history into ~150 m cells for the map (pure, unit tested). Rows logged minutes
 * apart in one cell are one occasion, so a long stop next to one router is not a "hot" cell.
 */
object HistoryHeatmap {
    const val CELL_DEG_LAT = 150.0 / 111_195.0
    const val OCCASION_GAP_MS = 30 * 60_000L
    const val MAX_CELLS = 400

    fun bin(
        points: List<HeatPoint>,
        kinds: Set<HeatKind>,
        time: HeatTime,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<HeatCell> {
        val nowHour = Instant.ofEpochMilli(nowMs).atZone(zone).hour
        val kept = points.filter { p ->
            p.kind in kinds && p.latitude.isFinite() && p.longitude.isFinite() && run {
                val z = Instant.ofEpochMilli(p.timestampMs).atZone(zone)
                when (time) {
                    HeatTime.ANY -> true
                    HeatTime.THIS_HOUR -> hourDistance(z.hour, nowHour) <= 2
                    HeatTime.WEEKDAYS -> z.dayOfWeek != DayOfWeek.SATURDAY && z.dayOfWeek != DayOfWeek.SUNDAY
                    HeatTime.WEEKENDS -> z.dayOfWeek == DayOfWeek.SATURDAY || z.dayOfWeek == DayOfWeek.SUNDAY
                }
            }
        }
        return kept.groupBy { cellOf(it.latitude, it.longitude) }.map { (cell, pts) ->
            val occasions = pts.groupBy { it.kind }.flatMap { (_, rows) -> occasionStarts(rows.map { it.timestampMs }) }
            val (latIdx, lngIdx, lngStep) = cell
            HeatCell(
                minLat = latIdx * CELL_DEG_LAT,
                minLng = lngIdx * lngStep,
                maxLat = (latIdx + 1) * CELL_DEG_LAT,
                maxLng = (lngIdx + 1) * lngStep,
                count = occasions.size,
                summary = summarize(pts, zone)
            )
        }.sortedByDescending { it.count }.take(MAX_CELLS)
    }

    /** Longitude cells widen with latitude so a cell stays ~150 m wide; the row fixes the width. */
    private fun cellOf(lat: Double, lng: Double): Triple<Long, Long, Double> {
        val latIdx = floor(lat / CELL_DEG_LAT).toLong()
        val rowLat = (latIdx + 0.5) * CELL_DEG_LAT
        val lngStep = CELL_DEG_LAT / cos(Math.toRadians(rowLat)).coerceAtLeast(0.05)
        return Triple(latIdx, floor(lng / lngStep).toLong(), lngStep)
    }

    private fun occasionStarts(times: List<Long>): List<Long> {
        val out = mutableListOf<Long>()
        var last = Long.MIN_VALUE
        for (t in times.sorted()) {
            if (out.isEmpty() || t - last >= OCCASION_GAP_MS) out += t
            last = t
        }
        return out
    }

    private fun hourDistance(a: Int, b: Int): Int = minOf((a - b + 24) % 24, (b - a + 24) % 24)

    /** "Patrol signals: 6 times, mostly Tue–Thu, 7–9 AM". */
    fun summarize(pts: List<HeatPoint>, zone: ZoneId = ZoneId.systemDefault()): String =
        pts.groupBy { it.kind }.entries.sortedBy { it.key.ordinal }.joinToString("\n") { (kind, rows) ->
            val starts = occasionStarts(rows.map { it.timestampMs })
            val times = starts.map { Instant.ofEpochMilli(it).atZone(zone) }
            val n = times.size
            buildString {
                append(kind.label).append(": ").append(n).append(if (n == 1) " time" else " times")
                if (n >= 3) {
                    val days = times.groupingBy { it.dayOfWeek }.eachCount()
                    val topDays = days.entries.filter { it.value * 3 >= n }.map { it.key }.sorted()
                    val hours = times.map { it.hour }
                    val peak = (0..23).maxByOrNull { h -> hours.count { hourDistance(it, h) <= 1 } * 100 + hours.count { it == h } }!!
                    val nearPeak = hours.count { hourDistance(it, peak) <= 1 }
                    val parts = mutableListOf<String>()
                    if (topDays.isNotEmpty() && topDays.size <= 3) {
                        parts += topDays.joinToString("/") { it.getDisplayName(TextStyle.SHORT, Locale.US) }
                    }
                    if (nearPeak * 2 >= n) parts += hourRange(peak)
                    if (parts.isNotEmpty()) append(", mostly ").append(parts.joinToString(", "))
                }
                append(", last ").append(
                    java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.US).format(times.last())
                )
            }
        }

    private fun hourRange(center: Int): String {
        fun h(x: Int): String {
            val v = (x + 24) % 24
            val ampm = if (v < 12) "AM" else "PM"
            val twelve = if (v % 12 == 0) 12 else v % 12
            return "$twelve $ampm"
        }
        return h(center - 1) + "–" + h(center + 2)
    }
}
