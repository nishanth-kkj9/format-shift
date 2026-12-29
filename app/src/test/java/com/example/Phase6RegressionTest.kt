package com.example

import com.example.core.CapabilityCheckResult
import com.example.core.CapabilityPlanner
import com.example.core.ConversionRegistry
import com.example.core.DetectedImageInfo
import com.example.core.DetectedSource
import com.example.core.DetectedTextInfo
import com.example.core.DetectedTrack
import com.example.core.DeviceCapabilities
import com.example.core.EngineType
import com.example.core.EvidenceLevel
import com.example.core.ExecutorId
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.OutputMuxerKind
import com.example.core.ProbeResult
import com.example.core.RouteRegistry
import com.example.core.RouteRejectionReason
import com.example.core.TrackKind
import com.example.core.ValidatorId
import com.example.mediaengine.CodecCapabilityInspector
import com.example.mediaengine.FormatDetector
import com.example.mediaengine.ImageInspectionResult
import com.example.mediaengine.SourcePreflight
import com.example.mediaengine.TextInspectionResult
import com.example.mediaengine.TrackInspectionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 6 regression suite completing Section 7.1 detection fixtures, Section 7.2 positive/negative
 * route-planner rules, and RouteRegistry/Executor/Validator/CapabilityPlanner consistency checks.
 */
class Phase6RegressionTest {

    private fun padTo(bytes: ByteArray, size: Int): ByteArray =
        if (bytes.size >= size) bytes else bytes + ByteArray(size - bytes.size)

    private fun capableDevice(
        apiLevel: Int = 35,
        freeCacheBytes: Long = 2L * 1024L * 1024L * 1024L,
        isLowRam: Boolean = false,
        decoderMimes: Set<String> = setOf(
            "audio/mpeg",
            "audio/raw",
            "audio/vorbis",
            "audio/opus",
            "audio/mp4a-latm",
            "audio/flac",
            "audio/3gpp",
            "audio/amr-wb",
            "video/avc",
            "video/hevc",
            "video/x-vnd.on2.vp9",
        ),
        encoderMimes: Set<String> = setOf("audio/mp4a-latm", "video/avc"),
    ) = DeviceCapabilities(
        apiLevel = apiLevel,
        totalRamBytes = if (isLowRam) 2_000_000_000L else 6_000_000_000L,
        isLowRamDevice = isLowRam,
        freeCacheBytes = freeCacheBytes,
        decoderMimes = decoderMimes,
        encoderMimes = encoderMimes,
        supportedAbis = listOf("arm64-v8a"),
    )

    private fun inspector(
        decoder: (DetectedTrack) -> CapabilityCheckResult = { CapabilityCheckResult.SUPPORTED },
        encoder: (String) -> CapabilityCheckResult = { CapabilityCheckResult.SUPPORTED },
        muxer: (OutputMuxerKind, Int) -> CapabilityCheckResult = { kind, _ ->
            if (kind == OutputMuxerKind.NONE) CapabilityCheckResult.UNSUPPORTED else CapabilityCheckResult.SUPPORTED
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
        override fun checkMuxer(muxer: OutputMuxerKind, apiLevel: Int) = muxer(muxer, apiLevel)
    }

    // ---- Section 7.1 Detection Fixture Corpus ----

    @Test
    fun corpus_validSignaturesRecognizedForAllSupportedFormats_neverImmediatelyReady() {
        val fixtures = listOf(
            Triple("a.png", padTo(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), 33), "png" to FileCategory.IMAGE),
            Triple("b.jpg", padTo(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()), 24), "jpg" to FileCategory.IMAGE),
            Triple("c.webp", padTo("RIFF\u0020\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.US_ASCII), 24), "webp" to FileCategory.IMAGE),
            Triple("d.gif", padTo("GIF89a\u0001\u0000\u0001\u0000\u0000\u0000\u0000;".toByteArray(Charsets.ISO_8859_1), 16), "gif" to FileCategory.IMAGE),
            Triple("e.svg", """<svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"></svg>""".toByteArray(Charsets.UTF_8), "svg" to FileCategory.IMAGE),
            Triple("f.wav", padTo("RIFF\u0024\u0000\u0000\u0000WAVEfmt ".toByteArray(Charsets.US_ASCII), 44), "wav" to FileCategory.AUDIO),
            Triple("g.mp3", padTo(byteArrayOf(0x49, 0x44, 0x33, 0x04, 0x00, 0x00, 0x00, 0x00, 0x00, 0x10), 32), "mp3" to FileCategory.AUDIO),
            Triple("h.flac", padTo("fLaC\u0000\u0000\u0000\u0022".toByteArray(Charsets.US_ASCII), 42), "flac" to FileCategory.AUDIO),
            Triple("i.ogg", padTo("OggS\u0000\u0002".toByteArray(Charsets.US_ASCII), 32), "ogg" to FileCategory.AUDIO),
            Triple("j.mp4", padTo("\u0000\u0000\u0000\u0018ftypisom\u0000\u0000\u0002\u0000isom".toByteArray(Charsets.US_ASCII), 24), "mp4" to null),
            Triple("k.3gp", padTo("\u0000\u0000\u0000\u0018ftyp3gp4\u0000\u0000\u0002\u00003gp4".toByteArray(Charsets.US_ASCII), 24), "3gp" to null),
            Triple("l.webm", byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + "webm".toByteArray(Charsets.US_ASCII) + ByteArray(16), "webm" to null),
            Triple("m.mkv", byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + "matroska".toByteArray(Charsets.US_ASCII) + ByteArray(16), "mkv" to null),
            Triple("n.json", """{"k":"v"}""".toByteArray(Charsets.UTF_8), "json" to FileCategory.DATA),
            Triple("o.csv", "a,b\n1,2\n".toByteArray(Charsets.UTF_8), "csv" to FileCategory.DATA),
            Triple("p.tsv", "a\tb\n1\t2\n".toByteArray(Charsets.UTF_8), "tsv" to FileCategory.DATA),
            Triple("q.txt", "Plain UTF-8 notes".toByteArray(Charsets.UTF_8), "txt" to FileCategory.DOCUMENT),
            Triple("r.md", "# Title\n\nParagraph text".toByteArray(Charsets.UTF_8), "md" to FileCategory.DOCUMENT),
            Triple("s.html", "<!DOCTYPE html><html><body>Hi</body></html>".toByteArray(Charsets.UTF_8), "html" to FileCategory.DOCUMENT),
        )

        fixtures.forEach { (name, bytes, expected) ->
            val (fmt, cat) = expected
            val probe = FormatDetector.inspect(name, null, bytes, fileSizeBytes = bytes.size.toLong())
            assertEquals("Fixture $name state must be RECOGNIZED (never READY from header alone)", FileProbeState.RECOGNIZED, probe.state)
            assertEquals("Fixture $name format mismatch", fmt, probe.source?.containerFormat)
            assertEquals("Fixture $name category mismatch", cat, probe.source?.category)
            assertTrue("Fixture $name must not expose targets before Stage 2 preflight", probe.eligibleRoutes.isEmpty())
        }
    }

    @Test
    fun corpus_truncatedJpegGifWebp_rejectedAsDamaged() {
        val tinyStub = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        assertEquals(
            FileProbeState.UNKNOWN_FORMAT,
            FormatDetector.inspect("stub.jpg", "image/jpeg", tinyStub, fileSizeBytes = tinyStub.size.toLong()).state
        )

        val truncJpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertEquals(
            FileProbeState.DAMAGED_OR_UNREADABLE,
            FormatDetector.inspect("trunc.jpg", "image/jpeg", truncJpg, fileSizeBytes = truncJpg.size.toLong()).state
        )

        val truncGif = "GIF89a\u0001\u0000".toByteArray(Charsets.ISO_8859_1)
        assertEquals(
            FileProbeState.DAMAGED_OR_UNREADABLE,
            FormatDetector.inspect("trunc.gif", "image/gif", truncGif, fileSizeBytes = truncGif.size.toLong()).state
        )

        val truncWebp = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.US_ASCII)
        assertEquals(
            FileProbeState.DAMAGED_OR_UNREADABLE,
            FormatDetector.inspect("trunc.webp", "image/webp", truncWebp, fileSizeBytes = truncWebp.size.toLong()).state
        )
    }

    @Test
    fun corpus_extensionlessMarkdownAndHtml_andControlByteHeavyText() {
        // Without .md/markdown hint, conservative text probe keeps plain UTF-8 as txt rather than guessing md.
        val md = "# Heading\n\n- item one\n- item two\n".toByteArray(Charsets.UTF_8)
        val mdProbe = FormatDetector.inspect("NOTES", null, md, fileSizeBytes = md.size.toLong())
        assertEquals(FileProbeState.RECOGNIZED, mdProbe.state)
        assertEquals("txt", mdProbe.source?.containerFormat)
        assertEquals(FileCategory.DOCUMENT, mdProbe.source?.category)

        val html = "<html><head><title>T</title></head><body><p>Hello</p></body></html>".toByteArray(Charsets.UTF_8)
        val htmlProbe = FormatDetector.inspect("INDEX", null, html, fileSizeBytes = html.size.toLong())
        assertEquals(FileProbeState.RECOGNIZED, htmlProbe.state)
        assertEquals("html", htmlProbe.source?.containerFormat)
        assertEquals(FileCategory.DOCUMENT, htmlProbe.source?.category)

        val controlHeavy = ByteArray(64) { i ->
            when {
                i % 2 == 0 -> 0x07.toByte() // BEL control byte
                else -> 'A'.code.toByte()
            }
        }
        val controlProbe = FormatDetector.inspect("weird.txt", "text/plain", controlHeavy, fileSizeBytes = controlHeavy.size.toLong())
        assertEquals(FileProbeState.UNKNOWN_FORMAT, controlProbe.state)
        assertNull(controlProbe.source?.category)
        assertTrue(controlProbe.eligibleRoutes.isEmpty())
    }

    @Test
    fun corpus_providerMimeConflictsPreservedForAudioAndVideoContainers() {
        val flac = padTo("fLaC\u0000\u0000\u0000\u0022".toByteArray(Charsets.US_ASCII), 42)
        val flacProbe = FormatDetector.inspect("song.mp3", "audio/mpeg", flac, fileSizeBytes = 1024L)
        assertEquals("flac", flacProbe.source?.containerFormat)
        assertTrue(flacProbe.source!!.extensionMismatch)
        assertTrue(flacProbe.source!!.mimeMismatch)

        val ogg = padTo("OggS\u0000\u0002".toByteArray(Charsets.US_ASCII), 32)
        val oggProbe = FormatDetector.inspect("track.wav", "audio/wav", ogg, fileSizeBytes = 1024L)
        assertEquals("ogg", oggProbe.source?.containerFormat)
        assertTrue(oggProbe.source!!.extensionMismatch)
        assertTrue(oggProbe.source!!.mimeMismatch)

        val webm = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + "webm".toByteArray(Charsets.US_ASCII) + ByteArray(16)
        val webmProbe = FormatDetector.inspect("clip.mp4", "video/mp4", webm, fileSizeBytes = 2048L)
        assertEquals("webm", webmProbe.source?.containerFormat)
        assertTrue(webmProbe.source!!.extensionMismatch)
        assertTrue(webmProbe.source!!.mimeMismatch)

        val mkv = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + "matroska".toByteArray(Charsets.US_ASCII) + ByteArray(16)
        val mkvProbe = FormatDetector.inspect("movie.webm", "video/webm", mkv, fileSizeBytes = 2048L)
        assertEquals("mkv", mkvProbe.source?.containerFormat)
        assertTrue(mkvProbe.source!!.extensionMismatch)
        assertTrue(mkvProbe.source!!.mimeMismatch)
    }

    // ---- Section 7.2 Route Registry & Executor/Validator Consistency ----

    @Test
    fun routeRegistry_everyImplementedRouteHasMappedEngineExecutorValidatorAndPassesCapabilityPlanner() {
        val device = capableDevice()
        val implementedEngines = setOf(
            EngineType.ANDROID_IMAGE,
            EngineType.SVG_RENDERER,
            EngineType.MEDIA3_MEDIACODEC,
            EngineType.PURE_KOTLIN,
        )
        val implementedExecutors = ExecutorId.entries.filter { it != ExecutorId.NOT_IMPLEMENTED }.toSet()
        val implementedValidators = ValidatorId.entries.filter { it != ValidatorId.NOT_IMPLEMENTED }.toSet()

        assertTrue(RouteRegistry.IMPLEMENTED_ROUTES.isNotEmpty())
        RouteRegistry.IMPLEMENTED_ROUTES.forEach { route ->
            assertTrue("Executor ${route.executorId} missing for ${route.routeId}", route.executorId in implementedExecutors)
            assertTrue("Validator ${route.validatorId} missing for ${route.routeId}", route.validatorId in implementedValidators)
            assertTrue("Input engine ${route.input.readerEngine} unmapped for ${route.routeId}", route.input.readerEngine in implementedEngines)
            assertTrue("Output engine ${route.output.encoderEngine} unmapped for ${route.routeId}", route.output.encoderEngine in implementedEngines)
            assertTrue("Output muxer NONE invalid for ${route.routeId}", route.output.requiredMuxer != OutputMuxerKind.NONE)

            route.acceptedSourceFormats.forEach { src ->
                val decision = CapabilityPlanner.plan(
                    category = route.category,
                    sourceFormat = src,
                    targetFormat = route.targetFormat,
                    device = device,
                    fileSizeBytes = 1024L,
                    sourceHasAudio = true,
                )
                assertTrue(
                    "Route ${route.routeId} ($src -> ${route.targetFormat}) failed CapabilityPlanner on capable device: ${decision.reason}",
                    decision.isRunnable
                )
            }
        }
    }

    @Test
    fun routeRegistry_unsupportedAndExcludedTargetsNeverAppearInSelectableOutputs() {
        val device = capableDevice()
        val codecInsp = inspector()

        // SVG -> SVG excluded
        val svgStage = ProbeResult(
            state = FileProbeState.RECOGNIZED,
            source = DetectedSource(FileCategory.IMAGE, "svg", "image/svg+xml", detectedFrom = setOf(EvidenceLevel.MAGIC_SIGNATURE), fileSizeBytes = 256L),
            eligibleRoutes = emptyList(),
            rejectedRoutes = emptyList(),
            userMessage = "ok",
        )
        val svgRes = SourcePreflight.evaluate(
            stage1Probe = svgStage,
            device = device,
            codecInspector = codecInsp,
            imageInspector = { _, _ -> ImageInspectionResult.Decodable(DetectedImageInfo(64, 64, decodeSamplePassed = true), "ok") },
        )
        assertFalse("svg" in svgRes.eligibleRoutes.map { it.route.targetFormat })

        // HTML -> MD excluded
        val htmlStage = ProbeResult(
            state = FileProbeState.RECOGNIZED,
            source = DetectedSource(FileCategory.DOCUMENT, "html", "text/html", detectedFrom = setOf(EvidenceLevel.TEXT_CONTENT_VERIFIED), fileSizeBytes = 256L),
            eligibleRoutes = emptyList(),
            rejectedRoutes = emptyList(),
            userMessage = "ok",
        )
        val htmlRes = SourcePreflight.evaluate(
            stage1Probe = htmlStage,
            device = device,
            codecInspector = codecInsp,
            textInspector = { _, _ -> TextInspectionResult.Valid(DetectedTextInfo("UTF-8", true, 50, 3, true), "ok") },
        )
        assertFalse("md" in htmlRes.eligibleRoutes.map { it.route.targetFormat })
        assertTrue("txt" in htmlRes.eligibleRoutes.map { it.route.targetFormat })

        // Video outputs webm/mkv/ogg/avi/flv never appear
        val mp4Stage = ProbeResult(
            state = FileProbeState.RECOGNIZED,
            source = DetectedSource(FileCategory.VIDEO, "mp4", null, detectedFrom = setOf(EvidenceLevel.MAGIC_SIGNATURE), fileSizeBytes = 10_000L),
            eligibleRoutes = emptyList(),
            rejectedRoutes = emptyList(),
            userMessage = "ok",
        )
        val avTracks = listOf(
            DetectedTrack(0, "video/avc", TrackKind.VIDEO, width = 1280, height = 720, frameRate = 30f),
            DetectedTrack(1, "audio/mp4a-latm", TrackKind.AUDIO, sampleRate = 48000, channelCount = 2),
        )
        val mp4Res = SourcePreflight.evaluate(
            stage1Probe = mp4Stage,
            device = device,
            codecInspector = codecInsp,
            mediaInspector = { TrackInspectionResult.Inspected(avTracks, durationMs = 5_000L) },
        )
        val videoTargets = mp4Res.eligibleRoutes.map { it.route.targetFormat }.toSet()
        listOf("webm", "mkv", "ogg", "avi", "flv", "mov", "3gp").forEach { forbidden ->
            assertFalse("Forbidden target .$forbidden must not be selectable", forbidden in videoTargets)
        }

        // Excluded contract pairs match RouteRegistry exclusions
        ConversionRegistry.ALL_EXCLUSIONS.forEach { ex ->
            assertNull(RouteRegistry.findImplementedRoute(ex.category, ex.sourceFormat, ex.targetFormat))
        }
    }

    @Test
    fun preflight_videoLongerThan8sForGif_staysSelectableWithExplicitDurationWarning() {
        val mp4Stage = ProbeResult(
            state = FileProbeState.RECOGNIZED,
            source = DetectedSource(FileCategory.VIDEO, "mp4", null, detectedFrom = setOf(EvidenceLevel.MAGIC_SIGNATURE), fileSizeBytes = 50_000L),
            eligibleRoutes = emptyList(),
            rejectedRoutes = emptyList(),
            userMessage = "ok",
        )
        val videoTrack = listOf(
            DetectedTrack(0, "video/avc", TrackKind.VIDEO, width = 640, height = 360, frameRate = 30f, durationUs = 15_000_000L)
        )
        val res = SourcePreflight.evaluate(
            stage1Probe = mp4Stage,
            device = capableDevice(),
            codecInspector = inspector(),
            mediaInspector = { TrackInspectionResult.Inspected(videoTrack, durationMs = 15_000L) },
        )
        val gifRoute = res.eligibleRoutes.firstOrNull { it.route.targetFormat == "gif" }
        assertNotNull(gifRoute)
        assertTrue(gifRoute!!.warnings.any { it.contains("8s", ignoreCase = true) })
    }

    @Test
    fun preflight_threeGpVideoOnly_resolvesToVideoWithNoAudioExtractionRoutes() {
        val stage = ProbeResult(
            state = FileProbeState.RECOGNIZED,
            source = DetectedSource(null, "3gp", null, detectedFrom = setOf(EvidenceLevel.MAGIC_SIGNATURE), fileSizeBytes = 20_000L),
            eligibleRoutes = emptyList(),
            rejectedRoutes = emptyList(),
            userMessage = "ok",
        )
        val videoOnly = listOf(
            DetectedTrack(0, "video/3gpp", TrackKind.VIDEO, width = 352, height = 288, frameRate = 15f)
        )
        val res = SourcePreflight.evaluate(
            stage1Probe = stage,
            device = capableDevice(),
            codecInspector = inspector(),
            mediaInspector = { TrackInspectionResult.Inspected(videoOnly, durationMs = 4_000L) },
        )
        assertEquals(FileProbeState.READY, res.state)
        assertEquals(FileCategory.VIDEO, res.source?.category)
        assertEquals(false, res.source?.sourceHasAudio)
        assertEquals(setOf("mp4", "gif"), res.eligibleRoutes.map { it.route.targetFormat }.toSet())
    }

    @Test
    fun preflight_unsupportedAudioDecoderRemovesRouteWithReason() {
        val stage = ProbeResult(
            state = FileProbeState.RECOGNIZED,
            source = DetectedSource(FileCategory.AUDIO, "flac", "audio/flac", detectedFrom = setOf(EvidenceLevel.MAGIC_SIGNATURE), fileSizeBytes = 20_000L),
            eligibleRoutes = emptyList(),
            rejectedRoutes = emptyList(),
            userMessage = "ok",
        )
        val flacTrack = listOf(
            DetectedTrack(0, "audio/flac", TrackKind.AUDIO, sampleRate = 96000, channelCount = 2)
        )
        val res = SourcePreflight.evaluate(
            stage1Probe = stage,
            device = capableDevice(decoderMimes = setOf("audio/mpeg")),
            codecInspector = inspector(decoder = { CapabilityCheckResult.UNSUPPORTED }),
            mediaInspector = { TrackInspectionResult.Inspected(flacTrack, durationMs = 4_000L) },
        )
        assertEquals(FileProbeState.UNSUPPORTED_FORMAT, res.state)
        assertTrue(res.eligibleRoutes.isEmpty())
        assertTrue(res.rejectedRoutes.all { RouteRejectionReason.MISSING_INPUT_DECODER in it.reasons })
    }
}
