package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.CapabilityDecision
import com.example.core.CapabilityStatus
import com.example.core.ConversionItem
import com.example.core.EligibleConversionRoute
import com.example.core.EngineType
import com.example.core.EvidenceLevel
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.RouteRegistry
import com.example.core.TaskState
import com.example.core.ZipExportState
import com.example.ui.FormatShiftViewModel
import com.example.ui.components.BatchBar
import com.example.ui.components.FileQueueCard
import com.example.ui.theme.FormatShiftTheme
import org.junit.After
import org.junit.Assert.assertEquals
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
class Phase4UiAndViewModelTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var tempDir: File

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        tempDir = File(app.cacheDir, "phase4_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun sampleItem(
        id: String,
        category: FileCategory = FileCategory.IMAGE,
        ext: String = "png",
        targets: List<String> = listOf("jpg", "webp"),
        state: TaskState = TaskState.QUEUED,
        probeState: FileProbeState = FileProbeState.READY,
        errorMessage: String? = null,
        mismatchWarning: String? = null,
        limitations: List<String> = emptyList(),
        eligibleRoutes: List<EligibleConversionRoute> = emptyList(),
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
        extensionMismatchWarning = mismatchWarning,
        routeLimitations = limitations,
        eligibleRoutes = eligibleRoutes,
    )

    @Test
    fun fileQueueCard_readyState_showsDropdownOptionsAndConvertAndLimitation() {
        val svgRoute = RouteRegistry.findImplementedRoute(FileCategory.IMAGE, "png", "svg")!!
        val item = sampleItem(
            id = "ready1",
            targets = listOf("svg"),
            limitations = svgRoute.limitations,
            eligibleRoutes = listOf(
                EligibleConversionRoute(svgRoute, setOf(EvidenceLevel.MAGIC_SIGNATURE), svgRoute.limitations)
            ),
        )
        composeRule.setContent {
            FormatShiftTheme(darkTheme = false, dynamicColor = false) {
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
        composeRule.onNodeWithTag("target_dropdown_ready1").assertIsDisplayed()
        composeRule.onNodeWithTag("options_button_ready1").assertIsDisplayed()
        composeRule.onNodeWithTag("convert_button_ready1").assertIsDisplayed()
        composeRule.onNodeWithTag("route_limitation_ready1").assertIsDisplayed()
    }

    @Test
    fun fileQueueCard_probingState_hidesTargetsOptionsAndConvert() {
        val item = sampleItem(
            id = "probe1",
            targets = emptyList(),
            state = TaskState.PROBING,
            probeState = FileProbeState.PROBING,
        )
        composeRule.setContent {
            FormatShiftTheme(darkTheme = false, dynamicColor = false) {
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
        composeRule.onNodeWithTag("probing_indicator_probe1").assertIsDisplayed()
        composeRule.onNodeWithTag("target_dropdown_probe1").assertDoesNotExist()
        composeRule.onNodeWithTag("options_button_probe1").assertDoesNotExist()
        composeRule.onNodeWithTag("convert_button_probe1").assertDoesNotExist()
    }

    @Test
    fun fileQueueCard_unknownDamagedAndUnsupportedStates_showHonestLabelsAndNoTargets() {
        val unknownItem = sampleItem(
            id = "unk1",
            ext = "bin",
            targets = emptyList(),
            state = TaskState.UNSUPPORTED,
            probeState = FileProbeState.UNKNOWN_FORMAT,
            errorMessage = "Unknown file type.",
        )
        val damagedItem = sampleItem(
            id = "dmg1",
            ext = "png",
            targets = emptyList(),
            state = TaskState.UNSUPPORTED,
            probeState = FileProbeState.DAMAGED_OR_UNREADABLE,
            errorMessage = "File is empty (0 bytes).",
        )
        val unsupportedItem = sampleItem(
            id = "uns1",
            ext = "pdf",
            targets = emptyList(),
            state = TaskState.UNSUPPORTED,
            probeState = FileProbeState.UNSUPPORTED_FORMAT,
            errorMessage = "PDF is not supported.",
        )
        composeRule.setContent {
            FormatShiftTheme(darkTheme = false, dynamicColor = false) {
                androidx.compose.foundation.layout.Column {
                    listOf(unknownItem, damagedItem, unsupportedItem).forEach { item ->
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
        composeRule.onNodeWithTag("unsupported_reason_unk1").assertIsDisplayed()
        composeRule.onNodeWithText("Unknown file type").assertIsDisplayed()
        composeRule.onNodeWithTag("target_dropdown_unk1").assertDoesNotExist()

        composeRule.onNodeWithTag("unsupported_reason_dmg1").assertIsDisplayed()
        composeRule.onNodeWithText("Damaged or unreadable").assertIsDisplayed()
        composeRule.onNodeWithTag("target_dropdown_dmg1").assertDoesNotExist()

        composeRule.onNodeWithTag("unsupported_reason_uns1").assertIsDisplayed()
        composeRule.onNodeWithText("No compatible output").assertIsDisplayed()
        composeRule.onNodeWithTag("convert_button_uns1").assertDoesNotExist()
    }

    @Test
    fun fileQueueCard_extensionMismatch_showsWarningBanner() {
        val item = sampleItem(
            id = "mis1",
            ext = "png",
            mismatchWarning = "File content looks like PNG, but the name ends in .txt.",
        )
        composeRule.setContent {
            FormatShiftTheme(darkTheme = false, dynamicColor = false) {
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
        composeRule.onNodeWithTag("extension_mismatch_mis1").assertIsDisplayed()
        composeRule.onNodeWithText("File content looks like PNG, but the name ends in .txt.").assertIsDisplayed()
    }

    @Test
    fun batchBar_noCommonTarget_disablesSetAllAndShowsNotice() {
        val items = listOf(
            sampleItem("v1", FileCategory.VIDEO, "mp4", listOf("wav", "m4a")),
            sampleItem("v2", FileCategory.VIDEO, "mp4", listOf("gif")),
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
        composeRule.onNodeWithTag("no_common_target_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("global_format_dropdown").assertIsNotEnabled()
    }

    @Test
    fun batchBar_mixedCategories_showsGroupedNoticeAndNeverUnionsTargets() {
        val items = listOf(
            sampleItem("i1", FileCategory.IMAGE, "png", listOf("jpg", "webp")),
            sampleItem("i2", FileCategory.IMAGE, "svg", listOf("png", "webp")),
            sampleItem("d1", FileCategory.DOCUMENT, "txt", listOf("md", "html")),
        )
        var appliedPair: Pair<FileCategory, String>? = null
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
                    onApplyGlobalFormat = { cat, fmt -> appliedPair = cat to fmt },
                )
            }
        }
        composeRule.onNodeWithTag("mixed_categories_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("global_format_dropdown").performClick()
        // JPG is only on i1 (not i2), so strict Image intersection must contain WEBP only!
        composeRule.onNodeWithText("Images: All to .JPG").assertDoesNotExist()
        composeRule.onNodeWithText("Images: All to .WEBP").assertIsDisplayed()
        composeRule.onNodeWithText("Images: All to .WEBP").performClick()
        assertEquals(FileCategory.IMAGE to "webp", appliedPair)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun viewModel_addUris_transitionsProbingToReadyDamagedAndUnknown() {
        val validPng = File(tempDir, "ok.png").also { f ->
            val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.BLUE)
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        val emptyFile = File(tempDir, "empty.png").apply { writeBytes(ByteArray(0)) }
        val unknownBin = File(tempDir, "mystery.xyz").apply {
            writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x00, 0x7F.toByte(), 0x10, 0x20, 0x30))
        }

        val vm = FormatShiftViewModel(app)
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        mainLooper.idle()

        vm.addUris(
            listOf(
                Uri.fromFile(validPng),
                Uri.fromFile(emptyFile),
                Uri.fromFile(unknownBin),
            )
        )
        // Immediately after enqueue, items must be PROBING with zero targets.
        assertEquals(3, vm.queue.value.size)
        assertTrue(vm.queue.value.all { it.state == TaskState.PROBING && it.availableTargets.isEmpty() })

        val deadline = System.currentTimeMillis() + 5_000L
        while (vm.queue.value.any { it.state == TaskState.PROBING } && System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()

        val byName = vm.queue.value.associateBy { it.name }
        assertEquals(FileProbeState.READY, byName.getValue("ok.png").probeState)
        assertTrue(byName.getValue("ok.png").availableTargets.isNotEmpty())
        assertEquals(FileProbeState.DAMAGED_OR_UNREADABLE, byName.getValue("empty.png").probeState)
        assertTrue(byName.getValue("empty.png").availableTargets.isEmpty())
        assertEquals(FileProbeState.UNKNOWN_FORMAT, byName.getValue("mystery.xyz").probeState)
        assertTrue(byName.getValue("mystery.xyz").availableTargets.isEmpty())
    }
}
