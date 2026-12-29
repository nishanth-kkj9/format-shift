package com.example.core

/**
 * Explicit registry of FormatShift conversion routes and explicit exclusions.
 *
 * Each route binds separate input reader/decoder requirements, output encoder/muxer
 * requirements, an implemented [ExecutorId], and an implemented [ValidatorId].
 * This registry is a Phase 1 contract foundation and does NOT replace
 * [CapabilityPlanner] runtime filtering until later phases.
 */
object RouteRegistry {

    private val RASTER_STANDARD_SOURCES = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "ico")
    private val RASTER_HEIF_SOURCES = setOf("heic", "heif")
    private val AUDIO_SOURCES = setOf("mp3", "wav", "ogg", "aac", "m4a", "flac", "3gp", "amr")
    private val VIDEO_SOURCES = setOf("mp4", "mov", "webm", "mkv", "3gp")
    private val DATA_SOURCES = setOf("json", "csv", "tsv")
    private val DOC_SOURCES = setOf("txt", "md", "html", "htm")

    private val IMAGE_EDIT_OPTIONS = setOf(
        "resize", "crop", "rotate", "flip", "grayscale",
        "brightness", "contrast", "saturation", "bgColor", "socialPreset",
    )
    private val IMAGE_LOSSY_OPTIONS = IMAGE_EDIT_OPTIONS + setOf("quality", "maxFileSizeKb")
    private val AUDIO_OPTIONS = setOf("bitrate", "sampleRate", "channels", "volume", "trim")
    private val VIDEO_OPTIONS = setOf("resolution", "fps", "muteAudio")
    private val DATA_OPTIONS = setOf("delimiter", "prettyPrint", "indentSpaces")

    private const val MAX_SVG_BYTES = 4L * 1024L * 1024L
    private const val MAX_TEXT_CHARS = 10_000_000
    private const val MAX_VIDEO_GIF_DURATION_MS = 8_000L

    private fun imageRasterRoute(
        id: String,
        sources: Set<String>,
        target: String,
        mime: String,
        validator: ValidatorId,
        minInputApi: Int = 26,
        executor: ExecutorId = ExecutorId.ANDROID_IMAGE_BITMAP,
        muxer: OutputMuxerKind = OutputMuxerKind.IMAGE_CODEC,
        options: Set<String> = IMAGE_EDIT_OPTIONS,
        stability: CapabilityStatus = CapabilityStatus.STABLE,
        limitations: List<String> = emptyList(),
    ) = ConversionRouteDefinition(
        routeId = id,
        category = FileCategory.IMAGE,
        acceptedSourceFormats = sources,
        targetFormat = target,
        input = InputCapabilityRequirement(
            readerEngine = EngineType.ANDROID_IMAGE,
            requiresImageDecode = true,
            minApiLevel = minInputApi,
        ),
        output = OutputCapabilityRequirement(
            encoderEngine = EngineType.ANDROID_IMAGE,
            targetFormat = target,
            targetMime = mime,
            requiredMuxer = muxer,
        ),
        executorId = executor,
        validatorId = validator,
        supportedOptionKeys = options,
        resourceLimits = RouteResourceLimits(
            constrainedRamMaxPixels = CapabilityPlanner.LOW_RAM_IMAGE_PIXEL_THRESHOLD,
        ),
        stability = stability,
        limitations = limitations,
    )

    private fun svgToRasterRoute(
        target: String,
        mime: String,
        validator: ValidatorId,
        options: Set<String> = IMAGE_EDIT_OPTIONS,
        limitations: List<String> = emptyList(),
    ) = ConversionRouteDefinition(
        routeId = "image:svg->$target",
        category = FileCategory.IMAGE,
        acceptedSourceFormats = setOf("svg"),
        targetFormat = target,
        input = InputCapabilityRequirement(
            readerEngine = EngineType.SVG_RENDERER,
            requiresImageDecode = true,
            acceptedSourceMimes = setOf("image/svg+xml"),
        ),
        output = OutputCapabilityRequirement(
            encoderEngine = EngineType.ANDROID_IMAGE,
            targetFormat = target,
            targetMime = mime,
            requiredMuxer = OutputMuxerKind.IMAGE_CODEC,
        ),
        executorId = ExecutorId.ANDROID_SVG_RASTERIZER,
        validatorId = validator,
        supportedOptionKeys = options,
        resourceLimits = RouteResourceLimits(
            maxFileSizeBytes = MAX_SVG_BYTES,
            constrainedRamMaxPixels = CapabilityPlanner.LOW_RAM_IMAGE_PIXEL_THRESHOLD,
        ),
        stability = CapabilityStatus.STABLE,
        limitations = listOf("Vector graphics are rasterized offline; external URLs and scripts are blocked.") + limitations,
    )

    private val IMAGE_ROUTES: List<ConversionRouteDefinition> = listOf(
        imageRasterRoute("image:raster->jpg", RASTER_STANDARD_SOURCES, "jpg", "image/jpeg", ValidatorId.IMAGE_HEADER_AND_BOUNDS, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Lossy compression; transparency flattened; EXIF stripped.")),
        imageRasterRoute("image:raster->jpeg", RASTER_STANDARD_SOURCES, "jpeg", "image/jpeg", ValidatorId.IMAGE_HEADER_AND_BOUNDS, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Lossy compression; transparency flattened; EXIF stripped.")),
        imageRasterRoute("image:raster->png", RASTER_STANDARD_SOURCES, "png", "image/png", ValidatorId.IMAGE_HEADER_AND_BOUNDS, limitations = listOf("EXIF stripped; animated sources flatten to first frame.")),
        imageRasterRoute("image:raster->webp", RASTER_STANDARD_SOURCES, "webp", "image/webp", ValidatorId.IMAGE_HEADER_AND_BOUNDS, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Lossy compression; EXIF stripped.")),
        imageRasterRoute("image:raster->bmp", RASTER_STANDARD_SOURCES, "bmp", "image/bmp", ValidatorId.IMAGE_HEADER_AND_BOUNDS, limitations = listOf("Uncompressed bitmap output; EXIF stripped.")),
        imageRasterRoute("image:raster->ico", RASTER_STANDARD_SOURCES, "ico", "image/x-icon", ValidatorId.IMAGE_ICO_HEADER, limitations = listOf("Icon container output; EXIF stripped.")),
        imageRasterRoute("image:raster->gif", RASTER_STANDARD_SOURCES, "gif", "image/gif", ValidatorId.IMAGE_HEADER_AND_BOUNDS, limitations = listOf("Single-frame GIF output; palette quantized to 256 colors.")),
        imageRasterRoute("image:raster->svg", RASTER_STANDARD_SOURCES, "svg", "image/svg+xml", ValidatorId.IMAGE_SVG_MARKUP, executor = ExecutorId.ANDROID_IMAGE_SVG_WRAPPER, muxer = OutputMuxerKind.SVG_WRAPPER_WRITER, stability = CapabilityStatus.BETA, limitations = listOf("Raster-in-SVG wrapper (embeds PNG inside <svg>; not vector tracing).")),

        imageRasterRoute("image:heif->jpg", RASTER_HEIF_SOURCES, "jpg", "image/jpeg", ValidatorId.IMAGE_HEADER_AND_BOUNDS, minInputApi = 28, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Requires Android 9+ (API 28) for HEIC/HEIF decode; lossy output; EXIF stripped.")),
        imageRasterRoute("image:heif->jpeg", RASTER_HEIF_SOURCES, "jpeg", "image/jpeg", ValidatorId.IMAGE_HEADER_AND_BOUNDS, minInputApi = 28, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Requires Android 9+ (API 28) for HEIC/HEIF decode; lossy output; EXIF stripped.")),
        imageRasterRoute("image:heif->png", RASTER_HEIF_SOURCES, "png", "image/png", ValidatorId.IMAGE_HEADER_AND_BOUNDS, minInputApi = 28, limitations = listOf("Requires Android 9+ (API 28) for HEIC/HEIF decode; EXIF stripped.")),
        imageRasterRoute("image:heif->webp", RASTER_HEIF_SOURCES, "webp", "image/webp", ValidatorId.IMAGE_HEADER_AND_BOUNDS, minInputApi = 28, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Requires Android 9+ (API 28) for HEIC/HEIF decode; lossy output; EXIF stripped.")),
        imageRasterRoute("image:heif->bmp", RASTER_HEIF_SOURCES, "bmp", "image/bmp", ValidatorId.IMAGE_HEADER_AND_BOUNDS, minInputApi = 28, limitations = listOf("Requires Android 9+ (API 28) for HEIC/HEIF decode.")),
        imageRasterRoute("image:heif->ico", RASTER_HEIF_SOURCES, "ico", "image/x-icon", ValidatorId.IMAGE_ICO_HEADER, minInputApi = 28, limitations = listOf("Requires Android 9+ (API 28) for HEIC/HEIF decode.")),
        imageRasterRoute("image:heif->gif", RASTER_HEIF_SOURCES, "gif", "image/gif", ValidatorId.IMAGE_HEADER_AND_BOUNDS, minInputApi = 28, limitations = listOf("Requires Android 9+ (API 28) for HEIC/HEIF decode; single-frame GIF.")),
        imageRasterRoute("image:heif->svg", RASTER_HEIF_SOURCES, "svg", "image/svg+xml", ValidatorId.IMAGE_SVG_MARKUP, minInputApi = 28, executor = ExecutorId.ANDROID_IMAGE_SVG_WRAPPER, muxer = OutputMuxerKind.SVG_WRAPPER_WRITER, stability = CapabilityStatus.BETA, limitations = listOf("Requires Android 9+ (API 28); raster-in-SVG wrapper (not vector tracing).")),

        svgToRasterRoute("jpg", "image/jpeg", ValidatorId.IMAGE_HEADER_AND_BOUNDS, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Lossy compression; transparency flattened.")),
        svgToRasterRoute("jpeg", "image/jpeg", ValidatorId.IMAGE_HEADER_AND_BOUNDS, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Lossy compression; transparency flattened.")),
        svgToRasterRoute("png", "image/png", ValidatorId.IMAGE_HEADER_AND_BOUNDS),
        svgToRasterRoute("webp", "image/webp", ValidatorId.IMAGE_HEADER_AND_BOUNDS, options = IMAGE_LOSSY_OPTIONS, limitations = listOf("Lossy compression.")),
        svgToRasterRoute("bmp", "image/bmp", ValidatorId.IMAGE_HEADER_AND_BOUNDS),
        svgToRasterRoute("ico", "image/x-icon", ValidatorId.IMAGE_ICO_HEADER),
        svgToRasterRoute("gif", "image/gif", ValidatorId.IMAGE_HEADER_AND_BOUNDS, limitations = listOf("Single-frame GIF output; palette quantized to 256 colors.")),
    )

    private val AUDIO_ROUTES: List<ConversionRouteDefinition> = listOf(
        ConversionRouteDefinition(
            routeId = "audio:any->wav",
            category = FileCategory.AUDIO,
            acceptedSourceFormats = AUDIO_SOURCES,
            targetFormat = "wav",
            input = InputCapabilityRequirement(
                readerEngine = EngineType.MEDIA3_MEDIACODEC,
                requiresAudioTrack = true,
                acceptedSourceMimes = setOf("audio/mpeg", "audio/raw", "audio/vorbis", "audio/opus", "audio/mp4a-latm", "audio/flac", "audio/3gpp", "audio/amr-wb"),
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.MEDIA3_MEDIACODEC,
                targetFormat = "wav",
                targetMime = "audio/wav",
                requiredMuxer = OutputMuxerKind.RIFF_WAV_WRITER,
            ),
            executorId = ExecutorId.MEDIA3_AUDIO_PIPELINE,
            validatorId = ValidatorId.AUDIO_HEADER_AND_TRACKS,
            supportedOptionKeys = setOf("sampleRate", "channels", "volume", "trim"),
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Uncompressed PCM output can be significantly larger than compressed input."),
        ),
        ConversionRouteDefinition(
            routeId = "audio:any->m4a",
            category = FileCategory.AUDIO,
            acceptedSourceFormats = AUDIO_SOURCES,
            targetFormat = "m4a",
            input = InputCapabilityRequirement(
                readerEngine = EngineType.MEDIA3_MEDIACODEC,
                requiresAudioTrack = true,
                acceptedSourceMimes = setOf("audio/mpeg", "audio/raw", "audio/vorbis", "audio/opus", "audio/mp4a-latm", "audio/flac", "audio/3gpp", "audio/amr-wb"),
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.MEDIA3_MEDIACODEC,
                targetFormat = "m4a",
                targetMime = "audio/mp4",
                requiredEncoderMimes = setOf("audio/mp4a-latm"),
                requiredMuxer = OutputMuxerKind.MEDIA_MUXER_MPEG4,
            ),
            executorId = ExecutorId.MEDIA3_AUDIO_PIPELINE,
            validatorId = ValidatorId.AUDIO_HEADER_AND_TRACKS,
            supportedOptionKeys = AUDIO_OPTIONS,
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Lossy AAC-LC encoding; requires device AAC encoder."),
        ),
        ConversionRouteDefinition(
            routeId = "audio:any->aac",
            category = FileCategory.AUDIO,
            acceptedSourceFormats = AUDIO_SOURCES,
            targetFormat = "aac",
            input = InputCapabilityRequirement(
                readerEngine = EngineType.MEDIA3_MEDIACODEC,
                requiresAudioTrack = true,
                acceptedSourceMimes = setOf("audio/mpeg", "audio/raw", "audio/vorbis", "audio/opus", "audio/mp4a-latm", "audio/flac", "audio/3gpp", "audio/amr-wb"),
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.MEDIA3_MEDIACODEC,
                targetFormat = "aac",
                targetMime = "audio/aac",
                requiredEncoderMimes = setOf("audio/mp4a-latm"),
                requiredMuxer = OutputMuxerKind.RAW_ADTS_STREAM,
            ),
            executorId = ExecutorId.MEDIA3_AUDIO_PIPELINE,
            validatorId = ValidatorId.AUDIO_HEADER_AND_TRACKS,
            supportedOptionKeys = AUDIO_OPTIONS,
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Lossy ADTS AAC-LC output; metadata tags are not preserved."),
        ),
    )

    private val VIDEO_ROUTES: List<ConversionRouteDefinition> = listOf(
        ConversionRouteDefinition(
            routeId = "video:any->mp4",
            category = FileCategory.VIDEO,
            acceptedSourceFormats = VIDEO_SOURCES,
            targetFormat = "mp4",
            input = InputCapabilityRequirement(
                readerEngine = EngineType.MEDIA3_MEDIACODEC,
                requiresVideoTrack = true,
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.MEDIA3_MEDIACODEC,
                targetFormat = "mp4",
                targetMime = "video/mp4",
                requiredEncoderMimes = setOf("video/avc", "audio/mp4a-latm"),
                requiredMuxer = OutputMuxerKind.MEDIA3_MP4_DEFAULT,
            ),
            executorId = ExecutorId.MEDIA3_VIDEO_TRANSFORMER,
            validatorId = ValidatorId.VIDEO_HEADER_AND_TRACKS,
            supportedOptionKeys = VIDEO_OPTIONS,
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Lossy H.264/AAC transcode; source subtitle/data tracks are not preserved."),
        ),
        ConversionRouteDefinition(
            routeId = "video:any->gif",
            category = FileCategory.VIDEO,
            acceptedSourceFormats = VIDEO_SOURCES,
            targetFormat = "gif",
            input = InputCapabilityRequirement(
                readerEngine = EngineType.MEDIA3_MEDIACODEC,
                requiresVideoTrack = true,
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.MEDIA3_MEDIACODEC,
                targetFormat = "gif",
                targetMime = "image/gif",
                requiredMuxer = OutputMuxerKind.GIF89A_WRITER,
            ),
            executorId = ExecutorId.MEDIA3_VIDEO_TO_GIF,
            validatorId = ValidatorId.GIF_HEADER_AND_BOUNDS,
            supportedOptionKeys = setOf("resolution", "fps"),
            resourceLimits = RouteResourceLimits(maxDurationMs = MAX_VIDEO_GIF_DURATION_MS),
            stability = CapabilityStatus.BETA,
            limitations = listOf("Bounded animated GIF clip (max 8 seconds / 80 frames); audio is removed; 256-color palette."),
        ),
        ConversionRouteDefinition(
            routeId = "video:any->wav",
            category = FileCategory.VIDEO,
            acceptedSourceFormats = VIDEO_SOURCES,
            targetFormat = "wav",
            input = InputCapabilityRequirement(
                readerEngine = EngineType.MEDIA3_MEDIACODEC,
                requiresAudioTrack = true,
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.MEDIA3_MEDIACODEC,
                targetFormat = "wav",
                targetMime = "audio/wav",
                requiredMuxer = OutputMuxerKind.RIFF_WAV_WRITER,
            ),
            executorId = ExecutorId.MEDIA3_VIDEO_AUDIO_EXTRACT,
            validatorId = ValidatorId.AUDIO_HEADER_AND_TRACKS,
            supportedOptionKeys = setOf("sampleRate", "channels", "volume", "trim"),
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Audio extraction requires a confirmed audio track; video is discarded."),
        ),
        ConversionRouteDefinition(
            routeId = "video:any->m4a",
            category = FileCategory.VIDEO,
            acceptedSourceFormats = VIDEO_SOURCES,
            targetFormat = "m4a",
            input = InputCapabilityRequirement(
                readerEngine = EngineType.MEDIA3_MEDIACODEC,
                requiresAudioTrack = true,
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.MEDIA3_MEDIACODEC,
                targetFormat = "m4a",
                targetMime = "audio/mp4",
                requiredEncoderMimes = setOf("audio/mp4a-latm"),
                requiredMuxer = OutputMuxerKind.MEDIA_MUXER_MPEG4,
            ),
            executorId = ExecutorId.MEDIA3_VIDEO_AUDIO_EXTRACT,
            validatorId = ValidatorId.AUDIO_HEADER_AND_TRACKS,
            supportedOptionKeys = AUDIO_OPTIONS,
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Audio extraction requires a confirmed audio track; lossy AAC-LC output."),
        ),
        ConversionRouteDefinition(
            routeId = "video:any->aac",
            category = FileCategory.VIDEO,
            acceptedSourceFormats = VIDEO_SOURCES,
            targetFormat = "aac",
            input = InputCapabilityRequirement(
                readerEngine = EngineType.MEDIA3_MEDIACODEC,
                requiresAudioTrack = true,
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.MEDIA3_MEDIACODEC,
                targetFormat = "aac",
                targetMime = "audio/aac",
                requiredEncoderMimes = setOf("audio/mp4a-latm"),
                requiredMuxer = OutputMuxerKind.RAW_ADTS_STREAM,
            ),
            executorId = ExecutorId.MEDIA3_VIDEO_AUDIO_EXTRACT,
            validatorId = ValidatorId.AUDIO_HEADER_AND_TRACKS,
            supportedOptionKeys = AUDIO_OPTIONS,
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Audio extraction requires a confirmed audio track; raw ADTS AAC-LC output."),
        ),
    )

    private fun dataRoute(target: String, mime: String, validator: ValidatorId, limitations: List<String> = emptyList()) =
        ConversionRouteDefinition(
            routeId = "data:structured->$target",
            category = FileCategory.DATA,
            acceptedSourceFormats = DATA_SOURCES,
            targetFormat = target,
            input = InputCapabilityRequirement(
                readerEngine = EngineType.PURE_KOTLIN,
                requiresTextStructure = true,
            ),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.PURE_KOTLIN,
                targetFormat = target,
                targetMime = mime,
                requiredMuxer = OutputMuxerKind.PURE_KOTLIN_WRITER,
            ),
            executorId = ExecutorId.PURE_KOTLIN_DATA_CONVERTER,
            validatorId = validator,
            supportedOptionKeys = DATA_OPTIONS,
            resourceLimits = RouteResourceLimits(maxInputChars = MAX_TEXT_CHARS),
            stability = CapabilityStatus.STABLE,
            limitations = limitations,
        )

    private val DATA_ROUTES: List<ConversionRouteDefinition> = listOf(
        dataRoute("json", "application/json", ValidatorId.JSON_PARSE),
        dataRoute("csv", "text/csv", ValidatorId.TEXT_NON_EMPTY_BOUNDED),
        dataRoute("tsv", "text/tab-separated-values", ValidatorId.TEXT_NON_EMPTY_BOUNDED),
        dataRoute("xml", "application/xml", ValidatorId.XML_DOM_SAFE, limitations = listOf("Output-only XML generation; nested structures flattened conservatively.")),
        dataRoute("yaml", "text/yaml", ValidatorId.TEXT_NON_EMPTY_BOUNDED, limitations = listOf("Output-only YAML generation.")),
    )

    private val DOCUMENT_ROUTES: List<ConversionRouteDefinition> = listOf(
        ConversionRouteDefinition(
            routeId = "document:text->txt",
            category = FileCategory.DOCUMENT,
            acceptedSourceFormats = DOC_SOURCES,
            targetFormat = "txt",
            input = InputCapabilityRequirement(readerEngine = EngineType.PURE_KOTLIN, requiresTextStructure = true),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.PURE_KOTLIN,
                targetFormat = "txt",
                targetMime = "text/plain",
                requiredMuxer = OutputMuxerKind.PURE_KOTLIN_WRITER,
            ),
            executorId = ExecutorId.PURE_KOTLIN_DOC_CONVERTER,
            validatorId = ValidatorId.TEXT_NON_EMPTY_BOUNDED,
            resourceLimits = RouteResourceLimits(maxInputChars = MAX_TEXT_CHARS),
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Formatting and markup are stripped to plain UTF-8 text."),
        ),
        ConversionRouteDefinition(
            routeId = "document:text->md",
            category = FileCategory.DOCUMENT,
            acceptedSourceFormats = setOf("txt", "md"),
            targetFormat = "md",
            input = InputCapabilityRequirement(readerEngine = EngineType.PURE_KOTLIN, requiresTextStructure = true),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.PURE_KOTLIN,
                targetFormat = "md",
                targetMime = "text/markdown",
                requiredMuxer = OutputMuxerKind.PURE_KOTLIN_WRITER,
            ),
            executorId = ExecutorId.PURE_KOTLIN_DOC_CONVERTER,
            validatorId = ValidatorId.TEXT_NON_EMPTY_BOUNDED,
            resourceLimits = RouteResourceLimits(maxInputChars = MAX_TEXT_CHARS),
            stability = CapabilityStatus.STABLE,
            limitations = listOf("HTML -> Markdown is excluded."),
        ),
        ConversionRouteDefinition(
            routeId = "document:text->html",
            category = FileCategory.DOCUMENT,
            acceptedSourceFormats = DOC_SOURCES,
            targetFormat = "html",
            input = InputCapabilityRequirement(readerEngine = EngineType.PURE_KOTLIN, requiresTextStructure = true),
            output = OutputCapabilityRequirement(
                encoderEngine = EngineType.PURE_KOTLIN,
                targetFormat = "html",
                targetMime = "text/html",
                requiredMuxer = OutputMuxerKind.PURE_KOTLIN_WRITER,
            ),
            executorId = ExecutorId.PURE_KOTLIN_DOC_CONVERTER,
            validatorId = ValidatorId.HTML_ROOT,
            resourceLimits = RouteResourceLimits(maxInputChars = MAX_TEXT_CHARS),
            stability = CapabilityStatus.STABLE,
            limitations = listOf("Uses a lightweight offline Markdown/HTML subset converter."),
        ),
    )

    val EXCLUDED_ROUTES: List<ConversionRouteDefinition> = listOf(
        ConversionRouteDefinition(
            routeId = "excluded:image:svg->svg",
            category = FileCategory.IMAGE,
            acceptedSourceFormats = setOf("svg"),
            targetFormat = "svg",
            input = InputCapabilityRequirement(readerEngine = EngineType.SVG_RENDERER),
            output = OutputCapabilityRequirement(EngineType.UNSUPPORTED, "svg", "image/svg+xml"),
            executorId = ExecutorId.NOT_IMPLEMENTED,
            validatorId = ValidatorId.NOT_IMPLEMENTED,
            stability = CapabilityStatus.UNSUPPORTED,
            limitations = listOf("SVG -> SVG is omitted to avoid wrapping vector graphics inside raster SVG markup."),
        ),
        ConversionRouteDefinition(
            routeId = "excluded:document:html->md",
            category = FileCategory.DOCUMENT,
            acceptedSourceFormats = setOf("html", "htm"),
            targetFormat = "md",
            input = InputCapabilityRequirement(readerEngine = EngineType.PURE_KOTLIN),
            output = OutputCapabilityRequirement(EngineType.UNSUPPORTED, "md", "text/markdown"),
            executorId = ExecutorId.NOT_IMPLEMENTED,
            validatorId = ValidatorId.NOT_IMPLEMENTED,
            stability = CapabilityStatus.UNSUPPORTED,
            limitations = listOf("HTML -> Markdown is excluded because no arbitrary HTML-to-Markdown parser is enabled."),
        ),
        ConversionRouteDefinition(
            routeId = "excluded:document:pdf->any",
            category = FileCategory.DOCUMENT,
            acceptedSourceFormats = setOf("pdf"),
            targetFormat = "*",
            input = InputCapabilityRequirement(readerEngine = EngineType.UNSUPPORTED),
            output = OutputCapabilityRequirement(EngineType.UNSUPPORTED, "*", "application/octet-stream"),
            executorId = ExecutorId.NOT_IMPLEMENTED,
            validatorId = ValidatorId.NOT_IMPLEMENTED,
            stability = CapabilityStatus.UNSUPPORTED,
            limitations = listOf("PDF conversion is not supported on-device."),
        ),
        ConversionRouteDefinition(
            routeId = "excluded:image:avif->any",
            category = FileCategory.IMAGE,
            acceptedSourceFormats = setOf("avif"),
            targetFormat = "*",
            input = InputCapabilityRequirement(readerEngine = EngineType.UNSUPPORTED),
            output = OutputCapabilityRequirement(EngineType.UNSUPPORTED, "*", "application/octet-stream"),
            executorId = ExecutorId.NOT_IMPLEMENTED,
            validatorId = ValidatorId.NOT_IMPLEMENTED,
            stability = CapabilityStatus.UNSUPPORTED,
            limitations = listOf("AVIF decoding/encoding is excluded from supported routes."),
        ),
        ConversionRouteDefinition(
            routeId = "excluded:data:xml_yaml->any",
            category = FileCategory.DATA,
            acceptedSourceFormats = setOf("xml", "yaml", "yml"),
            targetFormat = "*",
            input = InputCapabilityRequirement(readerEngine = EngineType.UNSUPPORTED),
            output = OutputCapabilityRequirement(EngineType.UNSUPPORTED, "*", "application/octet-stream"),
            executorId = ExecutorId.NOT_IMPLEMENTED,
            validatorId = ValidatorId.NOT_IMPLEMENTED,
            stability = CapabilityStatus.UNSUPPORTED,
            limitations = listOf("XML and YAML are output-only formats; no input parser is enabled."),
        ),
    )

    val IMPLEMENTED_ROUTES: List<ConversionRouteDefinition> =
        IMAGE_ROUTES + AUDIO_ROUTES + VIDEO_ROUTES + DATA_ROUTES + DOCUMENT_ROUTES

    val ALL_ROUTES: List<ConversionRouteDefinition> =
        IMPLEMENTED_ROUTES + EXCLUDED_ROUTES

    fun findImplementedRoute(
        category: FileCategory,
        sourceFormat: String,
        targetFormat: String,
    ): ConversionRouteDefinition? {
        val src = sourceFormat.lowercase()
        val tgt = targetFormat.lowercase()
        return IMPLEMENTED_ROUTES.firstOrNull { route ->
            route.category == category &&
                src in route.acceptedSourceFormats &&
                route.targetFormat == tgt
        }
    }

    /**
     * Conservative contract gate confirming whether a route definition and probe/check state
     * satisfy the minimum contract to be marked selectable. Never treats [CapabilityCheckResult.UNKNOWN]
     * or non-ready [FileProbeState] as selectable.
     */
    fun evaluateContractGate(
        route: ConversionRouteDefinition,
        probeState: FileProbeState,
        capabilityChecks: Map<String, CapabilityCheckResult> = emptyMap(),
    ): List<RouteRejectionReason> {
        val reasons = mutableListOf<RouteRejectionReason>()
        if (route.executorId == ExecutorId.NOT_IMPLEMENTED) {
            reasons.add(RouteRejectionReason.MISSING_EXECUTOR)
        }
        if (route.validatorId == ValidatorId.NOT_IMPLEMENTED) {
            reasons.add(RouteRejectionReason.MISSING_VALIDATOR)
        }
        if (route.output.requiredMuxer == OutputMuxerKind.NONE) {
            reasons.add(RouteRejectionReason.MISSING_OUTPUT_MUXER)
        }
        if (!route.isFullyImplemented) {
            reasons.add(RouteRejectionReason.NOT_IMPLEMENTED)
        }
        when (probeState) {
            FileProbeState.READY, FileProbeState.PARTIALLY_SUPPORTED -> Unit
            FileProbeState.PENDING, FileProbeState.PROBING, FileProbeState.RECOGNIZED ->
                reasons.add(RouteRejectionReason.PROBE_INCOMPLETE)
            FileProbeState.UNKNOWN_FORMAT -> reasons.add(RouteRejectionReason.UNKNOWN_SOURCE_FORMAT)
            FileProbeState.UNSUPPORTED_FORMAT -> reasons.add(RouteRejectionReason.UNSUPPORTED_SOURCE_FORMAT)
            FileProbeState.DAMAGED_OR_UNREADABLE -> reasons.add(RouteRejectionReason.DAMAGED_SOURCE)
            FileProbeState.PROTECTED_OR_ENCRYPTED -> reasons.add(RouteRejectionReason.PROTECTED_SOURCE)
            FileProbeState.ACCESS_DENIED -> reasons.add(RouteRejectionReason.ACCESS_DENIED)
            FileProbeState.RESOURCE_LIMITED -> reasons.add(RouteRejectionReason.RESOURCE_LIMIT_EXCEEDED)
            FileProbeState.FAILED -> reasons.add(RouteRejectionReason.UNSUPPORTED_SOURCE_FORMAT)
        }
        if (capabilityChecks.values.any { it == CapabilityCheckResult.UNSUPPORTED }) {
            reasons.add(RouteRejectionReason.UNSUPPORTED_OPTIONS)
        }
        if (capabilityChecks.values.any { it == CapabilityCheckResult.UNKNOWN }) {
            reasons.add(RouteRejectionReason.UNKNOWN_CAPABILITY)
        }
        return reasons.distinct()
    }
}
