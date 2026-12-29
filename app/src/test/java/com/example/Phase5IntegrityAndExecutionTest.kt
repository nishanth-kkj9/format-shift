package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.core.ConversionOptions
import com.example.core.Dimensions
import com.example.core.FileCategory
import com.example.core.ImageConversionOptions
import com.example.core.OutputValidationLevel
import com.example.core.TaskState
import com.example.core.ValidationEvidence
import com.example.mediaengine.AndroidImageEngine
import com.example.mediaengine.ConversionRouter
import com.example.mediaengine.OutputValidator
import com.example.storage.FormatShiftDatabase
import com.example.ui.FormatShiftViewModel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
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
class Phase5IntegrityAndExecutionTest {

    private lateinit var app: Application
    private lateinit var tempDir: File

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        tempDir = File(app.cacheDir, "phase5_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun createValidPng(name: String, width: Int = 16, height: Int = 16): File {
        val file = File(tempDir, name)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(24, 110, 220))
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    @Test
    fun validationEvidence_completionGateRejectsUnverifiedAndFailedLevels() {
        assertFalse(
            ValidationEvidence(false, "MP4", "limited", OutputValidationLevel.CREATED_UNVERIFIED)
                .isAcceptableForCompletion
        )
        assertFalse(
            ValidationEvidence(true, "MP4", "failed", OutputValidationLevel.FAILED_VALIDATION)
                .isAcceptableForCompletion
        )
        assertFalse(
            ValidationEvidence(false, "MP4", "none", OutputValidationLevel.NONE)
                .isAcceptableForCompletion
        )
        assertTrue(
            ValidationEvidence(true, "JSON", "ok", OutputValidationLevel.VERIFIED_STRUCTURE)
                .isAcceptableForCompletion
        )
        assertTrue(
            ValidationEvidence(true, "PNG", "ok", OutputValidationLevel.VERIFIED_DECODE_SAMPLE)
                .isAcceptableForCompletion
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun outputValidator_rejectsCorruptZeroByteWrongSigAndMismatchedDimensions() {
        val empty = File(tempDir, "empty.png").apply { writeBytes(ByteArray(0)) }
        assertTrue(runCatching { OutputValidator.validate(empty, FileCategory.IMAGE, "png") }.isFailure)

        val corruptPng = File(tempDir, "corrupt.png").apply {
            writeBytes(
                byteArrayOf(
                    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                    0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                    0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte(),
                )
            )
        }
        assertTrue(runCatching { OutputValidator.validate(corruptPng, FileCategory.IMAGE, "png") }.isFailure)

        val validPng = createValidPng("actually_png.jpg")
        assertTrue(runCatching { OutputValidator.validate(validPng, FileCategory.IMAGE, "jpg") }.isFailure)
        assertTrue(
            runCatching {
                OutputValidator.validate(
                    validPng,
                    FileCategory.IMAGE,
                    "png",
                    expectedDimensions = Dimensions(64, 64),
                )
            }.isFailure
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun outputValidator_validatesGifFromVideoCategoryAndCountsFrames() {
        val png = createValidPng("frame_src.png", 16, 16)
        val gifOut = File(tempDir, "clip.gif")
        AndroidImageEngine.convert(
            contentResolver = app.contentResolver,
            sourceUri = Uri.fromFile(png),
            sourceFormat = "png",
            targetFormat = "gif",
            options = ImageConversionOptions(),
            outputFile = gifOut,
            isConstrainedRam = false,
        )
        val ev = OutputValidator.validate(gifOut, FileCategory.VIDEO, "gif")
        assertTrue(ev.isAcceptableForCompletion)
        assertEquals(OutputValidationLevel.VERIFIED_DECODE_SAMPLE, ev.level)
        assertTrue(ev.detail.contains("1 frame"))
    }

    @Test
    fun outputValidator_rejectsTruncatedGifBrokenIcoAndTruncatedWav() {
        val truncatedGif = File(tempDir, "bad.gif").apply {
            writeBytes("GIF89a\u0001\u0000\u0001\u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1))
        }
        assertTrue(runCatching { OutputValidator.validate(truncatedGif, FileCategory.IMAGE, "gif") }.isFailure)

        val truncatedIco = File(tempDir, "bad.ico").apply {
            writeBytes(ByteArray(24).also {
                it[2] = 1
                it[4] = 2 // claims 2 entries (needs 6 + 32 = 38 bytes), only 24 present
            })
        }
        assertTrue(runCatching { OutputValidator.validate(truncatedIco, FileCategory.IMAGE, "ico") }.isFailure)

        val truncatedWav = File(tempDir, "bad.wav").apply {
            val buf = ByteArray(60)
            "RIFF".toByteArray().copyInto(buf, 0)
            // Claim 10,000 byte chunk while file is only 60 bytes
            buf[4] = 0x10; buf[5] = 0x27; buf[6] = 0x00; buf[7] = 0x00
            "WAVEfmt ".toByteArray().copyInto(buf, 8)
            writeBytes(buf)
        }
        assertTrue(runCatching { OutputValidator.validate(truncatedWav, FileCategory.AUDIO, "wav") }.isFailure)
    }

    @Test
    fun outputValidator_rejectsInvalidUtf8AndIncompleteHtml() {
        val invalidUtf8 = File(tempDir, "bad_utf8.txt").apply {
            writeBytes(byteArrayOf(0xC3.toByte(), 0x28.toByte(), 0x61, 0x62))
        }
        assertTrue(runCatching { OutputValidator.validate(invalidUtf8, FileCategory.DOCUMENT, "txt") }.isFailure)

        val incompleteHtml = File(tempDir, "broken.html").apply {
            writeText("<html><body><p>missing closing tag", Charsets.UTF_8)
        }
        assertTrue(runCatching { OutputValidator.validate(incompleteHtml, FileCategory.DOCUMENT, "html") }.isFailure)

        val blankCsv = File(tempDir, "empty.csv").apply { writeText("   \n  ", Charsets.UTF_8) }
        assertTrue(runCatching { OutputValidator.validate(blankCsv, FileCategory.DATA, "csv") }.isFailure)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun conversionRouter_refusesToOverwriteSourceFile() = runTest {
        val src = createValidPng("source.png")
        val originalBytes = src.readBytes()

        val result = runCatching {
            ConversionRouter.execute(
                context = app,
                taskId = "overwrite_guard",
                sourceUri = Uri.fromFile(src),
                sourceName = src.name,
                sourceFormat = "png",
                sourceSizeBytes = src.length(),
                category = FileCategory.IMAGE,
                targetFormat = "png",
                options = ConversionOptions(),
                outputFile = src,
                onStage = { _, _ -> },
            )
        }
        assertTrue(result.isFailure)
        assertArrayEquals(originalBytes, src.readBytes())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun conversionRouter_revalidatesRejectsCorruptSourceAndRemovesStaging() = runTest {
        val corrupt = File(tempDir, "corrupted_later.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01, 0x02))
        }
        val originalBytes = corrupt.readBytes()
        val staging = File(tempDir, "stage_corrupt.webp")
        val out = File(tempDir, "out_corrupt.webp")

        val result = runCatching {
            ConversionRouter.execute(
                context = app,
                taskId = "reprobe_fail",
                sourceUri = Uri.fromFile(corrupt),
                sourceName = corrupt.name,
                sourceFormat = "png",
                sourceSizeBytes = corrupt.length(),
                category = FileCategory.IMAGE,
                targetFormat = "webp",
                options = ConversionOptions(),
                outputFile = out,
                stagingFileOverride = staging,
                onStage = { _, _ -> },
            )
        }
        assertTrue(result.isFailure)
        assertFalse(staging.exists())
        assertFalse(out.exists())
        assertArrayEquals(originalBytes, corrupt.readBytes())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun conversionRouter_rejectsRouteMismatchAndPublishesValidOutputViaStaging() = runTest {
        val src = createValidPng("valid_src.png", 24, 24)
        val originalBytes = src.readBytes()
        val mismatchStaging = File(tempDir, "mismatch_stage.webp")
        val mismatchOut = File(tempDir, "mismatch_out.webp")

        val mismatchResult = runCatching {
            ConversionRouter.execute(
                context = app,
                taskId = "mismatch_task",
                sourceUri = Uri.fromFile(src),
                sourceName = src.name,
                sourceFormat = "png",
                sourceSizeBytes = src.length(),
                category = FileCategory.IMAGE,
                targetFormat = "webp",
                options = ConversionOptions(),
                outputFile = mismatchOut,
                expectedRouteId = "image:svg->webp",
                stagingFileOverride = mismatchStaging,
                onStage = { _, _ -> },
            )
        }
        assertTrue(mismatchResult.isFailure)
        assertFalse(mismatchStaging.exists())
        assertFalse(mismatchOut.exists())

        val okStaging = File(tempDir, "ok_stage.webp")
        val okOut = File(tempDir, "ok_out.webp")
        val artifact = ConversionRouter.execute(
            context = app,
            taskId = "ok_task",
            sourceUri = Uri.fromFile(src),
            sourceName = src.name,
            sourceFormat = "png",
            sourceSizeBytes = src.length(),
            category = FileCategory.IMAGE,
            targetFormat = "webp",
            options = ConversionOptions(),
            outputFile = okOut,
            expectedRouteId = "image:raster->webp",
            stagingFileOverride = okStaging,
            onStage = { _, _ -> },
        )
        assertTrue(okOut.exists() && okOut.length() > 0L)
        assertFalse(okStaging.exists())
        assertTrue(artifact.validation.isAcceptableForCompletion)
        assertEquals(OutputValidationLevel.VERIFIED_DECODE_SAMPLE, artifact.validation.level)
        assertArrayEquals(originalBytes, src.readBytes())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun viewModel_convertSingle_storesValidationLevelInHistoryAndPreservesSource() {
        val src = createValidPng("vm_convert.png", 20, 20)
        val originalBytes = src.readBytes()
        val vm = FormatShiftViewModel(app)
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        mainLooper.idle()

        vm.addUris(listOf(Uri.fromFile(src)), preferredTarget = "jpg")
        val probeDeadline = System.currentTimeMillis() + 5_000L
        while ((vm.queue.value.isEmpty() || vm.queue.value.any { it.state == TaskState.PROBING }) &&
            System.currentTimeMillis() < probeDeadline
        ) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()

        val itemId = vm.queue.value.first().id
        vm.convertSingle(itemId)

        val convertDeadline = System.currentTimeMillis() + 5_000L
        while (vm.queue.value.first().state != TaskState.COMPLETED &&
            vm.queue.value.first().state != TaskState.FAILED &&
            System.currentTimeMillis() < convertDeadline
        ) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()

        val finished = vm.queue.value.first()
        assertEquals(TaskState.COMPLETED, finished.state)
        assertEquals(OutputValidationLevel.VERIFIED_DECODE_SAMPLE, finished.validationEvidence?.level)
        assertTrue(finished.validationEvidence?.isAcceptableForCompletion == true)
        assertArrayEquals(originalBytes, src.readBytes())

        var historyRow: com.example.storage.HistoryEntity? = null
        val historyDeadline = System.currentTimeMillis() + 5_000L
        while (historyRow == null && System.currentTimeMillis() < historyDeadline) {
            mainLooper.idle()
            historyRow = kotlinx.coroutines.runBlocking {
                FormatShiftDatabase.getInstance(app).formatShiftDao().getAllHistory()
                    .firstOrNull { it.originalName == "vm_convert.png" }
            }
            if (historyRow == null) Thread.sleep(20L)
        }
        mainLooper.idle()

        assertTrue(historyRow != null)
        assertTrue(historyRow!!.validationDetail.startsWith("[VERIFIED_DECODE_SAMPLE]"))
        val stagingLeftovers = File(app.cacheDir, "staging").listFiles()
            ?.filter { it.name.startsWith("vm_convert_") }
            .orEmpty()
        assertTrue(stagingLeftovers.isEmpty())
    }
}
