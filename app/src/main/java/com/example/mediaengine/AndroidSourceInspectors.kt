package com.example.mediaengine

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.caverock.androidsvg.SVG
import com.example.core.DetectedImageInfo
import com.example.core.DetectedTextInfo
import com.example.core.DetectedTrack
import com.example.core.TrackKind
import com.example.documentengine.DataDocumentConverter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlin.math.max

/**
 * Real Android `MediaExtractor`-based track inspector.
 * Extracts track kinds, MIME types, durations, dimensions, frame rates, sample rates,
 * channels, profiles, levels, and DRM protection state.
 */
class AndroidMediaTrackInspector(
    private val context: Context,
    private val uri: Uri,
) : MediaTrackInspector {

    override fun inspectTracks(): TrackInspectionResult {
        var extractor: MediaExtractor? = null
        return try {
            val active = MediaExtractor()
            extractor = active
            active.setDataSource(context, uri, null)

            val drmPresent = runCatching { active.drmInitData != null }.getOrDefault(false)
            if (drmPresent) {
                return TrackInspectionResult.Protected("DRM-protected or encrypted media cannot be converted offline.")
            }

            val count = active.trackCount
            if (count <= 0) {
                return TrackInspectionResult.Damaged("Media file contains no readable tracks.")
            }

            val tracks = mutableListOf<DetectedTrack>()
            var maxDurationUs = 0L

            for (i in 0 until count) {
                val fmt = active.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
                val kind = classifyTrackKind(mime)
                val durationUs = fmt.getLongOrNull(MediaFormat.KEY_DURATION)
                if (durationUs != null && durationUs > maxDurationUs) {
                    maxDurationUs = durationUs
                }
                val frameRate = fmt.getFrameRateOrNull()
                tracks.add(
                    DetectedTrack(
                        trackIndex = i,
                        mime = mime,
                        kind = kind,
                        durationUs = durationUs,
                        width = fmt.getIntOrNull(MediaFormat.KEY_WIDTH),
                        height = fmt.getIntOrNull(MediaFormat.KEY_HEIGHT),
                        frameRate = frameRate,
                        sampleRate = fmt.getIntOrNull(MediaFormat.KEY_SAMPLE_RATE),
                        channelCount = fmt.getIntOrNull(MediaFormat.KEY_CHANNEL_COUNT),
                        profile = fmt.getIntOrNull(MediaFormat.KEY_PROFILE),
                        level = fmt.getIntOrNull(MediaFormat.KEY_LEVEL),
                    )
                )
            }

            val durationMs = if (maxDurationUs > 0L) maxDurationUs / 1000L else null
            TrackInspectionResult.Inspected(tracks = tracks, durationMs = durationMs)
        } catch (_: SecurityException) {
            TrackInspectionResult.AccessDenied("Permission to read this media file was denied or expired.")
        } catch (e: LinkageError) {
            TrackInspectionResult.Unavailable("MediaExtractor unavailable: ${e.message ?: "host runtime"}")
        } catch (e: Exception) {
            TrackInspectionResult.Damaged("File appears damaged or unreadable (${e.message ?: "demux failed"}).")
        } finally {
            extractor?.let { runCatching { it.release() } }
        }
    }

    private fun classifyTrackKind(mime: String): TrackKind = when {
        mime.startsWith("video/") -> TrackKind.VIDEO
        mime.startsWith("audio/") -> TrackKind.AUDIO
        mime.startsWith("text/") || mime == "application/x-subrip" || mime == "application/ttml+xml" -> TrackKind.SUBTITLE
        mime.startsWith("application/") -> TrackKind.DATA
        else -> TrackKind.UNKNOWN
    }

    private fun MediaFormat.getIntOrNull(key: String): Int? =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

    private fun MediaFormat.getLongOrNull(key: String): Long? =
        if (containsKey(key)) runCatching { getLong(key) }.getOrNull() else null

    private fun MediaFormat.getFrameRateOrNull(): Float? {
        if (!containsKey(MediaFormat.KEY_FRAME_RATE)) return null
        return runCatching { getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
            ?: runCatching { getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrNull()
    }
}

/**
 * Real Android image preflight inspector:
 * - Raster: bounds-first check + pixel-count safety cap + bounded sample pixel decode (<= 512px).
 * - SVG: bounded read + safe markup check + AndroidSVG parse.
 * - ICO: ICONDIR + ICONDIRENTRY structural header validation.
 */
class AndroidImagePreflightInspector(
    private val contentResolver: ContentResolver,
    private val uri: Uri,
) : ImagePreflightInspector {

    override fun inspectImage(sourceFormat: String, maxAllowedPixels: Long): ImageInspectionResult {
        val fmt = sourceFormat.lowercase()
        return when (fmt) {
            "svg" -> inspectSvg()
            "ico" -> inspectIco()
            else -> inspectRaster(maxAllowedPixels)
        }
    }

    private fun inspectSvg(): ImageInspectionResult {
        return try {
            val bytes = contentResolver.openInputStream(uri)?.use { input ->
                SvgAdapter.readUpToBytes(input, SvgAdapter.MAX_SVG_BYTES + 1)
            } ?: return ImageInspectionResult.Damaged("Could not open SVG input stream.")

            if (bytes.size > SvgAdapter.MAX_SVG_BYTES) {
                return ImageInspectionResult.ResourceLimited("SVG file exceeds the 4 MB safety limit.")
            }

            val text = String(bytes, Charsets.UTF_8)
            SvgAdapter.validateSafeSvgMarkup(text)

            val svg = SVG.getFromInputStream(ByteArrayInputStream(bytes))
            val w = (svg.documentWidth.takeIf { it > 0f } ?: svg.documentViewBox?.width()?.takeIf { it > 0f } ?: 512f).toInt()
            val h = (svg.documentHeight.takeIf { it > 0f } ?: svg.documentViewBox?.height()?.takeIf { it > 0f } ?: 512f).toInt()
            if (w <= 0 || h <= 0) {
                return ImageInspectionResult.Damaged("SVG has invalid dimensions.")
            }
            ImageInspectionResult.Decodable(
                info = DetectedImageInfo(width = w, height = h, hasAlpha = true, isAnimated = false, frameCount = 1, decodeSamplePassed = true),
                detail = "Safe SVG parsed (${w}x$h)",
            )
        } catch (e: LinkageError) {
            ImageInspectionResult.Unavailable("SVG parser unavailable: ${e.message ?: "host runtime"}")
        } catch (e: Exception) {
            ImageInspectionResult.Damaged("SVG failed validation: ${e.message ?: "parse error"}")
        }
    }

    private fun inspectIco(): ImageInspectionResult {
        return try {
            val head = contentResolver.openInputStream(uri)?.use { input ->
                FormatDetector.readHeaderBounded(input, 22)
            } ?: return ImageInspectionResult.Damaged("Could not open ICO input stream.")
            if (head.size < 22 || head[0] != 0.toByte() || head[1] != 0.toByte() || head[2] != 1.toByte() || head[3] != 0.toByte()) {
                return ImageInspectionResult.Damaged("ICO header is invalid or truncated.")
            }
            val count = (head[4].toInt() and 0xFF) or ((head[5].toInt() and 0xFF) shl 8)
            if (count <= 0) {
                return ImageInspectionResult.Damaged("ICO file contains no icon images.")
            }
            val w = (head[6].toInt() and 0xFF).let { if (it == 0) 256 else it }
            val h = (head[7].toInt() and 0xFF).let { if (it == 0) 256 else it }
            ImageInspectionResult.Decodable(
                info = DetectedImageInfo(width = w, height = h, frameCount = count, decodeSamplePassed = true),
                detail = "ICO header valid (${w}x$h, $count entries)",
            )
        } catch (e: Exception) {
            ImageInspectionResult.Damaged("Could not read ICO header: ${e.message ?: "error"}")
        }
    }

    private fun inspectRaster(maxAllowedPixels: Long): ImageInspectionResult {
        var sampleBitmap: Bitmap? = null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = contentResolver.openInputStream(uri)
                ?: return ImageInspectionResult.Damaged("Could not open image input stream.")
            boundsStream.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }

            val w = boundsOpts.outWidth
            val h = boundsOpts.outHeight
            if (w <= 0 || h <= 0) {
                return ImageInspectionResult.Damaged("Image bounds could not be decoded (corrupt or unsupported).")
            }

            val pixels = w.toLong() * h.toLong()
            if (pixels > maxAllowedPixels) {
                return ImageInspectionResult.ResourceLimited("Image resolution (${w}x$h) exceeds device safety limit.")
            }

            val sampleSize = computeSampleSize(w, h, maxSampleEdge = 512)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            sampleBitmap = contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            }
            val bmp = sampleBitmap
                ?: return ImageInspectionResult.Damaged("Image failed bounded sample decode despite valid header.")

            val hasAlpha = bmp.hasAlpha()
            ImageInspectionResult.Decodable(
                info = DetectedImageInfo(
                    width = w,
                    height = h,
                    hasAlpha = hasAlpha,
                    decodeSamplePassed = true,
                ),
                detail = "Decoded sample (${bmp.width}x${bmp.height}) for ${w}x$h image",
            )
        } catch (e: LinkageError) {
            ImageInspectionResult.Unavailable("BitmapFactory unavailable: ${e.message ?: "host runtime"}")
        } catch (e: Exception) {
            ImageInspectionResult.Damaged("Image decode failed: ${e.message ?: "error"}")
        } finally {
            sampleBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun computeSampleSize(width: Int, height: Int, maxSampleEdge: Int): Int {
        var sample = 1
        val maxDim = max(width, height)
        while ((maxDim / sample) > maxSampleEdge) {
            sample *= 2
        }
        return sample
    }
}

/**
 * Bounded UTF-8 text/data structure inspector.
 * Rejects invalid UTF-8, NUL/binary control bytes, blank input, oversized files, and malformed JSON.
 */
class AndroidTextPreflightInspector(
    private val contentResolver: ContentResolver,
    private val uri: Uri,
) : TextPreflightInspector {

    override fun inspectText(sourceFormat: String, maxChars: Int): TextInspectionResult {
        val fmt = sourceFormat.lowercase()
        val text = try {
            contentResolver.openInputStream(uri)?.use { input ->
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                java.io.InputStreamReader(input, decoder).buffered().use { reader ->
                    readTextBounded(reader, maxChars)
                }
            } ?: return TextInspectionResult.Damaged("Could not open text input stream.")
        } catch (e: IllegalArgumentException) {
            return TextInspectionResult.ResourceLimited(e.message ?: "Text file exceeds safety limit.")
        } catch (e: CharacterCodingException) {
            return TextInspectionResult.Damaged("Text file contains invalid UTF-8 bytes.")
        } catch (e: Exception) {
            return TextInspectionResult.Damaged("Could not read text file: ${e.message ?: "error"}")
        }

        val clean = text.removePrefix("\uFEFF")
        if (clean.isBlank()) {
            return TextInspectionResult.Damaged("Text file is empty or contains only whitespace.")
        }
        if (clean.indexOf('\u0000') >= 0) {
            return TextInspectionResult.Damaged("Binary NUL byte detected inside text file.")
        }

        val lineCount = clean.count { it == '\n' } + 1
        return when (fmt) {
            "json" -> try {
                val parsed = Json.parseToJsonElement(clean.trim())
                checkJsonDepth(parsed, 0)
                TextInspectionResult.Valid(
                    info = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = true),
                    detail = "Valid JSON (${clean.length} chars)",
                )
            } catch (e: Exception) {
                TextInspectionResult.Damaged("Invalid JSON: ${e.message ?: "syntax error"}")
            }
            "csv", "tsv" -> {
                val hasNonEmpty = clean.lineSequence().any { it.isNotBlank() }
                if (!hasNonEmpty) {
                    TextInspectionResult.Damaged("Tabular file contains no data rows.")
                } else {
                    TextInspectionResult.Valid(
                        info = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = true),
                        detail = "Readable ${fmt.uppercase()} ($lineCount lines)",
                    )
                }
            }
            "html", "htm" -> {
                if (!clean.contains("<", ignoreCase = false)) {
                    TextInspectionResult.Damaged("HTML file contains no markup elements.")
                } else {
                    TextInspectionResult.Valid(
                        info = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = true),
                        detail = "Readable HTML (${clean.length} chars)",
                    )
                }
            }
            "xml", "yaml", "yml" -> {
                TextInspectionResult.Unsupported("XML and YAML are output-only formats.")
            }
            else -> TextInspectionResult.Valid(
                info = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = true),
                detail = "Readable UTF-8 ${fmt.uppercase()} ($lineCount lines)",
            )
        }
    }

    private fun readTextBounded(reader: java.io.Reader, maxChars: Int): String {
        val sb = StringBuilder()
        val buf = CharArray(8 * 1024)
        while (true) {
            val n = reader.read(buf)
            if (n == -1) break
            if (sb.length + n > maxChars) {
                throw IllegalArgumentException("Text file exceeds the on-device memory safety limit ($maxChars chars).")
            }
            sb.append(buf, 0, n)
        }
        return sb.toString()
    }

    private fun checkJsonDepth(element: JsonElement, depth: Int) {
        if (depth > DataDocumentConverter.MAX_NESTING_DEPTH) {
            throw IllegalArgumentException("JSON nesting exceeds maximum depth (${DataDocumentConverter.MAX_NESTING_DEPTH}).")
        }
        when (element) {
            is JsonArray -> element.forEach { checkJsonDepth(it, depth + 1) }
            is JsonObject -> element.values.forEach { checkJsonDepth(it, depth + 1) }
            else -> Unit
        }
    }
}
