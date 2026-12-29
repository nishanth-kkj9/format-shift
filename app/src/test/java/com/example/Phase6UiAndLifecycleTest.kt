package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.core.CapabilityDecision
import com.example.core.CapabilityStatus
import com.example.core.ConversionItem
import com.example.core.ConversionOptions
import com.example.core.EligibleConversionRoute
import com.example.core.EngineType
import com.example.core.EvidenceLevel
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.RouteRegistry
import com.example.core.TaskState
import com.example.core.ZipExportState
import com.example.mediaengine.ConversionRouter
import com.example.storage.FormatShiftDatabase
import com.example.ui.FormatShiftViewModel
import com.example.ui.components.BatchBar
import com.example.ui.components.ConversionOptionsSheet
import com.example.ui.components.FileQueueCard
import com.example.ui.theme.FormatShiftTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Phase6UiAndLifecycleTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var tempDir: File

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        tempDir = File(app.cacheDir, "phase6_ui_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun createValidPng(name: String, width: Int = 20, height: Int = 20): File {
        val f = File(tempDir, name)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(32, 128, 192))
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return f
    }

    private fun sampleItem(
        id: String,
        category: FileCategory = FileCategory.IMAGE,
        ext: String = "png",
        targets: List<String> = listOf("jpg", "webp"),
        state: TaskState = TaskState.QUEUED,
        probeState: FileProbeState = FileProbeState.READY,
        errorMessage: String? = null,
        limitations: List<String> = emptyList(),
        eligibleRoutes: List<EligibleConversionRoute> = emptyList(),
        selectedRouteId: String? = null,
    ): ConversionItem = ConversionItem(
        id = id,
        sourceUri = Uri.parse("file:///tmp/$id.$ext"),
        name = "$id.$ext",
        originalSize = 2048L,
        originalExtension = ext,
        category = category,
        targetFormat = targets.firstOrNull().orEmpty(),
        availableTargets = targets,
        capabilityDecision = if (probeState.allowsTargetSelection && targets.isNotEmpty()) {
            CapabilityDecision(EngineType.ANDROID_IMAGE, CapabilityStatus.STABLE, "Ready")
        } else {
            CapabilityDecision(EngineType.UNSUPPORTED, CapabilityStatus.UNSUPPORTED, errorMessage ?: "Unavailable")
        },
        state = state,
        statusMessage = if (state == TaskState.PROBING) "Checking file…" else "Ready",
        errorMessage = errorMessage,
        probeState = probeState,
        routeLimitations = limitations,
        eligibleRoutes = eligibleRoutes,
        selectedRouteId = selectedRouteId,
    )

    @Test
    fun fileQueueCard_protectedAccessDeniedAndResourceLimited_showHonestLabelsAndNoTargets() {
        val protectedItem = sampleItem(
            id = "prot1",
            category = FileCategory.VIDEO,
            ext = "mp4",
            targets = emptyList(),
            state = TaskState.UNSUPPORTED,
            probeState = FileProbeState.PROTECTED_OR_ENCRYPTED,
            errorMessage = "DRM-protected media cannot be read.",
        )
        val deniedItem = sampleItem(
            id = "den1",
            category = FileCategory.IMAGE,
            ext = "png",
            targets = emptyList(),
            state = TaskState.UNSUPPORTED,
            probeState = FileProbeState.ACCESS_DENIED,
            errorMessage = "File permission expired.",
        )
        val limitedItem = sampleItem(
            id = "lim1",
            category = FileCategory.DATA,
            ext = "json",
            targets = emptyList(),
            state = TaskState.UNSUPPORTED,
            probeState = FileProbeState.RESOURCE_LIMITED,
            errorMessage = "Exceeds safe on-device memory limit.",
        )

        composeRule.setContent {
            FormatShiftTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    listOf(protectedItem, deniedItem, limitedItem).forEach { item ->
                        FileQueueCard(
                            item = item,
                            onTargetFormatChange = {},
                            onOpenOptions = {},
                            onConvert = {},
                            onRetry = {},
                            onCancel = {},
                            onPreview = {},
                            onOpenWith = {},
                            onSave = {},
                            onShare = {},
                            onRemove = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("unsupported_reason_prot1").assertIsDisplayed()
        composeRule.onNodeWithText("Protected file").assertIsDisplayed()
        composeRule.onNodeWithTag("target_dropdown_prot1").assertDoesNotExist()
        composeRule.onNodeWithTag("convert_button_prot1").assertDoesNotExist()

        composeRule.onNodeWithTag("unsupported_reason_den1").assertIsDisplayed()
        composeRule.onNodeWithText("Access denied").assertIsDisplayed()
        composeRule.onNodeWithTag("target_dropdown_den1").assertDoesNotExist()

        composeRule.onNodeWithTag("unsupported_reason_lim1").assertIsDisplayed()
        composeRule.onNodeWithText("Storage or memory limit").assertIsDisplayed()
        composeRule.onNodeWithTag("target_dropdown_lim1").assertDoesNotExist()
    }

    @Test
    fun batchBar_whileAnyItemIsProbing_showsProbingNoticeAndDisablesGlobalDropdown() {
        val items = listOf(
            sampleItem("r1", FileCategory.IMAGE, "png", listOf("jpg", "webp")),
            sampleItem("p1", FileCategory.IMAGE, "jpg", emptyList(), state = TaskState.PROBING, probeState = FileProbeState.PROBING),
        )
        composeRule.setContent {
            FormatShiftTheme(darkTheme = false, dynamicColor = false) {
                BatchBar(
                    items = items,
                    zipExportState = ZipExportState.Idle,
                    hasDefaultSaveFolder = false,
                    onConvertAll = {},
                    onSaveAllToFolder = {},
                    onShareAll = {},
                    onDownloadZip = {},
                    onCancelZip = {},
                    onClearAll = {},
                    onApplyGlobalFormat = { _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("batch_probing_notice").assertIsDisplayed()
        composeRule.onNodeWithText("Checking 1 file…").assertIsDisplayed()
        composeRule.onNodeWithTag("global_format_dropdown").assertIsNotEnabled()
    }

    @Test
    fun conversionOptionsSheet_showsRouteLimitationsForSvgWrapperRoute() {
        val svgRoute = RouteRegistry.findImplementedRoute(FileCategory.IMAGE, "png", "svg")!!
        val item = sampleItem(
            id = "svg_opt",
            category = FileCategory.IMAGE,
            ext = "png",
            targets = listOf("svg"),
            limitations = svgRoute.limitations,
            eligibleRoutes = listOf(
                EligibleConversionRoute(svgRoute, setOf(EvidenceLevel.MAGIC_SIGNATURE, EvidenceLevel.SOURCE_DECODE_SAMPLE_PASSED), svgRoute.limitations)
            ),
            selectedRouteId = svgRoute.routeId,
        )
        composeRule.setContent {
            FormatShiftTheme(darkTheme = false, dynamicColor = false) {
                ConversionOptionsSheet(
                    item = item,
                    onDismiss = {},
                    onSave = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("options_route_limitations").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun viewModel_updateTargetAndApplyGlobalFormat_refuseIneligibleTargets() {
        val png = createValidPng("batch_img.png")
        val svg = File(tempDir, "batch_vec.svg").apply {
            writeText("""<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32"><rect width="32" height="32" fill="#224488"/></svg>""")
        }
        val vm = FormatShiftViewModel(app)
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        mainLooper.idle()

        vm.addUris(listOf(Uri.fromFile(png), Uri.fromFile(svg)))
        val deadline = System.currentTimeMillis() + 5_000L
        while ((vm.queue.value.size < 2 || vm.queue.value.any { it.state == TaskState.PROBING }) &&
            System.currentTimeMillis() < deadline
        ) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()

        val svgItem = vm.queue.value.first { it.name == "batch_vec.svg" }
        val pngItem = vm.queue.value.first { it.name == "batch_img.png" }
        assertFalse("svg" in svgItem.availableTargets)
        val originalSvgTarget = svgItem.targetFormat

        // Refuses unavailable/excluded target on direct update.
        vm.updateTargetFormat(svgItem.id, "svg")
        assertEquals(originalSvgTarget, vm.queue.value.first { it.id == svgItem.id }.targetFormat)

        vm.updateTargetFormat(pngItem.id, "mp4")
        assertEquals(pngItem.targetFormat, vm.queue.value.first { it.id == pngItem.id }.targetFormat)

        // Applying "webp" updates both homogeneous IMAGE items.
        vm.applyGlobalFormat("webp", FileCategory.IMAGE)
        assertTrue(vm.queue.value.all { it.targetFormat == "webp" })

        // Applying "svg" only updates PNG (which allows raster-in-SVG) and leaves SVG untouched.
        vm.applyGlobalFormat("svg", FileCategory.IMAGE)
        assertEquals("svg", vm.queue.value.first { it.id == pngItem.id }.targetFormat)
        assertEquals("webp", vm.queue.value.first { it.id == svgItem.id }.targetFormat)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun viewModel_cancelConversion_marksCancelledInQueueAndPreservesSource() {
        val src = createValidPng("cancel_src.png", 32, 32)
        val originalBytes = src.readBytes()
        val vm = FormatShiftViewModel(app)
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        mainLooper.idle()

        vm.addUris(listOf(Uri.fromFile(src)), preferredTarget = "webp")
        val deadline = System.currentTimeMillis() + 5_000L
        while ((vm.queue.value.isEmpty() || vm.queue.value.any { it.state == TaskState.PROBING }) &&
            System.currentTimeMillis() < deadline
        ) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()

        val id = vm.queue.value.first().id
        vm.convertSingle(id)
        vm.cancelConversion(id, "Cancelled by user test")
        mainLooper.idle()

        val cancelled = vm.queue.value.first { it.id == id }
        assertEquals(TaskState.CANCELLED, cancelled.state)
        assertArrayEquals(originalBytes, src.readBytes())

        // Allow any in-flight NonCancellable cleanup to finish and confirm no staging leftovers.
        val cleanupDeadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < cleanupDeadline) {
            mainLooper.idle()
            val leftovers = File(app.cacheDir, "staging").listFiles()
                ?.filter { it.name.startsWith("cancel_src_") }
                .orEmpty()
            if (leftovers.isEmpty()) break
            Thread.sleep(25L)
        }
        val finalLeftovers = File(app.cacheDir, "staging").listFiles()
            ?.filter { it.name.startsWith("cancel_src_") }
            .orEmpty()
        assertTrue("Expected cancelled task staging files to be deleted", finalLeftovers.isEmpty())

        // Also verify DB journal does not remain stuck in RUNNING/PREPARING once NonCancellable cleanup finishes.
        var activeJournalRows: List<com.example.storage.TaskJournalEntity> = emptyList()
        val journalDeadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < journalDeadline) {
            mainLooper.idle()
            activeJournalRows = runBlocking {
                FormatShiftDatabase.getInstance(app).formatShiftDao().getInterruptedTasks()
                    .filter { it.taskId == id }
            }
            if (activeJournalRows.isEmpty()) break
            Thread.sleep(25L)
        }
        assertTrue("Expected cancelled task not to remain active in Room journal", activeJournalRows.isEmpty())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun conversionRouter_cancelledCoroutine_deletesStagingAndPreservesSource() = runBlocking {
        val src = createValidPng("router_cancel.png", 32, 32)
        val originalBytes = src.readBytes()
        val staging = File(tempDir, "router_cancel_stage.webp")
        val out = File(tempDir, "router_cancel_out.webp")

        val job = launch {
            ConversionRouter.execute(
                context = app,
                taskId = "router_cancel_task",
                sourceUri = Uri.fromFile(src),
                sourceName = src.name,
                sourceFormat = "png",
                sourceSizeBytes = src.length(),
                category = FileCategory.IMAGE,
                targetFormat = "webp",
                options = ConversionOptions(),
                outputFile = out,
                stagingFileOverride = staging,
                onStage = { _, _ -> throw CancellationException("Simulated mid-flight cancel") },
            )
        }
        job.join()

        assertTrue(job.isCancelled)
        assertFalse("Staging file must be deleted on cancellation", staging.exists())
        assertFalse("Unvalidated final output must not be published on cancellation", out.exists())
        assertArrayEquals(originalBytes, src.readBytes())
    }
}
