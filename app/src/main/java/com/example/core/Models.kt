package com.example.core

import android.net.Uri
import kotlinx.serialization.Serializable

enum class FileCategory(val id: String, val displayLabel: String) {
    IMAGE("image", "Images"),
    AUDIO("audio", "Audio"),
    VIDEO("video", "Video"),
    DATA("data", "Data"),
    DOCUMENT("document", "Docs");

    companion object {
        fun fromId(id: String): FileCategory? = entries.find { it.id == id.lowercase() }
    }
}

enum class EngineType(val label: String) {
    ANDROID_IMAGE("Android Image Engine"),
    SVG_RENDERER("AndroidSVG Offline Renderer"),
    MEDIA3_MEDIACODEC("Android Media3 / MediaCodec"),
    PURE_KOTLIN("Pure Kotlin Engine"),
    UNSUPPORTED("Unsupported")
}

enum class CapabilityStatus(val label: String) {
    STABLE("Stable"),
    BETA("Beta"),
    EXPERIMENTAL("Experimental"),
    UNSUPPORTED("Unsupported"),
    DEVICE_UNAVAILABLE("Unavailable")
}

enum class TaskState(val isTerminal: Boolean, val isActive: Boolean) {
    PROBING(isTerminal = false, isActive = false),
    QUEUED(isTerminal = false, isActive = false),
    PREPARING(isTerminal = false, isActive = true),
    RUNNING(isTerminal = false, isActive = true),
    COMPLETED(isTerminal = true, isActive = false),
    FAILED(isTerminal = true, isActive = false),
    CANCELLED(isTerminal = true, isActive = false),
    UNSUPPORTED(isTerminal = true, isActive = false)
}

data class CapabilityDecision(
    val engine: EngineType,
    val status: CapabilityStatus,
    val reason: String,
    val lowRamWarning: String? = null,
    val runtimeProbeDetail: String? = null,
) {
    val isRunnable: Boolean
        get() = status != CapabilityStatus.UNSUPPORTED && status != CapabilityStatus.DEVICE_UNAVAILABLE
}

data class DeviceCapabilities(
    val apiLevel: Int,
    val totalRamBytes: Long,
    val isLowRamDevice: Boolean,
    val freeCacheBytes: Long,
    val decoderMimes: Set<String>,
    val encoderMimes: Set<String>,
    val supportedAbis: List<String> = emptyList(),
) {
    val isConstrainedRamDevice: Boolean
        get() = isLowRamDevice || (totalRamBytes in 1L..3_750_000_000L)
}

enum class SocialMediaPreset(
    val id: String,
    val label: String,
    val width: Int?,
    val height: Int?
) {
    CUSTOM("custom", "Custom Aspect / Original Dimensions", null, null),
    INSTAGRAM_SQUARE("instagram-square", "Instagram Square (1080 × 1080)", 1080, 1080),
    INSTAGRAM_STORY("instagram-story", "Instagram Story / Reel (1080 × 1920)", 1080, 1920),
    YOUTUBE_THUMB("youtube-thumb", "YouTube Thumbnail (1280 × 720)", 1280, 720),
    TWITTER_HEADER("twitter-header", "Twitter / X Header (1500 × 500)", 1500, 500),
    LINKEDIN_BANNER("linkedin-banner", "LinkedIn Banner (1584 × 396)", 1584, 396),
    FACEBOOK_COVER("facebook-cover", "Facebook Cover (820 × 312)", 820, 312),
    FAVICON("favicon", "Favicon App Icon (32 × 32)", 32, 32);
}

data class ImageConversionOptions(
    val quality: Int = 85, // 10..100
    val maintainAspectRatio: Boolean = true,
    val maxWidth: Int? = null,
    val maxHeight: Int? = null,
    val bgColorHex: String = "transparent",
    val grayscale: Boolean = false,
    val rotation: Int = 0, // 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val socialPreset: SocialMediaPreset = SocialMediaPreset.CUSTOM,
    val cropX: Int? = null,
    val cropY: Int? = null,
    val cropWidth: Int? = null,
    val cropHeight: Int? = null,
    val brightness: Int = 0, // -100..100
    val contrast: Int = 0, // -100..100
    val saturation: Int = 0, // -100..100
    val maxFileSizeKb: Int? = null, // Optional target budget for JPG/WEBP
)

data class AudioConversionOptions(
    val bitrate: String = "192k", // 128k, 192k, 256k, 320k
    val sampleRate: Int = 44100, // 22050, 44100, 48000
    val channels: Int = 2, // 1 or 2
    val volume: Int = 100, // 50..200
    val trimStartSec: Double? = null,
    val trimEndSec: Double? = null,
)

data class VideoConversionOptions(
    val resolution: String = "original", // original, 1080p, 720p, 480p, 360p
    val fps: Int = 30, // 15, 24, 30, 60
    val muteAudio: Boolean = false,
)

data class DataConversionOptions(
    val delimiter: String = ",", // ",", ";", "\t"
    val prettyPrint: Boolean = true,
    val indentSpaces: Int = 2, // 2 or 4
)

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

enum class OutputNameTemplate(val label: String, val exampleSuffix: String) {
    SUFFIX_CONVERTED("Original + _converted", "photo_converted.webp"),
    SUFFIX_FORMAT("Original + target format", "photo_to_webp.webp"),
    WITH_DATE("Original + date stamp", "photo_20261224.webp"),
    ORIGINAL("Keep original name", "photo.webp");

    fun formatBaseName(baseName: String, targetExt: String, dateStamp: String): String {
        val cleanBase = baseName.ifBlank { "converted" }
        val cleanExt = targetExt.lowercase()
        return when (this) {
            SUFFIX_CONVERTED -> "${cleanBase}_converted"
            SUFFIX_FORMAT -> "${cleanBase}_to_$cleanExt"
            WITH_DATE -> "${cleanBase}_$dateStamp"
            ORIGINAL -> cleanBase
        }
    }
}

data class ConversionOptions(
    val customOutputName: String? = null,
    val image: ImageConversionOptions = ImageConversionOptions(),
    val audio: AudioConversionOptions = AudioConversionOptions(),
    val video: VideoConversionOptions = VideoConversionOptions(),
    val data: DataConversionOptions = DataConversionOptions(),
)

data class Dimensions(val width: Int, val height: Int)

data class ValidationEvidence(
    val verified: Boolean,
    val formatSignature: String,
    val detail: String,
    val level: OutputValidationLevel = if (verified) {
        OutputValidationLevel.VERIFIED_STRUCTURE
    } else {
        OutputValidationLevel.CREATED_UNVERIFIED
    },
) {
    val isAcceptableForCompletion: Boolean
        get() = verified && level.isAcceptableForCompletion
}

data class ConversionItem(
    val id: String,
    val sourceUri: Uri,
    val name: String,
    val originalSize: Long,
    val originalExtension: String,
    val category: FileCategory,
    val targetFormat: String,
    val availableTargets: List<String>,
    val capabilityDecision: CapabilityDecision,
    val state: TaskState = TaskState.QUEUED,
    val progress: Int = 0,
    val statusMessage: String = "Queued",
    val elapsedMs: Long? = null,
    val options: ConversionOptions = ConversionOptions(),
    val convertedFilePath: String? = null,
    val savedOutputUri: String? = null,
    val convertedSize: Long? = null,
    val convertedName: String? = null,
    val convertedMime: String? = null,
    val errorMessage: String? = null,
    val validationEvidence: ValidationEvidence? = null,
    val dimensions: Dimensions? = null,
    val durationMs: Long? = null,
    val lineCount: Int? = null,
    val sourceHasAudio: Boolean? = null,
    val probeState: FileProbeState = FileProbeState.READY,
    val eligibleRoutes: List<EligibleConversionRoute> = emptyList(),
    val rejectedRoutes: List<RejectedConversionRoute> = emptyList(),
    val extensionMismatchWarning: String? = null,
    val routeLimitations: List<String> = emptyList(),
    val selectedRouteId: String? = null,
    val probeDiagnostics: List<String> = emptyList(),
)

@Serializable
data class ConversionHistoryItem(
    val id: String,
    val originalName: String,
    val convertedName: String,
    val categoryId: String,
    val sourceFormat: String,
    val targetFormat: String,
    val originalSize: Long,
    val convertedSize: Long,
    val timestamp: String,
    val createdAtMs: Long = 0L,
    val sessionFilePath: String? = null,
    val savedOutputUri: String? = null,
    val convertedMime: String? = null,
    val engineUsed: String = "",
    val capabilityStatus: String = "",
    val isOutputAccessible: Boolean = false,
)

data class InterruptedJournalNotice(
    val count: Int,
    val fileNames: List<String>,
)

sealed class ZipExportState {
    data object Idle : ZipExportState()
    data class Exporting(
        val completedEntries: Int,
        val totalEntries: Int,
        val currentFileName: String,
        val percent: Int,
    ) : ZipExportState()
    data class Completed(
        val zipFilePath: String,
        val totalBytes: Long,
        val entryCount: Int,
    ) : ZipExportState()
    data class Failed(val reason: String) : ZipExportState()
    data object Cancelled : ZipExportState()
}
