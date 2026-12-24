package com.example

import com.example.core.CapabilityPlanner
import com.example.core.CapabilityStatus
import com.example.core.ConversionOptions
import com.example.core.DeviceCapabilities
import com.example.core.Dimensions
import com.example.core.EngineType
import com.example.core.FileCategory
import com.example.core.VideoConversionOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityPlannerTest {

    private fun baseVivoApi30Device(
        freeCacheBytes: Long = 2L * 1024L * 1024L * 1024L,
        decoderMimes: Set<String> = setOf(
            "audio/mpeg",
            "audio/mp4a-latm",
            "audio/flac",
            "audio/vorbis",
            "audio/opus",
            "video/avc",
        ),
        encoderMimes: Set<String> = setOf("audio/mp4a-latm", "video/avc"),
    ) = DeviceCapabilities(
        apiLevel = 30,
        totalRamBytes = 3_000_000_000L,
        isLowRamDevice = false,
        freeCacheBytes = freeCacheBytes,
        decoderMimes = decoderMimes,
        encoderMimes = encoderMimes,
        supportedAbis = listOf("arm64-v8a"),
    )

    @Test
    fun svgConversion_usesSvgRendererForRasterAndExcludesSvgToSvg() {
        val device = baseVivoApi30Device()

        val svgToPng = CapabilityPlanner.plan(FileCategory.IMAGE, "svg", "png", device)
        assertTrue(svgToPng.isRunnable)
        assertEquals(EngineType.SVG_RENDERER, svgToPng.engine)
        assertEquals(CapabilityStatus.STABLE, svgToPng.status)

        val svgToBmp = CapabilityPlanner.plan(FileCategory.IMAGE, "svg", "bmp", device)
        assertTrue(svgToBmp.isRunnable)
        assertEquals(EngineType.SVG_RENDERER, svgToBmp.engine)

        val svgToSvg = CapabilityPlanner.plan(FileCategory.IMAGE, "svg", "svg", device)
        assertFalse(svgToSvg.isRunnable)
        assertEquals(CapabilityStatus.UNSUPPORTED, svgToSvg.status)
    }

    @Test
    fun heicDecode_requiresApi28OrHigher() {
        val api26 = baseVivoApi30Device().copy(apiLevel = 26)
        val dec26 = CapabilityPlanner.plan(FileCategory.IMAGE, "heic", "png", api26)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, dec26.status)
        assertFalse(dec26.isRunnable)

        val api30 = baseVivoApi30Device()
        val dec30 = CapabilityPlanner.plan(FileCategory.IMAGE, "heic", "png", api30)
        assertTrue(dec30.isRunnable)
        assertEquals(EngineType.ANDROID_IMAGE, dec30.engine)
    }

    @Test
    fun audioPlanning_checksDeviceDecodersAndAacEncoder_andAcceptsOggOpus() {
        val device = baseVivoApi30Device()

        val mp3ToWav = CapabilityPlanner.plan(FileCategory.AUDIO, "mp3", "wav", device)
        assertTrue(mp3ToWav.isRunnable)
        assertEquals(EngineType.MEDIA3_MEDIACODEC, mp3ToWav.engine)

        val wavToM4a = CapabilityPlanner.plan(FileCategory.AUDIO, "wav", "m4a", device)
        assertTrue(wavToM4a.isRunnable)

        val opusOnlyOgg = device.copy(decoderMimes = setOf("audio/opus"))
        val oggToWav = CapabilityPlanner.plan(FileCategory.AUDIO, "ogg", "wav", opusOnlyOgg)
        assertTrue(oggToWav.isRunnable)

        val noAacEnc = device.copy(encoderMimes = emptySet())
        val wavToAac = CapabilityPlanner.plan(FileCategory.AUDIO, "wav", "aac", noAacEnc)
        assertFalse(wavToAac.isRunnable)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, wavToAac.status)
    }

    @Test
    fun silentVideo_disallowsAudioExtractionTargets() {
        val device = baseVivoApi30Device()
        val selectable = CapabilityPlanner.getSelectableTargets(
            category = FileCategory.VIDEO,
            sourceFormat = "mp4",
            device = device,
            sourceHasAudio = false,
        )
        assertEquals(listOf("mp4", "gif"), selectable)

        val m4aDecision = CapabilityPlanner.plan(
            category = FileCategory.VIDEO,
            sourceFormat = "mp4",
            targetFormat = "m4a",
            device = device,
            sourceHasAudio = false,
        )
        assertFalse(m4aDecision.isRunnable)
        assertEquals(CapabilityStatus.UNSUPPORTED, m4aDecision.status)
    }

    @Test
    fun lowRamHeuristics_emitWarningsForLargeImagesAnd1080pVideo() {
        val device = baseVivoApi30Device()
        val largeImgDecision = CapabilityPlanner.plan(
            category = FileCategory.IMAGE,
            sourceFormat = "png",
            targetFormat = "jpg",
            device = device,
            sourceDimensions = Dimensions(5000, 4000)
        )
        assertTrue(largeImgDecision.isRunnable)
        assertNotNull(largeImgDecision.lowRamWarning)

        val videoDecision = CapabilityPlanner.plan(
            category = FileCategory.VIDEO,
            sourceFormat = "mp4",
            targetFormat = "mp4",
            device = device,
            options = ConversionOptions(video = VideoConversionOptions(resolution = "1080p"))
        )
        assertNotNull(videoDecision.lowRamWarning)
    }

    @Test
    fun lowFreeSpace_returnsDeviceUnavailable() {
        val tightDisk = baseVivoApi30Device(freeCacheBytes = 4L * 1024L * 1024L)
        val decision = CapabilityPlanner.plan(
            category = FileCategory.VIDEO,
            sourceFormat = "mp4",
            targetFormat = "mp4",
            device = tightDisk,
            fileSizeBytes = 20L * 1024L * 1024L
        )
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, decision.status)
        assertFalse(decision.isRunnable)
    }

    @Test
    fun auditMatrix_containsAll126NativeContractPairsAndAllRunnableOnCapableDevice() {
        val matrix = CapabilityPlanner.buildAuditMatrix(baseVivoApi30Device())
        assertEquals(126, matrix.size)
        assertTrue(matrix.all { it.decision.isRunnable })
    }
}
