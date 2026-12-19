package com.sentinelr8.engine.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveLogRetentionTest {

    private fun day(n: Int) = "drive-202601%02d.csv".format(n)

    @Test
    fun nothingIsDeletedWithinTheLimits() {
        val files = (1..14).map { day(it) to 1_000L }
        assertTrue(DriveLogRetention.filesToDelete(files).isEmpty())
        assertTrue(DriveLogRetention.filesToDelete(emptyList()).isEmpty())
    }

    @Test
    fun onlyTheNewestFilesAreKept() {
        val files = (1..20).map { day(it) to 1_000L }.shuffled()
        val delete = DriveLogRetention.filesToDelete(files)
        assertEquals((1..6).map { day(it) }.toSet(), delete.toSet())
    }

    @Test
    fun oldestFilesGoFirstWhenTheTotalIsTooLarge() {
        val files = listOf(day(1) to 60L, day(2) to 60L, day(3) to 60L)
        assertEquals(listOf(day(1)), DriveLogRetention.filesToDelete(files, keepFiles = 14, maxTotalBytes = 130L))
        assertEquals(
            setOf(day(1), day(2)),
            DriveLogRetention.filesToDelete(files, keepFiles = 14, maxTotalBytes = 100L).toSet()
        )
    }

    @Test
    fun theNewestLogIsNeverDeletedHoweverLarge() {
        val files = listOf(day(1) to 10L, day(2) to 999_999L)
        assertEquals(listOf(day(1)), DriveLogRetention.filesToDelete(files, keepFiles = 14, maxTotalBytes = 100L))
        assertEquals(listOf(day(1)), DriveLogRetention.filesToDelete(files, keepFiles = 0, maxTotalBytes = 100L))
    }
}
