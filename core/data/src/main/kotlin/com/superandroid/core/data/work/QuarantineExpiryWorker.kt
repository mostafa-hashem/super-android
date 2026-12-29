package com.superandroid.core.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.superandroid.core.data.db.QuarantineDao
import com.superandroid.core.data.vault.QuarantineVaultEngine
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.QuarantineItem
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Periodic WorkManager task strictly pruning expired (30+ day) Quarantine Vault payloads.
 */
@HiltWorker
class QuarantineExpiryWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParams: WorkerParameters,
        private val quarantineDao: QuarantineDao,
        private val vaultEngine: QuarantineVaultEngine,
    ) : CoroutineWorker(appContext, workerParams) {
        override suspend fun doWork(): Result {
            val now = System.currentTimeMillis()
            val expired = quarantineDao.getExpired(now)
            for (entity in expired) {
                val item =
                    QuarantineItem(
                        id = entity.id,
                        originalPath = entity.originalPath,
                        vaultPath = entity.vaultPath,
                        displayName = entity.displayName,
                        sizeBytes = entity.sizeBytes,
                        sha256 = entity.sha256,
                        category = runCatching { CleanCategory.valueOf(entity.category) }.getOrDefault(CleanCategory.LOGS_AND_TEMP),
                        deletedAtMs = entity.deletedAtMs,
                        expiresAtMs = entity.expiresAtMs,
                    )
                if (vaultEngine.deletePermanently(item)) {
                    quarantineDao.deleteById(entity.id)
                }
            }
            return Result.success()
        }
    }
