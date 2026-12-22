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
    val passed: Boolean? = null,
    /** Encounter review verdict ([com.sentinelr8.domain.model.UserLabel] name). */
    val userLabel: String? = null,
    /** Compact RSSI-over-time trace for encounter review. */
    val rssiTrace: String? = null
)

/** One scanning session with GPS (trip recorder, opt-in). */
@Entity(tableName = "trips", indices = [Index(value = ["startMs"])])
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startMs: Long,
    val endMs: Long? = null,
    val distanceMeters: Double = 0.0,
    val maxSpeedMph: Float = 0f,
    val pointCount: Int = 0
)

/** Light GPS breadcrumb of a trip (about one point per 50 m). */
@Entity(tableName = "track_points", indices = [Index(value = ["tripId"]), Index(value = ["timestampMs"])])
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val speedMph: Float,
    val headingDeg: Float?
)

/** One Uniden R8 alert encounter (band and frequency, start to end), for hotspots and trip summaries. */
@Entity(tableName = "r8_alerts", indices = [Index(value = ["startMs"])])
data class R8AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startMs: Long,
    val endMs: Long,
    /** KA, K, X, LASER ... (the R8's band key). */
    val band: String,
    val frequencyGhz: Double?,
    val peakBars: Int,
    val latitude: Double?,
    val longitude: Double?,
    val headingDeg: Float?,
    val speedMph: Float,
    /** A patrol radio was heard with it (R8 + patrol corroboration). */
    val corroborated: Boolean = false
)

/** A SABRE police report the plugin delivered (crowd report memory, opt-in). */
@Entity(tableName = "crowd_reports", indices = [Index(value = ["lastSeenMs"])])
data class CrowdReportEntity(
    @PrimaryKey val id: String,
    val subtype: String?,
    val latitude: Double,
    val longitude: Double,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val closestMeters: Double?
)

@Dao
interface TripDao {
    @Insert
    suspend fun insertTrip(trip: TripEntity): Long

    @Query("UPDATE trips SET endMs = :endMs, distanceMeters = :distanceMeters, maxSpeedMph = :maxSpeedMph, pointCount = :pointCount WHERE id = :id")
    suspend fun finishTrip(id: Long, endMs: Long, distanceMeters: Double, maxSpeedMph: Float, pointCount: Int)

    @Insert
    suspend fun insertPoints(points: List<TrackPointEntity>)

    @Query("SELECT * FROM trips ORDER BY startMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TripEntity>>

    @Query("SELECT * FROM track_points WHERE tripId = :tripId ORDER BY timestampMs")
    suspend fun pointsOf(tripId: Long): List<TrackPointEntity>

    @Query("SELECT * FROM track_points WHERE latitude BETWEEN :minLat AND :maxLat AND longitude BETWEEN :minLng AND :maxLng ORDER BY timestampMs")
    suspend fun pointsIn(minLat: Double, maxLat: Double, minLng: Double, maxLng: Double): List<TrackPointEntity>

    @Query("DELETE FROM track_points WHERE tripId IN (SELECT id FROM trips WHERE startMs < :cutoffMs)")
    suspend fun deletePointsOfTripsBefore(cutoffMs: Long)

    /** Every point, including any whose trip is already gone. */
    @Query("DELETE FROM track_points")
    suspend fun deleteAllPoints()

    @Query("DELETE FROM trips WHERE startMs < :cutoffMs")
    suspend fun deleteTripsBefore(cutoffMs: Long)

    /** A trip left open by a crash or a kill: closed at its last point. */
    @Query("UPDATE trips SET endMs = COALESCE((SELECT MAX(timestampMs) FROM track_points WHERE tripId = trips.id), startMs) WHERE endMs IS NULL AND id != :exceptId")
    suspend fun closeAbandoned(exceptId: Long)

    companion object {
        const val RETENTION_MS = 90L * 86_400_000L
    }
}

@Dao
interface R8AlertDao {
    @Insert
    suspend fun insert(alert: R8AlertEntity): Long

    @Query("SELECT * FROM r8_alerts WHERE startMs >= :sinceMs ORDER BY startMs")
    suspend fun since(sinceMs: Long): List<R8AlertEntity>

    @Query("SELECT * FROM r8_alerts WHERE startMs BETWEEN :fromMs AND :toMs ORDER BY startMs")
    suspend fun between(fromMs: Long, toMs: Long): List<R8AlertEntity>

    @Query("DELETE FROM r8_alerts WHERE startMs < :cutoffMs")
    suspend fun deleteBefore(cutoffMs: Long)

    companion object {
        const val RETENTION_MS = 365L * 86_400_000L
    }
}

@Dao
interface CrowdReportDao {
    @Query("SELECT * FROM crowd_reports WHERE id = :id")
    suspend fun get(id: String): CrowdReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(report: CrowdReportEntity)

    @Query("SELECT * FROM crowd_reports WHERE lastSeenMs >= :fromMs AND firstSeenMs <= :toMs")
    suspend fun between(fromMs: Long, toMs: Long): List<CrowdReportEntity>

    @Query("DELETE FROM crowd_reports WHERE lastSeenMs < :cutoffMs")
    suspend fun deleteBefore(cutoffMs: Long)

    companion object {
        const val RETENTION_MS = 90L * 86_400_000L
    }
}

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

    @Query("SELECT COUNT(*) FROM session_stats WHERE wifiThrottled = 1 AND minuteStartMs BETWEEN :fromMs AND :toMs")
    suspend fun throttledMinutes(fromMs: Long, toMs: Long): Int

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

/** Projection of [SightingEntity] for [SightingDao.visitsOf]. */
data class LabelCount(val label: String, val n: Int)

data class SightingVisit(val timestampMs: Long, val latitude: Double?, val longitude: Double?)

@Dao
interface SightingDao {
    /** Earlier sightings of one radio (the "seen before" history on alerts). */
    @Query("SELECT timestampMs, latitude, longitude FROM sightings WHERE macOrId = :mac AND timestampMs < :beforeMs ORDER BY timestampMs DESC LIMIT 2000")
    suspend fun visitsOf(mac: String, beforeMs: Long): List<SightingVisit>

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

    /** Recent geolocated sightings of every kind: the fixed-router and patrol-spot learners' evidence. */
    @Query("SELECT * FROM sightings WHERE latitude IS NOT NULL AND longitude IS NOT NULL ORDER BY timestampMs DESC LIMIT 8000")
    suspend fun getGeolocatedSightings(): List<SightingEntity>

    @Query("UPDATE sightings SET userLabel = :label WHERE id = :id")
    suspend fun setUserLabel(id: Long, label: String?)

    /** Verdicts for one rule: label to count. */
    @Query("SELECT userLabel AS label, COUNT(*) AS n FROM sightings WHERE ruleId = :ruleId AND userLabel IS NOT NULL GROUP BY userLabel")
    suspend fun labelCounts(ruleId: String): List<LabelCount>

    @Query("SELECT * FROM sightings WHERE timestampMs BETWEEN :fromMs AND :toMs")
    suspend fun between(fromMs: Long, toMs: Long): List<SightingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SightingEntity): Long

    /** One transaction for a tick's batch: Flow observers are invalidated once, not once per row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<SightingEntity>)

    @Query("DELETE FROM sightings")
    suspend fun clearAll()

    /**
     * Keyset page: the next [limit] rows strictly after (older than) the row ([beforeTs], [beforeId])
     * in `timestampMs DESC, id DESC` order. Unlike OFFSET paging, sightings inserted or pruned while
     * an export runs can't shift the pages (which duplicated or skipped rows). See [KEYSET_PAGE_SQL].
     */
    @Query(KEYSET_PAGE_SQL)
    suspend fun getPageBefore(beforeTs: Long, beforeId: Long, limit: Int): List<SightingEntity>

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

        /**
         * The `timestampMs <= :beforeTs` range lets SQLite walk index_sightings_timestampMs (which
         * also orders by rowid = id) instead of scanning the table; the OR only trims ties.
         */
        const val KEYSET_PAGE_SQL = "SELECT * FROM sightings WHERE timestampMs <= :beforeTs AND " +
            "(timestampMs < :beforeTs OR id < :beforeId) ORDER BY timestampMs DESC, id DESC LIMIT :limit"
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
        SessionStatEntity::class,
        TripEntity::class,
        TrackPointEntity::class,
        R8AlertEntity::class,
        CrowdReportEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class SentinelDatabase : RoomDatabase() {
    abstract fun lockoutDao(): LockoutDao
    abstract fun sightingDao(): SightingDao
    abstract fun customSignatureDao(): CustomSignatureDao
    abstract fun ruleOverrideDao(): RuleOverrideDao
    abstract fun sessionStatDao(): SessionStatDao
    abstract fun tripDao(): TripDao
    abstract fun r8AlertDao(): R8AlertDao
    abstract fun crowdReportDao(): CrowdReportDao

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

        /** v3 -> v4: sightings gain userLabel / rssiTrace; trips, track_points, r8_alerts, crowd_reports. */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4_STATEMENTS.forEach { db.execSQL(it) }
            }
        }

        /** Exposed for the JVM migration test. Must match Room's createSql in schemas/4.json. */
        val MIGRATION_3_4_STATEMENTS = listOf(
            "ALTER TABLE `sightings` ADD COLUMN `userLabel` TEXT",
            "ALTER TABLE `sightings` ADD COLUMN `rssiTrace` TEXT",
            "CREATE TABLE IF NOT EXISTS `trips` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startMs` INTEGER NOT NULL, `endMs` INTEGER, `distanceMeters` REAL NOT NULL, `maxSpeedMph` REAL NOT NULL, `pointCount` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_trips_startMs` ON `trips` (`startMs`)",
            "CREATE TABLE IF NOT EXISTS `track_points` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tripId` INTEGER NOT NULL, `timestampMs` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `speedMph` REAL NOT NULL, `headingDeg` REAL)",
            "CREATE INDEX IF NOT EXISTS `index_track_points_tripId` ON `track_points` (`tripId`)",
            "CREATE INDEX IF NOT EXISTS `index_track_points_timestampMs` ON `track_points` (`timestampMs`)",
            "CREATE TABLE IF NOT EXISTS `r8_alerts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, `band` TEXT NOT NULL, `frequencyGhz` REAL, `peakBars` INTEGER NOT NULL, `latitude` REAL, `longitude` REAL, `headingDeg` REAL, `speedMph` REAL NOT NULL, `corroborated` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_r8_alerts_startMs` ON `r8_alerts` (`startMs`)",
            "CREATE TABLE IF NOT EXISTS `crowd_reports` (`id` TEXT NOT NULL, `subtype` TEXT, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `firstSeenMs` INTEGER NOT NULL, `lastSeenMs` INTEGER NOT NULL, `closestMeters` REAL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_crowd_reports_lastSeenMs` ON `crowd_reports` (`lastSeenMs`)"
        )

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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
