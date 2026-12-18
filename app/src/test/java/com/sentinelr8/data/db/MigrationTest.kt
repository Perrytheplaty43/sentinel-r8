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
                st.executeQuery("PRAGMA index_list(`$t`)").use { rs ->
                    while (rs.next()) {
                        val name = rs.getString("name")
                        if (!name.startsWith("sqlite_autoindex")) cols += "INDEX $name unique=${rs.getInt("unique")}"
                    }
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
}

