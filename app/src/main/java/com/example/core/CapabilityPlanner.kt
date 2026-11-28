package com.example.core

import kotlin.math.max

data class MatrixAuditRow(
    val category: FileCategory,
    val sourceFormat: String,
    val targetFormat: String,
    val decision: CapabilityDecision,
    val legacyWebEngine: LegacyWebEngine,
)

/**
 * Pure Kotlin runtime capability planner.
 *
 * UI and ViewModel code must consult [CapabilityPlanner] instead of guessing codec
 * availability or building engine commands directly.
 */
object CapabilityPlanner {

    const val DEFAULT_MAX_HEAVY_CONCURRENCY = 1
    const val MIN_CACHE_HEADROOM_BYTES = 24L * 1024L * 1024L
    const val LOW_RAM_IMAGE_PIXEL_THRESHOLD = 12_000_000L // 12 MP

    fun plan(
        category: FileCategory,
        sourceFormat: String,
        targetFormat: String,
        device: DeviceCapabilities,
        options: ConversionOptions = ConversionOptions(),
        fileSizeBytes: Long = 0L,
        sourceDimensions: Dimensions? = null,
        activeHeavyJobs: Int = 0,
    ): CapabilityDecision {
        val src = sourceFormat.lowercase()
        val tgt = targetFormat.lowercase()
        val spec = ConversionRegistry.REGISTRY[category]
            ?: return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.UNSUPPORTED,
                reason = "Unknown file category: ${category.id}"
            )

        if (tgt !in spec.targets) {
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.UNSUPPORTED,
                reason = ".$tgt is not a supported target for ${category.displayLabel} files."
            )
        }

        if (ConversionRegistry.isExcluded(category, src, tgt)) {
            val detail = if (category == FileCategory.IMAGE && src == "svg") {
                "SVG sources are excluded from FFmpeg / $tgt raster exports per FormatShift contract."
            } else {
                "$src cannot be converted to $tgt (HTML -> Markdown is excluded)."
            }
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.UNSUPPORTED,
                reason = detail
            )
        }

        // Check storage headroom when staging/encoding media or large data files
        val estimatedNeeded = max(MIN_CACHE_HEADROOM_BYTES, fileSizeBytes * 2L + 4L * 1024L * 1024L)
        if (device.freeCacheBytes in 1L until estimatedNeeded) {
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.DEVICE_UNAVAILABLE,
                reason = "Insufficient temporary storage (${FormatUtils.formatBytes(device.freeCacheBytes)} free; need ~${FormatUtils.formatBytes(estimatedNeeded)})."
            )
        }

        val lowRamNote = buildLowRamWarning(
            category = category,
            targetFormat = tgt,
            device = device,
            options = options,
            fileSizeBytes = fileSizeBytes,
            sourceDimensions = sourceDimensions,
            activeHeavyJobs = activeHeavyJobs,
        )

        return when (category) {
            FileCategory.DATA -> CapabilityDecision(
                engine = EngineType.PURE_KOTLIN,
                status = CapabilityStatus.STABLE,
                reason = "Pure Kotlin JSON/CSV/TSV/XML/YAML serializer & parser.",
                lowRamWarning = lowRamNote,
            )

            FileCategory.DOCUMENT -> CapabilityDecision(
                engine = EngineType.PURE_KOTLIN,
                status = CapabilityStatus.STABLE,
                reason = "Pure Kotlin offline TXT/Markdown/HTML processor.",
                lowRamWarning = lowRamNote,
            )

            FileCategory.IMAGE -> planImage(src, tgt, device, lowRamNote)
            FileCategory.AUDIO -> planAudio(src, tgt, device, lowRamNote)
            FileCategory.VIDEO -> planVideo(src, tgt, device, lowRamNote)
        }
    }

    private fun planImage(
        src: String,
        tgt: String,
        device: DeviceCapabilities,
        lowRamNote: String?,
    ): CapabilityDecision {
        if (src == "svg") {
            return when (tgt) {
                "png", "jpg", "jpeg", "webp", "svg" -> CapabilityDecision(
                    engine = EngineType.SVG_RENDERER,
                    status = CapabilityStatus.BETA,
                    reason = "AndroidSVG static vector renderer (external URLs/scripts blocked; SVG filters unsupported).",
                    lowRamWarning = lowRamNote,
                )
                else -> CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.UNSUPPORTED,
                    reason = "SVG -> $tgt is excluded."
                )
            }
        }

        if (src == "avif") {
            // AVIF input is routed through AndroidImageEngine/BitmapFactory, not FFmpeg.
            // A generic AV1 MediaCodec or optional FFmpeg decoder does not make that route usable.
            val hasPlatformAvifDecode = device.apiLevel >= 31
            if (!hasPlatformAvifDecode) {
                return CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "AVIF input currently requires Android 12+ (API 31) platform image decoding; the Android 11 image route cannot use the optional FFmpeg AV1 decoder (current API ${device.apiLevel}).",
                    runtimeProbeDetail = "API ${device.apiLevel}, AV1 decoder absent"
                )
            }
        }

        if (tgt == "avif") {
            val hasFfmpegAvifEncode = device.ffmpegAvailable && ("libaom-av1" in device.ffmpegEncoders || "libsvtav1" in device.ffmpegEncoders)
            return if (hasFfmpegAvifEncode) {
                CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.EXPERIMENTAL,
                    reason = "AVIF encoding via local FFmpegKitNext AV1 encoder.",
                    lowRamWarning = lowRamNote ?: "AVIF software encoding is CPU-intensive on mobile.",
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "AVIF image muxing/encoding requires a locally built FFmpegKitNext AAR with AV1/AVIF support (Android Bitmap.compress has no AVIF encoder).",
                    runtimeProbeDetail = "API ${device.apiLevel}, FFmpeg AVIF encoder absent"
                )
            }
        }

        if ((src == "heic" || src == "heif") && device.apiLevel < 28) {
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.DEVICE_UNAVAILABLE,
                reason = "HEIC/HEIF decoding requires Android 9+ (API 28)."
            )
        }

        return when (tgt) {
            "jpg", "jpeg", "png", "webp" -> CapabilityDecision(
                engine = EngineType.ANDROID_IMAGE,
                status = if (src in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif", "ico")) {
                    CapabilityStatus.STABLE
                } else {
                    CapabilityStatus.BETA
                },
                reason = "Native Android Bitmap bounds-first decode & $tgt encoder (EXIF stripped).",
                lowRamWarning = lowRamNote,
            )
            "bmp", "ico", "gif" -> CapabilityDecision(
                engine = EngineType.ANDROID_IMAGE,
                status = CapabilityStatus.STABLE,
                reason = "Native decode + pure Kotlin ${tgt.uppercase()} encoder (EXIF stripped).",
                lowRamWarning = lowRamNote,
            )
            "svg" -> CapabilityDecision(
                engine = EngineType.ANDROID_IMAGE,
                status = CapabilityStatus.BETA,
                reason = "SVG Wrapper: embeds lossless PNG inside <svg> markup (not vector tracing).",
                lowRamWarning = lowRamNote,
            )
            else -> CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.UNSUPPORTED,
                reason = "Unsupported image target: $tgt"
            )
        }
    }

    private fun hasFfmpegEncoder(device: DeviceCapabilities, encoder: String): Boolean =
        device.ffmpegAvailable && encoder in device.ffmpegEncoders

    private fun planAudio(
        src: String,
        tgt: String,
        device: DeviceCapabilities,
        lowRamNote: String?,
    ): CapabilityDecision {
        val sourceMime = audioSourceMime(src)
        val hasDeviceDecode = src == "wav" || sourceMime in device.decoderMimes ||
            (src == "weba" && ("audio/opus" in device.decoderMimes || "audio/vorbis" in device.decoderMimes))
        val decoders = device.ffmpegDecoders
        val hasFfmpegDecode = device.ffmpegAvailable && when (src) {
            "mp3" -> "mp3" in decoders || "mp3float" in decoders
            "wav" -> decoders.any { it.startsWith("pcm_") }
            "ogg" -> "vorbis" in decoders || "opus" in decoders || "flac" in decoders
            "aac" -> "aac" in decoders
            "m4a" -> "aac" in decoders || "alac" in decoders
            "flac" -> "flac" in decoders
            "weba" -> "opus" in decoders || "vorbis" in decoders
            else -> decoders.isNotEmpty()
        }

        if (!hasDeviceDecode && !hasFfmpegDecode) {
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.DEVICE_UNAVAILABLE,
                reason = "No device MediaCodec or local FFmpeg decoder is available for .$src ($sourceMime).",
                runtimeProbeDetail = "Missing decoder: $sourceMime"
            )
        }

        return when (tgt) {
            "wav" -> when {
                hasDeviceDecode -> CapabilityDecision(
                    engine = EngineType.MEDIA3_MEDIACODEC,
                    status = CapabilityStatus.BETA,
                    reason = "Device MediaCodec PCM decode to a local RIFF WAV writer.",
                    lowRamWarning = lowRamNote,
                    runtimeProbeDetail = "Decode: $sourceMime",
                )
                hasFfmpegDecode && hasFfmpegEncoder(device, "pcm_s16le") -> CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpegKitNext PCM WAV conversion.",
                    lowRamWarning = lowRamNote,
                )
                else -> CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "No compatible WAV output encoder is available."
                )
            }

            "m4a", "aac" -> {
                val hasAacEncode = "audio/mp4a-latm" in device.encoderMimes
                when {
                    hasDeviceDecode && hasAacEncode -> CapabilityDecision(
                        engine = EngineType.MEDIA3_MEDIACODEC,
                        status = CapabilityStatus.BETA,
                        reason = "On-device MediaCodec AAC-LC encoding for " + tgt.uppercase() + ".",
                        lowRamWarning = lowRamNote,
                        runtimeProbeDetail = "Encode: audio/mp4a-latm",
                    )
                    hasFfmpegDecode && hasFfmpegEncoder(device, "aac") -> CapabilityDecision(
                        engine = EngineType.LOCAL_FFMPEG,
                        status = CapabilityStatus.BETA,
                        reason = "Local FFmpegKitNext AAC encoding.",
                        lowRamWarning = lowRamNote,
                    )
                    else -> CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.DEVICE_UNAVAILABLE,
                        reason = "No compatible AAC encoder and source decoder are available."
                    )
                }
            }

            "mp3", "ogg", "flac" -> {
                val encoder = when (tgt) {
                    "mp3" -> "libmp3lame"
                    "ogg" -> "libvorbis"
                    else -> "flac"
                }
                if (hasFfmpegDecode && hasFfmpegEncoder(device, encoder)) {
                    CapabilityDecision(
                        engine = EngineType.LOCAL_FFMPEG,
                        status = CapabilityStatus.BETA,
                        reason = "Local FFmpegKitNext " + encoder + " audio encoding.",
                        lowRamWarning = lowRamNote,
                        runtimeProbeDetail = "Encoder: $encoder",
                    )
                } else {
                    CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.DEVICE_UNAVAILABLE,
                        reason = tgt.uppercase() + " encoding requires the local FFmpegKitNext " + encoder + " encoder and a compatible source decoder.",
                        runtimeProbeDetail = "Required encoder: $encoder"
                    )
                }
            }

            else -> CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.UNSUPPORTED,
                reason = "Unsupported audio target: $tgt"
            )
        }
    }

    private fun planVideo(
        src: String,
        tgt: String,
        device: DeviceCapabilities,
        lowRamNote: String?,
    ): CapabilityDecision {
        val needsFfmpegContainer = src in setOf("flv", "avi")
        val ffmpegAvailable = device.ffmpegAvailable && device.ffmpegDecoders.isNotEmpty()
        if (needsFfmpegContainer && !ffmpegAvailable) {
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.DEVICE_UNAVAILABLE,
                reason = "." + src.uppercase() + " input requires a local FFmpeg demuxer; this optional engine is not available.",
                runtimeProbeDetail = "Requires FFmpeg container demuxer for .$src"
            )
        }

        val hasH264Encode = "video/avc" in device.encoderMimes
        val hasAacEncode = "audio/mp4a-latm" in device.encoderMimes
        val hasMpeg4 = hasFfmpegEncoder(device, "mpeg4")
        val hasAacFfmpeg = hasFfmpegEncoder(device, "aac")
        val hasMp3Ffmpeg = hasFfmpegEncoder(device, "libmp3lame")
        val hasWebmVideo = hasFfmpegEncoder(device, "libvpx-vp9") || hasFfmpegEncoder(device, "libvpx")
        val hasWebmAudio = hasFfmpegEncoder(device, "libopus")

        return when (tgt) {
            "mp4" -> when {
                !needsFfmpegContainer && hasH264Encode && hasAacEncode -> CapabilityDecision(
                    engine = EngineType.MEDIA3_MEDIACODEC,
                    status = CapabilityStatus.BETA,
                    reason = "Media3 Transformer with on-device H.264 and AAC encoders.",
                    lowRamWarning = lowRamNote,
                    runtimeProbeDetail = "Encoders: video/avc + audio/mp4a-latm",
                )
                ffmpegAvailable && hasMpeg4 && hasAacFfmpeg -> CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpeg MP4 muxer with MPEG-4 Part 2 video and AAC audio.",
                    lowRamWarning = lowRamNote,
                    runtimeProbeDetail = "Encoders: mpeg4 + aac",
                )
                else -> CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "MP4 requires a compatible Media3 H.264/AAC path or local FFmpeg mpeg4/AAC encoders."
                )
            }

            "mov" -> if (ffmpegAvailable && hasMpeg4 && hasAacFfmpeg) {
                CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpegKitNext QuickTime MOV muxer.",
                    lowRamWarning = lowRamNote,
                    runtimeProbeDetail = "Encoders: mpeg4 + aac; muxer: mov",
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "True QuickTime MOV output requires the local FFmpeg MOV muxer and compatible encoders."
                )
            }

            "webm" -> if (ffmpegAvailable && hasWebmVideo && hasWebmAudio) {
                CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpegKitNext WebM muxer with libvpx and libopus.",
                    lowRamWarning = lowRamNote,
                    runtimeProbeDetail = "Encoders: libvpx + libopus; muxer: webm",
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "WebM output requires local FFmpeg libvpx and libopus encoders; Media3 MP4 output is not a WebM substitute."
                )
            }

            "mkv" -> if (ffmpegAvailable && hasMpeg4 && hasAacFfmpeg) {
                CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpeg Matroska muxer with MPEG-4 video and AAC audio.",
                    lowRamWarning = lowRamNote,
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "MKV output requires local FFmpeg MPEG-4 video and AAC encoders."
                )
            }

            "avi" -> if (ffmpegAvailable && hasMpeg4 && hasMp3Ffmpeg) {
                CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpeg AVI muxer with MPEG-4 video and MP3 audio.",
                    lowRamWarning = lowRamNote,
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "AVI output requires local FFmpeg MPEG-4 video and LAME MP3 encoders."
                )
            }

            "gif" -> if (!needsFfmpegContainer || (ffmpegAvailable && hasFfmpegEncoder(device, "gif"))) {
                CapabilityDecision(
                    engine = if (needsFfmpegContainer) EngineType.LOCAL_FFMPEG else EngineType.MEDIA3_MEDIACODEC,
                    status = CapabilityStatus.BETA,
                    reason = "Bounded frame-by-frame animated GIF clip (maximum 8 seconds / 80 frames).",
                    lowRamWarning = lowRamNote,
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "GIF conversion from .$src requires a supported local FFmpeg decoder and GIF encoder."
                )
            }

            "wav", "m4a", "aac", "mp3", "ogg", "flac" -> {
                val audioEncoder = when (tgt) {
                    "wav" -> "pcm_s16le"
                    "m4a", "aac" -> "aac"
                    "mp3" -> "libmp3lame"
                    "ogg" -> "libvorbis"
                    else -> "flac"
                }
                val media3AudioTarget = tgt in setOf("wav", "m4a", "aac")
                val media3CanEncode = tgt == "wav" || hasAacEncode
                when {
                    !needsFfmpegContainer && media3AudioTarget && media3CanEncode -> CapabilityDecision(
                        engine = EngineType.MEDIA3_MEDIACODEC,
                        status = CapabilityStatus.BETA,
                        reason = "On-device video audio extraction to " + tgt.uppercase() + ".",
                        lowRamWarning = lowRamNote,
                    )
                    ffmpegAvailable && hasFfmpegEncoder(device, audioEncoder) -> CapabilityDecision(
                        engine = EngineType.LOCAL_FFMPEG,
                        status = CapabilityStatus.BETA,
                        reason = "Local FFmpegKitNext video audio extraction to " + tgt.uppercase() + ".",
                        lowRamWarning = lowRamNote,
                        runtimeProbeDetail = "Encoder: $audioEncoder",
                    )
                    else -> CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.DEVICE_UNAVAILABLE,
                        reason = "Video audio extraction to .$tgt requires a compatible Media3 or local FFmpeg encoder."
                    )
                }
            }

            else -> CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.UNSUPPORTED,
                reason = "Unsupported video target: $tgt"
            )
        }
    }

    fun getSelectableTargets(
        category: FileCategory,
        sourceFormat: String,
        device: DeviceCapabilities,
        options: ConversionOptions = ConversionOptions(),
        fileSizeBytes: Long = 0L,
    ): List<String> {
        return ConversionRegistry.getContractTargetsForSource(category, sourceFormat)
            .filter { tgt ->
                plan(category, sourceFormat, tgt, device, options, fileSizeBytes).isRunnable
            }
    }

    fun pickDefaultTarget(
        category: FileCategory,
        sourceFormat: String,
        selectableTargets: List<String>,
    ): String? {
        if (selectableTargets.isEmpty()) return null
        val preferred = ConversionRegistry.REGISTRY[category]?.defaultTarget?.invoke(sourceFormat)
        return if (preferred != null && preferred in selectableTargets) {
            preferred
        } else {
            selectableTargets.first()
        }
    }

    fun buildAuditMatrix(device: DeviceCapabilities): List<MatrixAuditRow> {
        return ConversionRegistry.ALL_CONTRACT_PAIRS.map { pair ->
            MatrixAuditRow(
                category = pair.category,
                sourceFormat = pair.sourceFormat,
                targetFormat = pair.targetFormat,
                decision = plan(pair.category, pair.sourceFormat, pair.targetFormat, device),
                legacyWebEngine = pair.legacyWebEngine,
            )
        }
    }

    private fun buildLowRamWarning(
        category: FileCategory,
        targetFormat: String,
        device: DeviceCapabilities,
        options: ConversionOptions,
        fileSizeBytes: Long,
        sourceDimensions: Dimensions?,
        activeHeavyJobs: Int,
    ): String? {
        val isConstrained = device.isConstrainedRamDevice
        if (category == FileCategory.IMAGE && sourceDimensions != null) {
            val pixels = sourceDimensions.width.toLong() * sourceDimensions.height.toLong()
            if (pixels > LOW_RAM_IMAGE_PIXEL_THRESHOLD && isConstrained) {
                return "High-res image (${sourceDimensions.width}×${sourceDimensions.height}) will be decoded with bounds downsampling for 3 GB RAM safety."
            }
        }
        if (category == FileCategory.VIDEO && targetFormat !in setOf("wav", "aac", "m4a", "mp3", "ogg", "flac")) {
            val res = options.video.resolution
            if (isConstrained && (res == "1080p" || res == "original" || fileSizeBytes > 50L * 1024L * 1024L)) {
                return "Video transcode on ~3 GB RAM may take longer & warm the device; running 1 heavy job at a time."
            }
        }
        if (activeHeavyJobs >= DEFAULT_MAX_HEAVY_CONCURRENCY && category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)) {
            return "Queued behind active media conversion (1 heavy job at a time)."
        }
        return null
    }

    private fun audioSourceMime(ext: String): String = when (ext.lowercase()) {
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/raw"
        "ogg" -> "audio/vorbis"
        "aac" -> "audio/mp4a-latm"
        "m4a" -> "audio/mp4a-latm"
        "flac" -> "audio/flac"
        "weba" -> "audio/opus"
        "3gp" -> "audio/3gpp"
        "amr" -> "audio/amr-wb"
        else -> "audio/*"
    }
}
