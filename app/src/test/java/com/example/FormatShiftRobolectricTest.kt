package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ConversionItem
import com.example.core.ConversionOptions
import com.example.core.EngineType
import com.example.core.FileCategory
import com.example.core.ImageConversionOptions
import com.example.core.TaskState
import com.example.core.CapabilityDecision
import com.example.core.CapabilityStatus
import com.example.mediaengine.AndroidImageEngine
import com.example.mediaengine.OutputValidator
import com.example.mediaengine.SvgAdapter
import com.example.storage.FormatShiftDatabase
import com.example.storage.HistoryRepository
import com.example.storage.ZipExporter
import com.example.ui.FormatShiftViewModel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FormatShiftRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: FormatShiftDatabase
    private lateinit var tempDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FormatShiftDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "robolectric_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun teardown() {
        db.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun manifestSecurity_neverContainsInternetPermission() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse("INTERNET permission must NEVER exist in manifest", Manifest.permission.INTERNET in perms)
    }

    @Test
    fun androidImageEngine_convertsPngToJpgBmpIcoGifSvgAndValidates() = runTest {
        val srcFile = createSamplePng(File(tempDir, "source.png"), 120, 80)
        val srcUri = Uri.fromFile(srcFile)

        // Note: Robolectric's host JVM ShadowBitmap falls back to PNG for WEBP (tested natively on Android device).
        val targets = listOf("jpg", "bmp", "ico", "gif", "svg")
        for (tgt in targets) {
            val out = File(tempDir, "converted.$tgt")
            val result = AndroidImageEngine.convert(
                contentResolver = context.contentResolver,
                sourceUri = srcUri,
                sourceFormat = "png",
                targetFormat = tgt,
                options = ImageConversionOptions(
                    quality = 85,
                    maxWidth = 64,
                    maxHeight = 64,
                    rotation = 90,
                    grayscale = true,
                ),
                outputFile = out,
                isConstrainedRam = true,
            ) {}

            assertTrue(result.outputFile.exists() && result.outputFile.length() > 0L)
            val evidence = OutputValidator.validate(result.outputFile, FileCategory.IMAGE, tgt)
            assertTrue("Expected verified output for .$tgt", evidence.verified)
        }

        // Verify OutputValidator explicitly rejects mismatched headers (e.g., PNG bytes claiming to be .webp)
        val fakeWebp = createSamplePng(File(tempDir, "fake.webp"), 32, 32)
        val validationFailure = runCatching {
            OutputValidator.validate(fakeWebp, FileCategory.IMAGE, "webp")
        }
        assertTrue(validationFailure.isFailure)
    }

    @Test
    fun svgAdapter_rendersStaticSvgAndRejectsScriptOrExternalUrls() {
        val validSvg = """
            <svg xmlns="http://www.w3.org/2000/svg" width="120" height="80" viewBox="0 0 120 80">
              <rect width="120" height="80" fill="#4F46E5"/>
              <circle cx="60" cy="40" r="22" fill="#FFFFFF"/>
            </svg>
        """.trimIndent()
        val bmp = SvgAdapter.renderBytesToBitmap(validSvg.toByteArray(Charsets.UTF_8), isConstrainedRam = true, requestedMaxDim = 120)
        assertEquals(120, bmp.width)
        assertEquals(80, bmp.height)
        bmp.recycle()

        val xssSvg = """<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script></svg>"""
        val rejectedScript = runCatching {
            SvgAdapter.renderBytesToBitmap(xssSvg.toByteArray(Charsets.UTF_8), isConstrainedRam = true)
        }
        assertTrue(rejectedScript.isFailure)

        val remoteHrefSvg = """<svg xmlns="http://www.w3.org/2000/svg"><image href="https://evil.example/x.png"/></svg>"""
        val rejectedRemote = runCatching {
            SvgAdapter.renderBytesToBitmap(remoteHrefSvg.toByteArray(Charsets.UTF_8), isConstrainedRam = true)
        }
        assertTrue(rejectedRemote.isFailure)
    }

    @Test
    fun roomTaskJournal_recoversInterruptedTasksAndCleansPartialFiles() = runTest {
        val repo = HistoryRepository(context, db.formatShiftDao())
        val partialFile = File(tempDir, "partial_video.mp4").apply { writeText("partial") }

        repo.recordTaskState(
            taskId = "task-interrupted-1",
            sourceUriString = "content://media/1",
            sourceName = "holiday_clip.mp4",
            categoryId = "video",
            sourceFormat = "mp4",
            targetFormat = "mp4",
            state = TaskState.RUNNING,
            tempOutputPath = partialFile.absolutePath,
        )

        val notice = repo.recoverInterruptedTasks()
        assertNotNull(notice)
        assertEquals(1, notice!!.count)
        assertTrue("holiday_clip.mp4" in notice.fileNames)
        assertFalse("Orphaned partial output must be deleted on recovery", partialFile.exists())

        val secondCheck = repo.recoverInterruptedTasks()
        assertEquals(null, secondCheck)
    }

    @Test
    fun zipExporter_streamsMultipleConvertedFilesAndDeduplicatesNames() = runTest {
        val f1 = createSamplePng(File(tempDir, "a.png"), 32, 32)
        val f2 = createSamplePng(File(tempDir, "b.png"), 32, 32)
        val dummyDecision = CapabilityDecision(EngineType.ANDROID_IMAGE, CapabilityStatus.STABLE, "ok")

        val items = listOf(
            ConversionItem(
                id = "1",
                sourceUri = Uri.fromFile(f1),
                name = "photo.png",
                originalSize = f1.length(),
                originalExtension = "png",
                category = FileCategory.IMAGE,
                targetFormat = "png",
                availableTargets = listOf("png"),
                capabilityDecision = dummyDecision,
                state = TaskState.COMPLETED,
                convertedFilePath = f1.absolutePath,
                convertedSize = f1.length(),
                convertedName = "photo_converted.png",
            ),
            ConversionItem(
                id = "2",
                sourceUri = Uri.fromFile(f2),
                name = "photo.png",
                originalSize = f2.length(),
                originalExtension = "png",
                category = FileCategory.IMAGE,
                targetFormat = "png",
                availableTargets = listOf("png"),
                capabilityDecision = dummyDecision,
                state = TaskState.COMPLETED,
                convertedFilePath = f2.absolutePath,
                convertedSize = f2.length(),
                convertedName = "photo_converted.png",
            )
        )

        val zipFile = ZipExporter.exportBatchZip(items, tempDir) {}
        assertTrue(zipFile.exists() && zipFile.length() > 0L)

        ZipFile(zipFile).use { zf ->
            val names = zf.entries().toList().map { it.name }
            assertEquals(listOf("photo_converted.png", "photo_converted_1.png"), names)
        }
    }

    private fun createSamplePng(file: File, w: Int, h: Int): File {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(Color.rgb(79, 70, 229))
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }
    @Test
    fun headerOnlyMp3WithNoReadableTrackIsRejected() {
        val id3File = File(tempDir, "header-only.mp3")
        id3File.writeBytes(byteArrayOf(
            0x49, 0x44, 0x33, 0x04, 0x00, 0x00, 0x00, 0x00,
            0x00, 0x00
        ) + ByteArray(128))

        try {
            OutputValidator.validate(id3File, FileCategory.AUDIO, "mp3")
            fail("An ID3 header without a readable audio track must not be accepted as a conversion.")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("no readable audio track", ignoreCase = true))
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun androidImageEngine_preservesTransparencyWhenBgIsTransparentAndCompositesWhiteForJpg() {
        val srcFile = File(tempDir, "alpha.png")
        val bmp = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        FileOutputStream(srcFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val pngOut = File(tempDir, "alpha_out.png")
        AndroidImageEngine.convert(
            contentResolver = context.contentResolver,
            sourceUri = Uri.fromFile(srcFile),
            sourceFormat = "png",
            targetFormat = "png",
            options = ImageConversionOptions(),
            outputFile = pngOut,
            isConstrainedRam = false,
        )
        val decodedPng = BitmapFactory.decodeFile(pngOut.absolutePath)
        assertNotNull(decodedPng)
        assertEquals(0, Color.alpha(decodedPng.getPixel(10, 10)))
        decodedPng.recycle()

        val jpgOut = File(tempDir, "alpha_out.jpg")
        AndroidImageEngine.convert(
            contentResolver = context.contentResolver,
            sourceUri = Uri.fromFile(srcFile),
            sourceFormat = "png",
            targetFormat = "jpg",
            options = ImageConversionOptions(),
            outputFile = jpgOut,
            isConstrainedRam = false,
        )
        val decodedJpg = BitmapFactory.decodeFile(jpgOut.absolutePath)
        assertNotNull(decodedJpg)
        assertEquals(255, Color.red(decodedJpg.getPixel(10, 10)))
        assertEquals(255, Color.green(decodedJpg.getPixel(10, 10)))
        assertEquals(255, Color.blue(decodedJpg.getPixel(10, 10)))
        decodedJpg.recycle()
    }

    @Test
    fun viewModel_handleIncomingIntent_enqueuesSharedStreamsAndSharedText() {
        val samplePng = createSamplePng(File(tempDir, "shared_photo.png"), 24, 24)
        val app = context.applicationContext as Application
        val vm = FormatShiftViewModel(app)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(samplePng))
        }
        vm.handleIncomingIntent(sendIntent)

        val textIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_TEXT, """[{"name":"FormatShift","offline":true}]""")
        }
        vm.handleIncomingIntent(textIntent)

        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 10_000L
        while (vm.queue.value.size < 2 && System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()

        assertEquals(2, vm.queue.value.size)
        assertTrue(vm.queue.value.any { it.category == FileCategory.IMAGE })
        assertTrue(vm.queue.value.any { it.category == FileCategory.DATA && it.originalExtension == "json" })
    }
}
