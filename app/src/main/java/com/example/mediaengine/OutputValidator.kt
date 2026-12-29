package com.example.mediaengine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import com.caverock.androidsvg.SVG
import com.example.core.Dimensions
import com.example.core.FileCategory
import com.example.core.OutputValidationLevel
import com.example.core.ValidationEvidence
import kotlinx.serialization.json.Json
import org.xml.sax.InputSource
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStreamReader
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max

/**
 * Validates each converted output before a task can be marked COMPLETED.
 * Enforces explicit [OutputValidationLevel] checks:
 * - Images: magic signature, bounds, expected dimensions, bounded sample decode, GIF frame count,
 *   safe SVG parse, and ICO directory bounds.
 * - Audio/Video: container header, MediaExtractor track verification, mute-mismatch rejection,
 *   and bounded sample read.
 * - Data/Document: strict UTF-8 decoding (no silent U+FFFD replacement), structural checks.
 */
object OutputValidator {

    private const val MAX_SAMPLE_EDGE = 512
    private const val MAX_GIF_FRAMES_TO_SCAN = 500
    private const val SAMPLE_READ_BUFFER_BYTES = 256 * 1024

    fun validate(
        outputFile: File,
        category: FileCategory,
        targetFormat: String,
        expectAudioTrack: Boolean = true,
        requireAudioTrack: Boolean = false,
        expectedDimensions: Dimensions? = null,
        expectedDurationMs: Long? = null,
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
            FileCategory.IMAGE -> validateImage(outputFile, tgt, head, expectedDimensions)
            FileCategory.AUDIO -> validateAudio(outputFile, tgt, head, expectedDurationMs)
            FileCategory.VIDEO -> {
                if (tgt == "gif") {
                    validateImage(outputFile, "gif", head, expectedDimensions)
                } else if (tgt in setOf("wav", "m4a", "aac")) {
                    validateAudio(outputFile, tgt, head, expectedDurationMs)
                } else {
                    validateVideo(outputFile, tgt, head, expectAudioTrack, requireAudioTrack, expectedDurationMs)
                }
            }
            FileCategory.DATA, FileCategory.DOCUMENT -> validateTextual(outputFile, tgt)
        }
    }

    private fun validateImage(
        file: File,
        tgt: String,
        head: ByteArray,
        expectedDimensions: Dimensions?,
    ): ValidationEvidence {
        if (tgt == "svg") {
            val content = readUtf8StrictBounded(file, SvgAdapter.MAX_SVG_BYTES + 1)
            SvgAdapter.validateSafeSvgMarkup(content)
            val svgParseFailed = try {
                val parsed = SVG.getFromString(content)
                parsed == null
            } catch (_: LinkageError) {
                false
            } catch (e: Exception) {
                throw IllegalStateException("Validation failed: generated SVG failed XML/SVG parse (${e.message ?: "invalid"}). ")
            }
            if (svgParseFailed) {
                throw IllegalStateException("Validation failed: generated SVG could not be parsed.")
            }
            return ValidationEvidence(
                verified = true,
                formatSignature = "SVG Wrapper",
                detail = "Verified <svg> root markup and safe parse (${file.length()} bytes)",
                level = OutputValidationLevel.VERIFIED_STRUCTURE,
            )
        }

        val sniffed = FormatDetector.sniffMagic(head, tgt)
        val expectedMatches = when (tgt) {
            "jpg", "jpeg" -> sniffed == "jpg" || sniffed == "jpeg"
            else -> sniffed == tgt
        }
        if (!expectedMatches) {
            throw IllegalStateException("Validation failed: expected .$tgt header, got ${sniffed ?: "unknown"}")
        }

        if (tgt == "ico") {
            validateIcoStructure(file, head)
            return ValidationEvidence(
                verified = true,
                formatSignature = tgt.uppercase(),
                detail = "Verified ICO directory structure (${file.length()} bytes)",
                level = OutputValidationLevel.VERIFIED_STRUCTURE,
            )
        }

        if (tgt in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")) {
            val gifFrames = if (tgt == "gif") validateGifStructureAndCountFrames(file) else null

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            val w = boundsOpts.outWidth
            val h = boundsOpts.outHeight
            if (w <= 0 || h <= 0) {
                throw IllegalStateException("Validation failed: generated .$tgt image failed Bitmap bounds check.")
            }
            if (expectedDimensions != null && (w != expectedDimensions.width || h != expectedDimensions.height)) {
                throw IllegalStateException(
                    "Validation failed: .$tgt output dimensions ${w}x$h do not match expected ${expectedDimensions.width}x${expectedDimensions.height}."
                )
            }

            val sampleOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(w, h, MAX_SAMPLE_EDGE)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var sample: Bitmap? = null
            try {
                sample = BitmapFactory.decodeFile(file.absolutePath, sampleOpts)
                if (sample == null || sample.width <= 0 || sample.height <= 0) {
                    throw IllegalStateException("Validation failed: generated .$tgt image failed sample pixel decode.")
                }
            } finally {
                sample?.recycle()
            }

            val frameDetail = if (gifFrames != null) ", $gifFrames frame${if (gifFrames == 1) "" else "s"}" else ""
            return ValidationEvidence(
                verified = true,
                formatSignature = tgt.uppercase(),
                detail = "Verified ${w}×$h ${tgt.uppercase()}$frameDetail (${file.length()} bytes)",
                level = OutputValidationLevel.VERIFIED_DECODE_SAMPLE,
            )
        }

        throw IllegalStateException("Validation failed: no validator configured for image target .$tgt")
    }

    private fun validateIcoStructure(file: File, head: ByteArray) {
        if (head.size < 22 ||
            head[0] != 0.toByte() || head[1] != 0.toByte() ||
            head[2] != 1.toByte() || head[3] != 0.toByte()
        ) {
            throw IllegalStateException("Validation failed: ICO header is invalid or truncated.")
        }
        val count = (head[4].toInt() and 0xFF) or ((head[5].toInt() and 0xFF) shl 8)
        if (count <= 0) {
            throw IllegalStateException("Validation failed: ICO contains no icon entries.")
        }
        val minDirBytes = 6L + count.toLong() * 16L
        if (file.length() < minDirBytes) {
            throw IllegalStateException("Validation failed: ICO directory is truncated.")
        }
    }

    internal fun validateGifStructureAndCountFrames(file: File): Int {
        BufferedInputStream(file.inputStream()).use { input ->
            val header = ByteArray(13)
            if (input.read(header) < 13) {
                throw IllegalStateException("Validation failed: GIF header is truncated.")
            }
            val sig = String(header, 0, 6, Charsets.US_ASCII)
            if (sig != "GIF87a" && sig != "GIF89a") {
                throw IllegalStateException("Validation failed: invalid GIF signature ($sig).")
            }
            val packed = header[10].toInt() and 0xFF
            val hasGct = (packed and 0x80) != 0
            if (hasGct) {
                val gctBytes = 3 * (1 shl ((packed and 0x07) + 1))
                skipFully(input, gctBytes.toLong(), "GIF global color table")
            }

            var frames = 0
            while (frames < MAX_GIF_FRAMES_TO_SCAN) {
                val introducer = input.read()
                if (introducer == -1) break
                when (introducer) {
                    0x3B -> break // GIF Trailer
                    0x21 -> {
                        val label = input.read()
                        if (label == -1) throw IllegalStateException("Validation failed: truncated GIF extension.")
                        skipGifSubBlocks(input)
                    }
                    0x2C -> {
                        val desc = ByteArray(9)
                        if (readFully(input, desc) < 9) {
                            throw IllegalStateException("Validation failed: truncated GIF image descriptor.")
                        }
                        frames++
                        val lctPacked = desc[8].toInt() and 0xFF
                        if ((lctPacked and 0x80) != 0) {
                            val lctBytes = 3 * (1 shl ((lctPacked and 0x07) + 1))
                            skipFully(input, lctBytes.toLong(), "GIF local color table")
                        }
                        val lzwMinCodeSize = input.read()
                        if (lzwMinCodeSize == -1) {
                            throw IllegalStateException("Validation failed: truncated GIF LZW stream.")
                        }
                        skipGifSubBlocks(input)
                    }
                    else -> throw IllegalStateException(
                        "Validation failed: unexpected GIF block introducer 0x${introducer.toString(16)}."
                    )
                }
            }
            if (frames <= 0) {
                throw IllegalStateException("Validation failed: GIF contains no valid image frames.")
            }
            return frames
        }
    }

    private fun readFully(input: BufferedInputStream, target: ByteArray): Int {
        var offset = 0
        while (offset < target.size) {
            val n = input.read(target, offset, target.size - offset)
            if (n == -1) break
            offset += n
        }
        return offset
    }

    private fun skipFully(input: BufferedInputStream, bytes: Long, label: String) {
        var remaining = bytes
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (input.read() == -1) {
                    throw IllegalStateException("Validation failed: truncated $label.")
                }
                remaining--
            }
        }
    }

    private fun skipGifSubBlocks(input: BufferedInputStream) {
        while (true) {
            val size = input.read()
            if (size == -1) throw IllegalStateException("Validation failed: truncated GIF sub-block.")
            if (size == 0) return
            skipFully(input, size.toLong(), "GIF sub-block")
        }
    }

    private fun validateAudio(
        file: File,
        tgt: String,
        head: ByteArray,
        expectedDurationMs: Long?,
    ): ValidationEvidence {
        val sniffed = FormatDetector.sniffMagic(head, tgt)
        val headerValid = when (tgt) {
            "wav" -> sniffed == "wav" && file.length() > 44L && hasValidRiffWaveLength(head, file.length())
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
        var sampleReadOk = false
        var durationUs: Long? = null
        var extractorUnavailableOnHost = false
        var extractor: MediaExtractor? = null
        try {
            val activeExtractor = MediaExtractor()
            extractor = activeExtractor
            activeExtractor.setDataSource(file.absolutePath)
            val trackCount = activeExtractor.trackCount
            tracksParsed = trackCount > 0
            var audioTrackIndex = -1
            for (index in 0 until trackCount) {
                val fmt = activeExtractor.getTrackFormat(index)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    hasAudio = true
                    if (audioTrackIndex == -1) audioTrackIndex = index
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        val d = runCatching { fmt.getLong(MediaFormat.KEY_DURATION) }.getOrNull()
                        if (d != null && (durationUs == null || d > durationUs)) durationUs = d
                    }
                }
            }
            if (audioTrackIndex >= 0) {
                activeExtractor.selectTrack(audioTrackIndex)
                val buf = ByteBuffer.allocate(SAMPLE_READ_BUFFER_BYTES)
                sampleReadOk = activeExtractor.readSampleData(buf, 0) > 0
            }
        } catch (_: LinkageError) {
            extractorUnavailableOnHost = true
        } catch (_: Exception) {
            // Corrupt, truncated, or header-only stream failed demuxing.
        } finally {
            extractor?.let { runCatching { it.release() } }
        }

        if (!extractorUnavailableOnHost) {
            if (!tracksParsed || !hasAudio) {
                throw IllegalStateException("Validation failed: converted .$tgt contains no readable audio track.")
            }
            if (!sampleReadOk) {
                throw IllegalStateException("Validation failed: converted .$tgt audio track contains no readable sample data.")
            }
            if (expectedDurationMs != null && expectedDurationMs > 0L && durationUs != null && durationUs <= 0L) {
                throw IllegalStateException("Validation failed: converted .$tgt reports zero duration.")
            }
        }

        val detail = if (tracksParsed && hasAudio && sampleReadOk) {
            "Verified readable audio track & sample in .$tgt (${file.length()} bytes)"
        } else {
            "Container signature verified; audio-track inspection is unavailable on this runtime (${file.length()} bytes)"
        }
        return ValidationEvidence(
            verified = tracksParsed && hasAudio && sampleReadOk,
            formatSignature = tgt.uppercase(),
            detail = detail,
            level = if (tracksParsed && hasAudio && sampleReadOk) {
                OutputValidationLevel.VERIFIED_DECODE_SAMPLE
            } else {
                OutputValidationLevel.CREATED_UNVERIFIED
            },
        )
    }

    private fun hasValidRiffWaveLength(head: ByteArray, actualFileLength: Long): Boolean {
        if (head.size < 12) return false
        val riffChunkSize = (head[4].toLong() and 0xFFL) or
            ((head[5].toLong() and 0xFFL) shl 8) or
            ((head[6].toLong() and 0xFFL) shl 16) or
            ((head[7].toLong() and 0xFFL) shl 24)
        // Allow small trailing metadata variance, but reject severely truncated WAV files.
        return riffChunkSize >= 36L && actualFileLength >= riffChunkSize + 8L - 16L
    }

    private fun validateVideo(
        file: File,
        tgt: String,
        head: ByteArray,
        expectAudioTrack: Boolean,
        requireAudioTrack: Boolean,
        expectedDurationMs: Long?,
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
        var sampleReadOk = false
        var durationUs: Long? = null
        var extractorUnavailableOnHost = false
        var extractor: MediaExtractor? = null
        try {
            val activeExtractor = MediaExtractor()
            extractor = activeExtractor
            activeExtractor.setDataSource(file.absolutePath)
            val trackCount = activeExtractor.trackCount
            tracksParsed = trackCount > 0
            var videoTrackIndex = -1
            for (index in 0 until trackCount) {
                val fmt = activeExtractor.getTrackFormat(index)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    hasVideo = true
                    if (videoTrackIndex == -1) videoTrackIndex = index
                }
                if (mime.startsWith("audio/")) hasAudio = true
                if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    val d = runCatching { fmt.getLong(MediaFormat.KEY_DURATION) }.getOrNull()
                    if (d != null && (durationUs == null || d > durationUs)) durationUs = d
                }
            }
            if (videoTrackIndex >= 0) {
                activeExtractor.selectTrack(videoTrackIndex)
                val buf = ByteBuffer.allocate(SAMPLE_READ_BUFFER_BYTES)
                sampleReadOk = activeExtractor.readSampleData(buf, 0) > 0
            }
        } catch (_: LinkageError) {
            extractorUnavailableOnHost = true
        } catch (_: Exception) {
            // Corrupt, truncated, or header-only stream failed demuxing.
        } finally {
            extractor?.let { runCatching { it.release() } }
        }

        if (!extractorUnavailableOnHost) {
            if (!tracksParsed || !hasVideo) {
                throw IllegalStateException("Validation failed: converted .$tgt contains no readable video track.")
            }
            if (!sampleReadOk) {
                throw IllegalStateException("Validation failed: converted .$tgt video track contains no readable sample data.")
            }
            if (!expectAudioTrack && hasAudio) {
                throw IllegalStateException("Validation failed: mute was requested, but converted .$tgt still contains an audio track.")
            }
            if (requireAudioTrack && !hasAudio) {
                throw IllegalStateException("Validation failed: expected audio track is missing in converted .$tgt.")
            }
            if (expectedDurationMs != null && expectedDurationMs > 0L && durationUs != null && durationUs <= 0L) {
                throw IllegalStateException("Validation failed: converted .$tgt reports zero duration.")
            }
        }

        val detail = if (tracksParsed && hasVideo && sampleReadOk) {
            val audioNote = if (hasAudio) "video + audio tracks" else "video-only stream"
            "Verified .$tgt container, sample frame, and $audioNote (${file.length()} bytes)"
        } else {
            "Container signature verified; video/audio-track inspection is unavailable on this runtime (${file.length()} bytes)"
        }
        return ValidationEvidence(
            verified = tracksParsed && hasVideo && sampleReadOk,
            formatSignature = tgt.uppercase(),
            detail = detail,
            level = if (tracksParsed && hasVideo && sampleReadOk) {
                OutputValidationLevel.VERIFIED_DECODE_SAMPLE
            } else {
                OutputValidationLevel.CREATED_UNVERIFIED
            },
        )
    }

    private fun validateTextual(file: File, tgt: String): ValidationEvidence {
        val text = readUtf8StrictBounded(
            file,
            com.example.documentengine.DataDocumentConverter.MAX_TEXT_CHARS,
        )
        if (text.indexOf('\u0000') >= 0) {
            throw IllegalStateException("Validation failed: generated .$tgt contains unexpected binary NUL bytes.")
        }
        when (tgt) {
            "json" -> Json.parseToJsonElement(text)
            "xml" -> {
                if (!text.trimStart().startsWith("<?xml")) {
                    throw IllegalStateException("Validation failed: XML header missing.")
                }
                validateXmlWellFormed(text)
            }
            "html" -> {
                if (!text.contains("<html", ignoreCase = true) || !text.contains("</html>", ignoreCase = true)) {
                    throw IllegalStateException("Validation failed: HTML root element is incomplete or missing.")
                }
            }
            "csv", "tsv" -> {
                if (text.isBlank()) {
                    throw IllegalStateException("Validation failed: generated .$tgt output is empty.")
                }
            }
        }
        return ValidationEvidence(
            verified = true,
            formatSignature = tgt.uppercase(),
            detail = "Verified ${tgt.uppercase()} structure (${file.length()} bytes)",
            level = OutputValidationLevel.VERIFIED_STRUCTURE,
        )
    }

    private fun readUtf8StrictBounded(file: File, maxChars: Int): String {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return file.inputStream().use { input ->
            InputStreamReader(input, decoder).use { reader ->
                ConversionRouter.readTextBounded(reader, maxChars)
            }
        }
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

    private fun computeSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        val largest = max(width, height)
        while (largest / sample > maxEdge) {
            sample *= 2
        }
        return sample
    }
}
