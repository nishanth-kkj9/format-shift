package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.CapabilityCheckResult
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.OutputMuxerKind
import com.example.mediaengine.AndroidCodecCapabilityInspector
import com.example.mediaengine.AndroidImagePreflightInspector
import com.example.mediaengine.AndroidTextPreflightInspector
import com.example.mediaengine.FormatDetector
import com.example.mediaengine.ImageInspectionResult
import com.example.mediaengine.TextInspectionResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SourcePreflightRobolectricTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "preflight_robo_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun teardown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun inspectFromUri_detectsZeroByteFileAutomaticallyAsDamaged() {
        val emptyFile = File(tempDir, "empty.png").apply { createNewFile() }
        val probe = FormatDetector.inspectFromUri(
            contentResolver = context.contentResolver,
            uri = Uri.fromFile(emptyFile),
            fileName = "empty.png",
            mimeType = "image/png",
        )
        assertEquals(FileProbeState.DAMAGED_OR_UNREADABLE, probe.state)
        assertTrue(probe.eligibleRoutes.isEmpty())
    }

    @Test
    fun imageInspector_validatesRealPngCorruptPngSafeSvgUnsafeSvgAndIco() {
        val validPng = File(tempDir, "valid.png")
        val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(Color.BLUE)
        FileOutputStream(validPng).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val pngRes = AndroidImagePreflightInspector(context.contentResolver, Uri.fromFile(validPng))
            .inspectImage("png", maxAllowedPixels = 10_000_000L)
        assertTrue(pngRes is ImageInspectionResult.Decodable)
        val decoded = pngRes as ImageInspectionResult.Decodable
        assertTrue(decoded.info.decodeSamplePassed)
        assertEquals(64, decoded.info.width)
        assertEquals(48, decoded.info.height)

        val corruptPng = File(tempDir, "corrupt.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(32) { 0x11 })
        }
        val corruptRes = AndroidImagePreflightInspector(context.contentResolver, Uri.fromFile(corruptPng))
            .inspectImage("png", maxAllowedPixels = 10_000_000L)
        assertTrue(corruptRes is ImageInspectionResult.Damaged)

        val safeSvg = File(tempDir, "safe.svg").apply {
            writeText("""<svg xmlns="http://www.w3.org/2000/svg" width="100" height="80"><rect width="100" height="80" fill="red"/></svg>""")
        }
        val safeSvgRes = AndroidImagePreflightInspector(context.contentResolver, Uri.fromFile(safeSvg))
            .inspectImage("svg", maxAllowedPixels = 10_000_000L)
        assertTrue(safeSvgRes is ImageInspectionResult.Decodable)

        val unsafeSvg = File(tempDir, "xss.svg").apply {
            writeText("""<svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><script>alert(1)</script></svg>""")
        }
        val unsafeSvgRes = AndroidImagePreflightInspector(context.contentResolver, Uri.fromFile(unsafeSvg))
            .inspectImage("svg", maxAllowedPixels = 10_000_000L)
        assertTrue(unsafeSvgRes is ImageInspectionResult.Damaged)

        val validIco = File(tempDir, "icon.ico").apply {
            writeBytes(
                byteArrayOf(
                    0x00, 0x00, 0x01, 0x00, 0x01, 0x00, // ICONDIR: 1 image
                    0x20, 0x20, 0x00, 0x00, 0x01, 0x00, 0x20, 0x00, // 32x32 32bpp
                    0x00, 0x00, 0x00, 0x00, 0x16, 0x00, 0x00, 0x00,
                )
            )
        }
        val icoRes = AndroidImagePreflightInspector(context.contentResolver, Uri.fromFile(validIco))
            .inspectImage("ico", maxAllowedPixels = 10_000_000L)
        assertTrue(icoRes is ImageInspectionResult.Decodable)
    }

    @Test
    fun textInspector_validatesJsonRejectsInvalidUtf8BlankNullAndOversized() {
        val validJson = File(tempDir, "ok.json").apply { writeText("""{"a":[1,2,3]}""", Charsets.UTF_8) }
        val jsonRes = AndroidTextPreflightInspector(context.contentResolver, Uri.fromFile(validJson))
            .inspectText("json", maxChars = 10_000)
        assertTrue(jsonRes is TextInspectionResult.Valid)

        val invalidUtf8 = File(tempDir, "bad.txt").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0xC3.toByte(), 0x28, 0x80.toByte()))
        }
        val utf8Res = AndroidTextPreflightInspector(context.contentResolver, Uri.fromFile(invalidUtf8))
            .inspectText("txt", maxChars = 10_000)
        assertTrue("Invalid UTF-8 must be rejected as Damaged, got $utf8Res", utf8Res is TextInspectionResult.Damaged)

        val nulFile = File(tempDir, "nul.txt").apply { writeBytes(byteArrayOf('a'.code.toByte(), 0x00, 'b'.code.toByte())) }
        val nulRes = AndroidTextPreflightInspector(context.contentResolver, Uri.fromFile(nulFile))
            .inspectText("txt", maxChars = 10_000)
        assertTrue(nulRes is TextInspectionResult.Damaged)

        val oversized = File(tempDir, "big.txt").apply { writeText("x".repeat(500)) }
        val bigRes = AndroidTextPreflightInspector(context.contentResolver, Uri.fromFile(oversized))
            .inspectText("txt", maxChars = 100)
        assertTrue(bigRes is TextInspectionResult.ResourceLimited)
    }

    @Test
    fun codecInspector_checksBuiltInMuxersAndRejectsNone() {
        assertEquals(CapabilityCheckResult.UNSUPPORTED, AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.NONE, 35))
        assertEquals(CapabilityCheckResult.SUPPORTED, AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.MEDIA3_MP4_DEFAULT, 35))
        assertEquals(CapabilityCheckResult.SUPPORTED, AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.GIF89A_WRITER, 35))
        assertEquals(CapabilityCheckResult.SUPPORTED, AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.RIFF_WAV_WRITER, 26))
        assertEquals(CapabilityCheckResult.SUPPORTED, AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.RAW_ADTS_STREAM, 26))
    }

    @Test
    fun inspectFromUri_mislabeledRealPngReportsImageMismatchAndRecognizedOnly() {
        val realPng = File(tempDir, "photo.jpg")
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        FileOutputStream(realPng).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val probe = FormatDetector.inspectFromUri(
            contentResolver = context.contentResolver,
            uri = Uri.fromFile(realPng),
            fileName = "photo.jpg",
            mimeType = "image/jpeg",
        )
        assertEquals(FileProbeState.RECOGNIZED, probe.state)
        assertEquals(FileCategory.IMAGE, probe.source?.category)
        assertEquals("png", probe.source?.containerFormat)
        assertTrue(probe.source!!.extensionMismatch)
        assertTrue(probe.source!!.mimeMismatch)
        assertTrue(probe.eligibleRoutes.isEmpty())
    }
}
