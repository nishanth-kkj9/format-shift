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
        ffmpegAvailable: Boolean = false,
        ffmpegEncoders: Set<String> = emptySet(),
        ffmpegDecoders: Set<String> = emptySet(),
        freeCacheBytes: Long = 2L * 1024L * 1024L * 1024L,
    ) = DeviceCapabilities(
        apiLevel = 30,
        totalRamBytes = 3_000_000_000L, // ~3 GB RAM Vivo V2069
        isLowRamDevice = false,
        freeCacheBytes = freeCacheBytes,
        decoderMimes = setOf("audio/mpeg", "audio/mp4a-latm", "audio/flac", "video/avc"),
        encoderMimes = setOf("audio/mp4a-latm", "video/avc"),
        ffmpegAvailable = ffmpegAvailable,
        ffmpegEncoders = ffmpegEncoders,
        ffmpegDecoders = ffmpegDecoders,
        supportedAbis = listOf("arm64-v8a"),
    )

    @Test
    fun missingFfmpegAar_marksMp3OggFlacMkvAviAsDeviceUnavailable() {
        val device = baseVivoApi30Device(ffmpegAvailable = false)

        val mp3Decision = CapabilityPlanner.plan(FileCategory.AUDIO, "wav", "mp3", device)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, mp3Decision.status)
        assertFalse(mp3Decision.isRunnable)

        val mkvDecision = CapabilityPlanner.plan(FileCategory.VIDEO, "mp4", "mkv", device)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, mkvDecision.status)
        assertFalse(mkvDecision.isRunnable)

        val flvDecision = CapabilityPlanner.plan(FileCategory.VIDEO, "flv", "mp4", device)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, flvDecision.status)
        assertFalse(flvDecision.isRunnable)
    }

    @Test
    fun bundlingFfmpegAar_unlocksMp3MkvAndFlvAsBeta() {
        val device = baseVivoApi30Device(
            ffmpegAvailable = true,
            ffmpegEncoders = setOf("libmp3lame", "mpeg4", "aac", "libvorbis", "libopus", "libvpx-vp9", "flac", "gif", "pcm_s16le"),
            ffmpegDecoders = setOf("mp3", "mp3float", "pcm_s16le", "vorbis", "opus", "aac", "flac", "h264"),
        )

        val mp3Decision = CapabilityPlanner.plan(FileCategory.AUDIO, "wav", "mp3", device)
        assertEquals(CapabilityStatus.BETA, mp3Decision.status)
        assertEquals(EngineType.LOCAL_FFMPEG, mp3Decision.engine)
        assertTrue(mp3Decision.isRunnable)

        val mkvDecision = CapabilityPlanner.plan(FileCategory.VIDEO, "mp4", "mkv", device)
        assertEquals(CapabilityStatus.BETA, mkvDecision.status)
        assertEquals(EngineType.LOCAL_FFMPEG, mkvDecision.engine)
    }

    @Test
    fun avifDecode_requiresApi31OrDecoderOrFfmpeg() {
        val api30 = baseVivoApi30Device(ffmpegAvailable = false)
        val dec30 = CapabilityPlanner.plan(FileCategory.IMAGE, "avif", "png", api30)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, dec30.status)

        val api31 = api30.copy(apiLevel = 31)
        val dec31 = CapabilityPlanner.plan(FileCategory.IMAGE, "avif", "png", api31)
        assertTrue(dec31.isRunnable)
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
    fun auditMatrix_containsAll216ContractPairs() {
        val matrix = CapabilityPlanner.buildAuditMatrix(baseVivoApi30Device())
        assertEquals(216, matrix.size)
    }
    @Test
    fun webmAndMovAreNotAdvertisedFromMedia3CodecNamesAlone() {
        val device = baseVivoApi30Device().copy(
            encoderMimes = setOf("audio/mp4a-latm", "video/avc", "video/x-vnd.on2.vp9", "audio/opus")
        )
        val webm = CapabilityPlanner.plan(FileCategory.VIDEO, "mp4", "webm", device)
        val mov = CapabilityPlanner.plan(FileCategory.VIDEO, "mp4", "mov", device)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, webm.status)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, mov.status)
        assertFalse(webm.isRunnable)
        assertFalse(mov.isRunnable)
    }

    @Test
    fun ffmpegFormatRequiresItsActualEncoderRatherThanOnlyTheAar() {
        val device = baseVivoApi30Device(
            ffmpegAvailable = true,
            ffmpegDecoders = setOf("pcm_s16le", "mp3", "h264"),
            ffmpegEncoders = setOf("mpeg4", "aac"),
        )
        val mp3 = CapabilityPlanner.plan(FileCategory.AUDIO, "wav", "mp3", device)
        val mov = CapabilityPlanner.plan(FileCategory.VIDEO, "mp4", "mov", device)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, mp3.status)
        assertEquals(CapabilityStatus.BETA, mov.status)
    }

    @Test
    fun webmRequiresBothLibvpxAndLibopusEncoders() {
        val videoOnly = baseVivoApi30Device(
            ffmpegAvailable = true,
            ffmpegDecoders = setOf("h264", "aac", "opus"),
            ffmpegEncoders = setOf("libvpx-vp9"),
        )
        val complete = videoOnly.copy(ffmpegEncoders = setOf("libvpx-vp9", "libopus"))
        assertFalse(CapabilityPlanner.plan(FileCategory.VIDEO, "mp4", "webm", videoOnly).isRunnable)
        assertTrue(CapabilityPlanner.plan(FileCategory.VIDEO, "mp4", "webm", complete).isRunnable)
    }

    @Test
    fun avifFfmpegDecoderDoesNotPretendBitmapFactoryRouteCanDecodeIt() {
        val api30WithFfmpeg = baseVivoApi30Device(
            ffmpegAvailable = true,
            ffmpegDecoders = setOf("libdav1d", "av1", "h264"),
            ffmpegEncoders = setOf("libaom-av1"),
        )
        val decision = CapabilityPlanner.plan(FileCategory.IMAGE, "avif", "png", api30WithFfmpeg)
        assertEquals(CapabilityStatus.DEVICE_UNAVAILABLE, decision.status)
        assertFalse(decision.isRunnable)
    }

}
