package com.example.mediaengine

import android.content.Context
import android.net.Uri
import com.example.core.CapabilityPlanner
import com.example.core.ConversionOptions
import com.example.core.Dimensions
import com.example.core.EngineType
import com.example.core.FileCategory
import com.example.core.ValidationEvidence
import com.example.documentengine.DataDocumentConverter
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
        sourceHasAudio: Boolean? = null,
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
            sourceHasAudio = sourceHasAudio,
        )

        if (!decision.isRunnable) {
            throw UnsupportedOperationException(decision.reason)
        }

        val targetExt = targetFormat.lowercase()

        when (decision.engine) {
            EngineType.PURE_KOTLIN -> {
                onStage(10, "Reading UTF-8 text stream...")
                val sourceText = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(sourceUri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                        readTextBounded(reader, DataDocumentConverter.MAX_TEXT_CHARS)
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
                                pct < 75 -> "Applying image transforms..."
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

            EngineType.UNSUPPORTED -> throw UnsupportedOperationException(decision.reason)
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
