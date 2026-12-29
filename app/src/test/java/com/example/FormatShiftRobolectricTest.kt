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
import kotlinx.coroutines.launch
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
    fun manifestLauncherActivity_isExportedAndResolvableWithFormatShiftLabel() {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        launcherIntent.`package` = context.packageName
        val launcherActivities = context.packageManager.queryIntentActivities(launcherIntent, 0)
        assertTrue("Expected a launchable MAIN/LAUNCHER activity", launcherActivities.isNotEmpty())
        val mainResolve = launcherActivities.first()
        assertEquals("com.example.MainActivity", mainResolve.activityInfo.name)
        assertTrue(mainResolve.activityInfo.exported)
        assertEquals("FormatShift", mainResolve.loadLabel(context.packageManager).toString())

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            `package` = context.packageName
        }
        val shareReceivers = context.packageManager.queryIntentActivities(shareIntent, 0)
        assertTrue("Expected share target activity to resolve", shareReceivers.isNotEmpty())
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
    fun androidImageEngine_convertsIcoToPngAndSvgToRasterTargets() = runTest {
        val srcPng = createSamplePng(File(tempDir, "src_for_ico.png"), 48, 48)
        val icoFile = File(tempDir, "sample.ico")
        AndroidImageEngine.convert(
            contentResolver = context.contentResolver,
            sourceUri = Uri.fromFile(srcPng),
            sourceFormat = "png",
            targetFormat = "ico",
            options = ImageConversionOptions(),
            outputFile = icoFile,
            isConstrainedRam = false,
        ) {}
        assertTrue(icoFile.exists() && icoFile.length() > 22L)

        val pngFromIco = File(tempDir, "from_ico.png")
        AndroidImageEngine.convert(
            contentResolver = context.contentResolver,
            sourceUri = Uri.fromFile(icoFile),
            sourceFormat = "ico",
            targetFormat = "png",
            options = ImageConversionOptions(),
            outputFile = pngFromIco,
            isConstrainedRam = false,
        ) {}
        val icoEvidence = OutputValidator.validate(pngFromIco, FileCategory.IMAGE, "png")
        assertTrue(icoEvidence.verified)

        val svgFile = File(tempDir, "vector.svg").apply {
            writeText(
                """<svg xmlns="http://www.w3.org/2000/svg" width="64" height="64"><rect width="64" height="64" fill="#4F46E5"/></svg>""",
                Charsets.UTF_8
            )
        }
        for (tgt in listOf("png", "bmp", "ico", "gif")) {
            val out = File(tempDir, "from_svg.$tgt")
            AndroidImageEngine.convert(
                contentResolver = context.contentResolver,
                sourceUri = Uri.fromFile(svgFile),
                sourceFormat = "svg",
                targetFormat = tgt,
                options = ImageConversionOptions(),
                outputFile = out,
                isConstrainedRam = true,
            ) {}
            val evidence = OutputValidator.validate(out, FileCategory.IMAGE, tgt)
            assertTrue("Expected verified SVG -> .$tgt", evidence.verified)
        }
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

    @Test
    fun safStorageHelper_sanitizesBaseNamesAndDeduplicatesCollisions() {
        assertEquals("report_2026_final", com.example.storage.SafStorageHelper.sanitizeOutputBaseName(" report/2026:final "))
        assertEquals("converted", com.example.storage.SafStorageHelper.sanitizeOutputBaseName("   ...  "))

        val existing = setOf("photo.jpg", "photo (1).jpg")
        assertEquals("photo (2).jpg", com.example.storage.SafStorageHelper.buildUniqueFileName("photo.jpg", existing))
        assertEquals("notes.txt", com.example.storage.SafStorageHelper.buildUniqueFileName("notes.txt", existing))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun viewModel_saveOptions_appliesCustomOutputName() {
        val samplePng = createSamplePng(File(tempDir, "origin.png"), 20, 20)
        val app = context.applicationContext as Application
        val vm = FormatShiftViewModel(app)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        vm.addUris(listOf(Uri.fromFile(samplePng)))
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 5_000L
        while ((vm.queue.value.isEmpty() || vm.queue.value.any { it.state == TaskState.PROBING }) &&
            System.currentTimeMillis() < deadline
        ) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()

        val id = vm.queue.value.first().id
        vm.saveOptions(id, ConversionOptions(customOutputName = "my_custom_export"))
        assertEquals("my_custom_export", vm.queue.value.first().options.customOutputName)
    }

    @Test
    fun outputNameTemplate_formatsAllModesCorrectly() {
        assertEquals(
            "vacation_converted",
            com.example.core.OutputNameTemplate.SUFFIX_CONVERTED.formatBaseName("vacation", "webp", "20261224")
        )
        assertEquals(
            "vacation_to_webp",
            com.example.core.OutputNameTemplate.SUFFIX_FORMAT.formatBaseName("vacation", "WEBP", "20261224")
        )
        assertEquals(
            "vacation_20261224",
            com.example.core.OutputNameTemplate.WITH_DATE.formatBaseName("vacation", "webp", "20261224")
        )
        assertEquals(
            "vacation",
            com.example.core.OutputNameTemplate.ORIGINAL.formatBaseName("vacation", "webp", "20261224")
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun androidImageEngine_targetMaxFileSizeKb_reducesJpegSizeComparedToMaxQuality() {
        val srcFile = File(tempDir, "noisy_source.png")
        val bmp = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = android.graphics.Paint()
        for (y in 0 until 240 step 8) {
            for (x in 0 until 240 step 8) {
                paint.color = Color.rgb((x * 13 + y * 7) % 256, (x * 5 + y * 19) % 256, (x * 23 + y * 3) % 256)
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + 8).toFloat(), (y + 8).toFloat(), paint)
            }
        }
        FileOutputStream(srcFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val highOut = File(tempDir, "high.jpg")
        AndroidImageEngine.convert(
            contentResolver = context.contentResolver,
            sourceUri = Uri.fromFile(srcFile),
            sourceFormat = "png",
            targetFormat = "jpg",
            options = ImageConversionOptions(quality = 100),
            outputFile = highOut,
            isConstrainedRam = false,
        )

        val budgetedOut = File(tempDir, "budgeted.jpg")
        AndroidImageEngine.convert(
            contentResolver = context.contentResolver,
            sourceUri = Uri.fromFile(srcFile),
            sourceFormat = "png",
            targetFormat = "jpg",
            options = ImageConversionOptions(quality = 100, maxFileSizeKb = 10),
            outputFile = budgetedOut,
            isConstrainedRam = false,
        )

        assertTrue(budgetedOut.exists() && budgetedOut.length() > 0L)
        assertTrue(
            "Expected budgeted JPEG (${budgetedOut.length()} B) <= max-quality JPEG (${highOut.length()} B)",
            budgetedOut.length() <= highOut.length()
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun viewModel_workflowPresetAndUndoRestore_workProperly() {
        val samplePng = createSamplePng(File(tempDir, "workflow_src.png"), 32, 32)
        val app = context.applicationContext as Application
        val vm = FormatShiftViewModel(app)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        vm.addUris(
            uris = listOf(Uri.fromFile(samplePng)),
            preferredTarget = "jpg",
            preferredImageOptions = ImageConversionOptions(quality = 78, maxWidth = 1280, maxHeight = 1280),
        )
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 5_000L
        while ((vm.queue.value.isEmpty() || vm.queue.value.any { it.state == TaskState.PROBING }) &&
            System.currentTimeMillis() < deadline
        ) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()

        val added = vm.queue.value.first()
        assertEquals("jpg", added.targetFormat)
        assertEquals(78, added.options.image.quality)
        assertEquals(1280, added.options.image.maxWidth)

        vm.removeItem(added.id, deleteUnreferencedFile = false)
        assertTrue(vm.queue.value.isEmpty())

        vm.restoreRemovedItem(added, 0)
        assertEquals(1, vm.queue.value.size)
        assertEquals(added.id, vm.queue.value.first().id)
    }

    @Test
    fun conversionRouter_readTextBounded_stopsAtSafetyLimit() {
        val ok = com.example.mediaengine.ConversionRouter.readTextBounded(java.io.StringReader("hello"), 10)
        assertEquals("hello", ok)

        val tooBig = runCatching {
            com.example.mediaengine.ConversionRouter.readTextBounded(java.io.StringReader("0123456789ABCDEF"), 8)
        }
        assertTrue(tooBig.isFailure)
    }

    @Test
    fun dataDocumentConverter_guardsLeadingWhitespaceFormulaAndObfuscatedUrls() {
        val json = kotlinx.serialization.json.Json.parseToJsonElement("""[{"expr":"  =SUM(A1:A2)"}]""")
        val csv = com.example.documentengine.DataDocumentConverter.jsonToCsv(json)
        assertTrue("Expected formula prefix quote guard for leading spaces: $csv", csv.contains("'  =SUM(A1:A2)"))

        val html = com.example.documentengine.DataDocumentConverter.markdownToHtml("[click](java\tscript:alert(1))")
        assertFalse("Obfuscated javascript: scheme must be neutralized: $html", html.contains("script:alert"))
        assertTrue(html.contains("href=\"#\""))
    }

    @Test
    fun outputValidator_validatesWellFormedXmlAndRejectsMalformedOrDtdXml() {
        val validXml = File(tempDir, "valid.xml").apply {
            writeText("""<?xml version="1.0" encoding="UTF-8"?><root><item>ok</item></root>""", Charsets.UTF_8)
        }
        val ev = OutputValidator.validate(validXml, FileCategory.DATA, "xml")
        assertTrue(ev.verified)

        val brokenXml = File(tempDir, "broken.xml").apply {
            writeText("""<?xml version="1.0" encoding="UTF-8"?><root><unclosed></root>""", Charsets.UTF_8)
        }
        assertTrue(runCatching { OutputValidator.validate(brokenXml, FileCategory.DATA, "xml") }.isFailure)

        val dtdXml = File(tempDir, "dtd.xml").apply {
            writeText(
                """<?xml version="1.0"?><!DOCTYPE root [<!ENTITY xxe "bad">]><root>&xxe;</root>""",
                Charsets.UTF_8
            )
        }
        assertTrue(runCatching { OutputValidator.validate(dtdXml, FileCategory.DATA, "xml") }.isFailure)
    }

    @Test
    fun viewModel_handleIncomingIntent_rejectsNonContentOrFileSchemes() {
        val app = context.applicationContext as Application
        val vm = FormatShiftViewModel(app)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val httpIntent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("https://example.com/untrusted.png")
            type = "image/png"
        }
        vm.handleIncomingIntent(httpIntent)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Non-local URI schemes must be rejected", vm.queue.value.isEmpty())
    }

    @Test
    fun conversionForegroundService_reportsStartFailureWithoutCrashing() = runTest {
        val failingContext = object : android.content.ContextWrapper(context) {
            override fun startForegroundService(service: Intent?): android.content.ComponentName? {
                throw IllegalStateException("Background start restricted")
            }

            override fun startService(service: Intent?): android.content.ComponentName? {
                throw IllegalStateException("Background start restricted")
            }
        }
        val errors = mutableListOf<String>()
        val job = backgroundScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) {
            com.example.service.ConversionForegroundService.serviceErrors.collect { errors.add(it) }
        }
        try {
            val started = com.example.service.ConversionForegroundService.startOrUpdate(
                context = failingContext,
                title = "Converting",
                detail = "test",
                progress = 20,
            )
            assertFalse(started)
            assertTrue("Expected serviceErrors emission on start failure", errors.isNotEmpty())
        } finally {
            job.cancel()
        }
    }

    @Test
    fun outputValidator_rejectsMalformedJsonAndHtmlMissingRoot() {
        val badJson = File(tempDir, "bad.json").apply { writeText("{not valid json", Charsets.UTF_8) }
        assertTrue(runCatching { OutputValidator.validate(badJson, FileCategory.DATA, "json") }.isFailure)

        val badHtml = File(tempDir, "bad.html").apply { writeText("plain text only", Charsets.UTF_8) }
        assertTrue(runCatching { OutputValidator.validate(badHtml, FileCategory.DOCUMENT, "html") }.isFailure)
    }
}
