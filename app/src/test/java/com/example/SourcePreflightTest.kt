package com.example

import com.example.core.CapabilityCheckResult
import com.example.core.DetectedImageInfo
import com.example.core.DetectedSource
import com.example.core.DetectedTextInfo
import com.example.core.DetectedTrack
import com.example.core.DeviceCapabilities
import com.example.core.EvidenceLevel
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.OutputMuxerKind
import com.example.core.ProbeResult
import com.example.core.RouteRejectionReason
import com.example.core.TrackKind
import com.example.mediaengine.CodecCapabilityInspector
import com.example.mediaengine.DeviceCodecProbe
import com.example.mediaengine.ImageInspectionResult
import com.example.mediaengine.SourcePreflight
import com.example.mediaengine.TextInspectionResult
import com.example.mediaengine.TrackInspectionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcePreflightTest {

    private fun baseDevice(
        apiLevel: Int = 30,
        totalRamBytes: Long = 6_000_000_000L,
        isLowRam: Boolean = false,
        freeCacheBytes: Long = 2L * 1024L * 1024L * 1024L,
        decoderMimes: Set<String> = setOf("video/avc", "audio/mp4a-latm", "audio/mpeg"),
        encoderMimes: Set<String> = setOf("video/avc", "audio/mp4a-latm"),
    ) = DeviceCapabilities(
        apiLevel = apiLevel,
        totalRamBytes = totalRamBytes,
        isLowRamDevice = isLowRam,
        freeCacheBytes = freeCacheBytes,
        decoderMimes = decoderMimes,
        encoderMimes = encoderMimes,
        supportedAbis = listOf("arm64-v8a"),
    )

    private fun fakeCodecInspector(
        decoder: (DetectedTrack) -> CapabilityCheckResult = { CapabilityCheckResult.SUPPORTED },
        encoder: (String) -> CapabilityCheckResult = { CapabilityCheckResult.SUPPORTED },
        muxerCheck: (OutputMuxerKind, Int) -> CapabilityCheckResult = { m, _ ->
            if (m == OutputMuxerKind.NONE) CapabilityCheckResult.UNSUPPORTED else CapabilityCheckResult.SUPPORTED
        },
    ) = object : CodecCapabilityInspector {
        override fun checkDecoder(track: DetectedTrack) = decoder(track)
        override fun checkEncoder(
            mime: String,
            width: Int?,
            height: Int?,
            frameRate: Float?,
            sampleRate: Int?,
            channelCount: Int?,
            bitrate: Int?,
            profile: Int?,
            level: Int?,
        ) = encoder(mime)
        override fun checkMuxer(muxer: OutputMuxerKind, apiLevel: Int) = muxerCheck(muxer, apiLevel)
    }

    private fun stage1Recognized(
        containerFormat: String,
        category: FileCategory? = null,
        sizeBytes: Long = 100_000L,
        extHint: String = containerFormat,
    ) = ProbeResult(
        state = FileProbeState.RECOGNIZED,
        source = DetectedSource(
            category = category,
            containerFormat = containerFormat,
            canonicalMime = null,
            extensionHint = extHint,
            detectedFrom = setOf(EvidenceLevel.EXTENSION_HINT, EvidenceLevel.MAGIC_SIGNATURE),
            fileSizeBytes = sizeBytes,
        ),
        eligibleRoutes = emptyList(),
        rejectedRoutes = emptyList(),
        userMessage = "Recognized",
    )

    @Test
    fun silentVideo_producesNoAudioExtractionRoutes_andStillAllowsVideoRoutes() {
        val videoOnly = listOf(
            DetectedTrack(0, "video/avc", TrackKind.VIDEO, durationUs = 4_000_000L, width = 1280, height = 720, frameRate = 30f)
        )
        val result = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("mp4", category = null),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(),
            mediaInspector = { TrackInspectionResult.Inspected(videoOnly, durationMs = 4000L) },
        )
        assertEquals(FileProbeState.READY, result.state)
        assertEquals(FileCategory.VIDEO, result.source?.category)
        assertEquals(false, result.source?.sourceHasAudio)
        val targets = result.eligibleRoutes.map { it.route.targetFormat }.toSet()
        assertEquals(setOf("mp4", "gif"), targets)
        val rejectedTargets = result.rejectedRoutes.associateBy { it.targetFormat }
        assertTrue(RouteRejectionReason.MISSING_AUDIO_TRACK in rejectedTargets["wav"]!!.reasons)
        assertTrue(RouteRejectionReason.MISSING_AUDIO_TRACK in rejectedTargets["m4a"]!!.reasons)
        assertTrue(RouteRejectionReason.MISSING_AUDIO_TRACK in rejectedTargets["aac"]!!.reasons)
    }

    @Test
    fun audioOnly3gp_resolvesToAudioAndProducesNoVideoOrGifRoutes() {
        val audioOnly = listOf(
            DetectedTrack(0, "audio/mp4a-latm", TrackKind.AUDIO, durationUs = 5_000_000L, sampleRate = 44100, channelCount = 2)
        )
        val result = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("3gp", category = null),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(),
            mediaInspector = { TrackInspectionResult.Inspected(audioOnly, durationMs = 5000L) },
        )
        assertEquals(FileProbeState.READY, result.state)
        assertEquals(FileCategory.AUDIO, result.source?.category)
        assertEquals(true, result.source?.sourceHasAudio)
        assertEquals(false, result.source?.sourceHasVideo)
        val targets = result.eligibleRoutes.map { it.route.targetFormat }.toSet()
        assertEquals(setOf("wav", "m4a", "aac"), targets)
        assertFalse("gif" in targets)
        assertFalse("mp4" in targets)
    }

    @Test
    fun threeGpWithVideoAndAudio_resolvesToVideoWithBothVideoAndAudioExtractRoutes() {
        val avTracks = listOf(
            DetectedTrack(0, "video/avc", TrackKind.VIDEO, width = 640, height = 480, frameRate = 24f),
            DetectedTrack(1, "audio/mp4a-latm", TrackKind.AUDIO, sampleRate = 44100, channelCount = 2),
        )
        val result = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("3gp", category = null),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(),
            mediaInspector = { TrackInspectionResult.Inspected(avTracks, durationMs = 3000L) },
        )
        assertEquals(FileProbeState.READY, result.state)
        assertEquals(FileCategory.VIDEO, result.source?.category)
        assertEquals(setOf("mp4", "gif", "wav", "m4a", "aac"), result.eligibleRoutes.map { it.route.targetFormat }.toSet())
    }

    @Test
    fun unknownHasAudioOrUnavailableMediaInspector_neverAssumesAudioExistsOrReady() {
        val result = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("mp4", category = null),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(),
            mediaInspector = { TrackInspectionResult.Unavailable("host JVM") },
        )
        assertEquals(FileProbeState.FAILED, result.state)
        assertNull(result.source?.sourceHasAudio)
        assertTrue(result.eligibleRoutes.isEmpty())
    }

    @Test
    fun mimeInventoryAloneIsNotProof_exactCodecRejectionOrUnknownHidesRoute() {
        val avTracks = listOf(
            DetectedTrack(0, "video/avc", TrackKind.VIDEO, width = 3840, height = 2160, frameRate = 60f, profile = 8, level = 51),
            DetectedTrack(1, "audio/mp4a-latm", TrackKind.AUDIO, sampleRate = 48000, channelCount = 2),
        )
        // Device MIME inventory *lists* video/avc, but exact format check says UNSUPPORTED for 4K60 profile!
        val result = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("mp4", category = null),
            device = baseDevice(decoderMimes = setOf("video/avc", "audio/mp4a-latm"), encoderMimes = setOf("video/avc", "audio/mp4a-latm")),
            codecInspector = fakeCodecInspector(
                decoder = { t ->
                    if (t.kind == TrackKind.VIDEO) CapabilityCheckResult.UNSUPPORTED else CapabilityCheckResult.SUPPORTED
                }
            ),
            mediaInspector = { TrackInspectionResult.Inspected(avTracks, durationMs = 5000L) },
        )
        assertEquals(FileProbeState.READY, result.state)
        val targets = result.eligibleRoutes.map { it.route.targetFormat }.toSet()
        assertEquals(setOf("wav", "m4a", "aac"), targets)
        assertFalse("mp4" in targets)
        assertFalse("gif" in targets)
        val mp4Rejected = result.rejectedRoutes.first { it.targetFormat == "mp4" }
        assertTrue(RouteRejectionReason.MISSING_INPUT_DECODER in mp4Rejected.reasons)

        // Exact check returning UNKNOWN must ALSO block route!
        val unknownRes = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("mp4", category = null),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(decoder = { CapabilityCheckResult.UNKNOWN }),
            mediaInspector = { TrackInspectionResult.Inspected(avTracks, durationMs = 5000L) },
        )
        assertEquals(FileProbeState.UNSUPPORTED_FORMAT, unknownRes.state)
        assertTrue(unknownRes.eligibleRoutes.isEmpty())
        assertTrue(unknownRes.rejectedRoutes.all { RouteRejectionReason.UNKNOWN_CAPABILITY in it.reasons })
    }

    @Test
    fun missingEncoderAndMissingMuxer_removeTargetWithExplicitReasons() {
        val avTracks = listOf(
            DetectedTrack(0, "video/avc", TrackKind.VIDEO, width = 1280, height = 720, frameRate = 30f),
            DetectedTrack(1, "audio/mp4a-latm", TrackKind.AUDIO, sampleRate = 44100, channelCount = 2),
        )
        val result = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("mp4", category = null),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(
                encoder = { mime -> if (mime == "audio/mp4a-latm") CapabilityCheckResult.UNSUPPORTED else CapabilityCheckResult.SUPPORTED },
                muxerCheck = { m, _ -> if (m == OutputMuxerKind.MEDIA3_MP4_DEFAULT) CapabilityCheckResult.UNSUPPORTED else CapabilityCheckResult.SUPPORTED },
            ),
            mediaInspector = { TrackInspectionResult.Inspected(avTracks, durationMs = 5000L) },
        )
        val targets = result.eligibleRoutes.map { it.route.targetFormat }.toSet()
        assertEquals(setOf("gif", "wav"), targets)
        assertTrue(RouteRejectionReason.MISSING_OUTPUT_MUXER in result.rejectedRoutes.first { it.targetFormat == "mp4" }.reasons)
        assertTrue(RouteRejectionReason.MISSING_OUTPUT_ENCODER in result.rejectedRoutes.first { it.targetFormat == "m4a" }.reasons)
        assertTrue(RouteRejectionReason.MISSING_OUTPUT_ENCODER in result.rejectedRoutes.first { it.targetFormat == "aac" }.reasons)
    }

    @Test
    fun mediaContainerWithoutAudioOrVideoTracks_isUnsupported() {
        val subtitleOnly = listOf(DetectedTrack(0, "text/vtt", TrackKind.SUBTITLE))
        val result = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("mp4", category = null),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(),
            mediaInspector = { TrackInspectionResult.Inspected(subtitleOnly, durationMs = 2000L) },
        )
        assertEquals(FileProbeState.UNSUPPORTED_FORMAT, result.state)
        assertTrue(result.eligibleRoutes.isEmpty())
    }

    @Test
    fun mediaInspectorFailures_mapDistinctlyToProtectedAccessDeniedAndDamaged() {
        val prot = SourcePreflight.evaluate(
            stage1Recognized("mp4"), baseDevice(), fakeCodecInspector(),
            mediaInspector = { TrackInspectionResult.Protected("DRM encrypted") },
        )
        assertEquals(FileProbeState.PROTECTED_OR_ENCRYPTED, prot.state)

        val denied = SourcePreflight.evaluate(
            stage1Recognized("mp4"), baseDevice(), fakeCodecInspector(),
            mediaInspector = { TrackInspectionResult.AccessDenied("Revoked permission") },
        )
        assertEquals(FileProbeState.ACCESS_DENIED, denied.state)

        val damaged = SourcePreflight.evaluate(
            stage1Recognized("mp4"), baseDevice(), fakeCodecInspector(),
            mediaInspector = { TrackInspectionResult.Damaged("Corrupt moov atom") },
        )
        assertEquals(FileProbeState.DAMAGED_OR_UNREADABLE, damaged.state)
    }

    @Test
    fun imagePreflight_requiresActualSampleDecodeAndEnforcesHeicApi28() {
        // Bounds-only (decodeSamplePassed = false) MUST fail!
        val boundsOnly = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("png", category = FileCategory.IMAGE),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(),
            imageInspector = { _, _ ->
                ImageInspectionResult.Decodable(
                    info = DetectedImageInfo(width = 800, height = 600, decodeSamplePassed = false),
                    detail = "bounds only",
                )
            },
        )
        assertEquals(FileProbeState.DAMAGED_OR_UNREADABLE, boundsOnly.state)
        assertTrue(boundsOnly.eligibleRoutes.isEmpty())

        // Actual sample decode passed -> READY
        val validPng = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("png", category = FileCategory.IMAGE),
            device = baseDevice(),
            codecInspector = fakeCodecInspector(),
            imageInspector = { _, _ ->
                ImageInspectionResult.Decodable(
                    info = DetectedImageInfo(width = 800, height = 600, hasAlpha = true, decodeSamplePassed = true),
                    detail = "decoded 400x300 sample",
                )
            },
        )
        assertEquals(FileProbeState.READY, validPng.state)
        assertTrue(EvidenceLevel.SOURCE_DECODE_SAMPLE_PASSED in validPng.source!!.detectedFrom)
        assertTrue(validPng.eligibleRoutes.isNotEmpty())

        // HEIC on API 26 -> UNSUPPORTED_FORMAT
        val heicApi26 = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("heic", category = FileCategory.IMAGE),
            device = baseDevice(apiLevel = 26),
            codecInspector = fakeCodecInspector(),
            imageInspector = { _, _ ->
                ImageInspectionResult.Decodable(DetectedImageInfo(100, 100, decodeSamplePassed = true), "ok")
            },
        )
        assertEquals(FileProbeState.UNSUPPORTED_FORMAT, heicApi26.state)
        assertTrue(heicApi26.eligibleRoutes.isEmpty())
    }

    @Test
    fun resourceLimits_enforceCacheHeadroomAndLowRamTextBounds() {
        val lowCache = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("png", category = FileCategory.IMAGE, sizeBytes = 20L * 1024L * 1024L),
            device = baseDevice(freeCacheBytes = 4L * 1024L * 1024L),
            codecInspector = fakeCodecInspector(),
            imageInspector = { _, _ ->
                ImageInspectionResult.Decodable(DetectedImageInfo(100, 100, decodeSamplePassed = true), "ok")
            },
        )
        assertEquals(FileProbeState.RESOURCE_LIMITED, lowCache.state)

        var seenMaxChars = 0
        val txtResult = SourcePreflight.evaluate(
            stage1Probe = stage1Recognized("json", category = FileCategory.DATA),
            device = baseDevice(totalRamBytes = 3_000_000_000L, isLowRam = true),
            codecInspector = fakeCodecInspector(),
            textInspector = { _, maxChars ->
                seenMaxChars = maxChars
                TextInspectionResult.Valid(
                    DetectedTextInfo("UTF-8", true, charCount = 120, lineCount = 5, structureVerified = true),
                    "ok",
                )
            },
        )
        assertEquals(SourcePreflight.CONSTRAINED_RAM_MAX_TEXT_CHARS, seenMaxChars)
        assertEquals(FileProbeState.READY, txtResult.state)
    }

    @Test
    fun media3MuxerCheck_distinguishesDefaultMp4FromUnsupportedWebmAndOgg() {
        assertEquals(CapabilityCheckResult.SUPPORTED, DeviceCodecProbe.checkMedia3TargetMuxer("mp4", 30))
        assertEquals(CapabilityCheckResult.SUPPORTED, DeviceCodecProbe.checkMedia3TargetMuxer("m4a", 30))
        assertEquals(CapabilityCheckResult.SUPPORTED, DeviceCodecProbe.checkMedia3TargetMuxer("aac", 30))
        assertEquals(CapabilityCheckResult.SUPPORTED, DeviceCodecProbe.checkMedia3TargetMuxer("wav", 30))
        assertEquals(CapabilityCheckResult.SUPPORTED, DeviceCodecProbe.checkMedia3TargetMuxer("gif", 30))
        assertEquals(CapabilityCheckResult.UNSUPPORTED, DeviceCodecProbe.checkMedia3TargetMuxer("webm", 30))
        assertEquals(CapabilityCheckResult.UNSUPPORTED, DeviceCodecProbe.checkMedia3TargetMuxer("ogg", 30))
        assertEquals(CapabilityCheckResult.UNSUPPORTED, DeviceCodecProbe.checkMedia3TargetMuxer("mkv", 30))
    }
}
