package com.example.mediaengine

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.net.Uri
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGExternalFileResolver
import java.io.ByteArrayInputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Safe offline SVG renderer built on AndroidSVG.
 *
 * Security & Low-RAM policy:
 * - Blocks all external/network/local file references via [OfflineOnlyResolver].
 * - Rejects `<script`, `<!ENTITY` (billion-laughs XML expansion), and external `http(s):`/`file:` hrefs.
 * - Bounds SVG file size (<= 4 MiB) and render dimensions (<= 2048 px on constrained RAM, <= 4096 px otherwise).
 */
object SvgAdapter {

    const val MAX_SVG_BYTES = 4 * 1024 * 1024

    private object OfflineOnlyResolver : SVGExternalFileResolver() {
        override fun resolveFont(fontName: String?, fontWeight: Int, fontStyle: String?): Typeface? = null
        override fun resolveImage(filename: String?): Bitmap? = null
        override fun isFormatSupported(mimeType: String?): Boolean = false
    }

    init {
        SVG.registerExternalFileResolver(OfflineOnlyResolver)
    }

    fun renderToBitmap(
        contentResolver: ContentResolver,
        sourceUri: Uri,
        isConstrainedRam: Boolean,
        requestedMaxDim: Int? = null,
    ): Bitmap {
        val bytes = contentResolver.openInputStream(sourceUri)?.use { input ->
            val buf = readUpToBytes(input, MAX_SVG_BYTES + 1)
            if (buf.size > MAX_SVG_BYTES) {
                throw IllegalArgumentException("SVG file exceeds the 4 MB safety limit.")
            }
            buf
        } ?: throw IllegalStateException("Could not open SVG input stream")

        return renderBytesToBitmap(bytes, isConstrainedRam, requestedMaxDim)
    }

    internal fun readUpToBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
        val chunk = ByteArray(8 * 1024)
        var remaining = maxBytes
        while (remaining > 0) {
            val read = input.read(chunk, 0, minOf(chunk.size, remaining))
            if (read == -1) break
            out.write(chunk, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    fun renderBytesToBitmap(
        svgBytes: ByteArray,
        isConstrainedRam: Boolean,
        requestedMaxDim: Int? = null,
    ): Bitmap {
        val text = String(svgBytes, Charsets.UTF_8)
        validateSafeSvgMarkup(text)

        val svg = try {
            SVG.getFromInputStream(ByteArrayInputStream(svgBytes))
        } catch (e: Exception) {
            throw IllegalArgumentException("Malformed or unsupported SVG file: ${e.message ?: "parse failure"}")
        }

        val maxAllowed = (requestedMaxDim ?: if (isConstrainedRam) 2048 else 4096).coerceIn(16, 4096)

        val rawW = svg.documentWidth.takeIf { it > 0f }
            ?: svg.documentViewBox?.width()?.takeIf { it > 0f }
            ?: 512f
        val rawH = svg.documentHeight.takeIf { it > 0f }
            ?: svg.documentViewBox?.height()?.takeIf { it > 0f }
            ?: 512f

        val scale = min(1f, maxAllowed.toFloat() / maxOf(rawW, rawH))
        val targetW = (rawW * scale).roundToInt().coerceIn(1, maxAllowed)
        val targetH = (rawH * scale).roundToInt().coerceIn(1, maxAllowed)

        svg.setDocumentWidth(targetW.toFloat())
        svg.setDocumentHeight(targetH.toFloat())

        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        svg.renderToCanvas(canvas)
        return bitmap
    }

    fun validateSafeSvgMarkup(svgText: String) {
        val lower = svgText.lowercase()
        if (!lower.contains("<svg")) {
            throw IllegalArgumentException("Input does not contain a valid <svg> root element.")
        }
        if (lower.contains("<!entity")) {
            throw IllegalArgumentException("Unsafe XML ENTITY declarations in SVG are rejected.")
        }
        if (Regex("<script\\b").containsMatchIn(lower)) {
            throw IllegalArgumentException("Active <script> tags in SVG are rejected for security.")
        }
        if (Regex("(?:xlink:)?href\\s*=\\s*[\"']\\s*(?:https?:|file:|javascript:)", RegexOption.IGNORE_CASE)
                .containsMatchIn(svgText)
        ) {
            throw IllegalArgumentException("External network/file references inside SVG are blocked in offline mode.")
        }
    }
}
