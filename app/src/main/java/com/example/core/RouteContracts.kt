package com.example.core

/**
 * Lifecycle state for source inspection and capability preflight.
 *
 * Only [READY] and [PARTIALLY_SUPPORTED] permit target selection in [ProbeResult].
 */
enum class FileProbeState {
    PENDING,
    PROBING,
    RECOGNIZED,
    READY,
    PARTIALLY_SUPPORTED,
    UNKNOWN_FORMAT,
    UNSUPPORTED_FORMAT,
    DAMAGED_OR_UNREADABLE,
    PROTECTED_OR_ENCRYPTED,
    ACCESS_DENIED,
    RESOURCE_LIMITED,
    FAILED;

    val allowsTargetSelection: Boolean
        get() = this == READY || this == PARTIALLY_SUPPORTED

    val isTerminal: Boolean
        get() = this != PENDING && this != PROBING && this != RECOGNIZED
}

/**
 * Evidence layers used to identify and inspect a source file.
 * Hints and magic bytes alone do not prove a file is intact or convertible.
 */
enum class EvidenceLevel {
    EXTENSION_HINT,
    PROVIDER_MIME_HINT,
    MAGIC_SIGNATURE,
    TEXT_CONTENT_VERIFIED,
    STRUCTURE_PARSED,
    TRACKS_INSPECTED,
    SOURCE_DECODE_SAMPLE_PASSED,
}

enum class DetectionConfidence {
    NONE,
    LOW_HINT_ONLY,
    MEDIUM_SIGNATURE,
    HIGH_PARSED,
    CONFIRMED_DECODABLE,
}

enum class TrackKind {
    VIDEO,
    AUDIO,
    SUBTITLE,
    DATA,
    UNKNOWN,
}

data class DetectedTrack(
    val trackIndex: Int,
    val mime: String,
    val kind: TrackKind,
    val durationUs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val frameRate: Float? = null,
    val sampleRate: Int? = null,
    val channelCount: Int? = null,
    val profile: Int? = null,
    val level: Int? = null,
)

data class DetectedImageInfo(
    val width: Int,
    val height: Int,
    val hasAlpha: Boolean? = null,
    val isAnimated: Boolean? = null,
    val frameCount: Int? = null,
    val decodeSamplePassed: Boolean = false,
)

data class DetectedTextInfo(
    val charset: String,
    val isValidUtf8: Boolean,
    val charCount: Int? = null,
    val lineCount: Int? = null,
    val structureVerified: Boolean = false,
)

data class DetectedSource(
    val category: FileCategory?,
    val containerFormat: String?,
    val canonicalMime: String?,
    val extensionHint: String? = null,
    val providerMimeHint: String? = null,
    val extensionMismatch: Boolean = false,
    val mimeMismatch: Boolean = false,
    val detectedFrom: Set<EvidenceLevel> = emptySet(),
    val confidence: DetectionConfidence = DetectionConfidence.NONE,
    val tracks: List<DetectedTrack> = emptyList(),
    val imageInfo: DetectedImageInfo? = null,
    val textInfo: DetectedTextInfo? = null,
    val fileSizeBytes: Long = 0L,
) {
    /**
     * Returns whether an audio track was confirmed by track inspection.
     * Returns `null` when tracks have not yet been inspected (never assumes yes/no).
     */
    val sourceHasAudio: Boolean?
        get() = if (EvidenceLevel.TRACKS_INSPECTED !in detectedFrom) {
            null
        } else {
            tracks.any { it.kind == TrackKind.AUDIO }
        }

    /**
     * Returns whether a video track was confirmed by track inspection.
     * Returns `null` when tracks have not yet been inspected.
     */
    val sourceHasVideo: Boolean?
        get() = if (EvidenceLevel.TRACKS_INSPECTED !in detectedFrom) {
            null
        } else {
            tracks.any { it.kind == TrackKind.VIDEO }
        }
}

/**
 * Post-conversion integrity level for generated outputs.
 */
enum class OutputValidationLevel {
    NONE,
    CREATED_UNVERIFIED,
    VERIFIED_STRUCTURE,
    VERIFIED_DECODE_SAMPLE,
    FAILED_VALIDATION;

    val isAcceptableForCompletion: Boolean
        get() = this == VERIFIED_STRUCTURE || this == VERIFIED_DECODE_SAMPLE
}

/**
 * Three-state capability check. [UNKNOWN] must never be treated as [SUPPORTED].
 */
enum class CapabilityCheckResult {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN;

    val isConfirmedSupported: Boolean
        get() = this == SUPPORTED
}

enum class OutputMuxerKind {
    NONE,
    IMAGE_CODEC,
    PURE_KOTLIN_WRITER,
    MEDIA3_MP4_DEFAULT,
    MEDIA_MUXER_MPEG4,
    RAW_ADTS_STREAM,
    RIFF_WAV_WRITER,
    GIF89A_WRITER,
    SVG_WRAPPER_WRITER,
}

/**
 * Concrete implemented executor path in FormatShift's engines.
 */
enum class ExecutorId {
    ANDROID_IMAGE_BITMAP,
    ANDROID_IMAGE_SVG_WRAPPER,
    ANDROID_SVG_RASTERIZER,
    MEDIA3_AUDIO_PIPELINE,
    MEDIA3_VIDEO_TRANSFORMER,
    MEDIA3_VIDEO_TO_GIF,
    MEDIA3_VIDEO_AUDIO_EXTRACT,
    PURE_KOTLIN_DATA_CONVERTER,
    PURE_KOTLIN_DOC_CONVERTER,
    NOT_IMPLEMENTED,
}

/**
 * Concrete implemented post-output validator path in `OutputValidator`.
 */
enum class ValidatorId {
    IMAGE_HEADER_AND_BOUNDS,
    IMAGE_ICO_HEADER,
    IMAGE_SVG_MARKUP,
    AUDIO_HEADER_AND_TRACKS,
    VIDEO_HEADER_AND_TRACKS,
    GIF_HEADER_AND_BOUNDS,
    JSON_PARSE,
    XML_DOM_SAFE,
    HTML_ROOT,
    TEXT_NON_EMPTY_BOUNDED,
    NOT_IMPLEMENTED,
}

enum class RouteRejectionReason {
    NOT_IMPLEMENTED,
    MISSING_EXECUTOR,
    MISSING_VALIDATOR,
    PROBE_INCOMPLETE,
    UNKNOWN_SOURCE_FORMAT,
    DAMAGED_SOURCE,
    PROTECTED_SOURCE,
    ACCESS_DENIED,
    EXCLUDED_COMBINATION,
    UNSUPPORTED_SOURCE_FORMAT,
    UNSUPPORTED_API_LEVEL,
    MISSING_VIDEO_TRACK,
    MISSING_AUDIO_TRACK,
    MISSING_INPUT_DECODER,
    MISSING_OUTPUT_ENCODER,
    MISSING_OUTPUT_MUXER,
    RESOURCE_LIMIT_EXCEEDED,
    INSUFFICIENT_STORAGE,
    UNSUPPORTED_OPTIONS,
    UNKNOWN_CAPABILITY,
}

/**
 * Input reader/demux/decoder requirements for a route (kept separate from output capabilities).
 */
data class InputCapabilityRequirement(
    val readerEngine: EngineType,
    val requiresVideoTrack: Boolean = false,
    val requiresAudioTrack: Boolean = false,
    val requiresImageDecode: Boolean = false,
    val requiresTextStructure: Boolean = false,
    val acceptedSourceMimes: Set<String> = emptySet(),
    val minApiLevel: Int = 26,
)

/**
 * Output encoder/muxer/writer requirements for a route (kept separate from input capabilities).
 */
data class OutputCapabilityRequirement(
    val encoderEngine: EngineType,
    val targetFormat: String,
    val targetMime: String,
    val requiredEncoderMimes: Set<String> = emptySet(),
    val requiredMuxer: OutputMuxerKind = OutputMuxerKind.NONE,
    val minApiLevel: Int = 26,
)

data class RouteResourceLimits(
    val minCacheHeadroomBytes: Long = CapabilityPlanner.MIN_CACHE_HEADROOM_BYTES,
    val maxFileSizeBytes: Long? = null,
    val maxInputChars: Int? = null,
    val maxInputPixels: Long? = null,
    val maxDurationMs: Long? = null,
    val constrainedRamMaxPixels: Long? = null,
)

/**
 * Explicit declaration of a conversion route tying input requirements, output requirements,
 * a real executor, and a real output validator together.
 */
data class ConversionRouteDefinition(
    val routeId: String,
    val category: FileCategory,
    val acceptedSourceFormats: Set<String>,
    val targetFormat: String,
    val input: InputCapabilityRequirement,
    val output: OutputCapabilityRequirement,
    val executorId: ExecutorId,
    val validatorId: ValidatorId,
    val supportedOptionKeys: Set<String> = emptySet(),
    val resourceLimits: RouteResourceLimits = RouteResourceLimits(),
    val stability: CapabilityStatus,
    val limitations: List<String> = emptyList(),
) {
    val isFullyImplemented: Boolean
        get() = executorId != ExecutorId.NOT_IMPLEMENTED &&
            validatorId != ValidatorId.NOT_IMPLEMENTED &&
            input.readerEngine != EngineType.UNSUPPORTED &&
            output.encoderEngine != EngineType.UNSUPPORTED &&
            output.requiredMuxer != OutputMuxerKind.NONE &&
            stability != CapabilityStatus.UNSUPPORTED &&
            stability != CapabilityStatus.DEVICE_UNAVAILABLE
}

/**
 * A route proven eligible for a specific inspected source on the current device.
 * Construction fails closed if the route lacks an executor, validator, or muxer.
 */
data class EligibleConversionRoute(
    val route: ConversionRouteDefinition,
    val verifiedBy: Set<EvidenceLevel>,
    val warnings: List<String> = emptyList(),
) {
    init {
        require(route.executorId != ExecutorId.NOT_IMPLEMENTED) {
            "Route '${route.routeId}' cannot be eligible without an implemented executor."
        }
        require(route.validatorId != ValidatorId.NOT_IMPLEMENTED) {
            "Route '${route.routeId}' cannot be eligible without an implemented validator."
        }
        require(route.output.requiredMuxer != OutputMuxerKind.NONE) {
            "Route '${route.routeId}' cannot be eligible without a declared output muxer/writer."
        }
        require(route.isFullyImplemented) {
            "Route '${route.routeId}' is not marked fully implemented."
        }
    }
}

data class RejectedConversionRoute(
    val routeId: String,
    val targetFormat: String,
    val reasons: List<RouteRejectionReason>,
    val detail: String,
)

/**
 * Result of source probing and route evaluation.
 * Enforces that non-ready states (PENDING, PROBING, RECOGNIZED, UNKNOWN, DAMAGED, etc.)
 * cannot carry selectable [eligibleRoutes].
 */
data class ProbeResult(
    val state: FileProbeState,
    val source: DetectedSource?,
    val eligibleRoutes: List<EligibleConversionRoute>,
    val rejectedRoutes: List<RejectedConversionRoute>,
    val userMessage: String,
    val diagnostics: List<String> = emptyList(),
) {
    init {
        if (!state.allowsTargetSelection) {
            require(eligibleRoutes.isEmpty()) {
                "ProbeResult in state $state must not expose selectable eligibleRoutes."
            }
        }
    }
}
