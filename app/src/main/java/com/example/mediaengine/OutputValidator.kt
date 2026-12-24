package com.example.mediaengine

import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.core.FileCategory
import com.example.core.ValidationEvidence
import kotlinx.serialization.json.Json
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Checks each converted output before a task can be marked COMPLETED.
 * Signature-only evidence is explicitly marked as limited rather than fully verified.
 */
object OutputValidator {

    fun validate(
        outputFile: File,
        category: FileCategory,
        targetFormat: String,
        expectAudioTrack: Boolean = true,
    ): ValidationEvidence {
        if (!outputFile.exists() || outputFile.length() == 0L) {
            throw IllegalStateException("Validation failed: output file is missing or empty.")
        }
        val tgt = targetFormat.lowercase()
        val head = outputFile.inputStream().use { input ->
            val buf = ByteArray(64)
            val n = input.read(buf)
            if (n > 0) buf.copyOf(n) else ByteArray(0)
        }

        return when (category) {
            FileCategory.IMAGE -> validateImage(outputFile, tgt, head)
            FileCategory.AUDIO -> validateAudio(outputFile, tgt, head)
            FileCategory.VIDEO -> {
                if (tgt == "gif") {
                    validateImage(outputFile, "gif", head)
                } else if (tgt in setOf("wav", "m4a", "aac")) {
                    validateAudio(outputFile, tgt, head)
                } else {
                    validateVideo(outputFile, tgt, head, expectAudioTrack)
                }
            }
            FileCategory.DATA, FileCategory.DOCUMENT -> validateTextual(outputFile, tgt)
        }
    }

    private fun validateImage(file: File, tgt: String, head: ByteArray): ValidationEvidence {
        if (tgt == "svg") {
            val content = file.readText(Charsets.UTF_8)
            SvgAdapter.validateSafeSvgMarkup(content)
            return ValidationEvidence(true, "SVG Wrapper", "Verified <svg> root markup (${file.length()} bytes)")
        }

        val sniffed = FormatDetector.sniffMagic(head, tgt)
        val expectedMatches = when (tgt) {
            "jpg", "jpeg" -> sniffed == "jpg" || sniffed == "jpeg"
            else -> sniffed == tgt
        }
        if (!expectedMatches) {
            throw IllegalStateException("Validation failed: expected .$tgt header, got ${sniffed ?: "unknown"}")
        }

        if (tgt in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                throw IllegalStateException("Validation failed: generated .$tgt image failed Bitmap bounds check.")
            }
            return ValidationEvidence(
                verified = true,
                formatSignature = tgt.uppercase(),
                detail = "Verified ${opts.outWidth}×${opts.outHeight} ${tgt.uppercase()} (${file.length()} bytes)"
            )
        }

        // ICO header (00 00 01 00) verified above
        return ValidationEvidence(
            verified = true,
            formatSignature = tgt.uppercase(),
            detail = "Verified ${tgt.uppercase()} container header (${file.length()} bytes)"
        )
    }

    private fun validateAudio(file: File, tgt: String, head: ByteArray): ValidationEvidence {
        val sniffed = FormatDetector.sniffMagic(head, tgt)
        val headerValid = when (tgt) {
            "wav" -> sniffed == "wav" && file.length() > 44L
            "m4a" -> sniffed == "m4a" || sniffed == "mp4"
            "aac" -> sniffed == "aac"
            "mp3" -> sniffed == "mp3"
            "ogg" -> sniffed == "ogg"
            "flac" -> sniffed == "flac"
            else -> true
        }
        if (!headerValid) {
            throw IllegalStateException("Validation failed: invalid .$tgt audio container header.")
        }

        var tracksParsed = false
        var hasAudio = false
        var extractorUnavailableOnHost = false
        var extractor: MediaExtractor? = null
        try {
            val activeExtractor = MediaExtractor()
            extractor = activeExtractor
            activeExtractor.setDataSource(file.absolutePath)
            val trackCount = activeExtractor.trackCount
            tracksParsed = trackCount > 0
            for (index in 0 until trackCount) {
                val mime = activeExtractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) hasAudio = true
            }
        } catch (_: LinkageError) {
            // Pure host-side non-Android JVM runtimes may not expose native MediaExtractor constructors/methods.
            extractorUnavailableOnHost = true
        } catch (_: Exception) {
            // Corrupt, truncated, or header-only stream failed demuxing.
        } finally {
            extractor?.let { runCatching { it.release() } }
        }

        if (!extractorUnavailableOnHost && (!tracksParsed || !hasAudio)) {
            throw IllegalStateException("Validation failed: converted .$tgt contains no readable audio track.")
        }

        val detail = if (tracksParsed && hasAudio) {
            "Verified readable audio track in .$tgt (" + file.length() + " bytes)"
        } else {
            "Container signature verified; audio-track inspection is unavailable on this runtime (" + file.length() + " bytes)"
        }
        return ValidationEvidence(
            verified = tracksParsed && hasAudio,
            formatSignature = tgt.uppercase(),
            detail = detail
        )
    }

    private fun validateVideo(
        file: File,
        tgt: String,
        head: ByteArray,
        expectAudioTrack: Boolean,
    ): ValidationEvidence {
        val sniffed = FormatDetector.sniffMagic(head, tgt)
        val headerValid = when (tgt) {
            "mp4", "mov" -> sniffed == "mp4" || sniffed == "mov"
            "webm" -> sniffed == "webm" || sniffed == "mkv"
            "mkv" -> sniffed == "mkv" || sniffed == "webm"
            "avi" -> sniffed == "avi"
            else -> true
        }
        if (!headerValid) {
            throw IllegalStateException("Validation failed: invalid .$tgt container signature.")
        }

        var tracksParsed = false
        var hasVideo = false
        var hasAudio = false
        var extractorUnavailableOnHost = false
        var extractor: MediaExtractor? = null
        try {
            val activeExtractor = MediaExtractor()
            extractor = activeExtractor
            activeExtractor.setDataSource(file.absolutePath)
            val trackCount = activeExtractor.trackCount
            tracksParsed = trackCount > 0
            for (index in 0 until trackCount) {
                val mime = activeExtractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) hasVideo = true
                if (mime.startsWith("audio/")) hasAudio = true
            }
        } catch (_: LinkageError) {
            // Pure host-side non-Android JVM runtimes may not expose native MediaExtractor methods.
            extractorUnavailableOnHost = true
        } catch (_: Exception) {
            // Corrupt, truncated, or header-only stream failed demuxing.
        } finally {
            extractor?.let { runCatching { it.release() } }
        }

        if (!extractorUnavailableOnHost && (!tracksParsed || !hasVideo)) {
            throw IllegalStateException("Validation failed: converted .$tgt contains no readable video track.")
        }

        val muteMismatch = !expectAudioTrack && hasAudio
        val detail = if (tracksParsed && hasVideo) {
            val audioNote = when {
                muteMismatch -> "warning: audio track present although mute was requested"
                hasAudio -> "video + audio tracks"
                else -> "video-only stream"
            }
            "Verified .$tgt container and $audioNote (" + file.length() + " bytes)"
        } else {
            "Container signature verified; video/audio-track inspection is unavailable on this runtime (" + file.length() + " bytes)"
        }
        return ValidationEvidence(
            verified = tracksParsed && hasVideo && !muteMismatch,
            formatSignature = tgt.uppercase(),
            detail = detail
        )
    }

    private fun validateTextual(file: File, tgt: String): ValidationEvidence {
        val text = file.bufferedReader(Charsets.UTF_8).use { reader ->
            ConversionRouter.readTextBounded(
                reader,
                com.example.documentengine.DataDocumentConverter.MAX_TEXT_CHARS
            )
        }
        when (tgt) {
            "json" -> Json.parseToJsonElement(text)
            "xml" -> {
                if (!text.trimStart().startsWith("<?xml")) {
                    throw IllegalStateException("Validation failed: XML header missing.")
                }
                validateXmlWellFormed(text)
            }
            "html" -> if (!text.contains("<html", ignoreCase = true)) {
                throw IllegalStateException("Validation failed: HTML root element missing.")
            }
        }
        return ValidationEvidence(
            verified = true,
            formatSignature = tgt.uppercase(),
            detail = "Verified ${tgt.uppercase()} output (${file.length()} bytes)"
        )
    }

    private fun validateXmlWellFormed(xml: String) {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isXIncludeAware = false
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "") }
            runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "") }
        }
        factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    }
}
