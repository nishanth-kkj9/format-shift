package com.example.mediaengine

import android.content.ContentResolver
import android.net.Uri
import com.example.core.CapabilityPlanner
import com.example.core.ConversionRegistry
import com.example.core.DeviceCapabilities
import com.example.core.FileCategory

data class DetectionResult(
    val category: FileCategory,
    val sourceFormat: String,
    val defaultTargetFormat: String?,
    val availableTargets: List<String>,
    val detectedFromMagicBytes: Boolean,
)

object FormatDetector {
    private val IMAGE_EXTS = ConversionRegistry.REGISTRY[FileCategory.IMAGE]!!.sourceFormats.toSet() +
        ConversionRegistry.EXTRA_ANDROID_SOURCE_EXTENSIONS[FileCategory.IMAGE].orEmpty()
    private val AUDIO_EXTS = ConversionRegistry.REGISTRY[FileCategory.AUDIO]!!.sourceFormats.toSet() +
        ConversionRegistry.EXTRA_ANDROID_SOURCE_EXTENSIONS[FileCategory.AUDIO].orEmpty()
    private val VIDEO_EXTS = ConversionRegistry.REGISTRY[FileCategory.VIDEO]!!.sourceFormats.toSet() +
        ConversionRegistry.EXTRA_ANDROID_SOURCE_EXTENSIONS[FileCategory.VIDEO].orEmpty()
    private val DATA_EXTS = ConversionRegistry.REGISTRY[FileCategory.DATA]!!.sourceFormats.toSet()

    fun detectFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        fileName: String,
        mimeType: String?,
        device: DeviceCapabilities,
    ): DetectionResult {
        val header = try {
            contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(512)
                val read = input.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            } ?: ByteArray(0)
        } catch (_: Exception) {
            ByteArray(0)
        }
        return detect(fileName, mimeType, header, device)
    }

    fun detect(
        fileName: String,
        mimeType: String?,
        headerBytes: ByteArray = ByteArray(0),
        device: DeviceCapabilities? = null,
    ): DetectionResult {
        val lower = fileName.lowercase()
        val ext = lower.substringAfterLast('.', "").trim()
        val type = mimeType?.lowercase().orEmpty()

        val magic = sniffMagic(headerBytes, ext)

        // Strict rejections before anything else (even if renamed)
        if (magic == "pdf" || ext == "pdf" || type == "application/pdf") {
            throw IllegalArgumentException("PDF files are not supported by FormatShift.")
        }
        if (magic == "xml" || ext == "xml" || ext == "yaml" || ext == "yml") {
            throw IllegalArgumentException("XML and YAML are output-only formats; convert JSON, CSV, or TSV instead.")
        }
        if (magic == "avif" || ext == "avif" || type == "image/avif") {
            throw IllegalArgumentException("AVIF images are not supported. Use PNG, JPG, WEBP, GIF, BMP, ICO, or SVG.")
        }
        if (magic == "flv" || magic == "avi" || ext in setOf("flv", "avi", "wmv", "wma", "weba") ||
            type in setOf("video/x-flv", "video/x-msvideo", "video/avi", "video/x-ms-wmv", "audio/x-ms-wma", "audio/webm")
        ) {
            throw IllegalArgumentException(".${(magic ?: ext).ifEmpty { "media" }.uppercase()} files are not supported natively on Android.")
        }

        val effectiveExt = magic ?: ext
        val detectedMagic = magic != null

        // 1. Image Formats
        if (effectiveExt in IMAGE_EXTS || (magic == null && type.startsWith("image/"))) {
            val sourceFormat = when {
                effectiveExt == "svg" || type == "image/svg+xml" -> "svg"
                effectiveExt.isNotEmpty() -> effectiveExt
                type.contains("jpeg") -> "jpg"
                type.contains("webp") -> "webp"
                else -> "png"
            }
            return buildResult(FileCategory.IMAGE, sourceFormat, device, detectedMagic)
        }

        // 2. Audio Formats
        if (effectiveExt in AUDIO_EXTS || (magic == null && type.startsWith("audio/"))) {
            val sourceFormat = when {
                effectiveExt.isNotEmpty() -> effectiveExt
                type.contains("mpeg") -> "mp3"
                type.contains("mp4") -> "m4a"
                type.contains("ogg") -> "ogg"
                type.contains("flac") -> "flac"
                else -> "wav"
            }
            return buildResult(FileCategory.AUDIO, sourceFormat, device, detectedMagic)
        }

        // 3. Video Formats
        if (effectiveExt in VIDEO_EXTS || (magic == null && type.startsWith("video/"))) {
            val sourceFormat = when {
                effectiveExt.isNotEmpty() -> effectiveExt
                type.contains("webm") -> "webm"
                type.contains("quicktime") -> "mov"
                type.contains("matroska") -> "mkv"
                else -> "mp4"
            }
            return buildResult(FileCategory.VIDEO, sourceFormat, device, detectedMagic)
        }

        // 4. Data Formats
        if (ext in DATA_EXTS || type.contains("json") || type.contains("csv") || type.contains("tab-separated")) {
            val sourceFormat = when {
                ext in DATA_EXTS -> ext
                type.contains("tab-separated") -> "tsv"
                type.contains("csv") -> "csv"
                else -> "json"
            }
            return buildResult(FileCategory.DATA, sourceFormat, device, detectedMagic)
        }

        // 5. Document Formats
        val docSource = when {
            magic == "html" -> "html"
            ext in setOf("txt", "md", "html", "htm") -> ext
            type.contains("html") -> "html"
            type.contains("markdown") -> "md"
            ext.isEmpty() || type.startsWith("text/") -> "txt"
            else -> throw IllegalArgumentException("Unsupported file format: .${ext.ifEmpty { "unknown" }}")
        }
        return buildResult(FileCategory.DOCUMENT, docSource, device, detectedMagic)
    }

    private fun buildResult(
        category: FileCategory,
        sourceFormat: String,
        device: DeviceCapabilities?,
        detectedFromMagicBytes: Boolean,
    ): DetectionResult {
        val available = if (device != null) {
            CapabilityPlanner.getSelectableTargets(category, sourceFormat, device)
        } else {
            ConversionRegistry.getContractTargetsForSource(category, sourceFormat)
        }
        val defaultTarget = if (device != null) {
            CapabilityPlanner.pickDefaultTarget(category, sourceFormat, available)
        } else {
            ConversionRegistry.REGISTRY[category]?.defaultTarget?.invoke(sourceFormat)
        }
        return DetectionResult(
            category = category,
            sourceFormat = sourceFormat,
            defaultTargetFormat = defaultTarget,
            availableTargets = available,
            detectedFromMagicBytes = detectedFromMagicBytes,
        )
    }

    fun sniffMagic(bytes: ByteArray, extHint: String = ""): String? {
        if (bytes.size < 4) return null

        // %PDF-
        if (bytes.size >= 5 && bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte() && bytes[4] == 0x2D.toByte()
        ) return "pdf"

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) return "png"

        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return if (extHint == "jpeg") "jpeg" else "jpg"
        }

        // GIF87a / GIF89a
        if (bytes.size >= 6) {
            val head6 = String(bytes, 0, 6, Charsets.US_ASCII)
            if (head6 == "GIF87a" || head6 == "GIF89a") return "gif"
        }

        // BMP: BM
        if (bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) return "bmp"

        // ICO: 00 00 01 00
        if (bytes[0] == 0.toByte() && bytes[1] == 0.toByte() && bytes[2] == 1.toByte() && bytes[3] == 0.toByte()) {
            return "ico"
        }

        // RIFF containers: WEBP, WAVE, AVI
        if (bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF") {
            val tag = String(bytes, 8, 4, Charsets.US_ASCII)
            return when (tag) {
                "WEBP" -> "webp"
                "WAVE" -> "wav"
                "AVI " -> "avi"
                else -> null
            }
        }

        // FLAC
        if (String(bytes, 0, 4, Charsets.US_ASCII) == "fLaC") return "flac"

        // OGG
        if (String(bytes, 0, 4, Charsets.US_ASCII) == "OggS") return "ogg"

        // FLV
        if (bytes[0] == 'F'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'V'.code.toByte()) {
            return "flv"
        }

        // MP3 (ID3 or MPEG frame sync)
        if (bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) {
            return "mp3"
        }
        if (bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0) {
            // Distinguish ADTS AAC vs MP3 frame sync using layer bits (00 = ADTS AAC, != 00 = MP3)
            val layer = (bytes[1].toInt() ushr 1) and 0x03
            return if (layer == 0) "aac" else "mp3"
        }

        // ISO BMFF ftyp box (offset 4..11)
        if (bytes.size >= 12 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp") {
            val brand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase()
            return when {
                brand.startsWith("avif") || brand.startsWith("avis") -> "avif"
                brand.startsWith("heic") || brand.startsWith("heix") || brand.startsWith("mif1") -> "heic"
                brand.startsWith("qt") -> "mov"
                brand.startsWith("m4a") -> "m4a"
                brand.startsWith("3gp") -> if (extHint in AUDIO_EXTS) "3gp" else "3gp"
                else -> if (extHint == "m4a") "m4a" else "mp4"
            }
        }

        // EBML (WebM / MKV)
        if (bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte()
        ) {
            val ascii = String(bytes, Charsets.US_ASCII).lowercase()
            return when {
                ascii.contains("webm") -> "webm"
                ascii.contains("matroska") -> "mkv"
                extHint in setOf("webm", "mkv") -> extHint
                else -> "mkv"
            }
        }

        // Text-based markup sniffing (SVG / HTML / XML)
        val snippet = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            .lowercase()
        if (snippet.startsWith("<svg") || (snippet.startsWith("<?xml") && snippet.contains("<svg"))) {
            return "svg"
        }
        if (snippet.startsWith("<!doctype html") || snippet.startsWith("<html")) {
            return "html"
        }
        if (snippet.startsWith("<?xml") && extHint == "xml") {
            return "xml"
        }

        return null
    }
}
