package com.sentinelr8.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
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

@Entity(tableName = "sightings")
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
    val timestampMs: Long
)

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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SightingEntity): Long

    @Query("DELETE FROM sightings")
    suspend fun clearAll()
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

@Database(
    entities = [
        LockoutEntity::class,
        SightingEntity::class,
        CustomSignatureEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SentinelDatabase : RoomDatabase() {
    abstract fun lockoutDao(): LockoutDao
    abstract fun sightingDao(): SightingDao
    abstract fun customSignatureDao(): CustomSignatureDao

    companion object {
        @Volatile
        private var instance: SentinelDatabase? = null

        fun getInstance(context: Context): SentinelDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SentinelDatabase::class.java,
                    "sentinel_r8.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
