package com.example

import android.app.Application
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.service.ConversionForegroundService
import com.example.storage.TempCleanupWorker
import java.util.concurrent.TimeUnit

class FormatShiftApplication : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()

    override fun onCreate() {
        super.onCreate()
        ConversionForegroundService.ensureNotificationChannel(this)
        scheduleCacheCleanup()
    }

    private fun scheduleCacheCleanup() {
        val cleanupWork = PeriodicWorkRequestBuilder<TempCleanupWorker>(24, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "formatshift_temp_cleanup",
            ExistingPeriodicWorkPolicy.KEEP,
            cleanupWork
        )
    }
}
