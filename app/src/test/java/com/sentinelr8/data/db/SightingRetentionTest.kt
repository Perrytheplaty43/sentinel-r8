package com.sentinelr8.data.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/** Runs the DAO's prune statement on a real SQLite database. */
class SightingRetentionTest {

    private val day = 86_400_000L
    private val now = 1_000L * day

    private fun db(): Connection {
        val conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use {
            it.execute("CREATE TABLE sightings (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestampMs INTEGER NOT NULL)")
        }
        return conn
    }

    private fun insert(conn: Connection, timestamps: List<Long>) {
        conn.autoCommit = false
        conn.prepareStatement("INSERT INTO sightings (timestampMs) VALUES (?)").use { ps ->
            for (t in timestamps) {
                ps.setLong(1, t)
                ps.addBatch()
            }
            ps.executeBatch()
        }
        conn.commit()
        conn.autoCommit = true
    }

    private fun prune(conn: Connection, cutoffMs: Long, keepRows: Int): Int {
        val sql = SightingDao.PRUNE_SQL.replace(":cutoffMs", "?").replace(":keepRows", "?")
        return conn.prepareStatement(sql).use { ps ->
            ps.setLong(1, cutoffMs)
            ps.setInt(2, keepRows)
            ps.executeUpdate()
        }
    }

    private fun count(conn: Connection, where: String = "1=1"): Int =
        conn.createStatement().use { st ->
            st.executeQuery("SELECT COUNT(*) FROM sightings WHERE $where").use { rs ->
                rs.next()
                rs.getInt(1)
            }
        }

    @Test
    fun retentionIsAtLeastNinetyDaysAndTenThousandRows() {
        assertTrue(SightingDao.RETENTION_MS >= 90L * day)
        assertTrue(SightingDao.RETENTION_MIN_ROWS >= 10_000)
    }

    @Test
    fun aLightUserKeepsOldHistoryBecauseItIsWithinTheNewestTenThousandRows() {
        db().use { conn ->
            insert(conn, (1..500).map { now - 400L * day - it })
            insert(conn, (1..500).map { now - it })
            assertEquals(0, prune(conn, now - SightingDao.RETENTION_MS, SightingDao.RETENTION_MIN_ROWS))
            assertEquals(1_000, count(conn))
        }
    }

    @Test
    fun aHeavyUserKeepsEverythingFromTheLastNinetyDays() {
        db().use { conn ->
            insert(conn, (1..12_000).map { now - 10L * day - it })
            assertEquals(0, prune(conn, now - SightingDao.RETENTION_MS, SightingDao.RETENTION_MIN_ROWS))
            assertEquals(12_000, count(conn))
        }
    }

    @Test
    fun onlyRowsBothOlderThanNinetyDaysAndBeyondTheNewestTenThousandAreDeleted() {
        db().use { conn ->
            insert(conn, (1..3_000).map { now - 200L * day - it })
            insert(conn, (1..9_000).map { now - 5L * day - it })
            val cutoff = now - SightingDao.RETENTION_MS
            assertEquals(2_000, prune(conn, cutoff, SightingDao.RETENTION_MIN_ROWS))
            assertEquals(10_000, count(conn))
            assertEquals("Every recent row survives", 9_000, count(conn, "timestampMs >= $cutoff"))
            assertEquals(
                "The old rows kept are the newest of the old",
                1_000,
                count(conn, "timestampMs >= ${now - 200L * day - 1_000L} AND timestampMs < $cutoff")
            )
            assertEquals("A second run finds nothing more", 0, prune(conn, cutoff, SightingDao.RETENTION_MIN_ROWS))
        }
    }
}
