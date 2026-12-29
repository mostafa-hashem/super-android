package com.superandroid.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.superandroid.core.data.work.QuarantineExpiryWorker
import com.superandroid.core.privilege.PrivilegeCoordinator
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class SuperApplication : Application(), Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var privilegeCoordinator: PrivilegeCoordinator

    override val workManagerConfiguration: Configuration
        get() =
            Configuration.Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        privilegeCoordinator.startMonitoring()
        scheduleQuarantinePruning()
    }

    private fun scheduleQuarantinePruning() {
        val request = PeriodicWorkRequestBuilder<QuarantineExpiryWorker>(24L, TimeUnit.HOURS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "quarantine_expiry_prune",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
