package com.superandroid.core.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey val id: String,
    val mode: String,
    val discoveredBytes: Long,
    val freedBytes: Long,
    val itemCount: Int,
    val timestampMs: Long,
)

@Entity(tableName = "quarantine_items")
data class QuarantineItemEntity(
    @PrimaryKey val id: String,
    val originalPath: String,
    val vaultPath: String,
    val displayName: String,
    val sizeBytes: Long,
    val sha256: String,
    val category: String,
    val deletedAtMs: Long,
    val expiresAtMs: Long,
)

@Entity(tableName = "exclusion_rules")
data class ExclusionRuleEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val value: String,
    val label: String,
    val createdAtMs: Long,
)

@Entity(tableName = "debloat_ledger")
data class DebloatLedgerEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val tier: String,
    val action: String,
    val timestampMs: Long,
)

@Entity(tableName = "app_size_cache")
data class AppSizeCacheEntity(
    @PrimaryKey val packageName: String,
    val apkBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val externalBytes: Long,
    val isEstimated: Boolean,
    val updatedAtMs: Long,
)

@Dao
interface ScanHistoryDao {
    @Query("SELECT * FROM scan_history ORDER BY timestampMs DESC LIMIT 50")
    fun observeRecent(): Flow<List<ScanHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScanHistoryEntity)
}

@Dao
interface QuarantineDao {
    @Query("SELECT * FROM quarantine_items ORDER BY deletedAtMs DESC")
    fun observeAll(): Flow<List<QuarantineItemEntity>>

    @Query("SELECT * FROM quarantine_items WHERE expiresAtMs <= :nowMs")
    suspend fun getExpired(nowMs: Long): List<QuarantineItemEntity>

    @Query("SELECT * FROM quarantine_items")
    suspend fun getAll(): List<QuarantineItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: QuarantineItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<QuarantineItemEntity>)

    @Query("DELETE FROM quarantine_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM quarantine_items")
    suspend fun deleteAll()
}

@Dao
interface ExclusionDao {
    @Query("SELECT * FROM exclusion_rules ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<ExclusionRuleEntity>>

    @Query("SELECT * FROM exclusion_rules")
    suspend fun getAll(): List<ExclusionRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ExclusionRuleEntity)

    @Query("DELETE FROM exclusion_rules WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface DebloatLedgerDao {
    @Query("SELECT * FROM debloat_ledger ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<DebloatLedgerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DebloatLedgerEntity)

    @Query("DELETE FROM debloat_ledger WHERE packageName = :packageName")
    suspend fun delete(packageName: String)
}

@Dao
interface AppSizeCacheDao {
    @Query("SELECT * FROM app_size_cache")
    suspend fun getAll(): List<AppSizeCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<AppSizeCacheEntity>)
}

@Database(
    entities = [
        ScanHistoryEntity::class,
        QuarantineItemEntity::class,
        ExclusionRuleEntity::class,
        DebloatLedgerEntity::class,
        AppSizeCacheEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class SuperDatabase : RoomDatabase() {
    abstract fun scanHistoryDao(): ScanHistoryDao

    abstract fun quarantineDao(): QuarantineDao

    abstract fun exclusionDao(): ExclusionDao

    abstract fun debloatLedgerDao(): DebloatLedgerDao

    abstract fun appSizeCacheDao(): AppSizeCacheDao
}
