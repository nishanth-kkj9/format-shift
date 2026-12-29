package com.example.mediaengine

import com.example.core.CapabilityCheckResult
import com.example.core.CapabilityPlanner
import com.example.core.ConversionRouteDefinition
import com.example.core.DetectedImageInfo
import com.example.core.DetectedSource
import com.example.core.DetectedTextInfo
import com.example.core.DetectedTrack
import com.example.core.DetectionConfidence
import com.example.core.DeviceCapabilities
import com.example.core.EligibleConversionRoute
import com.example.core.EvidenceLevel
import com.example.core.ExecutorId
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.OutputMuxerKind
import com.example.core.ProbeResult
import com.example.core.RejectedConversionRoute
import com.example.core.RouteRegistry
import com.example.core.RouteRejectionReason
import com.example.core.TrackKind
import com.example.core.ValidatorId
import kotlin.math.max

sealed interface TrackInspectionResult {
    data class Inspected(
        val tracks: List<DetectedTrack>,
        val durationMs: Long?,
    ) : TrackInspectionResult
    data class Damaged(val reason: String) : TrackInspectionResult
    data class Protected(val reason: String) : TrackInspectionResult
    data class AccessDenied(val reason: String) : TrackInspectionResult
    data class Unavailable(val reason: String) : TrackInspectionResult
}

sealed interface ImageInspectionResult {
    data class Decodable(
        val info: DetectedImageInfo,
        val detail: String,
    ) : ImageInspectionResult
    data class Damaged(val reason: String) : ImageInspectionResult
    data class ResourceLimited(val reason: String) : ImageInspectionResult
    data class Unavailable(val reason: String) : ImageInspectionResult
}

sealed interface TextInspectionResult {
    data class Valid(
        val info: DetectedTextInfo,
        val detail: String,
    ) : TextInspectionResult
    data class Damaged(val reason: String) : TextInspectionResult
    data class ResourceLimited(val reason: String) : TextInspectionResult
    data class Unsupported(val reason: String) : TextInspectionResult
}

fun interface MediaTrackInspector {
    fun inspectTracks(): TrackInspectionResult
}

fun interface ImagePreflightInspector {
    fun inspectImage(sourceFormat: String, maxAllowedPixels: Long): ImageInspectionResult
}

fun interface TextPreflightInspector {
    fun inspectText(sourceFormat: String, maxChars: Int): TextInspectionResult
}

/**
 * Pure-Kotlin Phase 3 orchestrator combining Stage 1 content detection, Stage 2 deep source
 * integrity probes (tracks, image sample decode, SVG safe parse, bounded text validation),
 * and Stage 3 exact device/codec/muxer/resource route eligibility checks.
 *
 * Does NOT alter the UI or `CapabilityPlanner` yet (wired in Phase 4).
 */
object SourcePreflight {

    const val CONSTRAINED_RAM_MAX_TEXT_CHARS = 3_000_000
    const val STANDARD_MAX_TEXT_CHARS = 10_000_000
    const val CONSTRAINED_RAM_MAX_IMAGE_PIXELS = 36_000_000L // ~36 MP
    const val STANDARD_MAX_IMAGE_PIXELS = 64_000_000L // ~64 MP

    private const val DEFAULT_TARGET_AUDIO_SAMPLE_RATE = 44100
    private const val DEFAULT_TARGET_AUDIO_CHANNELS = 2
    private const val DEFAULT_TARGET_AUDIO_BITRATE = 192_000
    private const val DEFAULT_TARGET_VIDEO_FPS = 30f

    private val MEDIA_CONTAINERS = setOf(
        "3gp", "mp4", "mov", "webm", "mkv", "ebml",
        "mp3", "wav", "ogg", "aac", "m4a", "flac", "amr",
    )

    fun evaluate(
        stage1Probe: ProbeResult,
        device: DeviceCapabilities,
        codecInspector: CodecCapabilityInspector,
        mediaInspector: MediaTrackInspector? = null,
        imageInspector: ImagePreflightInspector? = null,
        textInspector: TextPreflightInspector? = null,
        candidateRoutes: List<ConversionRouteDefinition> = RouteRegistry.IMPLEMENTED_ROUTES,
    ): ProbeResult {
        // Preserve already-terminal failures from Stage 1 (unknown, unsupported, damaged, denied).
        if (stage1Probe.state.isTerminal) {
            return stage1Probe
        }

        val initialSource = stage1Probe.source
            ?: return ProbeResult(
                state = FileProbeState.UNKNOWN_FORMAT,
                source = null,
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = "Unknown file type — no source evidence available.",
                diagnostics = stage1Probe.diagnostics,
            )

        val fmt = initialSource.containerFormat?.lowercase().orEmpty()
        if (fmt.isEmpty()) {
            return ProbeResult(
                state = FileProbeState.UNKNOWN_FORMAT,
                source = initialSource,
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = "Unknown file type — container format could not be identified.",
                diagnostics = stage1Probe.diagnostics,
            )
        }

        // Global cache headroom preflight check
        val neededCache = max(
            CapabilityPlanner.MIN_CACHE_HEADROOM_BYTES,
            initialSource.fileSizeBytes * 2L + 4L * 1024L * 1024L,
        )
        if (device.freeCacheBytes in 1L until neededCache) {
            return ProbeResult(
                state = FileProbeState.RESOURCE_LIMITED,
                source = initialSource,
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = "Insufficient temporary storage for safe on-device conversion.",
                diagnostics = stage1Probe.diagnostics + "Free cache ${device.freeCacheBytes} < required $neededCache",
            )
        }

        val diagnostics = stage1Probe.diagnostics.toMutableList()
        val isMediaCandidate = fmt in MEDIA_CONTAINERS ||
            initialSource.category == FileCategory.AUDIO ||
            initialSource.category == FileCategory.VIDEO

        val verifiedSource: DetectedSource
        val sourceDurationMs: Long?

        when {
            isMediaCandidate -> {
                if (mediaInspector == null) {
                    return ProbeResult(
                        state = FileProbeState.FAILED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = "Media track inspection is unavailable.",
                        diagnostics = diagnostics + "No MediaTrackInspector supplied",
                    )
                }
                when (val trackResult = mediaInspector.inspectTracks()) {
                    is TrackInspectionResult.Protected -> return ProbeResult(
                        state = FileProbeState.PROTECTED_OR_ENCRYPTED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = trackResult.reason,
                        diagnostics = diagnostics + "Protected/DRM media: ${trackResult.reason}",
                    )
                    is TrackInspectionResult.AccessDenied -> return ProbeResult(
                        state = FileProbeState.ACCESS_DENIED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = trackResult.reason,
                        diagnostics = diagnostics + "Access denied: ${trackResult.reason}",
                    )
                    is TrackInspectionResult.Damaged -> return ProbeResult(
                        state = FileProbeState.DAMAGED_OR_UNREADABLE,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = trackResult.reason,
                        diagnostics = diagnostics + "Damaged media: ${trackResult.reason}",
                    )
                    is TrackInspectionResult.Unavailable -> return ProbeResult(
                        state = FileProbeState.FAILED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = "Could not verify media tracks on this runtime.",
                        diagnostics = diagnostics + "Track inspector unavailable: ${trackResult.reason}",
                    )
                    is TrackInspectionResult.Inspected -> {
                        val hasVideo = trackResult.tracks.any { it.kind == TrackKind.VIDEO }
                        val hasAudio = trackResult.tracks.any { it.kind == TrackKind.AUDIO }
                        if (!hasVideo && !hasAudio) {
                            return ProbeResult(
                                state = FileProbeState.UNSUPPORTED_FORMAT,
                                source = initialSource.copy(
                                    category = null,
                                    detectedFrom = initialSource.detectedFrom + EvidenceLevel.TRACKS_INSPECTED,
                                    confidence = DetectionConfidence.HIGH_PARSED,
                                    tracks = trackResult.tracks,
                                ),
                                eligibleRoutes = emptyList(),
                                rejectedRoutes = emptyList(),
                                userMessage = "Container contains no readable audio or video tracks.",
                                diagnostics = diagnostics + "Inspected ${trackResult.tracks.size} tracks; none are audio/video",
                            )
                        }
                        val resolvedCategory = if (hasVideo) FileCategory.VIDEO else FileCategory.AUDIO
                        sourceDurationMs = trackResult.durationMs
                        diagnostics.add(
                            "Tracks inspected: video=$hasVideo, audio=$hasAudio, total=${trackResult.tracks.size}"
                        )
                        verifiedSource = initialSource.copy(
                            category = resolvedCategory,
                            detectedFrom = initialSource.detectedFrom + EvidenceLevel.TRACKS_INSPECTED,
                            confidence = DetectionConfidence.HIGH_PARSED,
                            tracks = trackResult.tracks,
                        )
                    }
                }
            }

            initialSource.category == FileCategory.IMAGE -> {
                if ((fmt == "heic" || fmt == "heif") && device.apiLevel < 28) {
                    return ProbeResult(
                        state = FileProbeState.UNSUPPORTED_FORMAT,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = "HEIC/HEIF decoding requires Android 9+ (API 28).",
                        diagnostics = diagnostics + "API ${device.apiLevel} < 28 required for HEIC/HEIF",
                    )
                }
                if (imageInspector == null) {
                    return ProbeResult(
                        state = FileProbeState.FAILED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = "Image decode inspection is unavailable.",
                        diagnostics = diagnostics + "No ImagePreflightInspector supplied",
                    )
                }
                val maxPixels = if (device.isConstrainedRamDevice) {
                    CONSTRAINED_RAM_MAX_IMAGE_PIXELS
                } else {
                    STANDARD_MAX_IMAGE_PIXELS
                }
                when (val imgResult = imageInspector.inspectImage(fmt, maxPixels)) {
                    is ImageInspectionResult.Damaged -> return ProbeResult(
                        state = FileProbeState.DAMAGED_OR_UNREADABLE,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = imgResult.reason,
                        diagnostics = diagnostics + "Damaged image: ${imgResult.reason}",
                    )
                    is ImageInspectionResult.ResourceLimited -> return ProbeResult(
                        state = FileProbeState.RESOURCE_LIMITED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = imgResult.reason,
                        diagnostics = diagnostics + "Image resource limit: ${imgResult.reason}",
                    )
                    is ImageInspectionResult.Unavailable -> return ProbeResult(
                        state = FileProbeState.FAILED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = "Could not verify image decodability on this runtime.",
                        diagnostics = diagnostics + "Image inspector unavailable: ${imgResult.reason}",
                    )
                    is ImageInspectionResult.Decodable -> {
                        if (!imgResult.info.decodeSamplePassed || imgResult.info.width <= 0 || imgResult.info.height <= 0) {
                            return ProbeResult(
                                state = FileProbeState.DAMAGED_OR_UNREADABLE,
                                source = initialSource.copy(imageInfo = imgResult.info),
                                eligibleRoutes = emptyList(),
                                rejectedRoutes = emptyList(),
                                userMessage = "Image failed sample decode validation.",
                                diagnostics = diagnostics + "Bounds alone do not prove decodability",
                            )
                        }
                        sourceDurationMs = null
                        diagnostics.add("Image verified: ${imgResult.detail}")
                        verifiedSource = initialSource.copy(
                            detectedFrom = initialSource.detectedFrom + setOf(
                                EvidenceLevel.STRUCTURE_PARSED,
                                EvidenceLevel.SOURCE_DECODE_SAMPLE_PASSED,
                            ),
                            confidence = DetectionConfidence.CONFIRMED_DECODABLE,
                            imageInfo = imgResult.info,
                        )
                    }
                }
            }

            initialSource.category == FileCategory.DATA || initialSource.category == FileCategory.DOCUMENT -> {
                if (textInspector == null) {
                    return ProbeResult(
                        state = FileProbeState.FAILED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = "Text structure inspection is unavailable.",
                        diagnostics = diagnostics + "No TextPreflightInspector supplied",
                    )
                }
                val maxChars = if (device.isConstrainedRamDevice) {
                    CONSTRAINED_RAM_MAX_TEXT_CHARS
                } else {
                    STANDARD_MAX_TEXT_CHARS
                }
                when (val txtResult = textInspector.inspectText(fmt, maxChars)) {
                    is TextInspectionResult.Damaged -> return ProbeResult(
                        state = FileProbeState.DAMAGED_OR_UNREADABLE,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = txtResult.reason,
                        diagnostics = diagnostics + "Damaged text: ${txtResult.reason}",
                    )
                    is TextInspectionResult.ResourceLimited -> return ProbeResult(
                        state = FileProbeState.RESOURCE_LIMITED,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = txtResult.reason,
                        diagnostics = diagnostics + "Text limit: ${txtResult.reason}",
                    )
                    is TextInspectionResult.Unsupported -> return ProbeResult(
                        state = FileProbeState.UNSUPPORTED_FORMAT,
                        source = initialSource,
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = txtResult.reason,
                        diagnostics = diagnostics + "Unsupported text: ${txtResult.reason}",
                    )
                    is TextInspectionResult.Valid -> {
                        sourceDurationMs = null
                        diagnostics.add("Text verified: ${txtResult.detail}")
                        val newEvidence = buildSet {
                            addAll(initialSource.detectedFrom)
                            add(EvidenceLevel.TEXT_CONTENT_VERIFIED)
                            if (txtResult.info.structureVerified) add(EvidenceLevel.STRUCTURE_PARSED)
                        }
                        verifiedSource = initialSource.copy(
                            detectedFrom = newEvidence,
                            confidence = if (txtResult.info.structureVerified) {
                                DetectionConfidence.HIGH_PARSED
                            } else {
                                DetectionConfidence.MEDIUM_SIGNATURE
                            },
                            textInfo = txtResult.info,
                        )
                    }
                }
            }

            else -> return ProbeResult(
                state = FileProbeState.UNKNOWN_FORMAT,
                source = initialSource,
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = "Unknown file type — no preflight path available.",
                diagnostics = diagnostics,
            )
        }

        // Stage 3: Evaluate matching routes strictly against inspected source + exact device capabilities.
        val resolvedCategory = verifiedSource.category!!
        val matchingRoutes = candidateRoutes.filter { route ->
            route.category == resolvedCategory && fmt in route.acceptedSourceFormats
        }

        val eligible = mutableListOf<EligibleConversionRoute>()
        val rejected = mutableListOf<RejectedConversionRoute>()

        for (route in matchingRoutes) {
            val reasons = mutableListOf<RouteRejectionReason>()
            val details = mutableListOf<String>()
            val warnings = mutableListOf<String>()

            if (route.executorId == ExecutorId.NOT_IMPLEMENTED) {
                reasons.add(RouteRejectionReason.MISSING_EXECUTOR)
                details.add("No executor implemented")
            }
            if (route.validatorId == ValidatorId.NOT_IMPLEMENTED) {
                reasons.add(RouteRejectionReason.MISSING_VALIDATOR)
                details.add("No validator implemented")
            }
            if (device.apiLevel < route.input.minApiLevel || device.apiLevel < route.output.minApiLevel) {
                reasons.add(RouteRejectionReason.UNSUPPORTED_API_LEVEL)
                details.add("Requires API ${max(route.input.minApiLevel, route.output.minApiLevel)}+; device is API ${device.apiLevel}")
            }

            // Track presence requirements (never treat null/unknown as confirmed yes!)
            if (route.input.requiresVideoTrack && verifiedSource.sourceHasVideo != true) {
                reasons.add(RouteRejectionReason.MISSING_VIDEO_TRACK)
                details.add("Source does not contain a confirmed video track")
            }
            if (route.input.requiresAudioTrack && verifiedSource.sourceHasAudio != true) {
                reasons.add(RouteRejectionReason.MISSING_AUDIO_TRACK)
                details.add("Source does not contain a confirmed audio track")
            }

            // Resource limits
            val limits = route.resourceLimits
            if (limits.maxFileSizeBytes != null && verifiedSource.fileSizeBytes > limits.maxFileSizeBytes) {
                reasons.add(RouteRejectionReason.RESOURCE_LIMIT_EXCEEDED)
                details.add("File size ${verifiedSource.fileSizeBytes} exceeds route limit ${limits.maxFileSizeBytes}")
            }
            if (limits.maxDurationMs != null && sourceDurationMs != null && sourceDurationMs > limits.maxDurationMs) {
                warnings.add("Clip will be bounded to ${limits.maxDurationMs / 1000}s for ${route.targetFormat.uppercase()} output.")
            }
            val imgInfo = verifiedSource.imageInfo
            if (imgInfo != null) {
                val pixels = imgInfo.width.toLong() * imgInfo.height.toLong()
                if (limits.maxInputPixels != null && pixels > limits.maxInputPixels) {
                    reasons.add(RouteRejectionReason.RESOURCE_LIMIT_EXCEEDED)
                    details.add("Image pixels $pixels exceed limit ${limits.maxInputPixels}")
                }
                if (device.isConstrainedRamDevice && limits.constrainedRamMaxPixels != null && pixels > limits.constrainedRamMaxPixels) {
                    warnings.add("High-resolution image will be downsampled for low-RAM safety.")
                }
            }
            val txtInfo = verifiedSource.textInfo
            if (limits.maxInputChars != null && txtInfo?.charCount != null && txtInfo.charCount > limits.maxInputChars) {
                reasons.add(RouteRejectionReason.RESOURCE_LIMIT_EXCEEDED)
                details.add("Text length ${txtInfo.charCount} exceeds route limit ${limits.maxInputChars}")
            }
            if (device.freeCacheBytes in 1L until limits.minCacheHeadroomBytes) {
                reasons.add(RouteRejectionReason.INSUFFICIENT_STORAGE)
                details.add("Insufficient cache headroom")
            }

            // Exact input decoder check for required media tracks
            if (route.input.requiresVideoTrack && verifiedSource.sourceHasVideo == true) {
                val videoTrack = verifiedSource.tracks.first { it.kind == TrackKind.VIDEO }
                val check = codecInspector.checkDecoder(videoTrack)
                when (check) {
                    CapabilityCheckResult.UNSUPPORTED -> {
                        reasons.add(RouteRejectionReason.MISSING_INPUT_DECODER)
                        details.add("No decoder supports video track ${videoTrack.mime} (${videoTrack.width}x${videoTrack.height})")
                    }
                    CapabilityCheckResult.UNKNOWN -> {
                        reasons.add(RouteRejectionReason.UNKNOWN_CAPABILITY)
                        details.add("Decoder support could not be confirmed for ${videoTrack.mime}")
                    }
                    CapabilityCheckResult.SUPPORTED -> Unit
                }
                // If converting video->mp4 and source has an audio track, verify audio decoder too.
                if (route.targetFormat == "mp4" && verifiedSource.sourceHasAudio == true) {
                    val audioTrack = verifiedSource.tracks.first { it.kind == TrackKind.AUDIO }
                    when (codecInspector.checkDecoder(audioTrack)) {
                        CapabilityCheckResult.UNSUPPORTED -> {
                            reasons.add(RouteRejectionReason.MISSING_INPUT_DECODER)
                            details.add("No decoder supports audio track ${audioTrack.mime}")
                        }
                        CapabilityCheckResult.UNKNOWN -> {
                            reasons.add(RouteRejectionReason.UNKNOWN_CAPABILITY)
                            details.add("Decoder support could not be confirmed for audio track ${audioTrack.mime}")
                        }
                        CapabilityCheckResult.SUPPORTED -> Unit
                    }
                }
            }
            if (route.input.requiresAudioTrack && verifiedSource.sourceHasAudio == true) {
                val audioTrack = verifiedSource.tracks.first { it.kind == TrackKind.AUDIO }
                when (codecInspector.checkDecoder(audioTrack)) {
                    CapabilityCheckResult.UNSUPPORTED -> {
                        reasons.add(RouteRejectionReason.MISSING_INPUT_DECODER)
                        details.add("No decoder supports audio track ${audioTrack.mime}")
                    }
                    CapabilityCheckResult.UNKNOWN -> {
                        reasons.add(RouteRejectionReason.UNKNOWN_CAPABILITY)
                        details.add("Decoder support could not be confirmed for ${audioTrack.mime}")
                    }
                    CapabilityCheckResult.SUPPORTED -> Unit
                }
            }

            // Output encoder check (exact parameters when known; silent video skips AAC encoder requirement)
            val videoTrack = verifiedSource.tracks.firstOrNull { it.kind == TrackKind.VIDEO }
            val audioTrack = verifiedSource.tracks.firstOrNull { it.kind == TrackKind.AUDIO }
            for (encMime in route.output.requiredEncoderMimes) {
                if (route.targetFormat == "mp4" && encMime.startsWith("audio/") && verifiedSource.sourceHasAudio == false) {
                    continue
                }
                val encCheck = if (encMime.startsWith("video/")) {
                    codecInspector.checkEncoder(
                        mime = encMime,
                        width = videoTrack?.width,
                        height = videoTrack?.height,
                        frameRate = videoTrack?.frameRate ?: DEFAULT_TARGET_VIDEO_FPS,
                    )
                } else {
                    codecInspector.checkEncoder(
                        mime = encMime,
                        sampleRate = audioTrack?.sampleRate ?: DEFAULT_TARGET_AUDIO_SAMPLE_RATE,
                        channelCount = (audioTrack?.channelCount ?: DEFAULT_TARGET_AUDIO_CHANNELS).coerceIn(1, 2),
                        bitrate = DEFAULT_TARGET_AUDIO_BITRATE,
                    )
                }
                when (encCheck) {
                    CapabilityCheckResult.UNSUPPORTED -> {
                        reasons.add(RouteRejectionReason.MISSING_OUTPUT_ENCODER)
                        details.add("No encoder supports output $encMime")
                    }
                    CapabilityCheckResult.UNKNOWN -> {
                        reasons.add(RouteRejectionReason.UNKNOWN_CAPABILITY)
                        details.add("Encoder support could not be confirmed for $encMime")
                    }
                    CapabilityCheckResult.SUPPORTED -> Unit
                }
            }

            // Output muxer check
            when (codecInspector.checkMuxer(route.output.requiredMuxer, device.apiLevel)) {
                CapabilityCheckResult.UNSUPPORTED -> {
                    reasons.add(RouteRejectionReason.MISSING_OUTPUT_MUXER)
                    details.add("Muxer ${route.output.requiredMuxer} is unavailable on API ${device.apiLevel}")
                }
                CapabilityCheckResult.UNKNOWN -> {
                    reasons.add(RouteRejectionReason.UNKNOWN_CAPABILITY)
                    details.add("Muxer ${route.output.requiredMuxer} availability is unknown")
                }
                CapabilityCheckResult.SUPPORTED -> Unit
            }

            if (reasons.isEmpty() && route.isFullyImplemented) {
                eligible.add(
                    EligibleConversionRoute(
                        route = route,
                        verifiedBy = verifiedSource.detectedFrom,
                        warnings = warnings + route.limitations,
                    )
                )
            } else {
                rejected.add(
                    RejectedConversionRoute(
                        routeId = route.routeId,
                        targetFormat = route.targetFormat,
                        reasons = reasons.distinct(),
                        detail = details.joinToString("; ").ifBlank { "Route unavailable." },
                    )
                )
            }
        }

        val finalState = when {
            eligible.isNotEmpty() -> FileProbeState.READY
            rejected.isNotEmpty() && rejected.all {
                it.reasons.all { r -> r == RouteRejectionReason.RESOURCE_LIMIT_EXCEEDED || r == RouteRejectionReason.INSUFFICIENT_STORAGE }
            } -> FileProbeState.RESOURCE_LIMITED
            else -> FileProbeState.UNSUPPORTED_FORMAT
        }

        val userMessage = when (finalState) {
            FileProbeState.READY -> {
                if (verifiedSource.extensionMismatch) {
                    "File content looks like ${fmt.uppercase()}, but the name ends in .${verifiedSource.extensionHint}."
                } else {
                    "Ready — ${eligible.size} compatible output(s) verified for this device."
                }
            }
            FileProbeState.RESOURCE_LIMITED ->
                "This file exceeds current device storage or memory safety limits."
            else ->
                "Recognized, but no compatible conversion is available on this device."
        }

        return ProbeResult(
            state = finalState,
            source = verifiedSource,
            eligibleRoutes = eligible,
            rejectedRoutes = rejected,
            userMessage = userMessage,
            diagnostics = diagnostics,
        )
    }
}
