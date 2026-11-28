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
            val hasPlatformAvifDecode = device.apiLevel >= 31 || "video/av01" in device.decoderMimes
            val hasFfmpegAvifDecode = device.ffmpegAvailable && ("libdav1d" in device.ffmpegDecoders || "av1" in device.ffmpegDecoders)
            if (!hasPlatformAvifDecode && !hasFfmpegAvifDecode) {
                return CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "AVIF decoding requires Android 12+ (API 31), an AV1 MediaCodec decoder, or a local FFmpegKitNext AAR with libdav1d (current API ${device.apiLevel}).",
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

    private fun planAudio(
        src: String,
        tgt: String,
        device: DeviceCapabilities,
        lowRamNote: String?,
    ): CapabilityDecision {
        val sourceMime = audioSourceMime(src)
        val hasDeviceDecode = src == "wav" || sourceMime in device.decoderMimes ||
            (src == "weba" && ("audio/opus" in device.decoderMimes || "audio/vorbis" in device.decoderMimes))
        val hasFfmpeg = device.ffmpegAvailable

        if (!hasDeviceDecode && !hasFfmpeg) {
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.DEVICE_UNAVAILABLE,
                reason = "No device MediaCodec decoder for .$src ($sourceMime) and local FFmpegKitNext AAR is not bundled.",
                runtimeProbeDetail = "Missing decoder: $sourceMime"
            )
        }

        return when (tgt) {
            "wav" -> CapabilityDecision(
                engine = if (hasDeviceDecode) EngineType.MEDIA3_MEDIACODEC else EngineType.LOCAL_FFMPEG,
                status = CapabilityStatus.BETA,
                reason = if (hasDeviceDecode) {
                    "Device MediaCodec PCM decode -> streaming RIFF WAV writer (verify on physical device)."
                } else {
                    "Local FFmpegKitNext PCM WAV conversion."
                },
                lowRamWarning = lowRamNote,
                runtimeProbeDetail = "Decode: $sourceMime",
            )
            "m4a", "aac" -> {
                val hasAacEncode = "audio/mp4a-latm" in device.encoderMimes
                when {
                    hasDeviceDecode && hasAacEncode -> CapabilityDecision(
                        engine = EngineType.MEDIA3_MEDIACODEC,
                        status = CapabilityStatus.BETA,
                        reason = "Hardware/platform MediaCodec AAC-LC encode (${tgt.uppercase()}).",
                        lowRamWarning = lowRamNote,
                        runtimeProbeDetail = "Encode: audio/mp4a-latm",
                    )
                    hasFfmpeg -> CapabilityDecision(
                        engine = EngineType.LOCAL_FFMPEG,
                        status = CapabilityStatus.BETA,
                        reason = "Local FFmpegKitNext AAC encoding.",
                        lowRamWarning = lowRamNote,
                    )
                    else -> CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.DEVICE_UNAVAILABLE,
                        reason = "Device MediaCodec AAC encoder unavailable and local FFmpegKitNext AAR is not bundled."
                    )
                }
            }
            "mp3", "ogg", "flac" -> {
                val codecName = when (tgt) {
                    "mp3" -> "libmp3lame"
                    "ogg" -> "libvorbis/libopus"
                    else -> "flac"
                }
                if (hasFfmpeg) {
                    CapabilityDecision(
                        engine = EngineType.LOCAL_FFMPEG,
                        status = CapabilityStatus.BETA,
                        reason = "Local FFmpegKitNext $codecName audio encoder.",
                        lowRamWarning = lowRamNote,
                    )
                } else {
                    CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.DEVICE_UNAVAILABLE,
                        reason = "${tgt.uppercase()} encoding requires a locally built FFmpegKitNext AAR ($codecName); Android MediaCodec does not ship a universal ${tgt.uppercase()} file encoder.",
                        runtimeProbeDetail = "Requires local FFmpeg AAR ($codecName)"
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
        val hasFfmpeg = device.ffmpegAvailable

        if (needsFfmpegContainer && !hasFfmpeg) {
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.DEVICE_UNAVAILABLE,
                reason = ".${src.uppercase()} container demuxing requires the locally built FFmpegKitNext AAR (Android MediaExtractor lacks general ${src.uppercase()} support).",
                runtimeProbeDetail = "Requires local FFmpeg AAR for .$src"
            )
        }

        val hasH264Encode = "video/avc" in device.encoderMimes
        val hasVp9Encode = "video/x-vnd.on2.vp9" in device.encoderMimes
        val hasVp8Encode = "video/x-vnd.on2.vp8" in device.encoderMimes
        val hasAacEncode = "audio/mp4a-latm" in device.encoderMimes
        val hasOpusEncode = "audio/opus" in device.encoderMimes

        return when (tgt) {
            "mp4" -> when {
                !needsFfmpegContainer && hasH264Encode && hasAacEncode -> CapabilityDecision(
                    engine = EngineType.MEDIA3_MEDIACODEC,
                    status = CapabilityStatus.BETA,
                    reason = "AndroidX Media3 Transformer (H.264 + AAC MediaCodec hardware/device path).",
                    lowRamWarning = lowRamNote,
                    runtimeProbeDetail = "Encoders: video/avc + audio/mp4a-latm",
                )
                hasFfmpeg -> CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpegKitNext MP4 transcode.",
                    lowRamWarning = lowRamNote,
                )
                else -> CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "Device lacks H.264/AAC MediaCodec encoders and local FFmpegKitNext AAR is not bundled."
                )
            }

            "mov" -> when {
                hasFfmpeg -> CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpegKitNext QuickTime MOV muxer.",
                    lowRamWarning = lowRamNote,
                )
                !needsFfmpegContainer && hasH264Encode && hasAacEncode -> CapabilityDecision(
                    engine = EngineType.MEDIA3_MEDIACODEC,
                    status = CapabilityStatus.EXPERIMENTAL,
                    reason = "Media3 MP4/ISO-BMFF compatible output wrapped with .mov extension (true QuickTime muxer requires FFmpegKitNext AAR).",
                    lowRamWarning = lowRamNote,
                )
                else -> CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "MOV transcoding requires H.264/AAC codecs or local FFmpegKitNext AAR."
                )
            }

            "webm" -> when {
                !needsFfmpegContainer && (hasVp9Encode || hasVp8Encode) && hasOpusEncode -> CapabilityDecision(
                    engine = EngineType.MEDIA3_MEDIACODEC,
                    status = CapabilityStatus.BETA,
                    reason = "AndroidX Media3 Transformer (VP8/VP9 + Opus WebM muxer).",
                    lowRamWarning = lowRamNote,
                    runtimeProbeDetail = "Encoders: VP8/VP9 + Opus",
                )
                hasFfmpeg -> CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpegKitNext WebM transcode.",
                    lowRamWarning = lowRamNote,
                )
                else -> CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "Device lacks VP8/VP9 + Opus MediaCodec encoders (common on API 26–30 chipsets) and local FFmpegKitNext AAR is not bundled.",
                    runtimeProbeDetail = "VP9=$hasVp9Encode, VP8=$hasVp8Encode, Opus=$hasOpusEncode"
                )
            }

            "mkv", "avi" -> if (hasFfmpeg) {
                CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpegKitNext ${tgt.uppercase()} muxer.",
                    lowRamWarning = lowRamNote,
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "${tgt.uppercase()} container muxing is not supported by Android Media3/MediaMuxer and requires the locally built FFmpegKitNext AAR.",
                    runtimeProbeDetail = "Requires local FFmpeg AAR"
                )
            }

            "gif" -> if (!needsFfmpegContainer || hasFfmpeg) {
                CapabilityDecision(
                    engine = if (!needsFfmpegContainer) EngineType.MEDIA3_MEDIACODEC else EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Bounded frame-by-frame animated GIF clip (max 8s / 80 frames for low-RAM safety).",
                    lowRamWarning = lowRamNote,
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "Decoding .$src to GIF requires local FFmpegKitNext AAR."
                )
            }

            "wav", "m4a", "aac" -> {
                val hasAac = tgt == "wav" || hasAacEncode
                when {
                    !needsFfmpegContainer && hasAac -> CapabilityDecision(
                        engine = EngineType.MEDIA3_MEDIACODEC,
                        status = CapabilityStatus.BETA,
                        reason = "On-device audio track extraction to ${tgt.uppercase()} (fails safely if video has no audio stream).",
                        lowRamWarning = lowRamNote,
                    )
                    hasFfmpeg -> CapabilityDecision(
                        engine = EngineType.LOCAL_FFMPEG,
                        status = CapabilityStatus.BETA,
                        reason = "Local FFmpegKitNext audio extraction to ${tgt.uppercase()}.",
                        lowRamWarning = lowRamNote,
                    )
                    else -> CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.DEVICE_UNAVAILABLE,
                        reason = "Audio extraction for .$src -> .$tgt is unavailable on this device."
                    )
                }
            }

            "mp3", "ogg", "flac" -> if (hasFfmpeg) {
                CapabilityDecision(
                    engine = EngineType.LOCAL_FFMPEG,
                    status = CapabilityStatus.BETA,
                    reason = "Local FFmpegKitNext audio extraction to ${tgt.uppercase()}.",
                    lowRamWarning = lowRamNote,
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "Extracting .$tgt audio requires a locally built FFmpegKitNext AAR.",
                    runtimeProbeDetail = "Requires local FFmpeg AAR"
                )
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
