package com.superandroid.app.bootstrap

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.superandroid.core.data.work.QuarantineExpiryWorker
import com.superandroid.core.privilege.PrivilegeCoordinator
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates ordered application startup outside [android.app.Application] so entry points
 * remain minimal and easy to test.
 */
@Singleton
class AppBootstrapper
    @Inject
    constructor(
        private val privilegeCoordinator: PrivilegeCoordinator,
    ) {
        fun initialize(context: Context) {
            initializePrivilegeMonitoring()
            scheduleQuarantinePruning(context)
        }

        private fun initializePrivilegeMonitoring() {
            privilegeCoordinator.startMonitoring()
        }

        private fun scheduleQuarantinePruning(context: Context) {
            val request = PeriodicWorkRequestBuilder<QuarantineExpiryWorker>(24L, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                QUARANTINE_PRUNE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        private companion object {
            const val QUARANTINE_PRUNE_WORK_NAME = "quarantine_expiry_prune"
        }
    }
