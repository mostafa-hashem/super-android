package com.superandroid.core.data.di

import android.content.Context
import androidx.room.Room
import com.superandroid.core.data.db.AppSizeCacheDao
import com.superandroid.core.data.db.DebloatLedgerDao
import com.superandroid.core.data.db.ExclusionDao
import com.superandroid.core.data.db.QuarantineDao
import com.superandroid.core.data.db.ScanHistoryDao
import com.superandroid.core.data.db.SuperDatabase
import com.superandroid.core.data.vault.QuarantineVaultEngine
import com.superandroid.core.domain.safety.PathSafetyPolicy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): SuperDatabase =
        Room.databaseBuilder(
            context,
            SuperDatabase::class.java,
            "super_android.db",
        ).fallbackToDestructiveMigration(dropAllTables = false).build()

    @Provides
    fun provideScanHistoryDao(db: SuperDatabase): ScanHistoryDao = db.scanHistoryDao()

    @Provides
    fun provideQuarantineDao(db: SuperDatabase): QuarantineDao = db.quarantineDao()

    @Provides
    fun provideExclusionDao(db: SuperDatabase): ExclusionDao = db.exclusionDao()

    @Provides
    fun provideDebloatLedgerDao(db: SuperDatabase): DebloatLedgerDao = db.debloatLedgerDao()

    @Provides
    fun provideAppSizeCacheDao(db: SuperDatabase): AppSizeCacheDao = db.appSizeCacheDao()

    @Provides
    @Singleton
    fun provideQuarantineVaultEngine(
        @ApplicationContext context: Context,
    ): QuarantineVaultEngine {
        val vaultDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "quarantine_vault")
        return QuarantineVaultEngine(vaultDir)
    }

    @Provides
    @Singleton
    fun providePathSafetyPolicy(
        @ApplicationContext context: Context,
    ): PathSafetyPolicy {
        val vaultDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "quarantine_vault").absolutePath
        val backupDir = "/storage/emulated/0/Download/SuperAndroid/Backups"
        return PathSafetyPolicy(selfVaultDir = vaultDir, selfBackupDir = backupDir)
    }
}
