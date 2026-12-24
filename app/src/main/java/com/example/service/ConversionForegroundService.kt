package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Foreground Service for active heavy media conversions (Images, Audio, Video).
 * Uses `mediaProcessing` foregroundServiceType on Android 15 (API 35+) and
 * implements `onTimeout` to cleanly stop and preserve task journal state if the
 * system enforces the 6-hour mediaProcessing execution limit.
 */
class ConversionForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "formatshift_processing"
        const val NOTIFICATION_ID = 4091

        const val ACTION_START_OR_UPDATE = "com.example.service.ACTION_START_OR_UPDATE"
        const val ACTION_CANCEL_ALL = "com.example.service.ACTION_CANCEL_ALL"
        const val ACTION_STOP = "com.example.service.ACTION_STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_DETAIL = "extra_detail"
        const val EXTRA_PROGRESS = "extra_progress"

        private val _cancelRequests = MutableSharedFlow<String>(extraBufferCapacity = 4)
        val cancelRequests: SharedFlow<String> = _cancelRequests.asSharedFlow()

        private val _serviceErrors = MutableSharedFlow<String>(extraBufferCapacity = 4)
        val serviceErrors: SharedFlow<String> = _serviceErrors.asSharedFlow()

        fun ensureNotificationChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Media Conversions",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress for local on-device file conversions."
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun startOrUpdate(context: Context, title: String, detail: String, progress: Int): Boolean {
            ensureNotificationChannel(context)
            val intent = Intent(context, ConversionForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_PROGRESS, progress.coerceIn(0, 100))
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                val detailMsg = e.message?.take(120)?.let { " ($it)" } ?: ""
                _serviceErrors.tryEmit("Background progress notification unavailable$detailMsg")
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ConversionForegroundService::class.java))
            } catch (_: Exception) {
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel(this)
        when (intent?.action) {
            ACTION_CANCEL_ALL -> {
                _cancelRequests.tryEmit("Conversion cancelled from notification")
                stopForegroundAndSelf()
            }
            ACTION_STOP -> {
                stopForegroundAndSelf()
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Converting media locally"
                val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Processing on-device..."
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0) ?: 0
                val notification = buildNotification(title, detail, progress)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    val detailMsg = e.message?.take(120)?.let { " ($it)" } ?: ""
                    _serviceErrors.tryEmit("Could not keep foreground conversion notification active$detailMsg")
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        _cancelRequests.tryEmit("System mediaProcessing time limit reached — retry remaining items")
        stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    private fun buildNotification(title: String, detail: String, progress: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, ConversionForegroundService::class.java).apply {
            action = ACTION_CANCEL_ALL
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .setContentIntent(contentPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPendingIntent)
            .build()
    }
}
