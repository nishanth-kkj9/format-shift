package com.example

import com.example.core.DetectionConfidence
import com.example.core.EvidenceLevel
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.mediaengine.FormatDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatDetectorTest {

    private fun padTo(bytes: ByteArray, size: Int): ByteArray =
        if (bytes.size >= size) bytes else bytes + ByteArray(size - bytes.size)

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

    // ---- Phase 2 evidence, mismatch, ambiguous container, and text probe tests ----

    @Test
    fun inspect_validMagicMatchesRecognizedNotReady() {
        val pngBytes = padTo(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), 33)
        val probe = FormatDetector.inspect("photo.png", "image/png", pngBytes, fileSizeBytes = 1024L)
        assertEquals(FileProbeState.RECOGNIZED, probe.state)
        assertTrue(probe.eligibleRoutes.isEmpty())
        assertEquals("png", probe.source?.containerFormat)
        assertEquals(FileCategory.IMAGE, probe.source?.category)
        assertTrue(EvidenceLevel.MAGIC_SIGNATURE in probe.source!!.detectedFrom)
    }

    @Test
    fun inspect_mislabeledFilesReportContentEvidenceAndMismatch() {
        val pngBytes = padTo(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), 33)
        val pngAsJpg = FormatDetector.inspect("photo.jpg", "image/jpeg", pngBytes, fileSizeBytes = 500L)
        assertEquals(FileProbeState.RECOGNIZED, pngAsJpg.state)
        assertEquals("png", pngAsJpg.source?.containerFormat)
        assertTrue(pngAsJpg.source!!.extensionMismatch)
        assertTrue(pngAsJpg.source!!.mimeMismatch)
        assertTrue(pngAsJpg.userMessage.contains("PNG"))

        val pdfBytes = "%PDF-1.7\n1 0 obj".toByteArray(Charsets.US_ASCII)
        val pdfAsJpg = FormatDetector.inspect("scan.jpg", "image/jpeg", pdfBytes, fileSizeBytes = 2048L)
        assertEquals(FileProbeState.UNSUPPORTED_FORMAT, pdfAsJpg.state)
        assertTrue(pdfAsJpg.source!!.extensionMismatch)
        assertTrue(pdfAsJpg.eligibleRoutes.isEmpty())

        val wavBytes = padTo("RIFF\u0024\u0000\u0000\u0000WAVEfmt ".toByteArray(Charsets.US_ASCII), 44)
        val wavAsMp4 = FormatDetector.inspect("song.mp4", "video/mp4", wavBytes, fileSizeBytes = 4096L)
        assertEquals(FileProbeState.RECOGNIZED, wavAsMp4.state)
        assertEquals("wav", wavAsMp4.source?.containerFormat)
        assertEquals(FileCategory.AUDIO, wavAsMp4.source?.category)
        assertTrue(wavAsMp4.source!!.extensionMismatch)
        assertTrue(wavAsMp4.source!!.mimeMismatch)
    }

    @Test
    fun inspect_unknownBinaryNeverBecomesTxt_evenWithoutExtensionOrNamedTxt() {
        val binary = byteArrayOf(0x13, 0x00, 0x7F, 0x8A.toByte(), 0xFE.toByte(), 0x01, 0x02, 0x03, 0x04, 0x99.toByte())

        val noExt = FormatDetector.inspect("mysteryfile", null, binary, fileSizeBytes = binary.size.toLong())
        assertEquals(FileProbeState.UNKNOWN_FORMAT, noExt.state)
        assertNull(noExt.source?.category)
        assertNull(noExt.source?.containerFormat)
        assertTrue(noExt.eligibleRoutes.isEmpty())

        val namedTxt = FormatDetector.inspect("fake.txt", "text/plain", binary, fileSizeBytes = binary.size.toLong())
        assertEquals(FileProbeState.UNKNOWN_FORMAT, namedTxt.state)
        assertNull(namedTxt.source?.category)
        assertTrue(namedTxt.source!!.mimeMismatch)

        val invalidUtf8 = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0xC3.toByte(), 0x28, 0xA0.toByte(), 0xA1.toByte())
        val badText = FormatDetector.inspect("bad.txt", "text/plain", invalidUtf8, fileSizeBytes = invalidUtf8.size.toLong())
        assertEquals(FileProbeState.UNKNOWN_FORMAT, badText.state)
    }

    @Test
    fun inspect_providerMimeIsNeverSoleProofWhenHeaderIsEmpty() {
        val emptyProbe = FormatDetector.inspect("image.png", "image/png", ByteArray(0), fileSizeBytes = null)
        assertEquals(FileProbeState.UNKNOWN_FORMAT, emptyProbe.state)
        assertNull(emptyProbe.source?.category)
        assertEquals(DetectionConfidence.LOW_HINT_ONLY, emptyProbe.source?.confidence)
        assertTrue(emptyProbe.eligibleRoutes.isEmpty())
    }

    @Test
    fun inspect_zeroByteAndTruncatedHeadersBecomeDamagedNotReady() {
        val zero = FormatDetector.inspect("empty.png", "image/png", ByteArray(0), fileSizeBytes = 0L)
        assertEquals(FileProbeState.DAMAGED_OR_UNREADABLE, zero.state)
        assertTrue(zero.eligibleRoutes.isEmpty())

        val truncPng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val probe = FormatDetector.inspect("trunc.png", "image/png", truncPng, fileSizeBytes = truncPng.size.toLong())
        assertEquals(FileProbeState.DAMAGED_OR_UNREADABLE, probe.state)
        assertEquals("png", probe.source?.containerFormat)
        assertTrue(probe.eligibleRoutes.isEmpty())

        val truncWav = "RIFF\u0000\u0000\u0000\u0000WAVE".toByteArray(Charsets.US_ASCII)
        val wavProbe = FormatDetector.inspect("trunc.wav", "audio/wav", truncWav, fileSizeBytes = truncWav.size.toLong())
        assertEquals(FileProbeState.DAMAGED_OR_UNREADABLE, wavProbe.state)
    }

    @Test
    fun inspect_threeGpAndGenericIsoBmffStayAmbiguousWithoutTracks() {
        val threeGp = padTo("\u0000\u0000\u0000\u0018ftyp3gp4\u0000\u0000\u0002\u00003gp4isom".toByteArray(Charsets.US_ASCII), 24)
        val probe3gp = FormatDetector.inspect("clip.3gp", "audio/3gpp", threeGp, fileSizeBytes = 10_000L)
        assertEquals(FileProbeState.RECOGNIZED, probe3gp.state)
        assertEquals("3gp", probe3gp.source?.containerFormat)
        assertNull("3GP category must stay null until track inspection", probe3gp.source?.category)
        assertNull(probe3gp.source?.sourceHasAudio)
        assertNull(probe3gp.source?.sourceHasVideo)

        val legacy3gp = FormatDetector.detect("clip.3gp", "audio/3gpp", threeGp)
        assertTrue(legacy3gp.isAmbiguousContainer)
        assertTrue("Legacy detect must not emit branch-order targets for 3GP", legacy3gp.availableTargets.isEmpty())

        val mp4Box = padTo("\u0000\u0000\u0000\u0018ftypisom\u0000\u0000\u0002\u0000isommp42".toByteArray(Charsets.US_ASCII), 24)
        val probeMp4 = FormatDetector.inspect("media.mp4", "video/mp4", mp4Box, fileSizeBytes = 50_000L)
        assertEquals(FileProbeState.RECOGNIZED, probeMp4.state)
        assertEquals("mp4", probeMp4.source?.containerFormat)
        assertNull("Generic ISO-BMFF container category must await track inspection", probeMp4.source?.category)
    }

    @Test
    fun inspect_avifWrappedWithMif1BrandIsRejected_andUnknownEbmlIsNotDefaultedToMkv() {
        val mif1Avif = "\u0000\u0000\u0000\u0018ftypmif1\u0000\u0000\u0000\u0000mif1avif".toByteArray(Charsets.US_ASCII)
        val avifProbe = FormatDetector.inspect("photo.heic", "image/heic", mif1Avif, fileSizeBytes = 2048L)
        assertEquals(FileProbeState.UNSUPPORTED_FORMAT, avifProbe.state)
        assertEquals("avif", avifProbe.source?.containerFormat)

        val ebmlUnknown = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x10)
        val ebmlProbe = FormatDetector.inspect("stream.bin", null, ebmlUnknown, fileSizeBytes = 2048L)
        assertEquals(FileProbeState.RECOGNIZED, ebmlProbe.state)
        assertEquals("ebml", ebmlProbe.source?.containerFormat)
        assertNull(ebmlProbe.source?.category)
    }

    @Test
    fun inspect_boundedTextProbeDetectsValidSubsetAndRejectsXmlOrMalformedJson() {
        val json = """{"name":"FormatShift","ok":true}""".toByteArray(Charsets.UTF_8)
        val jsonProbe = FormatDetector.inspect("data_no_ext", null, json, fileSizeBytes = json.size.toLong())
        assertEquals(FileProbeState.RECOGNIZED, jsonProbe.state)
        assertEquals("json", jsonProbe.source?.containerFormat)
        assertEquals(FileCategory.DATA, jsonProbe.source?.category)
        assertEquals(true, jsonProbe.source?.textInfo?.structureVerified)

        val badJson = """{"broken": }""".toByteArray(Charsets.UTF_8)
        val badJsonProbe = FormatDetector.inspect("broken.json", "application/json", badJson, fileSizeBytes = badJson.size.toLong())
        assertEquals(FileProbeState.DAMAGED_OR_UNREADABLE, badJsonProbe.state)

        val csv = "name,age\nAlice,30\nBob,25\n".toByteArray(Charsets.UTF_8)
        val csvProbe = FormatDetector.inspect("rows_no_ext", null, csv, fileSizeBytes = csv.size.toLong())
        assertEquals("csv", csvProbe.source?.containerFormat)
        assertEquals(FileCategory.DATA, csvProbe.source?.category)

        val tsv = "name\tage\nAlice\t30\nBob\t25\n".toByteArray(Charsets.UTF_8)
        val tsvProbe = FormatDetector.inspect("rows.tsv", null, tsv, fileSizeBytes = tsv.size.toLong())
        assertEquals("tsv", tsvProbe.source?.containerFormat)

        val plainText = "Hello world from an extensionless UTF-8 note.".toByteArray(Charsets.UTF_8)
        val txtProbe = FormatDetector.inspect("README", null, plainText, fileSizeBytes = plainText.size.toLong())
        assertEquals("txt", txtProbe.source?.containerFormat)
        assertEquals(FileCategory.DOCUMENT, txtProbe.source?.category)
        assertTrue(EvidenceLevel.TEXT_CONTENT_VERIFIED in txtProbe.source!!.detectedFrom)

        val xmlAsTxt = """<?xml version="1.0"?><root><a/></root>""".toByteArray(Charsets.UTF_8)
        val xmlProbe = FormatDetector.inspect("disguised.txt", "text/plain", xmlAsTxt, fileSizeBytes = xmlAsTxt.size.toLong())
        assertEquals(FileProbeState.UNSUPPORTED_FORMAT, xmlProbe.state)
        assertEquals("xml", xmlProbe.source?.containerFormat)
    }

    @Test
    fun inspect_detectsAmrAndAsfSignatures() {
        val amr = "#!AMR\n\u0001\u0002\u0003".toByteArray(Charsets.US_ASCII)
        val amrProbe = FormatDetector.inspect("voice.bin", null, amr, fileSizeBytes = 100L)
        assertEquals(FileProbeState.RECOGNIZED, amrProbe.state)
        assertEquals("amr", amrProbe.source?.containerFormat)
        assertEquals(FileCategory.AUDIO, amrProbe.source?.category)

        val asfGuid = byteArrayOf(
            0x30, 0x26, 0xB2.toByte(), 0x75, 0x8E.toByte(), 0x66, 0xCF.toByte(), 0x11,
            0xA6.toByte(), 0xD9.toByte(), 0x00, 0xAA.toByte(), 0x00, 0x62, 0xCE.toByte(), 0x6C,
        )
        val wmvProbe = FormatDetector.inspect("clip.mp4", "video/mp4", asfGuid, fileSizeBytes = 4096L)
        assertEquals(FileProbeState.UNSUPPORTED_FORMAT, wmvProbe.state)
        assertEquals("wmv", wmvProbe.source?.containerFormat)
        assertTrue(wmvProbe.source!!.extensionMismatch)
    }

    @Test
    fun inspect_rejectsRandomBinaryStartingWithFfE0NotAsMp3() {
        val randomBytes = byteArrayOf(0xFF.toByte(), 0xE8.toByte(), 0xFC.toByte(), 0x00, 0x12, 0x00, 0x77, 0x00)
        val probe = FormatDetector.inspect("junk.bin", null, randomBytes, fileSizeBytes = randomBytes.size.toLong())
        assertEquals(FileProbeState.UNKNOWN_FORMAT, probe.state)
        assertNotNull(probe.userMessage)
    }

    @Test
    fun textStartingWithAShortSignatureIsNotMistakenForABinaryFile() {
        val result = FormatDetector.detect("people.csv", "text/csv", "BMI,weight\n22,70\n".toByteArray())
        assertEquals("csv", result.sourceFormat)
    }
}
