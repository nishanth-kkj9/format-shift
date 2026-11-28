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
        onStage: (Int, String) -> Unit,
    ): ConversionArtifact {
        val deviceCaps = withContext(Dispatchers.IO) { DeviceCodecProbe.probe(context) }
        val decision = CapabilityPlanner.plan(
            category = category,
            sourceFormat = sourceFormat,
            targetFormat = targetFormat,
            device = deviceCaps,
            options = options,
            fileSizeBytes = sourceSizeBytes,
        )

        if (!decision.isRunnable) {
            throw UnsupportedOperationException(decision.reason)
        }

        val targetExt = targetFormat.lowercase()
        val mimeType = ConversionRegistry.getMimeForTarget(category, targetExt)
            ?: "application/octet-stream"

        var stagedInput: File? = null
        try {
            when (decision.engine) {
                EngineType.PURE_KOTLIN -> {
                    onStage(10, "Reading UTF-8 text stream...")
                    val sourceText = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(sourceUri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: throw IllegalStateException("Could not open source text stream (permission may have expired)")
                    }
                    val res = withContext(Dispatchers.IO) {
                        DataDocumentConverter.convert(
                            sourceText = sourceText,
                            sourceName = sourceName,
                            targetFormat = targetExt,
                            options = options.data,
                            outputFile = outputFile,
                            onProgress = { pct -> onStage(pct, "Formatting ${targetExt.uppercase()} output...") }
                        )
                    }
                    val evidence = OutputValidator.validate(res.outputFile, category, targetExt)
                    return ConversionArtifact(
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
                            sourceFormat = sourceFormat,
                            targetFormat = targetExt,
                            options = options.image,
                            outputFile = outputFile,
                            isConstrainedRam = deviceCaps.isConstrainedRamDevice,
                            onProgress = { pct ->
                                val stage = when {
                                    pct < 30 -> "Bounds-checked image decode..."
                                    pct < 75 -> "Applying transforms & stripping EXIF..."
                                    else -> "Encoding ${targetExt.uppercase()} output..."
                                }
                                onStage(pct, stage)
                            }
                        )
                    }
                    val evidence = OutputValidator.validate(res.outputFile, category, targetExt)
                    return ConversionArtifact(
                        outputFile = res.outputFile,
                        mimeType = res.mimeType,
                        dimensions = res.dimensions,
                        validation = evidence,
                        engineUsed = decision.engine,
                    )
                }

                EngineType.MEDIA3_MEDIACODEC -> {
                    val res = if (category == FileCategory.AUDIO) {
                        Media3CodecEngine.convertAudio(
                            context = context,
                            sourceUri = sourceUri,
                            targetFormat = targetExt,
                            options = options.audio,
                            outputFile = outputFile,
                            onProgress = { pct -> onStage(pct, "Encoding audio stream (${targetExt.uppercase()})...") }
                        )
                    } else {
                        Media3CodecEngine.convertVideo(
                            context = context,
                            sourceUri = sourceUri,
                            targetFormat = targetExt,
                            videoOptions = options.video,
                            audioOptions = options.audio,
                            outputFile = outputFile,
                            isConstrainedRam = deviceCaps.isConstrainedRamDevice,
                            onProgress = { pct -> onStage(pct, "Processing media (${targetExt.uppercase()})...") }
                        )
                    }
                    val evidence = OutputValidator.validate(
                        outputFile = res.outputFile,
                        category = category,
                        targetFormat = targetExt,
                        expectAudioTrack = !options.video.muteAudio
                    )
                    return ConversionArtifact(
                        outputFile = res.outputFile,
                        mimeType = res.mimeType,
                        durationMs = res.durationMs,
                        validation = evidence,
                        engineUsed = decision.engine,
                    )
                }

                EngineType.LOCAL_FFMPEG -> {
                    onStage(10, "Staging input into app-private cache...")
                    stagedInput = withContext(Dispatchers.IO) {
                        val stagingDir = File(context.cacheDir, "staging").apply { mkdirs() }
                        val staged = File(stagingDir, "${taskId.take(8)}.${sourceFormat.lowercase()}")
                        SafStorageHelper.copyUriToFile(context.contentResolver, sourceUri, staged)
                        staged
                    }
                    onStage(30, "Running local FFmpegKitNext pipeline...")
                    var outputValidated = false
                    try {
                        val args = LocalFfmpegEngine.buildArguments(
                            category = category,
                            inputPath = stagedInput.absolutePath,
                            outputPath = outputFile.absolutePath,
                            targetFormat = targetExt,
                            audioOptions = options.audio,
                            videoOptions = options.video,
                        )
                        LocalFfmpegEngine.executeCancellable(args, outputFile)
                        onStage(95, "Validating generated output...")
                        val evidence = withContext(Dispatchers.IO) {
                            OutputValidator.validate(
                                outputFile = outputFile,
                                category = category,
                                targetFormat = targetExt,
                                expectAudioTrack = !options.video.muteAudio
                            )
                        }
                        outputValidated = true
                        return ConversionArtifact(
                            outputFile = outputFile,
                            mimeType = mimeType,
                            validation = evidence,
                            engineUsed = decision.engine,
                        )
                    } finally {
                        if (!outputValidated) outputFile.delete()
                    }
                }

                EngineType.UNSUPPORTED -> throw UnsupportedOperationException(decision.reason)
            }
        } finally {
            if (stagedInput != null && stagedInput.exists()) {
                stagedInput.delete()
            }
        }
    }
}
