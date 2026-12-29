package com.superandroid.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.superandroid.app.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OperationSessionCoordinator
    @Inject
    constructor() {
        private val _activeLabel = MutableStateFlow<String?>(null)
        val activeLabel: StateFlow<String?> = _activeLabel.asStateFlow()

        @Volatile
        private var cancelCallback: (() -> Unit)? = null

        fun begin(
            label: String,
            onCancel: () -> Unit,
        ) {
            _activeLabel.value = label
            cancelCallback = onCancel
        }

        fun requestCancel() {
            cancelCallback?.invoke()
            end()
        }

        fun end() {
            _activeLabel.value = null
            cancelCallback = null
        }
    }

/**
 * Foreground service keeping long scans, hashing, and cleanups alive under aggressive OEM
 * background killers with an immediate Cancel notification action.
 */
@AndroidEntryPoint
class SuperOperationService : Service() {
    @Inject
    lateinit var sessionCoordinator: OperationSessionCoordinator

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_CANCEL) {
            sessionCoordinator.requestCancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel()
        val cancelIntent = Intent(this, SuperOperationService::class.java).apply { action = ACTION_CANCEL }
        val cancelPending =
            PendingIntent.getService(
                this,
                10,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val label = intent?.getStringExtra(EXTRA_LABEL) ?: getString(R.string.service_running_title)
        val notification =
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(getString(R.string.service_running_title))
                .setContentText(label)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(0, getString(R.string.service_cancel_action), cancelPending)
                .build()
        startForeground(NOTIFICATION_ID, notification)
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.service_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "super_android_ops"
        const val NOTIFICATION_ID = 7001
        const val ACTION_CANCEL = "com.superandroid.action.CANCEL_OP"
        const val EXTRA_LABEL = "label"
    }
}
