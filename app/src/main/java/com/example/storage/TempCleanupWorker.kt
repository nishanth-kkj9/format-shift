package com.example.storage

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Deferrable background maintenance worker to clean up orphaned staging, temp ZIP,
 * and expired session converted files older than 12 hours.
 *
 * NOTE: WorkManager is NEVER used for active user-visible media conversions.
 */
class TempCleanupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val protectedPaths = runCatching {
                FormatShiftDatabase.getInstance(applicationContext)
                    .formatShiftDao()
                    .getInterruptedTasks()
                    .mapNotNull { it.tempOutputPath }
                    .toSet()
            }.getOrDefault(emptySet())

            val cutoffMs = System.currentTimeMillis() - 12L * 3600L * 1000L
            val subdirs = listOf("staging", "zips", "converted", "shared", "exports")
            subdirs.forEach { dirName ->
                val dir = File(applicationContext.cacheDir, dirName)
                if (dir.exists() && dir.isDirectory) {
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile &&
                            file.absolutePath !in protectedPaths &&
                            file.lastModified() < cutoffMs
                        ) {
                            file.delete()
                        }
                    }
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
