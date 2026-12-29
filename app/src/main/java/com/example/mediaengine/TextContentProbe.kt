package com.example.mediaengine

import com.example.core.DetectedTextInfo
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Conservative, bounded UTF-8 text probe for Phase 2 content detection.
 *
 * Rejects NUL bytes, binary control-heavy payloads, and invalid UTF-8 sequences so unknown
 * binary data is never silently classified as TXT.
 */
internal object TextContentProbe {

    data class TextProbeResult(
        val isReadableUtf8: Boolean,
        val isBlank: Boolean = false,
        val detectedFormat: String? = null,
        val textInfo: DetectedTextInfo? = null,
        val isMalformedJson: Boolean = false,
        val reason: String? = null,
    )

    fun probe(
        bytes: ByteArray,
        extHint: String,
        mimeHint: String,
        isCompleteSample: Boolean,
    ): TextProbeResult {
        if (bytes.isEmpty()) {
            return TextProbeResult(isReadableUtf8 = false, isBlank = true, reason = "No bytes available for text probe.")
        }

        // Fast binary rejection: any NUL byte or excessive non-whitespace ASCII control bytes.
        var controlBytes = 0
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v == 0x00) {
                return TextProbeResult(isReadableUtf8 = false, reason = "Binary NUL byte detected.")
            }
            if ((v < 0x20 && v != 0x09 && v != 0x0A && v != 0x0D && v != 0x0C) || v == 0x7F) {
                controlBytes++
            }
        }
        if (controlBytes > 0 && (bytes.size < 64 || controlBytes * 50 > bytes.size)) {
            return TextProbeResult(isReadableUtf8 = false, reason = "Binary control characters detected.")
        }

        val decodeTarget = if (isCompleteSample) bytes else trimIncompleteTrailingUtf8(bytes)
        if (decodeTarget.isEmpty()) {
            return TextProbeResult(isReadableUtf8 = false, reason = "Incomplete UTF-8 sequence.")
        }

        val decoded = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(decodeTarget))
                .toString()
        } catch (_: CharacterCodingException) {
            return TextProbeResult(isReadableUtf8 = false, reason = "Invalid UTF-8 byte sequence.")
        }

        val clean = decoded.removePrefix("\uFEFF")
        val trimmed = clean.trimStart()
        val lineCount = if (clean.isEmpty()) 0 else clean.count { it == '\n' } + 1

        if (trimmed.isEmpty()) {
            return TextProbeResult(
                isReadableUtf8 = true,
                isBlank = true,
                textInfo = DetectedTextInfo(
                    charset = "UTF-8",
                    isValidUtf8 = true,
                    charCount = clean.length,
                    lineCount = lineCount,
                    structureVerified = false,
                ),
                reason = "Text file contains only whitespace.",
            )
        }

        val lowerTrimmed = trimmed.lowercase()

        // Markup signatures
        if (lowerTrimmed.startsWith("<svg") || (lowerTrimmed.startsWith("<?xml") && lowerTrimmed.contains("<svg"))) {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "svg",
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
            )
        }
        if (lowerTrimmed.startsWith("<!doctype html") || lowerTrimmed.startsWith("<html")) {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "html",
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
            )
        }
        if (lowerTrimmed.startsWith("<?xml")) {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "xml",
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
            )
        }

        // Output-only YAML hint check (do not guess arbitrary prose with colons as YAML)
        if (extHint == "yaml" || extHint == "yml" || mimeHint.contains("yaml")) {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "yaml",
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
            )
        }

        // JSON detection & bounded validation
        val startsLikeJson = trimmed.startsWith("{") || trimmed.startsWith("[")
        if (startsLikeJson && isCompleteSample) {
            val validJson = try {
                Json.parseToJsonElement(trimmed)
                true
            } catch (_: Exception) {
                false
            }
            if (validJson) {
                return TextProbeResult(
                    isReadableUtf8 = true,
                    detectedFormat = "json",
                    textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = true),
                )
            }
            if (extHint == "json" || mimeHint.contains("json")) {
                return TextProbeResult(
                    isReadableUtf8 = true,
                    detectedFormat = "json",
                    isMalformedJson = true,
                    textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
                    reason = "Declared JSON content failed syntax validation.",
                )
            }
        } else if (startsLikeJson && !isCompleteSample && looksLikeJsonPrefix(trimmed)) {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "json",
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
            )
        } else if (!startsLikeJson && isCompleteSample && extHint == "json") {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "json",
                isMalformedJson = true,
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
                reason = "File is named .json but content is not valid JSON.",
            )
        }

        // Tabular TSV / CSV (conservative: consistent delimiters without hint)
        val lines = clean.lineSequence().filter { it.isNotBlank() }.take(10).toList()
        if (extHint == "tsv" || mimeHint.contains("tab-separated") || hasConsistentDelimiter(lines, '\t')) {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "tsv",
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
            )
        }
        if (extHint == "csv" || mimeHint.contains("csv") || hasConsistentDelimiter(lines, ',')) {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "csv",
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
            )
        }

        // Markdown (require hint to avoid broadening plain text detection)
        if (extHint == "md" || extHint == "markdown" || mimeHint.contains("markdown")) {
            return TextProbeResult(
                isReadableUtf8 = true,
                detectedFormat = "md",
                textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
            )
        }

        // Plain readable UTF-8 text
        return TextProbeResult(
            isReadableUtf8 = true,
            detectedFormat = "txt",
            textInfo = DetectedTextInfo("UTF-8", true, clean.length, lineCount, structureVerified = false),
        )
    }

    private fun trimIncompleteTrailingUtf8(bytes: ByteArray): ByteArray {
        val len = bytes.size
        var check = 1
        while (check <= 3 && check <= len) {
            val b = bytes[len - check].toInt() and 0xFF
            if ((b and 0xC0) == 0x80) {
                // Continuation byte; keep scanning backwards.
                check++
            } else {
                val expectedLen = when {
                    (b and 0x80) == 0 -> 1
                    (b and 0xE0) == 0xC0 -> 2
                    (b and 0xF0) == 0xE0 -> 3
                    (b and 0xF8) == 0xF0 -> 4
                    else -> 1
                }
                return if (check < expectedLen) bytes.copyOf(len - check) else bytes
            }
        }
        return bytes
    }

    private fun looksLikeJsonPrefix(trimmed: String): Boolean {
        if (trimmed.length < 2) return false
        val afterOpen = trimmed.drop(1).trimStart()
        if (afterOpen.isEmpty()) return false
        val c = afterOpen[0]
        return if (trimmed.startsWith("{")) {
            c == '"' || c == '}'
        } else {
            c == '{' || c == '[' || c == '"' || c == ']' || c.isDigit() || c == '-' || c == 't' || c == 'f' || c == 'n'
        }
    }

    private fun hasConsistentDelimiter(lines: List<String>, delimiter: Char): Boolean {
        if (lines.size < 2) return false
        val counts = lines.map { line -> countUnquotedDelimiter(line, delimiter) }
        val first = counts.first()
        return first >= 1 && counts.all { it == first }
    }

    private fun countUnquotedDelimiter(line: String, delimiter: Char): Int {
        var inQuotes = false
        var count = 0
        for (ch in line) {
            if (ch == '"') inQuotes = !inQuotes
            else if (ch == delimiter && !inQuotes) count++
        }
        return count
    }
}
