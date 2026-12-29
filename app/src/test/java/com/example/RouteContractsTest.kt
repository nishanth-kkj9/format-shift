package com.example

import com.example.core.CapabilityCheckResult
import com.example.core.CapabilityStatus
import com.example.core.ConversionRegistry
import com.example.core.ConversionRouteDefinition
import com.example.core.DetectedSource
import com.example.core.DetectedTrack
import com.example.core.EligibleConversionRoute
import com.example.core.EngineType
import com.example.core.EvidenceLevel
import com.example.core.ExecutorId
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.InputCapabilityRequirement
import com.example.core.OutputCapabilityRequirement
import com.example.core.OutputMuxerKind
import com.example.core.OutputValidationLevel
import com.example.core.ProbeResult
import com.example.core.RouteRegistry
import com.example.core.RouteRejectionReason
import com.example.core.TrackKind
import com.example.core.ValidatorId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteContractsTest {

    private val sampleValidRoute = RouteRegistry.findImplementedRoute(
        FileCategory.IMAGE, "png", "jpg"
    )!!

    @Test
    fun probeStates_onlyReadyAndPartiallySupportedAllowTargetSelection() {
        val selectable = FileProbeState.entries.filter { it.allowsTargetSelection }.toSet()
        assertEquals(setOf(FileProbeState.READY, FileProbeState.PARTIALLY_SUPPORTED), selectable)

        val blockedStates = listOf(
            FileProbeState.PENDING,
            FileProbeState.PROBING,
            FileProbeState.RECOGNIZED,
            FileProbeState.UNKNOWN_FORMAT,
            FileProbeState.UNSUPPORTED_FORMAT,
            FileProbeState.DAMAGED_OR_UNREADABLE,
            FileProbeState.PROTECTED_OR_ENCRYPTED,
            FileProbeState.ACCESS_DENIED,
            FileProbeState.RESOURCE_LIMITED,
            FileProbeState.FAILED,
        )
        blockedStates.forEach { state ->
            assertFalse("$state must not allow target selection", state.allowsTargetSelection)
        }
    }

    @Test
    fun probeResult_rejectsEligibleRoutesWhenStateIsNotSelectable() {
        val eligible = EligibleConversionRoute(
            route = sampleValidRoute,
            verifiedBy = setOf(EvidenceLevel.MAGIC_SIGNATURE, EvidenceLevel.SOURCE_DECODE_SAMPLE_PASSED),
        )
        val disallowedStates = listOf(
            FileProbeState.PENDING,
            FileProbeState.PROBING,
            FileProbeState.RECOGNIZED,
            FileProbeState.UNKNOWN_FORMAT,
            FileProbeState.UNSUPPORTED_FORMAT,
            FileProbeState.DAMAGED_OR_UNREADABLE,
            FileProbeState.PROTECTED_OR_ENCRYPTED,
            FileProbeState.ACCESS_DENIED,
            FileProbeState.RESOURCE_LIMITED,
            FileProbeState.FAILED,
        )

        disallowedStates.forEach { state ->
            var threw = false
            try {
                ProbeResult(
                    state = state,
                    source = null,
                    eligibleRoutes = listOf(eligible),
                    rejectedRoutes = emptyList(),
                    userMessage = "Blocked state",
                )
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("ProbeResult($state) must reject eligibleRoutes", threw)
        }

        val ready = ProbeResult(
            state = FileProbeState.READY,
            source = null,
            eligibleRoutes = listOf(eligible),
            rejectedRoutes = emptyList(),
            userMessage = "Ready",
        )
        assertEquals(1, ready.eligibleRoutes.size)
    }

    @Test
    fun eligibleRoute_cannotBeCreatedWithoutExecutorValidatorOrMuxer() {
        val noExecutor = sampleValidRoute.copy(executorId = ExecutorId.NOT_IMPLEMENTED)
        val noValidator = sampleValidRoute.copy(validatorId = ValidatorId.NOT_IMPLEMENTED)
        val noMuxer = sampleValidRoute.copy(
            output = sampleValidRoute.output.copy(requiredMuxer = OutputMuxerKind.NONE)
        )
        val unsupportedStatus = sampleValidRoute.copy(stability = CapabilityStatus.UNSUPPORTED)

        listOf(noExecutor, noValidator, noMuxer, unsupportedStatus).forEach { invalid ->
            assertFalse("${invalid.routeId} must not be marked fully implemented", invalid.isFullyImplemented)
            var threw = false
            try {
                EligibleConversionRoute(
                    route = invalid,
                    verifiedBy = setOf(EvidenceLevel.SOURCE_DECODE_SAMPLE_PASSED),
                )
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Invalid route must not construct EligibleConversionRoute", threw)
        }
    }

    @Test
    fun unknownCapabilityCheck_isNeverTreatedAsSupported() {
        assertFalse(CapabilityCheckResult.UNKNOWN.isConfirmedSupported)
        assertFalse(CapabilityCheckResult.UNSUPPORTED.isConfirmedSupported)
        assertTrue(CapabilityCheckResult.SUPPORTED.isConfirmedSupported)

        val reasons = RouteRegistry.evaluateContractGate(
            route = sampleValidRoute,
            probeState = FileProbeState.READY,
            capabilityChecks = mapOf("encoder" to CapabilityCheckResult.UNKNOWN),
        )
        assertTrue(RouteRejectionReason.UNKNOWN_CAPABILITY in reasons)
    }

    @Test
    fun contractGate_mapsEveryNonReadyProbeStateToExplicitRejectionReason() {
        assertTrue(
            RouteRejectionReason.PROBE_INCOMPLETE in RouteRegistry.evaluateContractGate(
                sampleValidRoute, FileProbeState.RECOGNIZED
            )
        )
        assertTrue(
            RouteRejectionReason.PROBE_INCOMPLETE in RouteRegistry.evaluateContractGate(
                sampleValidRoute, FileProbeState.PROBING
            )
        )
        assertTrue(
            RouteRejectionReason.UNKNOWN_SOURCE_FORMAT in RouteRegistry.evaluateContractGate(
                sampleValidRoute, FileProbeState.UNKNOWN_FORMAT
            )
        )
        assertTrue(
            RouteRejectionReason.DAMAGED_SOURCE in RouteRegistry.evaluateContractGate(
                sampleValidRoute, FileProbeState.DAMAGED_OR_UNREADABLE
            )
        )
        assertTrue(
            RouteRejectionReason.UNSUPPORTED_SOURCE_FORMAT in RouteRegistry.evaluateContractGate(
                sampleValidRoute, FileProbeState.UNSUPPORTED_FORMAT
            )
        )
        assertTrue(
            RouteRegistry.evaluateContractGate(sampleValidRoute, FileProbeState.READY).isEmpty()
        )
    }

    @Test
    fun routeRegistry_separatesInputAndOutputRequirementsAndTracksImplementedRoutes() {
        val svgToPng = RouteRegistry.findImplementedRoute(FileCategory.IMAGE, "svg", "png")
        assertNotNull(svgToPng)
        assertEquals(EngineType.SVG_RENDERER, svgToPng!!.input.readerEngine)
        assertEquals(EngineType.ANDROID_IMAGE, svgToPng.output.encoderEngine)
        assertEquals(ExecutorId.ANDROID_SVG_RASTERIZER, svgToPng.executorId)

        val heicToPng = RouteRegistry.findImplementedRoute(FileCategory.IMAGE, "heic", "png")
        assertNotNull(heicToPng)
        assertEquals(28, heicToPng!!.input.minApiLevel)
        assertEquals(26, heicToPng.output.minApiLevel)

        val videoToM4a = RouteRegistry.findImplementedRoute(FileCategory.VIDEO, "mp4", "m4a")
        assertNotNull(videoToM4a)
        assertTrue(videoToM4a!!.input.requiresAudioTrack)
        assertFalse(videoToM4a.input.requiresVideoTrack)
        assertEquals(setOf("audio/mp4a-latm"), videoToM4a.output.requiredEncoderMimes)
        assertEquals(OutputMuxerKind.MEDIA_MUXER_MPEG4, videoToM4a.output.requiredMuxer)

        val videoToGif = RouteRegistry.findImplementedRoute(FileCategory.VIDEO, "mp4", "gif")
        assertNotNull(videoToGif)
        assertTrue(videoToGif!!.input.requiresVideoTrack)
        assertEquals(OutputMuxerKind.GIF89A_WRITER, videoToGif.output.requiredMuxer)
        assertEquals(ExecutorId.MEDIA3_VIDEO_TO_GIF, videoToGif.executorId)
        assertEquals(CapabilityStatus.BETA, videoToGif.stability)
    }

    @Test
    fun routeRegistry_hasUniqueIdsCompleteImplementationsAndExplicitExclusions() {
        val ids = RouteRegistry.ALL_ROUTES.map { it.routeId }
        assertEquals(ids.size, ids.toSet().size)

        RouteRegistry.IMPLEMENTED_ROUTES.forEach { route ->
            assertTrue("${route.routeId} must be fully implemented", route.isFullyImplemented)
            assertTrue("${route.routeId} must accept >=1 source", route.acceptedSourceFormats.isNotEmpty())
        }

        RouteRegistry.EXCLUDED_ROUTES.forEach { route ->
            assertFalse("${route.routeId} must not be marked implemented", route.isFullyImplemented)
            val reasons = RouteRegistry.evaluateContractGate(route, FileProbeState.READY)
            assertTrue(RouteRejectionReason.MISSING_EXECUTOR in reasons)
            assertTrue(RouteRejectionReason.MISSING_VALIDATOR in reasons)
        }

        ConversionRegistry.ALL_CONTRACT_PAIRS.forEach { pair ->
            assertNotNull(
                "Contract pair ${pair.category}:${pair.sourceFormat}->${pair.targetFormat} lacks an explicit route definition",
                RouteRegistry.findImplementedRoute(pair.category, pair.sourceFormat, pair.targetFormat)
            )
        }

        ConversionRegistry.ALL_EXCLUSIONS.forEach { ex ->
            assertNull(
                "Excluded pair ${ex.category}:${ex.sourceFormat}->${ex.targetFormat} must not appear in IMPLEMENTED_ROUTES",
                RouteRegistry.findImplementedRoute(ex.category, ex.sourceFormat, ex.targetFormat)
            )
        }
    }

    @Test
    fun detectedSource_derivesTrackPresenceOnlyWhenTracksWereInspected() {
        val unprobed = DetectedSource(
            category = FileCategory.VIDEO,
            containerFormat = "mp4",
            canonicalMime = "video/mp4",
            detectedFrom = setOf(EvidenceLevel.MAGIC_SIGNATURE),
        )
        assertNull(unprobed.sourceHasAudio)
        assertNull(unprobed.sourceHasVideo)

        val silentVideo = unprobed.copy(
            detectedFrom = setOf(EvidenceLevel.MAGIC_SIGNATURE, EvidenceLevel.TRACKS_INSPECTED),
            tracks = listOf(DetectedTrack(trackIndex = 0, mime = "video/avc", kind = TrackKind.VIDEO)),
        )
        assertEquals(true, silentVideo.sourceHasVideo)
        assertEquals(false, silentVideo.sourceHasAudio)

        val audioVideo = silentVideo.copy(
            tracks = silentVideo.tracks + DetectedTrack(trackIndex = 1, mime = "audio/mp4a-latm", kind = TrackKind.AUDIO)
        )
        assertEquals(true, audioVideo.sourceHasAudio)
    }

    @Test
    fun outputValidationLevel_allowsCompletionOnlyWhenVerified() {
        assertFalse(OutputValidationLevel.NONE.isAcceptableForCompletion)
        assertFalse(OutputValidationLevel.CREATED_UNVERIFIED.isAcceptableForCompletion)
        assertFalse(OutputValidationLevel.FAILED_VALIDATION.isAcceptableForCompletion)
        assertTrue(OutputValidationLevel.VERIFIED_STRUCTURE.isAcceptableForCompletion)
        assertTrue(OutputValidationLevel.VERIFIED_DECODE_SAMPLE.isAcceptableForCompletion)
    }

    @Test
    fun syntheticUnsupportedRoute_cannotBypassContractGate() {
        val theoreticalOnly = ConversionRouteDefinition(
            routeId = "theoretical:image:avif->png",
            category = FileCategory.IMAGE,
            acceptedSourceFormats = setOf("avif"),
            targetFormat = "png",
            input = InputCapabilityRequirement(readerEngine = EngineType.UNSUPPORTED),
            output = OutputCapabilityRequirement(EngineType.ANDROID_IMAGE, "png", "image/png", requiredMuxer = OutputMuxerKind.IMAGE_CODEC),
            executorId = ExecutorId.NOT_IMPLEMENTED,
            validatorId = ValidatorId.IMAGE_HEADER_AND_BOUNDS,
            stability = CapabilityStatus.UNSUPPORTED,
        )
        val reasons = RouteRegistry.evaluateContractGate(theoreticalOnly, FileProbeState.READY)
        assertTrue(RouteRejectionReason.MISSING_EXECUTOR in reasons)
        assertTrue(RouteRejectionReason.NOT_IMPLEMENTED in reasons)
    }
}
