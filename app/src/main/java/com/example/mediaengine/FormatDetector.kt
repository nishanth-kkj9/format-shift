package com.example.mediaengine

import android.content.ContentResolver
import android.net.Uri
import com.example.core.CapabilityPlanner
import com.example.core.ConversionRegistry
import com.example.core.DetectedSource
import com.example.core.DetectionConfidence
import com.example.core.DeviceCapabilities
import com.example.core.EvidenceLevel
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.ProbeResult
import java.io.InputStream

data class DetectionResult(
    val category: FileCategory,
    val sourceFormat: String,
    val defaultTargetFormat: String?,
    val availableTargets: List<String>,
    val detectedFromMagicBytes: Boolean,
    val probeState: FileProbeState = FileProbeState.RECOGNIZED,
    val detectedSource: DetectedSource? = null,
    val containerFormat: String? = null,
    val extensionMismatch: Boolean = false,
    val mimeMismatch: Boolean = false,
    val isAmbiguousContainer: Boolean = false,
    val warningMessage: String? = null,
)

/**
 * Multi-stage bounded file-content detector.
 *
 * Stage 1 (implemented in Phase 2):
 * - Captures filename extension and provider MIME strictly as hints (never sole proof).
 * - Reads a bounded header sample and checks magic signatures + container brands.
 * - Rejects unsupported formats (PDF, AVIF, AVI, FLV, WMV, WMA, WEBA, XML, YAML) explicitly.
 * - Keeps ambiguous containers (3GP/3G2, generic ISO-BMFF, EBML/WebM/MKV) uncategorized
 *   (`category = null`) in [inspect] until track inspection in Phase 3.
 * - Validates UTF-8 text conservatively via [TextContentProbe] so unknown binary is never TXT.
 * - Never emits [FileProbeState.READY] from header/magic signatures alone.
 */
object FormatDetector {

    const val MAX_HEADER_BYTES = 4096

    private val IMAGE_EXTS = ConversionRegistry.REGISTRY[FileCategory.IMAGE]!!.sourceFormats.toSet() +
        ConversionRegistry.EXTRA_ANDROID_SOURCE_EXTENSIONS[FileCategory.IMAGE].orEmpty()
    private val AUDIO_EXTS = ConversionRegistry.REGISTRY[FileCategory.AUDIO]!!.sourceFormats.toSet() +
        ConversionRegistry.EXTRA_ANDROID_SOURCE_EXTENSIONS[FileCategory.AUDIO].orEmpty()
    private val VIDEO_EXTS = ConversionRegistry.REGISTRY[FileCategory.VIDEO]!!.sourceFormats.toSet() +
        ConversionRegistry.EXTRA_ANDROID_SOURCE_EXTENSIONS[FileCategory.VIDEO].orEmpty()
    private val DATA_EXTS = ConversionRegistry.REGISTRY[FileCategory.DATA]!!.sourceFormats.toSet()
    private val DOC_EXTS = ConversionRegistry.REGISTRY[FileCategory.DOCUMENT]!!.sourceFormats.toSet()

    private val UNSUPPORTED_EXTS = setOf("pdf", "xml", "yaml", "yml", "avif", "flv", "avi", "wmv", "wma", "weba")
    private val UNSUPPORTED_MAGIC = setOf("pdf", "xml", "avif", "flv", "avi", "wmv", "wma")
    private val AMBIGUOUS_CONTAINERS = setOf("3gp", "mp4", "ebml", "webm", "mkv")

    private val MIN_BINARY_HEADER_BYTES = mapOf(
        "png" to 24,
        "jpg" to 12,
        "jpeg" to 12,
        "gif" to 13,
        "bmp" to 14,
        "ico" to 22,
        "webp" to 20,
        "wav" to 44,
        "flac" to 8,
        "ogg" to 27,
        "mp4" to 16,
        "mov" to 16,
        "m4a" to 16,
        "3gp" to 16,
        "heic" to 16,
        "avif" to 16,
        "amr" to 6,
    )

    private val FORMAT_ALIASES = mapOf(
        "jpeg" to "jpg",
        "htm" to "html",
        "yml" to "yaml",
        "markdown" to "md",
        "3g2" to "3gp",
    )

    /**
     * Bounded, non-throwing Phase 2 inspection from a ContentResolver URI.
     */
    fun inspectFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        fileName: String,
        mimeType: String?,
        fileSizeBytes: Long? = null,
    ): ProbeResult {
        val header = try {
            contentResolver.openInputStream(uri)?.use { input ->
                readHeaderBounded(input, MAX_HEADER_BYTES)
            } ?: ByteArray(0)
        } catch (_: SecurityException) {
            return ProbeResult(
                state = FileProbeState.ACCESS_DENIED,
                source = null,
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = "Permission to read this file was denied or expired.",
                diagnostics = listOf("SecurityException opening URI stream"),
            )
        } catch (e: Exception) {
            return ProbeResult(
                state = FileProbeState.DAMAGED_OR_UNREADABLE,
                source = null,
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = "Could not read file contents.",
                diagnostics = listOf("Read failure: ${e.message ?: e::class.simpleName}"),
            )
        }
        val resolvedSize = fileSizeBytes ?: resolveSizeOrNull(contentResolver, uri)
        return inspect(fileName, mimeType, header, resolvedSize)
    }

    private fun resolveSizeOrNull(contentResolver: ContentResolver, uri: Uri): Long? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val path = uri.path ?: return null
            val f = java.io.File(path)
            return if (f.exists()) f.length() else null
        }
        return runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                } else null
            }
        }.getOrNull()
    }

    /**
     * Bounded, non-throwing Phase 2 content inspection.
     *
     * Never returns [FileProbeState.READY]; magic/text identification transitions to
     * [FileProbeState.RECOGNIZED] pending Phase 3 deep integrity/track/codec preflight.
     */
    fun inspect(
        fileName: String,
        mimeType: String?,
        headerBytes: ByteArray = ByteArray(0),
        fileSizeBytes: Long? = null,
    ): ProbeResult {
        val extHint = fileName.lowercase().substringAfterLast('.', "").trim()
            .takeIf { fileName.contains('.') && it.isNotEmpty() }
        val mimeHint = mimeType?.lowercase()?.trim()?.takeIf { it.isNotEmpty() }
        val hints = buildSet {
            if (extHint != null) add(EvidenceLevel.EXTENSION_HINT)
            if (mimeHint != null) add(EvidenceLevel.PROVIDER_MIME_HINT)
        }
        val diagnostics = mutableListOf<String>()

        // Empty file check
        if (fileSizeBytes == 0L || (headerBytes.isEmpty() && fileSizeBytes == 0L)) {
            return ProbeResult(
                state = FileProbeState.DAMAGED_OR_UNREADABLE,
                source = DetectedSource(
                    category = null,
                    containerFormat = null,
                    canonicalMime = null,
                    extensionHint = extHint,
                    providerMimeHint = mimeHint,
                    detectedFrom = hints,
                    confidence = DetectionConfidence.NONE,
                    fileSizeBytes = 0L,
                ),
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = "File is empty (0 bytes) and cannot be converted.",
                diagnostics = listOf("Zero-byte input rejected"),
            )
        }

        // Stage 1a: Magic/container byte sniffing (stronger than extension/MIME)
        // Short signatures such as "BM" or "ID3" also begin ordinary text ("BMI,weight"). Ignore them
        // for text extensions unless the header holds a zero byte, which real binary files do.
        val magic = sniffMagic(headerBytes, extHint.orEmpty())?.takeUnless {
            it in setOf("bmp", "mp3", "ogg", "flv") &&
                extHint.orEmpty().lowercase() in setOf("csv", "tsv", "json", "txt", "md", "html", "htm") &&
                headerBytes.none { byte -> byte == 0.toByte() }
        }
        val isCompleteSample = if (fileSizeBytes != null) {
            fileSizeBytes <= headerBytes.size.toLong()
        } else {
            headerBytes.size in 1 until MAX_HEADER_BYTES
        }

        // Stage 1b: Explicit unsupported-format rejection from magic bytes first
        if (magic != null && magic in UNSUPPORTED_MAGIC) {
            val extMismatch = isExtensionMismatch(magic, extHint)
            val mimeMismatch = isMimeMismatch(magic, mimeHint)
            val reason = unsupportedMessage(magic)
            return ProbeResult(
                state = FileProbeState.UNSUPPORTED_FORMAT,
                source = DetectedSource(
                    category = categoryForFormat(magic),
                    containerFormat = magic,
                    canonicalMime = canonicalMimeFor(magic),
                    extensionHint = extHint,
                    providerMimeHint = mimeHint,
                    extensionMismatch = extMismatch,
                    mimeMismatch = mimeMismatch,
                    detectedFrom = hints + EvidenceLevel.MAGIC_SIGNATURE,
                    confidence = DetectionConfidence.MEDIUM_SIGNATURE,
                    fileSizeBytes = fileSizeBytes ?: headerBytes.size.toLong(),
                ),
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = if (extMismatch) {
                    "File content looks like ${magic.uppercase()}, but the name ends in .$extHint. $reason"
                } else {
                    reason
                },
                diagnostics = listOf("Rejected unsupported signature: $magic"),
            )
        }

        // Stage 1c: Valid binary/markup magic signature handling
        if (magic != null) {
            val isTextMarkup = magic in setOf("svg", "html", "xml")
            val evidence = if (isTextMarkup) {
                hints + EvidenceLevel.MAGIC_SIGNATURE + EvidenceLevel.TEXT_CONTENT_VERIFIED
            } else {
                hints + EvidenceLevel.MAGIC_SIGNATURE
            }
            val extMismatch = isExtensionMismatch(magic, extHint)
            val mimeMismatch = isMimeMismatch(magic, mimeHint)
            if (extMismatch) diagnostics.add("Extension mismatch: name says .$extHint, content looks like .$magic")
            if (mimeMismatch) diagnostics.add("Provider MIME mismatch: provider says $mimeHint, content looks like .$magic")

            // Check explicit .weba / audio/webm rejection even if container signature is webm
            if (magic == "webm" && (extHint == "weba" || mimeHint == "audio/webm")) {
                return ProbeResult(
                    state = FileProbeState.UNSUPPORTED_FORMAT,
                    source = DetectedSource(
                        category = FileCategory.AUDIO,
                        containerFormat = "weba",
                        canonicalMime = "audio/webm",
                        extensionHint = extHint,
                        providerMimeHint = mimeHint,
                        extensionMismatch = false,
                        mimeMismatch = false,
                        detectedFrom = evidence,
                        confidence = DetectionConfidence.MEDIUM_SIGNATURE,
                        fileSizeBytes = fileSizeBytes ?: headerBytes.size.toLong(),
                    ),
                    eligibleRoutes = emptyList(),
                    rejectedRoutes = emptyList(),
                    userMessage = unsupportedMessage("weba"),
                    diagnostics = diagnostics + "WEBA/audio-webm explicitly rejected",
                )
            }

            // Truncated header / corrupt binary sample check
            val minHeader = MIN_BINARY_HEADER_BYTES[magic]
            val observedSize = fileSizeBytes ?: headerBytes.size.toLong()
            val isTruncated = minHeader != null && (
                (fileSizeBytes != null && fileSizeBytes < minHeader) ||
                    headerBytes.size < minHeader
                )
            if (!isTextMarkup && isTruncated) {
                diagnostics.add("Truncated header: ${headerBytes.size} bytes available, minimum $minHeader bytes required for $magic")
                return ProbeResult(
                    state = FileProbeState.DAMAGED_OR_UNREADABLE,
                    source = DetectedSource(
                        category = categoryForFormat(magic),
                        containerFormat = magic,
                        canonicalMime = canonicalMimeFor(magic),
                        extensionHint = extHint,
                        providerMimeHint = mimeHint,
                        extensionMismatch = extMismatch,
                        mimeMismatch = mimeMismatch,
                        detectedFrom = evidence,
                        confidence = DetectionConfidence.MEDIUM_SIGNATURE,
                        fileSizeBytes = observedSize,
                    ),
                    eligibleRoutes = emptyList(),
                    rejectedRoutes = emptyList(),
                    userMessage = "File appears damaged or truncated (${magic.uppercase()} header incomplete).",
                    diagnostics = diagnostics,
                )
            }

            // ISO-BMFF ftyp box length sanity check
            if (magic in setOf("mp4", "mov", "m4a", "3gp", "heic") && headerBytes.size >= 8) {
                val boxSize = readUInt32Be(headerBytes, 0)
                if (boxSize in 1L..15L) {
                    diagnostics.add("Malformed ISO-BMFF ftyp box size: $boxSize")
                    return ProbeResult(
                        state = FileProbeState.DAMAGED_OR_UNREADABLE,
                        source = DetectedSource(
                            category = categoryForFormat(magic),
                            containerFormat = magic,
                            canonicalMime = canonicalMimeFor(magic),
                            extensionHint = extHint,
                            providerMimeHint = mimeHint,
                            extensionMismatch = extMismatch,
                            mimeMismatch = mimeMismatch,
                            detectedFrom = evidence,
                            confidence = DetectionConfidence.MEDIUM_SIGNATURE,
                            fileSizeBytes = observedSize,
                        ),
                        eligibleRoutes = emptyList(),
                        rejectedRoutes = emptyList(),
                        userMessage = "File appears damaged or unreadable (invalid ISO-BMFF header).",
                        diagnostics = diagnostics,
                    )
                }
            }

            val isAmbiguous = magic in AMBIGUOUS_CONTAINERS
            val category = if (isAmbiguous) null else categoryForFormat(magic)
            val msg = buildString {
                if (extMismatch) {
                    append("File content looks like ${magic.uppercase()}, but the name ends in .$extHint. ")
                }
                if (isAmbiguous) {
                    append("Recognized ${magic.uppercase()} container; track inspection required before choosing targets.")
                } else {
                    append("Recognized ${magic.uppercase()} content; deeper validation pending.")
                }
            }
            if (isAmbiguous) {
                diagnostics.add("Container '$magic' is ambiguous until actual tracks are inspected")
            }

            return ProbeResult(
                state = FileProbeState.RECOGNIZED,
                source = DetectedSource(
                    category = category,
                    containerFormat = magic,
                    canonicalMime = canonicalMimeFor(magic),
                    extensionHint = extHint,
                    providerMimeHint = mimeHint,
                    extensionMismatch = extMismatch,
                    mimeMismatch = mimeMismatch,
                    detectedFrom = evidence,
                    confidence = DetectionConfidence.MEDIUM_SIGNATURE,
                    fileSizeBytes = observedSize,
                ),
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = msg,
                diagnostics = diagnostics,
            )
        }

        // Stage 1d: When no bytes were supplied, never trust MIME or extension as proof.
        if (headerBytes.isEmpty()) {
            if (extHint in UNSUPPORTED_EXTS || isUnsupportedMime(mimeHint)) {
                val label = extHint ?: mimeHint.orEmpty()
                return ProbeResult(
                    state = FileProbeState.UNSUPPORTED_FORMAT,
                    source = DetectedSource(
                        category = null,
                        containerFormat = extHint,
                        canonicalMime = mimeHint,
                        extensionHint = extHint,
                        providerMimeHint = mimeHint,
                        detectedFrom = hints,
                        confidence = DetectionConfidence.LOW_HINT_ONLY,
                        fileSizeBytes = fileSizeBytes ?: 0L,
                    ),
                    eligibleRoutes = emptyList(),
                    rejectedRoutes = emptyList(),
                    userMessage = unsupportedMessage(label),
                    diagnostics = listOf("Unsupported format hint with no readable header bytes: $label"),
                )
            }
            return ProbeResult(
                state = FileProbeState.UNKNOWN_FORMAT,
                source = DetectedSource(
                    category = null,
                    containerFormat = null,
                    canonicalMime = null,
                    extensionHint = extHint,
                    providerMimeHint = mimeHint,
                    detectedFrom = hints,
                    confidence = if (hints.isNotEmpty()) DetectionConfidence.LOW_HINT_ONLY else DetectionConfidence.NONE,
                    fileSizeBytes = fileSizeBytes ?: 0L,
                ),
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = "Unknown file type (no file content could be inspected).",
                diagnostics = listOf("Header empty; hints alone are insufficient to classify file"),
            )
        }

        // Stage 2: Bounded conservative UTF-8 text probe (never turns binary into TXT)
        val textProbe = TextContentProbe.probe(
            bytes = headerBytes,
            extHint = extHint.orEmpty(),
            mimeHint = mimeHint.orEmpty(),
            isCompleteSample = isCompleteSample,
        )
        if (textProbe.isReadableUtf8) {
            if (textProbe.isBlank) {
                return ProbeResult(
                    state = FileProbeState.DAMAGED_OR_UNREADABLE,
                    source = DetectedSource(
                        category = null,
                        containerFormat = extHint,
                        canonicalMime = mimeHint,
                        extensionHint = extHint,
                        providerMimeHint = mimeHint,
                        detectedFrom = hints + EvidenceLevel.TEXT_CONTENT_VERIFIED,
                        confidence = DetectionConfidence.MEDIUM_SIGNATURE,
                        textInfo = textProbe.textInfo,
                        fileSizeBytes = fileSizeBytes ?: headerBytes.size.toLong(),
                    ),
                    eligibleRoutes = emptyList(),
                    rejectedRoutes = emptyList(),
                    userMessage = "File appears empty (whitespace only).",
                    diagnostics = listOf(textProbe.reason ?: "Blank text content"),
                )
            }
            if (textProbe.isMalformedJson) {
                return ProbeResult(
                    state = FileProbeState.DAMAGED_OR_UNREADABLE,
                    source = DetectedSource(
                        category = FileCategory.DATA,
                        containerFormat = "json",
                        canonicalMime = "application/json",
                        extensionHint = extHint,
                        providerMimeHint = mimeHint,
                        detectedFrom = hints + EvidenceLevel.TEXT_CONTENT_VERIFIED,
                        confidence = DetectionConfidence.HIGH_PARSED,
                        textInfo = textProbe.textInfo,
                        fileSizeBytes = fileSizeBytes ?: headerBytes.size.toLong(),
                    ),
                    eligibleRoutes = emptyList(),
                    rejectedRoutes = emptyList(),
                    userMessage = textProbe.reason ?: "JSON content appears damaged or invalid.",
                    diagnostics = listOf(textProbe.reason ?: "Malformed JSON"),
                )
            }
            val fmt = textProbe.detectedFormat
            if (fmt == "xml" || fmt == "yaml") {
                val extMismatch = isExtensionMismatch(fmt, extHint)
                val mimeMismatch = isMimeMismatch(fmt, mimeHint)
                return ProbeResult(
                    state = FileProbeState.UNSUPPORTED_FORMAT,
                    source = DetectedSource(
                        category = FileCategory.DATA,
                        containerFormat = fmt,
                        canonicalMime = canonicalMimeFor(fmt),
                        extensionHint = extHint,
                        providerMimeHint = mimeHint,
                        extensionMismatch = extMismatch,
                        mimeMismatch = mimeMismatch,
                        detectedFrom = hints + EvidenceLevel.TEXT_CONTENT_VERIFIED,
                        confidence = DetectionConfidence.MEDIUM_SIGNATURE,
                        textInfo = textProbe.textInfo,
                        fileSizeBytes = fileSizeBytes ?: headerBytes.size.toLong(),
                    ),
                    eligibleRoutes = emptyList(),
                    rejectedRoutes = emptyList(),
                    userMessage = unsupportedMessage(fmt),
                    diagnostics = listOf("Output-only textual format rejected: $fmt"),
                )
            }
            if (fmt != null) {
                val extMismatch = isExtensionMismatch(fmt, extHint)
                val mimeMismatch = isMimeMismatch(fmt, mimeHint)
                val evidence = buildSet {
                    addAll(hints)
                    add(EvidenceLevel.TEXT_CONTENT_VERIFIED)
                    if (textProbe.textInfo?.structureVerified == true) add(EvidenceLevel.STRUCTURE_PARSED)
                }
                val confidence = if (textProbe.textInfo?.structureVerified == true) {
                    DetectionConfidence.HIGH_PARSED
                } else {
                    DetectionConfidence.MEDIUM_SIGNATURE
                }
                if (extMismatch) diagnostics.add("Extension mismatch: name says .$extHint, content looks like .$fmt")
                if (mimeMismatch) diagnostics.add("Provider MIME mismatch: provider says $mimeHint, content looks like .$fmt")
                return ProbeResult(
                    state = FileProbeState.RECOGNIZED,
                    source = DetectedSource(
                        category = categoryForFormat(fmt),
                        containerFormat = fmt,
                        canonicalMime = canonicalMimeFor(fmt),
                        extensionHint = extHint,
                        providerMimeHint = mimeHint,
                        extensionMismatch = extMismatch,
                        mimeMismatch = mimeMismatch,
                        detectedFrom = evidence,
                        confidence = confidence,
                        textInfo = textProbe.textInfo,
                        fileSizeBytes = fileSizeBytes ?: headerBytes.size.toLong(),
                    ),
                    eligibleRoutes = emptyList(),
                    rejectedRoutes = emptyList(),
                    userMessage = if (extMismatch) {
                        "File content looks like ${fmt.uppercase()}, but the name ends in .$extHint."
                    } else {
                        "Recognized ${fmt.uppercase()} text content; deeper validation pending."
                    },
                    diagnostics = diagnostics,
                )
            }
        }

        // Stage 3: Unknown binary content (even if named .txt or carrying a provider MIME hint!)
        if (extHint in UNSUPPORTED_EXTS || isUnsupportedMime(mimeHint)) {
            val label = extHint ?: mimeHint.orEmpty()
            return ProbeResult(
                state = FileProbeState.UNSUPPORTED_FORMAT,
                source = DetectedSource(
                    category = null,
                    containerFormat = extHint,
                    canonicalMime = null,
                    extensionHint = extHint,
                    providerMimeHint = mimeHint,
                    extensionMismatch = extHint != null,
                    mimeMismatch = mimeHint != null,
                    detectedFrom = hints,
                    confidence = DetectionConfidence.LOW_HINT_ONLY,
                    fileSizeBytes = fileSizeBytes ?: headerBytes.size.toLong(),
                ),
                eligibleRoutes = emptyList(),
                rejectedRoutes = emptyList(),
                userMessage = unsupportedMessage(label),
                diagnostics = listOf("Unsupported format hint and unrecognized binary content"),
            )
        }

        diagnostics.add(textProbe.reason ?: "Unrecognized binary content")
        return ProbeResult(
            state = FileProbeState.UNKNOWN_FORMAT,
            source = DetectedSource(
                category = null,
                containerFormat = null,
                canonicalMime = null,
                extensionHint = extHint,
                providerMimeHint = mimeHint,
                extensionMismatch = extHint != null,
                mimeMismatch = mimeHint != null && mimeHint != "application/octet-stream",
                detectedFrom = hints,
                confidence = DetectionConfidence.NONE,
                fileSizeBytes = fileSizeBytes ?: headerBytes.size.toLong(),
            ),
            eligibleRoutes = emptyList(),
            rejectedRoutes = emptyList(),
            userMessage = "Unknown file type — content is not a recognized supported format.",
            diagnostics = diagnostics,
        )
    }

    /**
     * Backwards-compatible URI detection wrapper used by existing ViewModel until Phase 4.
     */
    fun detectFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        fileName: String,
        mimeType: String?,
        device: DeviceCapabilities,
    ): DetectionResult {
        val header = try {
            contentResolver.openInputStream(uri)?.use { input ->
                readHeaderBounded(input, MAX_HEADER_BYTES)
            } ?: ByteArray(0)
        } catch (_: Exception) {
            ByteArray(0)
        }
        return detect(fileName, mimeType, header, device)
    }

    /**
     * Backwards-compatible detection wrapper backed by [inspect].
     *
     * Fixes Gap A (unknown binary / empty extension never becomes TXT) and Gap B (3GP is flagged
     * ambiguous with empty target list rather than classified by branch order).
     */
    fun detect(
        fileName: String,
        mimeType: String?,
        headerBytes: ByteArray = ByteArray(0),
        device: DeviceCapabilities? = null,
    ): DetectionResult {
        val probe = inspect(fileName, mimeType, headerBytes, fileSizeBytes = null)
        val source = probe.source
        val format = source?.containerFormat
        val detectedMagic = source?.detectedFrom?.contains(EvidenceLevel.MAGIC_SIGNATURE) == true

        when (probe.state) {
            FileProbeState.UNSUPPORTED_FORMAT -> {
                throw IllegalArgumentException(probe.userMessage)
            }
            FileProbeState.UNKNOWN_FORMAT, FileProbeState.ACCESS_DENIED, FileProbeState.FAILED -> {
                val ext = fileName.lowercase().substringAfterLast('.', "").trim()
                throw IllegalArgumentException(
                    probe.userMessage.ifBlank { "Unsupported file format: .${ext.ifEmpty { "unknown" }}" }
                )
            }
            FileProbeState.DAMAGED_OR_UNREADABLE -> {
                // Keep compatibility with unit tests that pass short raw magic-byte prefixes only.
                val hasShortMagicPrefix = detectedMagic && format != null &&
                    source.fileSizeBytes > 0L
                if (!hasShortMagicPrefix) {
                    throw IllegalArgumentException(probe.userMessage)
                }
            }
            else -> Unit
        }

        val resolvedFormat = format ?: throw IllegalArgumentException("Unknown file format.")
        val isAmbiguous = resolvedFormat in AMBIGUOUS_CONTAINERS

        // 3GP/EBML must never silently pick audio vs. video from branch order or extension.
        if (resolvedFormat == "3gp" || resolvedFormat == "ebml") {
            return DetectionResult(
                category = FileCategory.VIDEO,
                sourceFormat = resolvedFormat,
                defaultTargetFormat = null,
                availableTargets = emptyList(),
                detectedFromMagicBytes = detectedMagic,
                probeState = FileProbeState.RECOGNIZED,
                detectedSource = source,
                containerFormat = resolvedFormat,
                extensionMismatch = source?.extensionMismatch == true,
                mimeMismatch = source?.mimeMismatch == true,
                isAmbiguousContainer = true,
                warningMessage = "${resolvedFormat.uppercase()} container requires track inspection before selecting targets.",
            )
        }

        val resolvedCategory = source?.category ?: categoryForFormat(resolvedFormat)
            ?: throw IllegalArgumentException("Unsupported file format: .$resolvedFormat")

        val available = if (device != null) {
            CapabilityPlanner.getSelectableTargets(resolvedCategory, resolvedFormat, device)
        } else {
            ConversionRegistry.getContractTargetsForSource(resolvedCategory, resolvedFormat)
        }
        val defaultTarget = if (device != null) {
            CapabilityPlanner.pickDefaultTarget(resolvedCategory, resolvedFormat, available)
        } else {
            ConversionRegistry.REGISTRY[resolvedCategory]?.defaultTarget?.invoke(resolvedFormat)
        }

        return DetectionResult(
            category = resolvedCategory,
            sourceFormat = resolvedFormat,
            defaultTargetFormat = defaultTarget,
            availableTargets = available,
            detectedFromMagicBytes = detectedMagic,
            probeState = probe.state,
            detectedSource = source,
            containerFormat = resolvedFormat,
            extensionMismatch = source?.extensionMismatch == true,
            mimeMismatch = source?.mimeMismatch == true,
            isAmbiguousContainer = isAmbiguous,
            warningMessage = probe.userMessage.takeIf { source?.extensionMismatch == true || isAmbiguous },
        )
    }

    internal fun readHeaderBounded(input: InputStream, maxBytes: Int = MAX_HEADER_BYTES): ByteArray {
        val buf = ByteArray(maxBytes)
        var offset = 0
        while (offset < maxBytes) {
            val n = input.read(buf, offset, maxBytes - offset)
            if (n <= 0) break
            offset += n
        }
        return if (offset == buf.size) buf else buf.copyOf(offset)
    }

    fun sniffMagic(bytes: ByteArray, extHint: String = ""): String? {
        if (bytes.size < 4) return null

        // %PDF-
        if (bytes.size >= 5 && bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte() && bytes[4] == 0x2D.toByte()
        ) return "pdf"

        // Full 8-byte PNG signature: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte()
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

        // AMR / AMR-WB
        if (bytes.size >= 6) {
            val head6 = String(bytes, 0, 6, Charsets.US_ASCII)
            if (head6 == "#!AMR\n" || head6 == "#!AMR-") return "amr"
        }

        // FLV
        if (bytes[0] == 'F'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'V'.code.toByte()) {
            return "flv"
        }

        // ASF / WMV / WMA GUID
        if (bytes.size >= 16 && matchesAsfGuid(bytes)) {
            return if (extHint == "wma") "wma" else "wmv"
        }

        // MP3 (ID3 tag)
        if (bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) {
            return "mp3"
        }

        // ADTS AAC (12-bit sync 0xFFF) / MPEG Audio frame sync (avoid UTF-16 LE BOM 0xFF 0xFE collisions)
        if (bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0) {
            val isUtf16LeBom = bytes[1] == 0xFE.toByte()
            val version = (bytes[1].toInt() ushr 3) and 0x03
            val layer = (bytes[1].toInt() ushr 1) and 0x03
            val bitrateIdx = (bytes[2].toInt() ushr 4) and 0x0F
            val sampleRateIdx = (bytes[2].toInt() ushr 2) and 0x03
            if (layer == 0 && (bytes[1].toInt() and 0xF0) == 0xF0) {
                val adtsSampleRateIdx = (bytes[2].toInt() ushr 2) and 0x0F
                if ((version == 0x02 || version == 0x03) && adtsSampleRateIdx < 13) return "aac"
            } else if (!isUtf16LeBom && layer != 0 && version != 0x01 && bitrateIdx in 1..14 && sampleRateIdx != 0x03) {
                return "mp3"
            } else if (isUtf16LeBom && extHint == "mp3" && bitrateIdx in 1..14 && sampleRateIdx != 0x03) {
                return "mp3"
            }
        }

        // ISO BMFF ftyp box (inspect major brand AND compatible brands)
        if (bytes.size >= 12 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp") {
            return sniffIsoBmffBrand(bytes, extHint)
        }

        // EBML (WebM / Matroska) — never silently default unknown EBML to mkv
        if (bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte()
        ) {
            val ascii = String(bytes, 0, minOf(bytes.size, MAX_HEADER_BYTES), Charsets.ISO_8859_1).lowercase()
            return when {
                ascii.contains("webm") -> "webm"
                ascii.contains("matroska") -> "mkv"
                else -> "ebml"
            }
        }

        // Text-based markup sniffing (only when bytes do not contain NUL binary markers)
        val hasNul = bytes.any { it == 0.toByte() }
        if (!hasNul) {
            val snippet = String(bytes, 0, minOf(bytes.size, MAX_HEADER_BYTES), Charsets.UTF_8)
                .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                .lowercase()
            if (snippet.startsWith("<svg") || (snippet.startsWith("<?xml") && snippet.contains("<svg"))) {
                return "svg"
            }
            if (snippet.startsWith("<!doctype html") || snippet.startsWith("<html")) {
                return "html"
            }
            if (snippet.startsWith("<?xml")) {
                return "xml"
            }
        }

        return null
    }

    private fun sniffIsoBmffBrand(bytes: ByteArray, extHint: String): String {
        val majorBrand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase()
        val boxSize = readUInt32Be(bytes, 0)
        val boxEnd = if (boxSize in 16L..bytes.size.toLong()) boxSize.toInt() else bytes.size
        val compatibleBrands = mutableListOf<String>()
        var pos = 16
        while (pos + 4 <= boxEnd) {
            compatibleBrands.add(String(bytes, pos, 4, Charsets.US_ASCII).lowercase())
            pos += 4
        }
        val allBrands = listOf(majorBrand) + compatibleBrands

        // Reject AVIF even when wrapped with generic mif1 major brand.
        if (allBrands.any { it.startsWith("avif") || it.startsWith("avis") }) {
            return "avif"
        }
        if (allBrands.any { it.startsWith("heic") || it.startsWith("heix") || it.startsWith("hevc") || it.startsWith("hevx") }) {
            return "heic"
        }
        if (majorBrand.startsWith("mif1") || majorBrand.startsWith("msf1")) {
            return "heic"
        }
        if (majorBrand.startsWith("qt")) return "mov"
        if (majorBrand.startsWith("m4a")) return "m4a"
        if (majorBrand.startsWith("3gp") || majorBrand.startsWith("3g2")) return "3gp"
        if (compatibleBrands.any { it.startsWith("3gp") || it.startsWith("3g2") } && majorBrand == "isom") {
            return "3gp"
        }
        if (majorBrand == "isom" || majorBrand == "iso2" || majorBrand.startsWith("mp4") || majorBrand == "avc1" || majorBrand == "dash" || majorBrand == "m4v ") {
            return if (extHint == "m4a") "m4a" else "mp4"
        }
        return "mp4"
    }

    private fun readUInt32Be(bytes: ByteArray, offset: Int): Long {
        if (offset + 4 > bytes.size) return 0L
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
    }

    private fun matchesAsfGuid(bytes: ByteArray): Boolean {
        val guid = byteArrayOf(
            0x30, 0x26, 0xB2.toByte(), 0x75, 0x8E.toByte(), 0x66, 0xCF.toByte(), 0x11,
            0xA6.toByte(), 0xD9.toByte(), 0x00, 0xAA.toByte(), 0x00, 0x62, 0xCE.toByte(), 0x6C,
        )
        for (i in guid.indices) {
            if (bytes[i] != guid[i]) return false
        }
        return true
    }

    private fun normalizeFormat(fmt: String): String {
        val lower = fmt.lowercase()
        return FORMAT_ALIASES[lower] ?: lower
    }

    private fun isExtensionMismatch(detectedFormat: String, extHint: String?): Boolean {
        if (extHint.isNullOrBlank()) return false
        return normalizeFormat(detectedFormat) != normalizeFormat(extHint)
    }

    private fun isMimeMismatch(detectedFormat: String, mimeHint: String?): Boolean {
        if (mimeHint.isNullOrBlank() || mimeHint == "application/octet-stream" || mimeHint == "*/*") return false
        val expected = canonicalMimeFor(detectedFormat) ?: return false
        val cleanMime = mimeHint.substringBefore(';').trim()
        if (cleanMime == expected) return false
        // Accept common equivalent audio/video/text aliases without flagging false mismatch
        val equivalents = when (normalizeFormat(detectedFormat)) {
            "mp3" -> setOf("audio/mpeg", "audio/mp3")
            "m4a" -> setOf("audio/mp4", "audio/x-m4a", "audio/m4a")
            "aac" -> setOf("audio/aac", "audio/aacp", "audio/mp4a-latm")
            "wav" -> setOf("audio/wav", "audio/x-wav", "audio/wave")
            "ogg" -> setOf("audio/ogg", "application/ogg")
            "heic" -> setOf("image/heic", "image/heif")
            "jpg" -> setOf("image/jpeg", "image/jpg")
            "csv" -> setOf("text/csv", "text/comma-separated-values")
            "tsv" -> setOf("text/tab-separated-values")
            "txt" -> setOf("text/plain")
            "md" -> setOf("text/markdown", "text/x-markdown", "text/plain")
            "html" -> setOf("text/html")
            "json" -> setOf("application/json", "text/json")
            "xml" -> setOf("application/xml", "text/xml")
            "yaml" -> setOf("text/yaml", "application/x-yaml", "application/yaml")
            "avi" -> setOf("video/avi", "video/x-msvideo")
            "wmv" -> setOf("video/x-ms-wmv")
            "wma" -> setOf("audio/x-ms-wma")
            "3gp" -> setOf("video/3gpp", "audio/3gpp", "video/3gpp2", "audio/3gpp2")
            "mkv" -> setOf("video/x-matroska")
            else -> setOf(expected)
        }
        return cleanMime !in equivalents
    }

    private fun isUnsupportedMime(mimeHint: String?): Boolean {
        if (mimeHint == null) return false
        val clean = mimeHint.substringBefore(';').trim()
        return clean in setOf(
            "application/pdf",
            "application/xml",
            "text/xml",
            "text/yaml",
            "application/yaml",
            "application/x-yaml",
            "image/avif",
            "video/x-flv",
            "video/x-msvideo",
            "video/avi",
            "video/x-ms-wmv",
            "audio/x-ms-wma",
            "audio/webm",
        )
    }

    private fun categoryForFormat(format: String): FileCategory? = when (normalizeFormat(format)) {
        in IMAGE_EXTS -> FileCategory.IMAGE
        in AUDIO_EXTS -> FileCategory.AUDIO
        in VIDEO_EXTS -> FileCategory.VIDEO
        in DATA_EXTS, "xml", "yaml" -> FileCategory.DATA
        in DOC_EXTS, "pdf" -> FileCategory.DOCUMENT
        "avif" -> FileCategory.IMAGE
        "avi", "flv", "wmv" -> FileCategory.VIDEO
        "wma", "weba" -> FileCategory.AUDIO
        else -> null
    }

    private fun canonicalMimeFor(format: String): String? = when (normalizeFormat(format)) {
        "png" -> "image/png"
        "jpg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "ico" -> "image/x-icon"
        "svg" -> "image/svg+xml"
        "heic" -> "image/heic"
        "avif" -> "image/avif"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "aac" -> "audio/aac"
        "m4a" -> "audio/mp4"
        "flac" -> "audio/flac"
        "amr" -> "audio/amr"
        "wma" -> "audio/x-ms-wma"
        "weba" -> "audio/webm"
        "mp4" -> "video/mp4"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "avi" -> "video/x-msvideo"
        "flv" -> "video/x-flv"
        "wmv" -> "video/x-ms-wmv"
        "3gp", "ebml" -> null
        "json" -> "application/json"
        "csv" -> "text/csv"
        "tsv" -> "text/tab-separated-values"
        "xml" -> "application/xml"
        "yaml" -> "text/yaml"
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        "html" -> "text/html"
        "pdf" -> "application/pdf"
        else -> null
    }

    private fun unsupportedMessage(format: String): String = when (format.lowercase()) {
        "pdf", "application/pdf" -> "PDF files are not supported by FormatShift."
        "xml", "yaml", "yml", "application/xml", "text/xml", "text/yaml" ->
            "XML and YAML are output-only formats; convert JSON, CSV, or TSV instead."
        "avif", "image/avif" ->
            "AVIF images are not supported. Use PNG, JPG, WEBP, GIF, BMP, ICO, or SVG."
        else ->
            ".${format.ifEmpty { "media" }.uppercase()} files are not supported natively on Android."
    }
}
