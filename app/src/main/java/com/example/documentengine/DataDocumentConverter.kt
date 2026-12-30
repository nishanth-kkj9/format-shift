package com.example.documentengine

import com.example.core.ConversionRegistry
import com.example.core.DataConversionOptions
import com.example.core.FileCategory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.io.File
import java.net.URI

object DataDocumentConverter {

    const val MAX_TEXT_CHARS = 10_000_000
    const val MAX_NESTING_DEPTH = 64

    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val compactJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    data class Result(
        val outputFile: File,
        val mimeType: String,
        val convertedText: String,
    )

    fun convert(
        sourceText: String,
        sourceName: String,
        targetFormat: String,
        options: DataConversionOptions,
        outputFile: File,
        onProgress: (Int) -> Unit = {},
    ): Result {
        val cleanSource = sourceText.removePrefix("\uFEFF")
        if (cleanSource.length > MAX_TEXT_CHARS) {
            throw IllegalArgumentException("Text file exceeds the 10M character on-device safety limit.")
        }
        if (cleanSource.isBlank()) {
            throw IllegalArgumentException("Source file is empty.")
        }
        onProgress(20)
        val lowerName = sourceName.lowercase()
        val ext = lowerName.substringAfterLast('.', "").trim()
        val tgt = targetFormat.lowercase()
        val allowed = setOf("json", "csv", "tsv", "xml", "yaml", "txt", "md", "html")
        if (tgt !in allowed) {
            throw IllegalArgumentException("Document/Data -> $targetFormat is not supported")
        }
        if (tgt == "md" && (ext == "html" || ext == "htm")) {
            throw IllegalArgumentException("HTML -> Markdown is excluded; no arbitrary HTML-to-Markdown parser is enabled.")
        }
        if (ext == "pdf") {
            throw IllegalArgumentException("PDF conversion is not supported.")
        }
        if (ext == "xml" || ext == "yaml" || ext == "yml") {
            throw IllegalArgumentException("XML and YAML are output-only formats; convert JSON, CSV, or TSV instead.")
        }

        onProgress(50)
        var sourceIsData = false
        val resultText: String

        val isDeclaredJson = ext == "json"
        val isDeclaredTabular = ext == "csv" || ext == "tsv" || ext == "tab"

        if (isDeclaredJson || (!isDeclaredTabular && !isHtmlSource(sourceName, cleanSource) && ext !in setOf("txt", "md") && isValidJson(cleanSource))) {
            sourceIsData = true
            val parsed = try {
                Json.parseToJsonElement(cleanSource.trim())
            } catch (e: Exception) {
                throw IllegalArgumentException("Invalid JSON syntax: ${e.message ?: "parse error"}")
            }
            checkDepth(parsed, 0)
            resultText = when (tgt) {
                "csv", "tsv" -> {
                    val sep = if (tgt == "tsv" || options.delimiter == "\t") "\t" else options.delimiter
                    jsonToCsv(parsed, sep)
                }
                "xml" -> jsonToXml(parsed)
                "yaml" -> jsonToYaml(parsed)
                "txt", "md" -> {
                    if (parsed is JsonPrimitive && parsed.isString) {
                        parsed.content
                    } else {
                        formatJson(parsed, options)
                    }
                }
                "json" -> formatJson(parsed, options)
                else -> throw IllegalArgumentException("JSON -> $targetFormat is not supported")
            }
        } else if (isDeclaredTabular || (ext !in setOf("txt", "md", "html", "htm") && looksLikeStrictTabular(cleanSource) != null)) {
            sourceIsData = true
            val sep = if (ext == "tsv" || ext == "tab") "\t" else (looksLikeStrictTabular(cleanSource) ?: ",")
            val parsedRows = csvToJson(cleanSource, sep)
            if (parsedRows.isEmpty()) {
                throw IllegalArgumentException("Tabular ${ext.uppercase()} input contains no data rows.")
            }
            resultText = when (tgt) {
                "json" -> formatJson(parsedRows, options)
                "xml" -> jsonToXml(buildJsonObject { put("record", parsedRows) })
                "yaml" -> jsonToYaml(parsedRows)
                "tsv" -> jsonToCsv(parsedRows, "\t")
                "csv" -> jsonToCsv(parsedRows, options.delimiter)
                else -> throw IllegalArgumentException("Tabular data -> $targetFormat is not supported")
            }
        } else {
            // Document domain: TXT, MD, HTML/HTM
            if (tgt in setOf("csv", "tsv", "xml", "yaml")) {
                throw IllegalArgumentException("Plain text/Markdown/HTML cannot be converted directly to $tgt; provide structured JSON/CSV/TSV.")
            }
            val isHtml = isHtmlSource(sourceName, cleanSource)
            val isMarkdown = ext == "md"
            if (tgt == "md" && isHtml) {
                throw IllegalArgumentException("HTML -> Markdown is excluded.")
            }
            resultText = when (tgt) {
                "txt" -> when {
                    isHtml -> htmlToPlainText(cleanSource)
                    isMarkdown -> markdownToPlainText(cleanSource)
                    else -> cleanSource
                }
                "html" -> if (isHtml) ensureHtmlRoot(cleanSource) else markdownToHtml(cleanSource)
                "md" -> cleanSource
                "json" -> {
                    val obj = buildJsonObject {
                        put("content", JsonPrimitive(cleanSource))
                        put("lines", buildJsonArray {
                            cleanSource.split("\n").forEach { add(JsonPrimitive(it)) }
                        })
                    }
                    formatJson(obj, options)
                }
                else -> throw IllegalArgumentException("Document -> $targetFormat is not supported")
            }
        }

        onProgress(85)
        outputFile.parentFile?.mkdirs()
        outputFile.writeText(resultText, Charsets.UTF_8)

        val category = if (sourceIsData) FileCategory.DATA else FileCategory.DOCUMENT
        val mime = ConversionRegistry.getMimeForTarget(category, tgt) ?: "text/plain"
        onProgress(100)
        return Result(outputFile = outputFile, mimeType = mime, convertedText = resultText)
    }

    private fun checkDepth(element: JsonElement, depth: Int) {
        if (depth > MAX_NESTING_DEPTH) {
            throw IllegalArgumentException("Input exceeds maximum nesting depth ($MAX_NESTING_DEPTH).")
        }
        when (element) {
            is JsonArray -> element.forEach { checkDepth(it, depth + 1) }
            is JsonObject -> element.values.forEach { checkDepth(it, depth + 1) }
            else -> Unit
        }
    }

    private fun formatJson(element: JsonElement, options: DataConversionOptions): String {
        if (!options.prettyPrint) {
            return compactJson.encodeToString(JsonElement.serializer(), element)
        }
        val raw = prettyJson.encodeToString(JsonElement.serializer(), element)
        if (options.indentSpaces == 4) return raw
        return raw.lineSequence().joinToString("\n") { line ->
            val leading = line.takeWhile { it == ' ' }.length
            val rest = line.drop(leading)
            " ".repeat((leading / 4) * 2 + (leading % 4)) + rest
        }
    }

    private fun isValidJson(str: String): Boolean = try {
        val trimmed = str.trim()
        if (trimmed.isEmpty() || !(trimmed.startsWith("{") || trimmed.startsWith("["))) {
            false
        } else {
            Json.parseToJsonElement(trimmed)
            true
        }
    } catch (_: Exception) {
        false
    }

    private fun ensureHtmlRoot(html: String): String {
        return if (html.contains("<html", ignoreCase = true)) {
            html
        } else {
            """<!DOCTYPE html>
<html>
<head><meta charset="utf-8"/><title>Converted Document</title></head>
<body>
$html
</body>
</html>"""
        }
    }

    private fun isHtmlSource(name: String, text: String): Boolean {
        if (Regex("\\.html?$", RegexOption.IGNORE_CASE).containsMatchIn(name)) return true
        return Regex(
            "^\\s*(?:<!doctype\\s+html|<html\\b|<head\\b|<body\\b|<p\\b|<div\\b|<table\\b)",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(text)
    }

    fun htmlToPlainText(html: String): String {
        var out = html
        out = out.replace(Regex("<!--[\\s\\S]*?-->"), "")
        out = out.replace(Regex("<(script|style)\\b[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE), "")
        out = out.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        out = out.replace(Regex("<li\\b[^>]*>", RegexOption.IGNORE_CASE), "\n- ")
        out = out.replace(
            Regex("</(p|div|h[1-6]|li|tr|section|article|header|footer|blockquote|ul|ol|table)>", RegexOption.IGNORE_CASE),
            "\n"
        )
        out = out.replace(Regex("<[^>]*>"), "")
        out = out.replace(Regex("&nbsp;", RegexOption.IGNORE_CASE), " ")
        out = out.replace(Regex("&lt;", RegexOption.IGNORE_CASE), "<")
        out = out.replace(Regex("&gt;", RegexOption.IGNORE_CASE), ">")
        out = out.replace(Regex("&quot;", RegexOption.IGNORE_CASE), "\"")
        out = out.replace(Regex("&#0?39;|&apos;", RegexOption.IGNORE_CASE), "'")
        out = out.replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&")
        out = out.replace(Regex("[ \\t]+\\n"), "\n")
        out = out.replace(Regex("\\n{3,}"), "\n\n")
        return out.trim()
    }

    private fun looksLikeStrictTabular(text: String): String? {
        val lines = text.replace("\r\n", "\n").split("\n").filter { it.trim().isNotEmpty() }
        if (lines.size < 2) return null
        val first = lines.first()
        val tabCount = first.count { it == '\t' }
        val commaCount = first.count { it == ',' }
        if (tabCount >= 1 && lines.drop(1).all { it.count { c -> c == '\t' } == tabCount }) {
            return "\t"
        }
        if (commaCount >= 1 && lines.drop(1).take(5).all { it.contains(',') }) {
            return ","
        }
        return null
    }

    fun parseCsv(text: String, delimiter: String): List<List<String>> {
        if (text.isBlank()) throw IllegalArgumentException("CSV/TSV input is empty.")
        val delimChar = delimiter[0]
        val rows = mutableListOf<List<String>>()
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var quoted = false
        var i = 0
        val src = text.replace("\r\n", "\n").replace("\r", "\n")

        fun endField() {
            fields.add(if (quoted) current.toString() else current.toString().trim())
            current.clear()
            quoted = false
        }

        fun endRecord() {
            endField()
            rows.add(fields.toList())
            fields.clear()
        }

        while (i < src.length) {
            val ch = src[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < src.length && src[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    current.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (current.isNotEmpty()) {
                            throw IllegalArgumentException("Malformed CSV: unexpected quote inside unquoted field.")
                        }
                        inQuotes = true
                        quoted = true
                    }
                    delimChar -> endField()
                    '\n' -> endRecord()
                    else -> current.append(ch)
                }
            }
            i++
        }
        if (inQuotes) {
            throw IllegalArgumentException("Malformed CSV: unterminated quoted field.")
        }
        if (current.isNotEmpty() || fields.isNotEmpty()) {
            endRecord()
        }
        return rows
    }

    fun jsonToCsv(json: JsonElement, delimiter: String = ","): String {
        val arr = when (json) {
            is JsonArray -> json.toList()
            else -> listOf(json)
        }
        if (arr.isEmpty()) {
            throw IllegalArgumentException("Cannot export an empty JSON array to CSV/TSV.")
        }
        val firstObj = arr.first() as? JsonObject
            ?: return arr.joinToString("\n") { csvCell(it, delimiter) }
        // Union of every record's keys, so fields that appear only in later records are not dropped.
        val headers = arr.filterIsInstance<JsonObject>().flatMap { it.keys }.distinct()
        if (headers.isEmpty()) {
            throw IllegalArgumentException("Cannot export an empty JSON object to CSV/TSV.")
        }
        val headerLine = headers.joinToString(delimiter) { csvCell(JsonPrimitive(it), delimiter) }
        val rows = arr.map { elem ->
            val rec = elem as? JsonObject ?: JsonObject(emptyMap())
            headers.joinToString(delimiter) { h -> csvCell(rec[h], delimiter) }
        }
        return (listOf(headerLine) + rows).joinToString("\n")
    }

    private val plainNumber = Regex("^[+-]?([0-9]+(\\.[0-9]+)?|\\.[0-9]+)([eE][+-]?[0-9]+)?$")

    private fun csvCell(value: JsonElement?, delimiter: String): String {
        if (value == null || value is JsonNull) return ""
        val strVal = when (value) {
            is JsonPrimitive -> value.content
            else -> compactJson.encodeToString(JsonElement.serializer(), value)
        }
        // Spreadsheet formula guard. Plain signed numbers such as -5 are data, not formulas.
        val guarded = if (
            Regex("^[\\s\\x00-\\x1F]*[=+\\-@]").containsMatchIn(strVal) &&
            !strVal.startsWith("\"") &&
            !plainNumber.matches(strVal)
        ) {
            "'$strVal"
        } else {
            strVal
        }
        return if (guarded.contains(delimiter) || guarded.contains('\n') || guarded.contains('"')) {
            "\"${guarded.replace("\"", "\"\"")}\""
        } else {
            guarded
        }
    }

    fun csvToJson(csvText: String, delimiter: String = ","): JsonArray {
        val records = parseCsv(csvText, delimiter)
        if (records.size < 2) return buildJsonArray {}
        val headers = records.first()
        if (headers.all { it.isBlank() }) {
            throw IllegalArgumentException("CSV/TSV header row is empty.")
        }
        // Repeated column names get a numeric suffix; a JSON object would otherwise keep only the last one.
        val used = mutableSetOf<String>()
        val keys = headers.map { header ->
            var key = header
            var n = 2
            while (!used.add(key)) key = "${header}_${n++}"
            key
        }
        return buildJsonArray {
            for (i in 1 until records.size) {
                val values = records[i]
                if (values.size == 1 && values[0].trim().isEmpty()) continue
                add(buildJsonObject {
                    keys.forEachIndexed { idx, key ->
                        put(key, JsonPrimitive(values.getOrNull(idx).orEmpty()))
                    }
                })
            }
        }
    }

    private fun escapeXml(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun xmlElementName(key: String): String {
        var name = key.replace(Regex("[^a-zA-Z0-9_]"), "_")
        if (name.isEmpty() || !Regex("^[a-zA-Z_]").containsMatchIn(name)) {
            name = "_$name"
        }
        return name
    }

    fun jsonToXml(obj: JsonElement, rootName: String = "root"): String {
        checkDepth(obj, 0)
        val cleanRoot = xmlElementName(rootName)
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<").append(cleanRoot).append(">\n")

        fun buildXml(data: JsonElement, indent: String) {
            when (data) {
                is JsonArray -> {
                    data.forEach { item ->
                        sb.append(indent).append("<item>\n")
                        buildXml(item, "$indent  ")
                        sb.append(indent).append("</item>\n")
                    }
                }
                is JsonObject -> {
                    data.entries.forEach { (key, value) ->
                        val cleanKey = xmlElementName(key)
                        if (value is JsonObject || value is JsonArray) {
                            sb.append(indent).append("<").append(cleanKey).append(">\n")
                            buildXml(value, "$indent  ")
                            sb.append(indent).append("</").append(cleanKey).append(">\n")
                        } else {
                            val text = if (value is JsonNull) "null" else (value as JsonPrimitive).content
                            sb.append(indent).append("<").append(cleanKey).append(">")
                                .append(escapeXml(text))
                                .append("</").append(cleanKey).append(">\n")
                        }
                    }
                }
                is JsonPrimitive -> sb.append(indent).append(escapeXml(data.content)).append("\n")
                is JsonNull -> sb.append(indent).append("null\n")
            }
        }

        buildXml(obj, "  ")
        sb.append("</").append(cleanRoot).append(">")
        return sb.toString()
    }

    private fun yamlScalar(raw: String, isString: Boolean): String {
        if (!isString) return raw
        val reserved = setOf("", "null", "true", "false", "yes", "no", "on", "off", "~")
        val needsQuote = raw in reserved ||
            Regex("^[-+0-9.]").containsMatchIn(raw) ||
            Regex("[:#&*!|>'\\%@`\\[\\]{},]").containsMatchIn(raw) ||
            Regex("^\\s|\\s$").containsMatchIn(raw) ||
            Regex("[\\n\\r\\t]").containsMatchIn(raw)
        return if (needsQuote) compactJson.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(raw)) else raw
    }

    fun jsonToYaml(obj: JsonElement, indent: Int = 0): String {
        if (indent / 2 > MAX_NESTING_DEPTH) {
            throw IllegalArgumentException("YAML output exceeds max nesting depth ($MAX_NESTING_DEPTH).")
        }
        val sb = StringBuilder()
        val spaces = " ".repeat(indent)
        when (obj) {
            is JsonArray -> {
                if (obj.isEmpty()) {
                    sb.append(spaces).append("[]\n")
                } else {
                    obj.forEach { item ->
                        when {
                            item is JsonArray && item.isEmpty() -> sb.append(spaces).append("- []\n")
                            item is JsonObject && item.isEmpty() -> sb.append(spaces).append("- {}\n")
                            item is JsonObject || item is JsonArray -> {
                                sb.append(spaces).append("-\n").append(jsonToYaml(item, indent + 2))
                            }
                            item is JsonPrimitive -> {
                                sb.append(spaces).append("- ").append(yamlScalar(item.content, item.isString)).append("\n")
                            }
                            else -> {
                                sb.append(spaces).append("- null\n")
                            }
                        }
                    }
                }
            }
            is JsonObject -> {
                if (obj.isEmpty()) {
                    sb.append(spaces).append("{}\n")
                } else {
                    obj.entries.forEach { (key, value) ->
                        val safeKey = yamlScalar(key, true)
                        when {
                            value is JsonArray && value.isEmpty() -> sb.append(spaces).append(safeKey).append(": []\n")
                            value is JsonObject && value.isEmpty() -> sb.append(spaces).append(safeKey).append(": {}\n")
                            value is JsonObject || value is JsonArray -> {
                                sb.append(spaces).append(safeKey).append(":\n").append(jsonToYaml(value, indent + 2))
                            }
                            value is JsonPrimitive -> {
                                sb.append(spaces).append(safeKey).append(": ")
                                    .append(yamlScalar(value.content, value.isString)).append("\n")
                            }
                            else -> {
                                sb.append(spaces).append(safeKey).append(": null\n")
                            }
                        }
                    }
                }
            }
            is JsonPrimitive -> sb.append(spaces).append(yamlScalar(obj.content, obj.isString)).append("\n")
            is JsonNull -> sb.append(spaces).append("null\n")
        }
        return sb.toString()
    }

    fun markdownToPlainText(md: String): String {
        return md
            .replace("\r\n", "\n")
            .replace(Regex("```[a-zA-Z0-9_-]*\\n([\\s\\S]*?)```"), "$1")
            .replace(Regex("^#{1,6}\\s+", RegexOption.MULTILINE), "")
            .replace(Regex("^>\\s?", RegexOption.MULTILINE), "")
            .replace(Regex("^[-*_]{3,}\\s*$", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*[-*+]\\s+", RegexOption.MULTILINE), "• ")
            .replace(Regex("!\\[([^\\]]*)]\\(([^)]+)\\)"), "$1")
            .replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)")) { match ->
                val label = match.groupValues[1]
                val url = sanitizeUrl(match.groupValues[2])
                if (url == "#") label else "$label ($url)"
            }
            .replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")
            .replace(Regex("__(.*?)__"), "$1")
            .replace(Regex("\\*(.*?)\\*"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun markdownToHtml(md: String): String {
        fun formatInline(escapedLine: String): String {
            return escapedLine
                .replace(Regex("`([^`]+)`"), "<code>$1</code>")
                .replace(Regex("\\*\\*(.*?)\\*\\*"), "<b>$1</b>")
                .replace(Regex("\\*(.*?)\\*"), "<i>$1</i>")
                .replace(Regex("\\[(.*?)\\]\\((.*?)\\)")) { match ->
                    val text = match.groupValues[1]
                    val url = match.groupValues[2]
                    val safeUrl = sanitizeUrl(url).replace("\"", "&quot;").replace("'", "&apos;")
                    "<a href=\"$safeUrl\">$text</a>"
                }
        }

        val escaped = md
            .replace("\r\n", "\n")
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        val lines = escaped.split("\n")
        val body = StringBuilder()
        var inList = false

        fun closeList() {
            if (inList) {
                body.append("</ul>\n")
                inList = false
            }
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> {
                    closeList()
                }
                Regex("^[-*_]{3,}$").matches(trimmed) -> {
                    closeList()
                    body.append("<hr />\n")
                }
                trimmed.startsWith("### ") -> {
                    closeList()
                    body.append("<h3>").append(formatInline(trimmed.removePrefix("### "))).append("</h3>\n")
                }
                trimmed.startsWith("## ") -> {
                    closeList()
                    body.append("<h2>").append(formatInline(trimmed.removePrefix("## "))).append("</h2>\n")
                }
                trimmed.startsWith("# ") -> {
                    closeList()
                    body.append("<h1>").append(formatInline(trimmed.removePrefix("# "))).append("</h1>\n")
                }
                trimmed.startsWith("&gt; ") -> {
                    closeList()
                    body.append("<blockquote>").append(formatInline(trimmed.removePrefix("&gt; "))).append("</blockquote>\n")
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    if (!inList) {
                        body.append("<ul>\n")
                        inList = true
                    }
                    body.append("<li>").append(formatInline(trimmed.drop(2))).append("</li>\n")
                }
                else -> {
                    closeList()
                    body.append("<p>").append(formatInline(trimmed)).append("</p>\n")
                }
            }
        }
        closeList()

        return """<!DOCTYPE html>
<html>
<head><meta charset="utf-8"/><title>Converted Document</title></head>
<body style="font-family:sans-serif;padding:2rem;line-height:1.6;">
${body.toString().trimEnd()}
</body>
</html>"""
    }

    private fun sanitizeUrl(url: String): String {
        val trimmed = url.trim()
        val normalized = trimmed.replace(Regex("[\\s\\x00-\\x1F]+"), "")
        if (!Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(normalized)) {
            return trimmed
        }
        return try {
            val scheme = URI(normalized).scheme?.lowercase()
            if (scheme in setOf("http", "https", "mailto")) trimmed else "#"
        } catch (_: Exception) {
            "#"
        }
    }
}
