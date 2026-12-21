package com.sentinelr8.engine.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HistoryHeatmapTest {
    private val utc = ZoneId.of("UTC")
    private fun at(day: Int, hour: Int, min: Int = 0) = ZonedDateTime.of(2026, 12, day, hour, min, 0, 0, utc).toInstant().toEpochMilli()

    @Test
    fun rowsMinutesApartAreOneOccasionAndTheSummaryFindsThePattern() {
        // Tue 15, Wed 16, Thu 17 Dec 2026 around 8 AM, with repeats minutes apart.
        val pts = listOf(15, 16, 17, 22).flatMap { d ->
            listOf(HeatPoint(47.0, -122.0, at(d, 8), HeatKind.PATROL), HeatPoint(47.0001, -122.0, at(d, 8, 5), HeatKind.PATROL))
        } + HeatPoint(47.0, -122.0, at(18, 20), HeatKind.ALPR)
        val cells = HistoryHeatmap.bin(pts, setOf(HeatKind.PATROL), HeatTime.ANY, at(22, 12), utc)
        assertEquals(1, cells.size)
        assertEquals(4, cells.single().count)
        assertEquals("Patrol signals: 4 times, mostly Tue, 7 AM–10 AM, last Dec 22", cells.single().summary)
    }

    @Test
    fun filtersByKindAndTime() {
        val pts = listOf(HeatPoint(47.0, -122.0, at(19, 8), HeatKind.R8), HeatPoint(47.0, -122.0, at(16, 8), HeatKind.R8))
        assertTrue(HistoryHeatmap.bin(pts, setOf(HeatKind.PATROL), HeatTime.ANY, 0, utc).isEmpty())
        assertEquals(1, HistoryHeatmap.bin(pts, setOf(HeatKind.R8), HeatTime.WEEKENDS, 0, utc).single().count)
        assertTrue(HistoryHeatmap.bin(pts, setOf(HeatKind.R8), HeatTime.THIS_HOUR, at(20, 20), utc).isEmpty())
        // Points 1 km apart land in different cells.
        val far = pts + HeatPoint(47.01, -122.0, at(19, 8), HeatKind.R8)
        assertEquals(2, HistoryHeatmap.bin(far, setOf(HeatKind.R8), HeatTime.ANY, 0, utc).size)
    }
}
