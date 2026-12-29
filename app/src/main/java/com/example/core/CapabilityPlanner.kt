package com.example.core

import kotlin.math.max

data class MatrixAuditRow(
    val category: FileCategory,
    val sourceFormat: String,
    val targetFormat: String,
    val decision: CapabilityDecision,
)

/**
 * Pure Kotlin runtime capability planner.
 *
 * UI and ViewModel code consult [CapabilityPlanner] to determine native on-device
 * engine routing, codec availability, and low-RAM warnings.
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
        sourceHasAudio: Boolean? = null,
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
                "SVG -> SVG is omitted to preserve vector sources."
            } else {
                "$src cannot be converted to $tgt (HTML -> Markdown is excluded)."
            }
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.UNSUPPORTED,
                reason = detail
            )
        }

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
            FileCategory.VIDEO -> planVideo(tgt, device, lowRamNote, sourceHasAudio)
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
                "png", "jpg", "jpeg", "webp", "bmp", "ico", "gif" -> CapabilityDecision(
                    engine = EngineType.SVG_RENDERER,
                    status = CapabilityStatus.STABLE,
                    reason = "AndroidSVG offline vector rasterizer (external URLs/scripts blocked).",
                    lowRamWarning = lowRamNote,
                )
                else -> CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.UNSUPPORTED,
                    reason = "SVG -> $tgt is excluded."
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
                status = CapabilityStatus.STABLE,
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
            (src == "ogg" && ("audio/vorbis" in device.decoderMimes || "audio/opus" in device.decoderMimes))

        if (!hasDeviceDecode) {
            return CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = CapabilityStatus.DEVICE_UNAVAILABLE,
                reason = "No on-device MediaCodec decoder is available for .$src ($sourceMime).",
                runtimeProbeDetail = "Missing decoder: $sourceMime"
            )
        }

        return when (tgt) {
            "wav" -> CapabilityDecision(
                engine = EngineType.MEDIA3_MEDIACODEC,
                status = CapabilityStatus.STABLE,
                reason = "On-device MediaCodec PCM decode to RIFF WAV.",
                lowRamWarning = lowRamNote,
                runtimeProbeDetail = "Decode: $sourceMime",
            )

            "m4a", "aac" -> {
                val hasAacEncode = "audio/mp4a-latm" in device.encoderMimes
                if (hasAacEncode) {
                    CapabilityDecision(
                        engine = EngineType.MEDIA3_MEDIACODEC,
                        status = CapabilityStatus.STABLE,
                        reason = "On-device MediaCodec AAC-LC encoding for ${tgt.uppercase()}.",
                        lowRamWarning = lowRamNote,
                        runtimeProbeDetail = "Encode: audio/mp4a-latm",
                    )
                } else {
                    CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.DEVICE_UNAVAILABLE,
                        reason = "On-device AAC encoder (audio/mp4a-latm) is unavailable on this device."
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
        tgt: String,
        device: DeviceCapabilities,
        lowRamNote: String?,
        sourceHasAudio: Boolean?,
    ): CapabilityDecision {
        val hasH264Encode = "video/avc" in device.encoderMimes
        val hasAacEncode = "audio/mp4a-latm" in device.encoderMimes

        return when (tgt) {
            "mp4" -> if (hasH264Encode && hasAacEncode) {
                CapabilityDecision(
                    engine = EngineType.MEDIA3_MEDIACODEC,
                    status = CapabilityStatus.STABLE,
                    reason = "Media3 Transformer with on-device H.264 and AAC encoders.",
                    lowRamWarning = lowRamNote,
                    runtimeProbeDetail = "Encoders: video/avc + audio/mp4a-latm",
                )
            } else {
                CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.DEVICE_UNAVAILABLE,
                    reason = "MP4 transcoding requires on-device H.264 (video/avc) and AAC encoders."
                )
            }

            "gif" -> CapabilityDecision(
                engine = EngineType.MEDIA3_MEDIACODEC,
                status = CapabilityStatus.BETA,
                reason = "Bounded frame-by-frame animated GIF clip (maximum 8 seconds / 80 frames).",
                lowRamWarning = lowRamNote,
            )

            "wav", "m4a", "aac" -> {
                if (sourceHasAudio == false) {
                    return CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.UNSUPPORTED,
                        reason = "This video contains no audio track to extract."
                    )
                }
                val canEncode = tgt == "wav" || hasAacEncode
                if (canEncode) {
                    CapabilityDecision(
                        engine = EngineType.MEDIA3_MEDIACODEC,
                        status = CapabilityStatus.STABLE,
                        reason = "On-device video audio extraction to ${tgt.uppercase()}.",
                        lowRamWarning = lowRamNote,
                    )
                } else {
                    CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.DEVICE_UNAVAILABLE,
                        reason = "Audio extraction to .$tgt requires on-device AAC encoder."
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
        sourceHasAudio: Boolean? = null,
    ): List<String> {
        return ConversionRegistry.getContractTargetsForSource(category, sourceFormat)
            .filter { tgt ->
                plan(
                    category = category,
                    sourceFormat = sourceFormat,
                    targetFormat = tgt,
                    device = device,
                    options = options,
                    fileSizeBytes = fileSizeBytes,
                    sourceHasAudio = sourceHasAudio,
                ).isRunnable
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
            )
        }
    }

    /**
     * Phase 4 strict target list derived exclusively from a ready [ProbeResult]'s fully
     * implemented [EligibleConversionRoute] entries. Returns empty list while probing or
     * for any non-selectable state.
     */
    fun selectableTargetsFromProbe(probeResult: ProbeResult): List<String> {
        if (!probeResult.state.allowsTargetSelection) return emptyList()
        return probeResult.eligibleRoutes
            .filter { it.route.isFullyImplemented }
            .map { it.route.targetFormat.lowercase() }
            .distinct()
    }

    /**
     * Ensures a selected target never remains stale after re-probing or option changes.
     */
    fun recalculateTarget(
        currentTarget: String,
        category: FileCategory,
        sourceFormat: String,
        eligibleTargets: List<String>,
    ): String? {
        if (eligibleTargets.isEmpty()) return null
        val normalized = currentTarget.lowercase()
        return if (normalized.isNotBlank() && normalized in eligibleTargets) {
            normalized
        } else {
            pickDefaultTarget(category, sourceFormat, eligibleTargets)
        }
    }

    /**
     * Produces a [CapabilityDecision] directly from a verified [EligibleConversionRoute],
     * preserving route limitations and low-RAM warnings.
     */
    fun decisionForRoute(
        eligibleRoute: EligibleConversionRoute,
        device: DeviceCapabilities,
        options: ConversionOptions = ConversionOptions(),
        fileSizeBytes: Long = 0L,
        sourceDimensions: Dimensions? = null,
        activeHeavyJobs: Int = 0,
    ): CapabilityDecision {
        val route = eligibleRoute.route
        val lowRamNote = buildLowRamWarning(
            category = route.category,
            targetFormat = route.targetFormat,
            device = device,
            options = options,
            fileSizeBytes = fileSizeBytes,
            sourceDimensions = sourceDimensions,
            activeHeavyJobs = activeHeavyJobs,
        )
        val reason = eligibleRoute.warnings.firstOrNull()
            ?: "${route.output.encoderEngine.label} (${route.targetFormat.uppercase()})"
        return CapabilityDecision(
            engine = route.output.encoderEngine,
            status = route.stability,
            reason = reason,
            lowRamWarning = lowRamNote,
            runtimeProbeDetail = "Route: ${route.routeId} • Muxer: ${route.output.requiredMuxer.name}",
        )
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
        if (category == FileCategory.VIDEO && targetFormat !in setOf("wav", "aac", "m4a")) {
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
        "3gp" -> "audio/3gpp"
        "amr" -> "audio/amr-wb"
        else -> "audio/*"
    }
}
