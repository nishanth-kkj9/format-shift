package com.example.storage

import com.example.core.ConversionItem
import com.example.core.ZipExportState
import com.example.core.ZipPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

object ZipExporter {

    private const val BUFFER_SIZE = 8 * 1024

    suspend fun exportBatchZip(
        items: List<ConversionItem>,
        cacheDir: File,
        onProgress: (ZipExportState.Exporting) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val zipDir = File(cacheDir, "zips").apply { mkdirs() }
        val freeBytes = SafStorageHelper.freeSpaceBytes(zipDir)
        val candidateFiles = items.mapNotNull { item ->
            val path = item.convertedFilePath ?: return@mapNotNull null
            val f = File(path)
            if (f.exists() && f.length() > 0L) (item to f) else null
        }

        if (candidateFiles.isEmpty()) {
            throw IllegalStateException("No completed output files remain in session cache.")
        }

        val entrySizes = candidateFiles.map { (_, file) -> file.length() }
        val decision = ZipPolicy.evaluate(entrySizes, freeBytes)
        if (decision is ZipPolicy.CheckResult.Denied) {
            throw IllegalStateException(decision.reason)
        }

        val zipFile = File(zipDir, "formatshift_converted_files.zip")
        if (zipFile.exists()) zipFile.delete()

        val usedNames = mutableSetOf<String>()
        val uniqueNames = candidateFiles.map { (item, file) ->
            ZipPolicy.uniqueEntryName(item.convertedName ?: file.name, usedNames)
        }
        val total = candidateFiles.size
        val totalBytes = entrySizes.sum().coerceAtLeast(1L)
        var bytesWritten = 0L

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                val buffer = ByteArray(BUFFER_SIZE)
                candidateFiles.forEachIndexed { idx, (_, srcFile) ->
                    coroutineContext.ensureActive()
                    val entryName = uniqueNames[idx]
                    val pct = ((bytesWritten * 100) / totalBytes).toInt().coerceIn(0, 99)
                    onProgress(
                        ZipExportState.Exporting(
                            completedEntries = idx,
                            totalEntries = total,
                            currentFileName = entryName,
                            percent = pct,
                        )
                    )
                    zos.putNextEntry(ZipEntry(entryName))
                    BufferedInputStream(FileInputStream(srcFile)).use { bis ->
                        var count: Int
                        while (bis.read(buffer).also { count = it } != -1) {
                            coroutineContext.ensureActive()
                            zos.write(buffer, 0, count)
                            bytesWritten += count
                        }
                    }
                    zos.closeEntry()
                }
                zos.flush()
            }
            if (!zipFile.exists() || zipFile.length() == 0L) {
                throw IllegalStateException("ZIP archive failed verification (empty output)")
            }
            onProgress(
                ZipExportState.Exporting(
                    completedEntries = total,
                    totalEntries = total,
                    currentFileName = zipFile.name,
                    percent = 100,
                )
            )
            zipFile
        } catch (t: Throwable) {
            if (zipFile.exists()) zipFile.delete()
            throw t
        }
    }
}
