package com.example.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.caverock.androidsvg.SVG
import com.example.core.Dimensions
import com.example.core.FileCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

data class FileMetadata(
    val dimensions: Dimensions? = null,
    val durationMs: Long? = null,
    val lineCount: Int? = null,
    val hasAudioTrack: Boolean? = null,
)

data class ResolvedFileInfo(
    val name: String,
    val sizeBytes: Long,
    val mimeType: String?,
)

object SafStorageHelper {

    private const val STREAM_BUFFER_SIZE = 8 * 1024

    fun sanitizeOutputBaseName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1F]"), "_")
            .trim('.', ' ')
        return cleaned.ifBlank { "converted" }
    }

    fun resolveTreeDisplayName(context: Context, treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            var displayName: String? = null
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx)
                }
            }
            displayName?.takeIf { it.isNotBlank() }
                ?: docId.substringAfterLast(':', docId).substringAfterLast('/').ifBlank { "Selected Folder" }
        } catch (_: Exception) {
            treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Selected Folder" } ?: "Selected Folder"
        }
    }

    fun buildUniqueFileName(desiredName: String, existingNames: Set<String>): String {
        val lowerExisting = existingNames.map { it.lowercase() }.toSet()
        if (desiredName.lowercase() !in lowerExisting) return desiredName
        val dot = desiredName.lastIndexOf('.')
        val base = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var index = 1
        while (index < 10_000) {
            val candidate = "$base ($index)$ext"
            if (candidate.lowercase() !in lowerExisting) return candidate
            index++
        }
        return "${base}_${System.currentTimeMillis()}$ext"
    }

    suspend fun saveFileToTreeUri(
        context: Context,
        srcFile: File,
        treeUri: Uri,
        desiredFileName: String,
        mimeType: String,
    ): Uri? = withContext(Dispatchers.IO) {
        if (!srcFile.exists() || !srcFile.isFile) return@withContext null
        val resolver = context.contentResolver
        try {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

            val existingNames = mutableSetOf<String>()
            resolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.let { existingNames.add(it) }
                    }
                }
            }

            val uniqueName = buildUniqueFileName(desiredFileName, existingNames)
            val targetMime = mimeType.takeIf { it.isNotBlank() && it != "*/*" } ?: "application/octet-stream"
            val createdUri = DocumentsContract.createDocument(resolver, parentDocUri, targetMime, uniqueName)
                ?: return@withContext null

            val copied = copyFileToUri(resolver, srcFile, createdUri)
            if (copied) {
                createdUri
            } else {
                runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun freeSpaceBytes(dir: File): Long {
        return try {
            dir.mkdirs()
            StatFs(dir.absolutePath).availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun tryTakePersistableReadPermission(contentResolver: ContentResolver, uri: Uri) {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Photo Picker URIs or transient FileProvider URIs are not persistable; fail safely.
        } catch (_: Exception) {
        }
    }

    fun tryTakePersistableWritePermission(contentResolver: ContentResolver, uri: Uri) {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    fun isUriAccessible(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val path = uri.path ?: return false
                File(path).let { it.exists() && it.canRead() }
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun copyUriToFile(
        contentResolver: ContentResolver,
        uri: Uri,
        destFile: File,
    ) = withContext(Dispatchers.IO) {
        destFile.parentFile?.mkdirs()
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        coroutineContext.ensureActive()
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: throw IllegalStateException("Could not open source file stream")
        } catch (t: Throwable) {
            if (destFile.exists()) destFile.delete()
            throw t
        }
    }

    suspend fun copyFileToUri(
        contentResolver: ContentResolver,
        srcFile: File,
        destUri: Uri,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!srcFile.exists() || !srcFile.isFile) return@withContext false
        try {
            contentResolver.openOutputStream(destUri)?.use { output ->
                FileInputStream(srcFile).use { input ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        coroutineContext.ensureActive()
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return@withContext false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resolveUriInfo(contentResolver: ContentResolver, uri: Uri): ResolvedFileInfo {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size = 0L
        val mime = try {
            contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        }

        if (uri.scheme == "file") {
            val file = File(uri.path.orEmpty())
            if (file.exists()) {
                name = file.name
                size = file.length()
            }
            return ResolvedFileInfo(name, size, mime)
        }

        try {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
        }

        if (size <= 0L) {
            size = try {
                contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    pfd.statSize.coerceAtLeast(0L)
                } ?: 0L
            } catch (_: Exception) {
                0L
            }
        }

        return ResolvedFileInfo(name, size, mime)
    }

    suspend fun extractMetadata(
        context: Context,
        uri: Uri,
        category: FileCategory,
        sourceFormat: String,
    ): FileMetadata = withContext(Dispatchers.IO) {
        when (category) {
            FileCategory.IMAGE -> {
                if (sourceFormat.equals("svg", ignoreCase = true)) {
                    extractSvgDims(context.contentResolver, uri)
                } else {
                    extractImageDims(context.contentResolver, uri)
                }
            }
            FileCategory.AUDIO -> extractMediaDuration(context, uri, includeVideoDims = false)
            FileCategory.VIDEO -> extractMediaDuration(context, uri, includeVideoDims = true)
            FileCategory.DATA, FileCategory.DOCUMENT -> extractLineCount(context.contentResolver, uri)
        }
    }

    private fun extractImageDims(resolver: ContentResolver, uri: Uri): FileMetadata {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                FileMetadata(dimensions = Dimensions(opts.outWidth, opts.outHeight))
            } else FileMetadata()
        } catch (_: Exception) {
            FileMetadata()
        }
    }

    private fun extractSvgDims(resolver: ContentResolver, uri: Uri): FileMetadata {
        return try {
            val svg = resolver.openInputStream(uri)?.use { SVG.getFromInputStream(it) } ?: return FileMetadata()
            val viewBox = svg.documentViewBox
            val w = (if (svg.documentWidth > 0f) svg.documentWidth else viewBox?.width() ?: 0f).roundToInt()
            val h = (if (svg.documentHeight > 0f) svg.documentHeight else viewBox?.height() ?: 0f).roundToInt()
            if (w > 0 && h > 0) FileMetadata(dimensions = Dimensions(w, h)) else FileMetadata()
        } catch (_: Exception) {
            FileMetadata()
        }
    }

    private fun extractMediaDuration(
        context: Context,
        uri: Uri,
        includeVideoDims: Boolean,
    ): FileMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val dims = if (includeVideoDims) {
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                if (w != null && h != null && w > 0 && h > 0) Dimensions(w, h) else null
            } else null
            val hasAudio = if (includeVideoDims) probeHasAudioTrack(context, uri) else true
            FileMetadata(dimensions = dims, durationMs = durMs, hasAudioTrack = hasAudio)
        } catch (_: Exception) {
            FileMetadata(hasAudioTrack = if (includeVideoDims) probeHasAudioTrack(context, uri) else null)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun probeHasAudioTrack(context: Context, uri: Uri): Boolean? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            val count = extractor.trackCount
            if (count <= 0) return null
            (0 until count).any { idx ->
                extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            }
        } catch (_: LinkageError) {
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun extractLineCount(resolver: ContentResolver, uri: Uri): FileMetadata {
        return try {
            val lines = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                var count = 0
                while (reader.readLine() != null && count < 200_000) count++
                count
            }
            FileMetadata(lineCount = lines)
        } catch (_: Exception) {
            FileMetadata()
        }
    }
}
