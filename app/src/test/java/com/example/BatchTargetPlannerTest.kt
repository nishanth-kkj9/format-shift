package com.example

import android.net.Uri
import com.example.core.BatchTargetPlan
import com.example.core.BatchTargetPlanner
import com.example.core.CapabilityDecision
import com.example.core.CapabilityPlanner
import com.example.core.CapabilityStatus
import com.example.core.ConversionItem
import com.example.core.DeviceCapabilities
import com.example.core.EligibleConversionRoute
import com.example.core.EngineType
import com.example.core.EvidenceLevel
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.ProbeResult
import com.example.core.RouteRegistry
import com.example.core.TaskState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BatchTargetPlannerTest {

    private val defaultDevice = DeviceCapabilities(
        apiLevel = 35,
        totalRamBytes = 6L * 1024L * 1024L * 1024L,
        isLowRamDevice = false,
        freeCacheBytes = 512L * 1024L * 1024L,
        decoderMimes = setOf("video/avc", "audio/mp4a-latm", "audio/mpeg"),
        encoderMimes = setOf("video/avc", "audio/mp4a-latm"),
    )

    private fun makeItem(
        id: String,
        category: FileCategory,
        ext: String,
        targets: List<String>,
        state: TaskState = TaskState.QUEUED,
        probeState: FileProbeState = FileProbeState.READY,
    ): ConversionItem = ConversionItem(
        id = id,
        sourceUri = Uri.parse("file:///tmp/$id.$ext"),
        name = "$id.$ext",
        originalSize = 1024L,
        originalExtension = ext,
        category = category,
        targetFormat = targets.firstOrNull().orEmpty(),
        availableTargets = targets,
        capabilityDecision = if (targets.isNotEmpty() && probeState.allowsTargetSelection) {
            CapabilityDecision(EngineType.ANDROID_IMAGE, CapabilityStatus.STABLE, "Ready")
        } else {
            CapabilityDecision(EngineType.UNSUPPORTED, CapabilityStatus.UNSUPPORTED, "Unavailable")
        },
        state = state,
        probeState = probeState,
    )

    @Test
    fun plan_emptyQueue_returnsEmpty() {
        assertEquals(BatchTargetPlan.Empty, BatchTargetPlanner.plan(emptyList()))
    }

    @Test
    fun plan_anyItemProbing_returnsProbingAndExposesNoTargets() {
        val ready = makeItem("a", FileCategory.IMAGE, "png", listOf("jpg", "webp"))
        val probing = makeItem(
            "b",
            FileCategory.IMAGE,
            "jpg",
            emptyList(),
            state = TaskState.PROBING,
            probeState = FileProbeState.PROBING,
        )
        val recognized = makeItem(
            "c",
            FileCategory.IMAGE,
            "bmp",
            emptyList(),
            state = TaskState.PROBING,
            probeState = FileProbeState.RECOGNIZED,
        )

        val plan = BatchTargetPlanner.plan(listOf(ready, probing, recognized))
        assertTrue(plan is BatchTargetPlan.Probing)
        assertEquals(2, (plan as BatchTargetPlan.Probing).probingCount)
    }

    @Test
    fun plan_homogeneousBatch_returnsStrictIntersectionAndCountsExcluded() {
        val png = makeItem("a", FileCategory.IMAGE, "png", listOf("jpg", "webp", "svg"))
        val svg = makeItem("b", FileCategory.IMAGE, "svg", listOf("png", "jpg", "webp"))
        val damaged = makeItem(
            "c",
            FileCategory.IMAGE,
            "png",
            emptyList(),
            state = TaskState.UNSUPPORTED,
            probeState = FileProbeState.DAMAGED_OR_UNREADABLE,
        )

        val plan = BatchTargetPlanner.plan(listOf(png, svg, damaged)) as BatchTargetPlan.Homogeneous
        assertEquals(FileCategory.IMAGE, plan.category)
        assertEquals(listOf("jpg", "webp"), plan.commonTargets)
        assertEquals(2, plan.eligibleItemCount)
        assertEquals(1, plan.excludedItemCount)
    }

    @Test
    fun plan_homogeneousBatch_emptyIntersectionReturnsEmptyCommonTargets() {
        val videoWithAudio = makeItem("v1", FileCategory.VIDEO, "mp4", listOf("wav", "m4a"))
        val videoSilent = makeItem("v2", FileCategory.VIDEO, "mp4", listOf("gif"))

        val plan = BatchTargetPlanner.plan(listOf(videoWithAudio, videoSilent)) as BatchTargetPlan.Homogeneous
        assertEquals(FileCategory.VIDEO, plan.category)
        assertTrue(plan.commonTargets.isEmpty())
        assertEquals(2, plan.eligibleItemCount)
    }

    @Test
    fun plan_mixedCategories_groupsIntersectionsPerCategoryNeverUnion() {
        val img1 = makeItem("i1", FileCategory.IMAGE, "png", listOf("jpg", "webp", "gif"))
        val img2 = makeItem("i2", FileCategory.IMAGE, "svg", listOf("png", "jpg", "webp"))
        val doc1 = makeItem("d1", FileCategory.DOCUMENT, "txt", listOf("md", "html"))
        val doc2 = makeItem("d2", FileCategory.DOCUMENT, "html", listOf("txt"))

        val plan = BatchTargetPlanner.plan(listOf(img1, img2, doc1, doc2)) as BatchTargetPlan.MixedCategories
        assertEquals(listOf("jpg", "webp"), plan.categoryIntersections[FileCategory.IMAGE])
        assertEquals(emptyList<String>(), plan.categoryIntersections[FileCategory.DOCUMENT])
        assertEquals(2, plan.categoryCounts[FileCategory.IMAGE])
        assertEquals(2, plan.categoryCounts[FileCategory.DOCUMENT])
        assertEquals(0, plan.excludedItemCount)
    }

    @Test
    fun plan_onlyUnsupportedItems_returnsNoEligibleItems() {
        val unknown = makeItem(
            "u",
            FileCategory.DOCUMENT,
            "bin",
            emptyList(),
            state = TaskState.UNSUPPORTED,
            probeState = FileProbeState.UNKNOWN_FORMAT,
        )
        val plan = BatchTargetPlanner.plan(listOf(unknown)) as BatchTargetPlan.NoEligibleItems
        assertEquals(1, plan.excludedItemCount)
    }

    @Test
    fun selectableTargetsFromProbe_blocksNonReadyStates() {
        val probing = ProbeResult(
            state = FileProbeState.PROBING,
            source = null,
            eligibleRoutes = emptyList(),
            rejectedRoutes = emptyList(),
            userMessage = "Checking…",
        )
        assertTrue(CapabilityPlanner.selectableTargetsFromProbe(probing).isEmpty())

        val route = RouteRegistry.findImplementedRoute(FileCategory.IMAGE, "png", "svg")!!
        val ready = ProbeResult(
            state = FileProbeState.READY,
            source = null,
            eligibleRoutes = listOf(
                EligibleConversionRoute(
                    route = route,
                    verifiedBy = setOf(EvidenceLevel.MAGIC_SIGNATURE, EvidenceLevel.SOURCE_DECODE_SAMPLE_PASSED),
                    warnings = route.limitations,
                )
            ),
            rejectedRoutes = emptyList(),
            userMessage = "Ready",
        )
        assertEquals(listOf("svg"), CapabilityPlanner.selectableTargetsFromProbe(ready))
    }

    @Test
    fun recalculateTarget_neverRetainsStaleTarget() {
        assertEquals("webp", CapabilityPlanner.recalculateTarget("webp", FileCategory.IMAGE, "png", listOf("jpg", "webp")))
        assertEquals("jpg", CapabilityPlanner.recalculateTarget("gif", FileCategory.IMAGE, "png", listOf("jpg", "webp")))
        assertNull(CapabilityPlanner.recalculateTarget("jpg", FileCategory.IMAGE, "png", emptyList()))
    }

    @Test
    fun decisionForRoute_preservesRouteLimitationsAndStability() {
        val svgRoute = RouteRegistry.findImplementedRoute(FileCategory.IMAGE, "png", "svg")!!
        val eligible = EligibleConversionRoute(
            route = svgRoute,
            verifiedBy = setOf(EvidenceLevel.MAGIC_SIGNATURE, EvidenceLevel.SOURCE_DECODE_SAMPLE_PASSED),
            warnings = svgRoute.limitations,
        )
        val decision = CapabilityPlanner.decisionForRoute(eligible, defaultDevice)
        assertEquals(CapabilityStatus.BETA, decision.status)
        assertTrue(decision.reason.contains("wrapper", ignoreCase = true))
        assertTrue(decision.runtimeProbeDetail?.contains(svgRoute.routeId) == true)
    }
}
