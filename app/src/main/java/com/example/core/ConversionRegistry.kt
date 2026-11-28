package com.example.core

enum class LegacyWebEngine {
    BROWSER,
    SERVER
}

data class SourceContractPair(
    val category: FileCategory,
    val sourceFormat: String,
    val targetFormat: String,
    val targetMime: String,
    val legacyWebEngine: LegacyWebEngine,
)

data class SourceExclusion(
    val category: FileCategory,
    val sourceFormat: String,
    val targetFormat: String,
    val reason: String,
)

data class TargetCapabilities(
    val quality: Boolean = false,
    val resize: Boolean = false,
    val preview: Boolean = true,
    val audioExtract: Boolean = false,
)

data class TargetSpec(
    val format: String,
    val mime: String,
    val legacyWebEngine: LegacyWebEngine,
    val capabilities: TargetCapabilities,
)

data class CategoryContractSpec(
    val category: FileCategory,
    val sourceFormats: List<String>,
    val targets: Map<String, TargetSpec>,
    val excludedTargetsBySource: Map<String, List<String>> = emptyMap(),
    val defaultTarget: (String) -> String,
)

data class OptionVisibility(
    val quality: Boolean,
    val videoShape: Boolean,
    val audioBitrate: Boolean,
    val dataFormatting: Boolean,
)

/**
 * Exact 216-pair + 6-exclusion source contract ported from nishanth-kkj9/format-shift
 * (`src/core/conversionRegistry.ts` and `docs/format-matrix.md`).
 *
 * Notice: `legacyWebEngine` preserves the source contract classification (77 browser, 139 server).
 * Actual Android runtime routing and support status are evaluated separately by [CapabilityPlanner].
 */
object ConversionRegistry {

    private val IMAGE_TARGETS: Map<String, TargetSpec> = linkedMapOf(
        "jpg" to TargetSpec("jpg", "image/jpeg", LegacyWebEngine.BROWSER, TargetCapabilities(quality = true, resize = true)),
        "jpeg" to TargetSpec("jpeg", "image/jpeg", LegacyWebEngine.BROWSER, TargetCapabilities(quality = true, resize = true)),
        "png" to TargetSpec("png", "image/png", LegacyWebEngine.BROWSER, TargetCapabilities(quality = false, resize = true)),
        "webp" to TargetSpec("webp", "image/webp", LegacyWebEngine.BROWSER, TargetCapabilities(quality = true, resize = true)),
        "svg" to TargetSpec("svg", "image/svg+xml", LegacyWebEngine.BROWSER, TargetCapabilities(resize = true)),
        "gif" to TargetSpec("gif", "image/gif", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "bmp" to TargetSpec("bmp", "image/bmp", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "ico" to TargetSpec("ico", "image/x-icon", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "avif" to TargetSpec("avif", "image/avif", LegacyWebEngine.SERVER, TargetCapabilities(quality = true, resize = true)),
    )

    private val AUDIO_TARGETS: Map<String, TargetSpec> = linkedMapOf(
        "wav" to TargetSpec("wav", "audio/wav", LegacyWebEngine.BROWSER, TargetCapabilities()),
        "mp3" to TargetSpec("mp3", "audio/mpeg", LegacyWebEngine.SERVER, TargetCapabilities(quality = true)),
        "ogg" to TargetSpec("ogg", "audio/ogg", LegacyWebEngine.SERVER, TargetCapabilities(quality = true)),
        "aac" to TargetSpec("aac", "audio/aac", LegacyWebEngine.SERVER, TargetCapabilities(quality = true)),
        "m4a" to TargetSpec("m4a", "audio/mp4", LegacyWebEngine.SERVER, TargetCapabilities(quality = true)),
        "flac" to TargetSpec("flac", "audio/flac", LegacyWebEngine.SERVER, TargetCapabilities()),
    )

    private val VIDEO_TARGETS: Map<String, TargetSpec> = linkedMapOf(
        "mp4" to TargetSpec("mp4", "video/mp4", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "webm" to TargetSpec("webm", "video/webm", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "mov" to TargetSpec("mov", "video/quicktime", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "mkv" to TargetSpec("mkv", "video/x-matroska", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "avi" to TargetSpec("avi", "video/x-msvideo", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "gif" to TargetSpec("gif", "image/gif", LegacyWebEngine.SERVER, TargetCapabilities(resize = true)),
        "mp3" to TargetSpec("mp3", "audio/mpeg", LegacyWebEngine.SERVER, TargetCapabilities(audioExtract = true, quality = true)),
        "wav" to TargetSpec("wav", "audio/wav", LegacyWebEngine.SERVER, TargetCapabilities(audioExtract = true)),
        "ogg" to TargetSpec("ogg", "audio/ogg", LegacyWebEngine.SERVER, TargetCapabilities(audioExtract = true, quality = true)),
        "aac" to TargetSpec("aac", "audio/aac", LegacyWebEngine.SERVER, TargetCapabilities(audioExtract = true, quality = true)),
        "m4a" to TargetSpec("m4a", "audio/mp4", LegacyWebEngine.SERVER, TargetCapabilities(audioExtract = true, quality = true)),
        "flac" to TargetSpec("flac", "audio/flac", LegacyWebEngine.SERVER, TargetCapabilities(audioExtract = true)),
    )

    private val DATA_TARGETS: Map<String, TargetSpec> = linkedMapOf(
        "json" to TargetSpec("json", "application/json", LegacyWebEngine.BROWSER, TargetCapabilities()),
        "csv" to TargetSpec("csv", "text/csv", LegacyWebEngine.BROWSER, TargetCapabilities()),
        "tsv" to TargetSpec("tsv", "text/tab-separated-values", LegacyWebEngine.BROWSER, TargetCapabilities()),
        "xml" to TargetSpec("xml", "application/xml", LegacyWebEngine.BROWSER, TargetCapabilities()),
        "yaml" to TargetSpec("yaml", "text/yaml", LegacyWebEngine.BROWSER, TargetCapabilities()),
    )

    private val DOCUMENT_TARGETS: Map<String, TargetSpec> = linkedMapOf(
        "txt" to TargetSpec("txt", "text/plain", LegacyWebEngine.BROWSER, TargetCapabilities()),
        "md" to TargetSpec("md", "text/markdown", LegacyWebEngine.BROWSER, TargetCapabilities()),
        "html" to TargetSpec("html", "text/html", LegacyWebEngine.BROWSER, TargetCapabilities()),
    )

    val REGISTRY: Map<FileCategory, CategoryContractSpec> = linkedMapOf(
        FileCategory.IMAGE to CategoryContractSpec(
            category = FileCategory.IMAGE,
            sourceFormats = listOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "svg", "avif"),
            targets = IMAGE_TARGETS,
            excludedTargetsBySource = mapOf(
                "svg" to listOf("gif", "bmp", "ico", "avif")
            ),
            defaultTarget = { src ->
                when (src.lowercase()) {
                    "png" -> "jpg"
                    "jpg", "jpeg" -> "webp"
                    else -> "png"
                }
            }
        ),
        FileCategory.AUDIO to CategoryContractSpec(
            category = FileCategory.AUDIO,
            sourceFormats = listOf("mp3", "wav", "ogg", "aac", "m4a", "flac", "weba"),
            targets = AUDIO_TARGETS,
            defaultTarget = { src -> if (src.lowercase() == "wav") "m4a" else "wav" }
        ),
        FileCategory.VIDEO to CategoryContractSpec(
            category = FileCategory.VIDEO,
            sourceFormats = listOf("mp4", "webm", "mov", "avi", "mkv", "flv"),
            targets = VIDEO_TARGETS,
            defaultTarget = { src -> if (src.lowercase() == "mp4") "webm" else "mp4" }
        ),
        FileCategory.DATA to CategoryContractSpec(
            category = FileCategory.DATA,
            sourceFormats = listOf("json", "csv", "tsv"),
            targets = DATA_TARGETS,
            defaultTarget = { src -> if (src.lowercase() == "json") "csv" else "json" }
        ),
        FileCategory.DOCUMENT to CategoryContractSpec(
            category = FileCategory.DOCUMENT,
            sourceFormats = listOf("txt", "md", "html", "htm"),
            targets = DOCUMENT_TARGETS,
            excludedTargetsBySource = mapOf(
                "html" to listOf("md"),
                "htm" to listOf("md")
            ),
            defaultTarget = { src ->
                when (src.lowercase()) {
                    "md", "txt" -> "html"
                    else -> "txt"
                }
            }
        ),
    )

    /** Additional Android-friendly source container aliases accepted during detection. */
    val EXTRA_ANDROID_SOURCE_EXTENSIONS: Map<FileCategory, Set<String>> = mapOf(
        FileCategory.IMAGE to setOf("heic", "heif"),
        FileCategory.AUDIO to setOf("3gp", "amr"),
        FileCategory.VIDEO to setOf("3gp"),
    )

    val ALL_CONTRACT_PAIRS: List<SourceContractPair> by lazy {
        val pairs = mutableListOf<SourceContractPair>()
        REGISTRY.values.forEach { catSpec ->
            catSpec.sourceFormats.forEach { src ->
                val excluded = catSpec.excludedTargetsBySource[src].orEmpty()
                catSpec.targets.values.forEach { tgt ->
                    if (tgt.format !in excluded) {
                        pairs.add(
                            SourceContractPair(
                                category = catSpec.category,
                                sourceFormat = src,
                                targetFormat = tgt.format,
                                targetMime = tgt.mime,
                                legacyWebEngine = tgt.legacyWebEngine,
                            )
                        )
                    }
                }
            }
        }
        pairs
    }

    val ALL_EXCLUSIONS: List<SourceExclusion> by lazy {
        val out = mutableListOf<SourceExclusion>()
        REGISTRY.values.forEach { catSpec ->
            catSpec.excludedTargetsBySource.forEach { (src, targets) ->
                targets.forEach { tgt ->
                    val reason = if (catSpec.category == FileCategory.IMAGE && src == "svg") {
                        "SVG sources cannot route to FFmpeg or legacy server rasterizers for $tgt in the FormatShift contract."
                    } else {
                        "HTML -> Markdown is excluded because no arbitrary HTML-to-Markdown parser is enabled."
                    }
                    out.add(SourceExclusion(catSpec.category, src, tgt, reason))
                }
            }
        }
        out
    }

    fun isExcluded(category: FileCategory, sourceFormat: String, targetFormat: String): Boolean {
        val spec = REGISTRY[category] ?: return true
        return spec.excludedTargetsBySource[sourceFormat.lowercase()]?.contains(targetFormat.lowercase()) == true
    }

    fun getContractTargetsForSource(category: FileCategory, sourceFormat: String): List<String> {
        val spec = REGISTRY[category] ?: return emptyList()
        val excluded = spec.excludedTargetsBySource[sourceFormat.lowercase()].orEmpty()
        return spec.targets.keys.filter { it !in excluded }
    }

    fun getAvailableTargets(category: FileCategory): List<String> =
        REGISTRY[category]?.targets?.keys?.toList().orEmpty()

    fun getMimeForTarget(category: FileCategory, targetFormat: String): String? =
        REGISTRY[category]?.targets?.get(targetFormat.lowercase())?.mime

    fun extensionForMime(mime: String): String? {
        val clean = mime.lowercase()
        for (spec in REGISTRY.values) {
            for (target in spec.targets.values) {
                if (target.mime == clean) return target.format
            }
        }
        return null
    }

    fun optionVisibility(category: FileCategory, targetFormat: String): OptionVisibility {
        val capabilities = REGISTRY[category]?.targets?.get(targetFormat.lowercase())?.capabilities
        return OptionVisibility(
            quality = capabilities?.quality == true,
            videoShape = category == FileCategory.VIDEO && capabilities?.audioExtract != true,
            audioBitrate = category == FileCategory.AUDIO && capabilities?.quality == true,
            dataFormatting = category == FileCategory.DATA,
        )
    }
}
