package com.example

import com.example.core.FileCategory
import com.example.mediaengine.FormatDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatDetectorTest {

    @Test
    fun sniffMagic_detectsCommonImageAudioAndVideoSignatures() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val wavHeader = "RIFF\u0000\u0000\u0000\u0000WAVE".toByteArray(Charsets.US_ASCII)
        val flacHeader = "fLaC\u0000\u0000\u0000\u0022".toByteArray(Charsets.US_ASCII)
        val mp4Header = "\u0000\u0000\u0000\u0018ftypisom".toByteArray(Charsets.US_ASCII)

        val png = FormatDetector.detect("photo.bin", null, pngHeader)
        assertEquals(FileCategory.IMAGE, png.category)
        assertEquals("png", png.sourceFormat)
        assertTrue(png.detectedFromMagicBytes)

        val jpg = FormatDetector.detect("photo.jpg", null, jpgHeader)
        assertEquals("jpg", jpg.sourceFormat)

        val wav = FormatDetector.detect("clip.bin", null, wavHeader)
        assertEquals(FileCategory.AUDIO, wav.category)
        assertEquals("wav", wav.sourceFormat)

        val flac = FormatDetector.detect("track.flac", null, flacHeader)
        assertEquals(FileCategory.AUDIO, flac.category)
        assertEquals("flac", flac.sourceFormat)

        val mp4 = FormatDetector.detect("video.mp4", null, mp4Header)
        assertEquals(FileCategory.VIDEO, mp4.category)
        assertEquals("mp4", mp4.sourceFormat)
    }

    @Test(expected = IllegalArgumentException::class)
    fun renamedPdfDisguisedAsJpg_isRejectedByMagicBytes() {
        val pdfBytes = "%PDF-1.7\n...".toByteArray(Charsets.US_ASCII)
        FormatDetector.detect("fake_photo.jpg", "image/jpeg", pdfBytes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun xmlAndYamlSources_areRejected() {
        FormatDetector.detect("config.xml", "application/xml")
    }

    @Test(expected = IllegalArgumentException::class)
    fun avifImages_areRejected() {
        val avifHeader = "\u0000\u0000\u0000\u0018ftypavif".toByteArray(Charsets.US_ASCII)
        FormatDetector.detect("photo.avif", "image/avif", avifHeader)
    }

    @Test(expected = IllegalArgumentException::class)
    fun flvAndAviVideos_areRejected() {
        val flvHeader = "FLV\u0001\u0005".toByteArray(Charsets.US_ASCII)
        FormatDetector.detect("clip.flv", "video/x-flv", flvHeader)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aviRiffVideo_isRejected() {
        val aviHeader = "RIFF\u0000\u0000\u0000\u0000AVI ".toByteArray(Charsets.US_ASCII)
        FormatDetector.detect("clip.avi", "video/x-msvideo", aviHeader)
    }

    @Test(expected = IllegalArgumentException::class)
    fun webaAudio_isRejected() {
        FormatDetector.detect("audio.weba", "audio/webm")
    }
}
