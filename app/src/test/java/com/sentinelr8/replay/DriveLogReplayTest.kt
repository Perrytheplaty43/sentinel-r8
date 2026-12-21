package com.sentinelr8.replay

import com.sentinelr8.engine.location.GeoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import kotlin.math.log10

/**
 * Drive-log replay regression tests. The synthetic drive always runs. Real drive logs run when
 * SENTINEL_DRIVE_LOGS names a folder of drive-*.csv files; they stay out of the repo, since they
 * hold other people's device addresses.
 */
class DriveLogReplayTest {
    private val dLat = 1.0 / 111_195.0

    /** The car drives north past an Axon camera parked 40 m off the road, 1 km in. */
    private fun synthetic(): List<String> {
        val header = "time_utc,source,address,name_or_ssid,rssi,freq_mhz,lat,lon,speed_mph,matched_rule,extra"
        val axonLat = 47.0 + 1_000 * dLat
        val axonLng = -122.0 + 40.0 / (111_195.0 * kotlin.math.cos(Math.toRadians(47.0)))
        return listOf(header) + (0 until 150).flatMap { s ->
            val carLat = 47.0 + s * 13.4 * dLat // 30 mph
            val ts = Instant.ofEpochMilli(1_766_000_000_000L + s * 1_000L).toString()
            val d = GeoMath.distanceMeters(carLat, -122.0, axonLat, axonLng)
            val rssi = (-45 - 25 * log10(d.coerceAtLeast(1.0))).toInt()
            val fix = String.format(java.util.Locale.US, "%.6f,%.6f,30.0", carLat, -122.0)
            listOf("$ts,BLE,AA:BB:CC:00:00:01,phone,-70,,$fix,,random") +
                if (rssi >= -98) listOf("$ts,BLE,00:25:DF:12:34:56,,$rssi,,$fix,axon_signal_ble,uuids=0000FC81-0000-1000-8000-00805F9B34FB") else emptyList()
        }
    }

    @Test
    fun csvCellsAreSplitLikeTheWriterQuotesThem() {
        assertEquals(listOf("a", "b,c", "d\"e", ""), DriveLogReplayer.splitCsv("a,\"b,c\",\"d\"\"e\","))
    }

    @Test
    fun anAxonPassIsCalledOnceThenPassedWithoutALoop() {
        val result = DriveLogReplayer.replay(DriveLogReplayer.parse(synthetic().asSequence()))
        val axon = result.callouts.filter { it.phrase.contains("Axon", ignoreCase = true) }
        assertTrue("Axon announced: ${result.callouts}", axon.isNotEmpty())
        assertTrue("No callout loop: ${result.callouts}", axon.size <= 4)
        assertTrue("The phone is never called out", result.callouts.none { it.threatId.contains("AA:BB:CC", ignoreCase = true) })
    }

    @Test
    fun realDriveLogsReplayWithoutCrashesOrAlertLoops() {
        val dir = System.getenv("SENTINEL_DRIVE_LOGS")?.let(::File)
        assumeTrue("Set SENTINEL_DRIVE_LOGS to replay real drives", dir != null && dir.isDirectory)
        val files = dir!!.listFiles { f -> f.name.startsWith("drive-") && f.name.endsWith(".csv") }.orEmpty().sortedBy { it.name }
        assumeTrue(files.isNotEmpty())
        for (f in files) {
            val r = DriveLogReplayer.replayFile(f)
            println("${f.name}: ${r.rows} RF rows, ${r.callouts.size} callouts, max ${r.maxActive} active")
            r.callouts.groupBy { it.phrase }.entries.sortedByDescending { it.value.size }.take(8)
                .forEach { println("   ${it.value.size}x  ${it.key}") }
            // A loop: the same threat called out more than 6 times inside 10 minutes.
            r.callouts.groupBy { it.threatId }.forEach { (id, calls) ->
                val times = calls.map { it.timeMs }.sorted()
                times.forEachIndexed { i, t ->
                    val inWindow = times.subList(i, times.size).count { it - t < 10 * 60_000L }
                    assertTrue("${f.name}: $id called $inWindow times in 10 min", inWindow <= 6)
                }
            }
        }
    }
}
