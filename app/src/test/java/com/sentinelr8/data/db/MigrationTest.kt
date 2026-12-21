package com.sentinelr8.data.db

import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * Runs MIGRATION_1_2's SQL on a real SQLite v1 database built from Room's exported 1.json, then
 * checks the result has exactly the tables, columns, defaults and indices Room expects in 2.json
 * (the same properties Room validates at open time) and that data is moved correctly.
 */
class MigrationTest {

    private fun schema(version: Int): JsonObject {
        val text = javaClass.classLoader!!
            .getResource("com.sentinelr8.data.db.SentinelDatabase/$version.json")!!
            .readText()
        return Json.parseToJsonElement(text).jsonObject["database"]!!.jsonObject
    }

    private fun createFrom(schema: JsonObject): Connection {
        val conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            for (entity in schema["entities"]!!.jsonArray) {
                val e = entity.jsonObject
                val table = e["tableName"]!!.jsonPrimitive.content
                st.execute(e["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                e["indices"]?.jsonArray?.forEach { idx ->
                    st.execute(idx.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
        }
        return conn
    }

    private fun describe(conn: Connection): Map<String, List<String>> {
        val out = sortedMapOf<String, List<String>>()
        val tables = mutableListOf<String>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'").use { rs ->
                while (rs.next()) tables += rs.getString(1)
            }
            for (t in tables) {
                val cols = mutableListOf<String>()
                st.executeQuery("PRAGMA table_info(`$t`)").use { rs ->
                    while (rs.next()) {
                        cols += listOf(
                            rs.getString("name"), rs.getString("type"), rs.getInt("notnull"),
                            rs.getString("dflt_value"), rs.getInt("pk")
                        ).joinToString("|")
                    }
                }
                val indices = mutableListOf<Pair<String, Int>>()
                st.executeQuery("PRAGMA index_list(`$t`)").use { rs ->
                    while (rs.next()) {
                        val name = rs.getString("name")
                        if (!name.startsWith("sqlite_autoindex")) indices += name to rs.getInt("unique")
                    }
                }
                // Room validates index columns too, not just names.
                for ((name, unique) in indices) {
                    val idxCols = mutableListOf<String>()
                    st.executeQuery("PRAGMA index_info(`$name`)").use { rs ->
                        while (rs.next()) idxCols += rs.getString("name")
                    }
                    cols += "INDEX $name unique=$unique cols=${idxCols.joinToString(",")}"
                }
                out[t] = cols.sorted()
            }
        }
        return out
    }

    @Test
    fun migration1To2ProducesTheV2SchemaAndMovesBuiltInToggles() {
        val builtInId = DefaultSignatureCatalog.defaultRuleIds.first()
        val v1 = createFrom(schema(1))
        v1.createStatement().use { st ->
            // v1 stored a full copy of a built-in rule when it was toggled off...
            st.execute(
                "INSERT INTO custom_signatures VALUES ('$builtInId','Old label','V','FIXED_ALPR','HIGH','00:11:22','old',''," +
                    "'',0)"
            )
            // ...and genuinely custom rules alongside.
            st.execute("INSERT INTO custom_signatures VALUES ('custom-1','Mine','Me','CUSTOM','MEDIUM','','(?i)^unit','','',1)")
            st.execute(
                "INSERT INTO sightings (macOrId,label,vendor,category,confidence,source,peakRssi,latitude,longitude,speedMph,timestampMs) " +
                    "VALUES ('AA','L','V','FIXED_ALPR','LOW','WIFI',-70,37.0,-122.0,30.0,123)"
            )
            st.execute("INSERT INTO lockouts (macOrId,label,latitude,longitude,radiusMeters,createdAtMs) VALUES ('AA','x',1.0,2.0,150.0,5)")
        }

        v1.createStatement().use { st ->
            SentinelDatabase.migrationStatements(DefaultSignatureCatalog.defaultRuleIds).forEach { st.execute(it) }
        }

        val expected = describe(createFrom(schema(2))).filterKeys { it != "room_master_table" }
        val actual = describe(v1).filterKeys { it != "room_master_table" }
        assertEquals(expected, actual)

        v1.createStatement().use { st ->
            st.executeQuery("SELECT id, allowedSourcesCsv FROM custom_signatures").use { rs ->
                val rows = mutableListOf<String>()
                while (rs.next()) rows += rs.getString(1) + "=" + rs.getString(2)
                assertEquals(listOf("custom-1=BLE,WIFI"), rows)
            }
            st.executeQuery("SELECT ruleId, enabled FROM rule_overrides").use { rs ->
                val rows = mutableListOf<String>()
                while (rs.next()) rows += rs.getString(1) + "=" + rs.getInt(2)
                assertEquals(listOf("$builtInId=0"), rows)
            }
            st.executeQuery("SELECT COUNT(*), MAX(observedName) FROM sightings").use { rs ->
                rs.next()
                assertEquals(1, rs.getInt(1))
                assertEquals(null, rs.getString(2))
            }
            st.executeQuery("SELECT COUNT(*) FROM lockouts").use { rs ->
                rs.next()
                assertEquals(1, rs.getInt(1))
            }
        }
    }

    @Test
    fun aV1InstallMigratedThroughEveryStepMatchesAFreshV3Install() {
        val v1 = createFrom(schema(1))
        v1.createStatement().use { st ->
            SentinelDatabase.migrationStatements(DefaultSignatureCatalog.defaultRuleIds).forEach { st.execute(it) }
            SentinelDatabase.MIGRATION_2_3_STATEMENTS.forEach { st.execute(it) }
        }
        val expected = describe(createFrom(schema(3))).filterKeys { it != "room_master_table" }
        val actual = describe(v1).filterKeys { it != "room_master_table" }
        assertEquals(expected, actual)
    }

    @Test
    fun keysetExportPagesVisitEveryRowOnceEvenWithTiesAndConcurrentInserts() {
        val conn = createFrom(schema(3))
        val insert = "INSERT INTO sightings (macOrId,label,vendor,category,confidence,source,peakRssi,speedMph,timestampMs) " +
            "VALUES ('AA','L','V','CUSTOM','LOW','BLE',-70,0.0,?)"
        conn.prepareStatement(insert).use { ps ->
            // 25 rows sharing 5 timestamps, so page boundaries fall inside runs of equal timestamps.
            for (i in 0 until 25) {
                ps.setLong(1, 1_000L + i / 5)
                ps.executeUpdate()
            }
        }
        val sql = SightingDao.KEYSET_PAGE_SQL
            .replace(":beforeTs", "?1").replace(":beforeId", "?2").replace(":limit", "?3")
        val seen = mutableListOf<Long>()
        var beforeTs = Long.MAX_VALUE
        var beforeId = Long.MAX_VALUE
        var pages = 0
        while (true) {
            val page = mutableListOf<Pair<Long, Long>>()
            conn.prepareStatement(sql).use { ps ->
                ps.setLong(1, beforeTs)
                ps.setLong(2, beforeId)
                ps.setInt(3, 4)
                ps.executeQuery().use { rs -> while (rs.next()) page += rs.getLong("id") to rs.getLong("timestampMs") }
            }
            if (page.isEmpty()) break
            seen += page.map { it.first }
            beforeId = page.last().first
            beforeTs = page.last().second
            // The scanner logs a new (newest) sighting between pages: OFFSET paging re-exported a row.
            conn.prepareStatement(insert).use { ps ->
                ps.setLong(1, 9_999L)
                ps.executeUpdate()
            }
            pages++
            if (page.size < 4) break
        }
        assertEquals(7, pages)
        assertEquals((1L..25L).toList(), seen.sorted())
    }

    @Test
    fun migration2To3ProducesTheV3SchemaAndKeepsSightings() {
        val v2 = createFrom(schema(2))
        v2.createStatement().use { st ->
            st.execute(
                "INSERT INTO sightings (macOrId,label,vendor,category,confidence,source,peakRssi,latitude,longitude,speedMph,timestampMs,ruleId) " +
                    "VALUES ('AA','L','V','MOBILE_PATROL_ROUTER','MEDIUM','WIFI',-70,10.0,20.0,30.0,123,'cradlepoint_router')"
            )
        }
        v2.createStatement().use { st -> SentinelDatabase.MIGRATION_2_3_STATEMENTS.forEach { st.execute(it) } }

        val expected = describe(createFrom(schema(3))).filterKeys { it != "room_master_table" }
        val actual = describe(v2).filterKeys { it != "room_master_table" }
        assertEquals(expected, actual)

        v2.createStatement().use { st ->
            st.executeQuery("SELECT ruleId, directionClass, passed FROM sightings").use { rs ->
                rs.next()
                assertEquals("cradlepoint_router", rs.getString(1))
                assertEquals(null, rs.getString(2))
                assertEquals(null, rs.getObject(3))
            }
        }
    }

    @Test
    fun migration3To4ProducesTheV4SchemaAndKeepsSightings() {
        val v3 = createFrom(schema(3))
        v3.createStatement().use { st ->
            st.execute(
                "INSERT INTO sightings (macOrId,label,vendor,category,confidence,source,peakRssi,speedMph,timestampMs,passed) " +
                    "VALUES ('AA','L','V','MOBILE_PATROL_BLE','HIGH','BLE',-60,30.0,123,1)"
            )
        }
        v3.createStatement().use { st -> SentinelDatabase.MIGRATION_3_4_STATEMENTS.forEach { st.execute(it) } }
        val expected = describe(createFrom(schema(4))).filterKeys { it != "room_master_table" }
        val actual = describe(v3).filterKeys { it != "room_master_table" }
        assertEquals(expected, actual)
        v3.createStatement().use { st ->
            st.executeQuery("SELECT passed, userLabel, rssiTrace FROM sightings").use { rs ->
                rs.next()
                assertEquals(1, rs.getInt(1))
                assertEquals(null, rs.getString(2))
                assertEquals(null, rs.getString(3))
            }
        }
    }

    @Test
    fun aV1InstallMigratedThroughEveryStepMatchesAFreshV4Install() {
        val v1 = createFrom(schema(1))
        v1.createStatement().use { st ->
            SentinelDatabase.migrationStatements(DefaultSignatureCatalog.defaultRuleIds).forEach { st.execute(it) }
            SentinelDatabase.MIGRATION_2_3_STATEMENTS.forEach { st.execute(it) }
            SentinelDatabase.MIGRATION_3_4_STATEMENTS.forEach { st.execute(it) }
        }
        val expected = describe(createFrom(schema(4))).filterKeys { it != "room_master_table" }
        val actual = describe(v1).filterKeys { it != "room_master_table" }
        assertEquals(expected, actual)
    }
}
