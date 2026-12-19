package com.sentinelr8.data.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "lockouts")
data class LockoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val macOrId: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double,
    val createdAtMs: Long
)

@Entity(
    tableName = "sightings",
    indices = [Index(value = ["timestampMs"])]
)
data class SightingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val macOrId: String,
    val label: String,
    val vendor: String,
    val category: String,
    val confidence: String,
    val source: String,
    val peakRssi: Int,
    val latitude: Double?,
    val longitude: Double?,
    val speedMph: Float,
    val timestampMs: Long,
    val observedName: String? = null,
    val ruleId: String? = null,
    val matchEvidence: String? = null,
    /** Relative direction class when logged (AHEAD, BESIDE, ...), for reviewing direction accuracy. */
    val directionClass: String? = null,
    /** Whether a pass (peak then drop) had been detected when logged. */
    val passed: Boolean? = null
)

/**
 * One row per minute of scanning: what the scanners, SABRE, ADS-B and the road lookup were doing.
 * Kept for [SessionStatDao.RETENTION_MS] so a drive can be reviewed even with the drive log off.
 */
@Entity(
    tableName = "session_stats",
    indices = [Index(value = ["minuteStartMs"])]
)
data class SessionStatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val minuteStartMs: Long,
    val screenOn: Boolean?,
    val bleMode: String,
    val blePackets: Long,
    val wifiScans: Long,
    val wifiThrottled: Boolean,
    val sabreState: String,
    val sabreStatus: String,
    val adsbStatus: String,
    val geocodeOk: Int,
    val geocodeFailed: Int,
    val roadKnown: Boolean,
    val activeThreats: Int,
    val speedMph: Float
)

@Dao
interface SessionStatDao {
    @Insert
    suspend fun insert(entity: SessionStatEntity): Long

    @Query("DELETE FROM session_stats WHERE minuteStartMs < :beforeMs")
    suspend fun deleteOlderThan(beforeMs: Long)

    @Query("SELECT * FROM session_stats ORDER BY minuteStartMs DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<SessionStatEntity>

    companion object {
        const val RETENTION_MS = 14L * 24 * 60 * 60_000L
    }
}

/** User-created signatures only. Built-in rules are never copied here (see [RuleOverrideEntity]). */
@Entity(tableName = "custom_signatures")
data class CustomSignatureEntity(
    @PrimaryKey val id: String,
    val label: String,
    val vendor: String,
    val category: String,
    val baseConfidence: String,
    val ouiPrefixesCsv: String,
    val ssidOrNameRegex: String?,
    val bleServiceUuidsCsv: String,
    val bleManufacturerIdsCsv: String,
    val enabled: Boolean,
    @ColumnInfo(defaultValue = "BLE,WIFI")
    val allowedSourcesCsv: String = "BLE,WIFI"
)

/** Enable/disable override for a built-in rule, so catalog updates still reach the user. */
@Entity(tableName = "rule_overrides")
data class RuleOverrideEntity(
    @PrimaryKey val ruleId: String,
    val enabled: Boolean
)

@Dao
interface LockoutDao {
    @Query("SELECT * FROM lockouts ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<LockoutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LockoutEntity): Long

    @Query("DELETE FROM lockouts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SightingDao {
    @Query("SELECT * FROM sightings ORDER BY timestampMs DESC LIMIT 500")
    fun observeAll(): Flow<List<SightingEntity>>

    @Query("SELECT * FROM sightings ORDER BY timestampMs DESC")
    suspend fun getAllSnapshot(): List<SightingEntity>

    @Query("SELECT COUNT(*) FROM sightings")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM sightings WHERE speedMph < :maxSpeedMph AND latitude IS NOT NULL AND timestampMs >= :sinceMs")
    suspend fun getSlowSightingsSince(maxSpeedMph: Float, sinceMs: Long): List<SightingEntity>

    @Query("SELECT * FROM sightings WHERE latitude IS NOT NULL AND longitude IS NOT NULL AND category IN ('FIXED_ALPR','CUSTOM') ORDER BY timestampMs DESC LIMIT 2000")
    suspend fun getGeolocatedFixedCandidates(): List<SightingEntity>

    @Query("SELECT * FROM sightings WHERE latitude IS NOT NULL AND longitude IS NOT NULL AND category = 'MOBILE_PATROL_ROUTER' AND source = 'WIFI' ORDER BY timestampMs DESC LIMIT 3000")
    suspend fun getGeolocatedRouterSightings(): List<SightingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SightingEntity): Long

    @Query("DELETE FROM sightings")
    suspend fun clearAll()

    /** One page of the full history, newest first (exports are written page by page). */
    @Query("SELECT * FROM sightings ORDER BY timestampMs DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun getPage(limit: Int, offset: Int): List<SightingEntity>

    /** Returns the number of rows deleted. See [PRUNE_SQL]. */
    @Query(PRUNE_SQL)
    suspend fun pruneOld(cutoffMs: Long, keepRows: Int): Int

    companion object {
        /** Sightings are kept at least this long: site and fixed-router learning reads them. */
        const val RETENTION_MS = 90L * 86_400_000L
        /** ...and the newest this many rows are kept whatever their age. */
        const val RETENTION_MIN_ROWS = 10_000

        /**
         * Deletes a sighting only when it is BOTH older than the cutoff AND outside the newest
         * `keepRows` rows, so a light user keeps years of history and a heavy one keeps 90 days.
         */
        const val PRUNE_SQL = "DELETE FROM sightings WHERE timestampMs < :cutoffMs AND id NOT IN " +
            "(SELECT id FROM sightings ORDER BY timestampMs DESC, id DESC LIMIT :keepRows)"
    }
}

@Dao
interface CustomSignatureDao {
    @Query("SELECT * FROM custom_signatures ORDER BY label ASC")
    fun observeAll(): Flow<List<CustomSignatureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomSignatureEntity)

    @Query("DELETE FROM custom_signatures WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RuleOverrideDao {
    @Query("SELECT * FROM rule_overrides")
    fun observeAll(): Flow<List<RuleOverrideEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RuleOverrideEntity)

    @Query("DELETE FROM rule_overrides WHERE ruleId = :ruleId")
    suspend fun delete(ruleId: String)
}

@Database(
    entities = [
        LockoutEntity::class,
        SightingEntity::class,
        CustomSignatureEntity::class,
        RuleOverrideEntity::class,
        SessionStatEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class SentinelDatabase : RoomDatabase() {
    abstract fun lockoutDao(): LockoutDao
    abstract fun sightingDao(): SightingDao
    abstract fun customSignatureDao(): CustomSignatureDao
    abstract fun ruleOverrideDao(): RuleOverrideDao
    abstract fun sessionStatDao(): SessionStatDao

    companion object {
        @Volatile
        private var instance: SentinelDatabase? = null

        /**
         * v1 -> v2:
         *  - custom_signatures gains allowedSourcesCsv;
         *  - new rule_overrides table; v1 stored full stale copies of built-in rules in
         *    custom_signatures whenever the user toggled them, so those rows become plain
         *    enabled/disabled overrides and are removed from custom_signatures;
         *  - sightings gains observedName / ruleId / matchEvidence and an index on timestampMs.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrationStatements(DefaultSignatureCatalog.defaultRuleIds).forEach { db.execSQL(it) }
            }
        }

        /** v2 -> v3: sightings gain directionClass / passed; new session_stats table. */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3_STATEMENTS.forEach { db.execSQL(it) }
            }
        }

        /** Exposed for the JVM migration test. Must match Room's createSql in schemas/3.json. */
        val MIGRATION_2_3_STATEMENTS = listOf(
            "ALTER TABLE `sightings` ADD COLUMN `directionClass` TEXT",
            "ALTER TABLE `sightings` ADD COLUMN `passed` INTEGER",
            "CREATE TABLE IF NOT EXISTS `session_stats` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`minuteStartMs` INTEGER NOT NULL, `screenOn` INTEGER, `bleMode` TEXT NOT NULL, " +
                "`blePackets` INTEGER NOT NULL, `wifiScans` INTEGER NOT NULL, `wifiThrottled` INTEGER NOT NULL, " +
                "`sabreState` TEXT NOT NULL, `sabreStatus` TEXT NOT NULL, `adsbStatus` TEXT NOT NULL, " +
                "`geocodeOk` INTEGER NOT NULL, `geocodeFailed` INTEGER NOT NULL, `roadKnown` INTEGER NOT NULL, " +
                "`activeThreats` INTEGER NOT NULL, `speedMph` REAL NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_session_stats_minuteStartMs` ON `session_stats` (`minuteStartMs`)"
        )

        /** Exposed for the JVM migration test. */
        fun migrationStatements(builtInRuleIds: Collection<String>): List<String> {
            val idList = builtInRuleIds.joinToString(",") { "'" + it.replace("'", "''") + "'" }
            return listOf(
                "ALTER TABLE `custom_signatures` ADD COLUMN `allowedSourcesCsv` TEXT NOT NULL DEFAULT 'BLE,WIFI'",
                "CREATE TABLE IF NOT EXISTS `rule_overrides` (`ruleId` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`))",
                "INSERT OR REPLACE INTO `rule_overrides` (`ruleId`, `enabled`) SELECT `id`, `enabled` FROM `custom_signatures` WHERE `id` IN ($idList)",
                "DELETE FROM `custom_signatures` WHERE `id` IN ($idList)",
                "ALTER TABLE `sightings` ADD COLUMN `observedName` TEXT",
                "ALTER TABLE `sightings` ADD COLUMN `ruleId` TEXT",
                "ALTER TABLE `sightings` ADD COLUMN `matchEvidence` TEXT",
                "CREATE INDEX IF NOT EXISTS `index_sightings_timestampMs` ON `sightings` (`timestampMs`)"
            )
        }

        fun getInstance(context: Context): SentinelDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SentinelDatabase::class.java,
                    "sentinel_r8.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
