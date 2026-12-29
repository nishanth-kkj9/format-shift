package com.example.mediaengine

import android.content.Context
import android.net.Uri
import com.example.core.CapabilityPlanner
import com.example.core.ConversionOptions
import com.example.core.ConversionRegistry
import com.example.core.Dimensions
import com.example.core.EngineType
import com.example.core.FileCategory
import com.example.core.ValidationEvidence
import com.example.documentengine.DataDocumentConverter
import com.example.storage.SafStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.CodingErrorAction

object ConversionRouter {

    data class ConversionArtifact(
        val outputFile: File,
        val mimeType: String,
        val dimensions: Dimensions? = null,
        val durationMs: Long? = null,
        val validation: ValidationEvidence,
        val engineUsed: EngineType,
    )

    suspend fun execute(
        context: Context,
        taskId: String,
        sourceUri: Uri,
        sourceName: String,
        sourceFormat: String,
        sourceSizeBytes: Long,
        category: FileCategory,
        targetFormat: String,
        options: ConversionOptions,
        outputFile: File,
        sourceHasAudio: Boolean? = null,
        expectedRouteId: String? = null,
        stagingFileOverride: File? = null,
        onStage: (Int, String) -> Unit,
    ): ConversionArtifact {
        val targetExt = targetFormat.lowercase()
        val sourceCanonicalPath = if (sourceUri.scheme == "file") {
            sourceUri.path?.let { runCatching { File(it).canonicalPath }.getOrNull() }
        } else null
        if (sourceCanonicalPath != null && sourceCanonicalPath == runCatching { outputFile.canonicalPath }.getOrNull()) {
            throw IllegalArgumentException("Refusing to overwrite the original source file.")
        }

        val deviceCaps = withContext(Dispatchers.IO) { DeviceCodecProbe.probe(context) }

        // Phase 5: Re-probe live source & route eligibility immediately before conversion starts.
        val liveInfo = withContext(Dispatchers.IO) {
            SafStorageHelper.resolveUriInfo(context.contentResolver, sourceUri)
        }
        val knownSize = liveInfo.sizeBytes.takeIf { it > 0L } ?: sourceSizeBytes.takeIf { it > 0L }
        val stage1 = withContext(Dispatchers.IO) {
            FormatDetector.inspectFromUri(
                contentResolver = context.contentResolver,
                uri = sourceUri,
                fileName = liveInfo.name.ifBlank { sourceName },
                mimeType = liveInfo.mimeType,
                fileSizeBytes = knownSize,
            )
        }
        val reprobe = withContext(Dispatchers.IO) {
            SourcePreflight.evaluate(
                stage1Probe = stage1,
                device = deviceCaps,
                codecInspector = AndroidCodecCapabilityInspector,
                mediaInspector = AndroidMediaTrackInspector(context, sourceUri),
                imageInspector = AndroidImagePreflightInspector(context.contentResolver, sourceUri),
                textInspector = AndroidTextPreflightInspector(context.contentResolver, sourceUri),
            )
        }
        if (!reprobe.state.allowsTargetSelection) {
            throw IllegalStateException("Source file failed pre-conversion check: ${reprobe.userMessage}")
        }

        val eligibleRoute = reprobe.eligibleRoutes.firstOrNull {
            it.route.targetFormat.equals(targetExt, ignoreCase = true)
        }
        if (eligibleRoute == null) {
            val rejectedDetail = reprobe.rejectedRoutes
                .firstOrNull { it.targetFormat.equals(targetExt, ignoreCase = true) }
                ?.detail
                ?: "Target .${targetExt.uppercase()} is no longer eligible on this device."
            throw UnsupportedOperationException(rejectedDetail)
        }
        if (expectedRouteId != null && eligibleRoute.route.routeId != expectedRouteId) {
            throw IllegalStateException(
                "Conversion route changed (${expectedRouteId} -> ${eligibleRoute.route.routeId}). Re-check this file before converting."
            )
        }

        val resolvedCategory = reprobe.source?.category ?: category
        val resolvedSourceFormat = reprobe.source?.containerFormat?.lowercase()?.takeIf { it.isNotBlank() }
            ?: sourceFormat.lowercase()
        val resolvedSourceHasAudio = reprobe.source?.sourceHasAudio ?: sourceHasAudio

        val decision = CapabilityPlanner.plan(
            category = resolvedCategory,
            sourceFormat = resolvedSourceFormat,
            targetFormat = targetExt,
            device = deviceCaps,
            options = options,
            fileSizeBytes = knownSize ?: 0L,
            sourceDimensions = reprobe.source?.imageInfo?.let { Dimensions(it.width, it.height) },
            sourceHasAudio = resolvedSourceHasAudio,
        )
        if (!decision.isRunnable) {
            throw UnsupportedOperationException(decision.reason)
        }

        // Write exclusively to a unique task-specific staging file preserving target extension.
        val safeTaskId = taskId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "task" }
        val stagingFile = stagingFileOverride ?: File(
            File(context.cacheDir, "staging").apply { mkdirs() },
            "${safeTaskId}_${System.nanoTime()}_stage.$targetExt"
        )
        stagingFile.parentFile?.mkdirs()
        if (sourceCanonicalPath != null && sourceCanonicalPath == runCatching { stagingFile.canonicalPath }.getOrNull()) {
            throw IllegalArgumentException("Refusing to stage output over the original source file.")
        }

        var published = false
        try {
            val artifact = when (decision.engine) {
                EngineType.PURE_KOTLIN -> {
                    onStage(10, "Reading UTF-8 text stream...")
                    val sourceText = withContext(Dispatchers.IO) {
                        val decoder = Charsets.UTF_8.newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                        context.contentResolver.openInputStream(sourceUri)?.use { input ->
                            InputStreamReader(input, decoder).use { reader ->
                                readTextBounded(reader, DataDocumentConverter.MAX_TEXT_CHARS)
                            }
                        } ?: throw IllegalStateException("Could not open source text stream (permission may have expired)")
                    }
                    val res = withContext(Dispatchers.IO) {
                        DataDocumentConverter.convert(
                            sourceText = sourceText,
                            sourceName = sourceName,
                            targetFormat = targetExt,
                            options = options.data,
                            outputFile = stagingFile,
                            onProgress = { pct -> onStage(pct, "Formatting ${targetExt.uppercase()} output...") }
                        )
                    }
                    val evidence = OutputValidator.validate(res.outputFile, resolvedCategory, targetExt)
                    verifyOutputMatchesTarget(res.mimeType, targetExt)
                    verifyAcceptableEvidence(evidence)
                    ConversionArtifact(
                        outputFile = res.outputFile,
                        mimeType = res.mimeType,
                        validation = evidence,
                        engineUsed = decision.engine,
                    )
                }

                EngineType.ANDROID_IMAGE, EngineType.SVG_RENDERER -> {
                    val res = withContext(Dispatchers.IO) {
                        AndroidImageEngine.convert(
                            contentResolver = context.contentResolver,
                            sourceUri = sourceUri,
                            sourceFormat = resolvedSourceFormat,
                            targetFormat = targetExt,
                            options = options.image,
                            outputFile = stagingFile,
                            isConstrainedRam = deviceCaps.isConstrainedRamDevice,
                            onProgress = { pct ->
                                val stage = when {
                                    pct < 30 -> "Bounds-checked image decode..."
                                    pct < 75 -> "Applying image transforms..."
                                    else -> "Encoding ${targetExt.uppercase()} output..."
                                }
                                onStage(pct, stage)
                            }
                        )
                    }
                    val expectedDims = if (targetExt == "svg") null else res.dimensions
                    val evidence = OutputValidator.validate(
                        outputFile = res.outputFile,
                        category = resolvedCategory,
                        targetFormat = targetExt,
                        expectedDimensions = expectedDims,
                    )
                    verifyOutputMatchesTarget(res.mimeType, targetExt)
                    verifyAcceptableEvidence(evidence)
                    ConversionArtifact(
                        outputFile = res.outputFile,
                        mimeType = res.mimeType,
                        dimensions = res.dimensions,
                        validation = evidence,
                        engineUsed = decision.engine,
                    )
                }

                EngineType.MEDIA3_MEDIACODEC -> {
                    val res = if (resolvedCategory == FileCategory.AUDIO) {
                        Media3CodecEngine.convertAudio(
                            context = context,
                            sourceUri = sourceUri,
                            targetFormat = targetExt,
                            options = options.audio,
                            outputFile = stagingFile,
                            onProgress = { pct -> onStage(pct, "Encoding audio stream (${targetExt.uppercase()})...") }
                        )
                    } else {
                        Media3CodecEngine.convertVideo(
                            context = context,
                            sourceUri = sourceUri,
                            targetFormat = targetExt,
                            videoOptions = options.video,
                            audioOptions = options.audio,
                            outputFile = stagingFile,
                            isConstrainedRam = deviceCaps.isConstrainedRamDevice,
                            onProgress = { pct -> onStage(pct, "Processing media (${targetExt.uppercase()})...") }
                        )
                    }
                    val requireAudio = resolvedCategory == FileCategory.VIDEO &&
                        targetExt == "mp4" &&
                        !options.video.muteAudio &&
                        resolvedSourceHasAudio == true
                    val evidence = OutputValidator.validate(
                        outputFile = res.outputFile,
                        category = resolvedCategory,
                        targetFormat = targetExt,
                        expectAudioTrack = !options.video.muteAudio,
                        requireAudioTrack = requireAudio,
                        expectedDurationMs = res.durationMs,
                    )
                    verifyOutputMatchesTarget(res.mimeType, targetExt)
                    verifyAcceptableEvidence(evidence)
                    ConversionArtifact(
                        outputFile = res.outputFile,
                        mimeType = res.mimeType,
                        durationMs = res.durationMs,
                        validation = evidence,
                        engineUsed = decision.engine,
                    )
                }

                EngineType.UNSUPPORTED -> throw UnsupportedOperationException(decision.reason)
            }

            // Atomic publish only after every validation check succeeded.
            withContext(Dispatchers.IO) {
                publishStagingFile(stagingFile, outputFile)
            }
            published = true
            return artifact.copy(outputFile = outputFile)
        } finally {
            if (!published && stagingFile.exists()) {
                runCatching { stagingFile.delete() }
            }
        }
    }

    private fun verifyOutputMatchesTarget(mimeType: String, targetExt: String) {
        val actualExt = ConversionRegistry.extensionForMime(mimeType)?.lowercase() ?: return
        val matches = when {
            actualExt == targetExt -> true
            (actualExt == "jpg" || actualExt == "jpeg") && (targetExt == "jpg" || targetExt == "jpeg") -> true
            else -> false
        }
        if (!matches) {
            throw IllegalStateException("Validation failed: engine produced .$actualExt instead of requested .$targetExt.")
        }
    }

    private fun verifyAcceptableEvidence(evidence: ValidationEvidence) {
        if (!evidence.isAcceptableForCompletion) {
            throw IllegalStateException("Validation failed (${evidence.level.name}): ${evidence.detail}")
        }
    }

    internal fun publishStagingFile(stagingFile: File, finalOutputFile: File) {
        if (!stagingFile.exists() || stagingFile.length() == 0L) {
            throw IllegalStateException("Staging output is missing or empty.")
        }
        val parent = finalOutputFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("Could not create output directory.")
        }
        if (finalOutputFile.exists() && !finalOutputFile.delete()) {
            throw IllegalStateException("Could not replace previous output file.")
        }
        if (stagingFile.renameTo(finalOutputFile)) {
            return
        }
        // Fallback for cross-filesystem move: copy to sibling temp file, verify length, rename into place.
        val siblingTemp = File(parent ?: stagingFile.parentFile, ".publish_${System.nanoTime()}_${finalOutputFile.name}")
        try {
            stagingFile.inputStream().use { input ->
                siblingTemp.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            if (siblingTemp.length() != stagingFile.length()) {
                throw IllegalStateException("Output copy verification failed (byte count mismatch).")
            }
            if (!siblingTemp.renameTo(finalOutputFile)) {
                throw IllegalStateException("Failed to finalize validated output file.")
            }
            stagingFile.delete()
        } catch (e: Exception) {
            siblingTemp.delete()
            throw e
        }
    }

    internal fun readTextBounded(reader: java.io.Reader, maxChars: Int): String {
        val sb = StringBuilder()
        val buf = CharArray(8 * 1024)
        while (true) {
            val read = reader.read(buf)
            if (read == -1) break
            if (sb.length + read > maxChars) {
                throw IllegalArgumentException("Text file exceeds the ${maxChars / 1_000_000}M character on-device safety limit.")
            }
            sb.append(buf, 0, read)
        }
        return sb.toString()
    }
}
