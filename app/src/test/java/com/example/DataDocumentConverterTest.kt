package com.example

import com.example.core.DataConversionOptions
import com.example.documentengine.DataDocumentConverter
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataDocumentConverterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun csvWithMultilineQuotedFieldsAndEscapedQuotes_convertsToJsonCorrectly() {
        val csv = "id,name,bio\n1,\"Alice \"\"Wonder\"\"\",\"Line 1\nLine 2\"\n2,Bob,\"Plain, text\"\n"
        val outFile = tempFolder.newFile("out.json")
        DataDocumentConverter.convert(
            sourceText = csv,
            sourceName = "users.csv",
            targetFormat = "json",
            options = DataConversionOptions(prettyPrint = true, indentSpaces = 2),
            outputFile = outFile
        ) {}
        val json = outFile.readText(Charsets.UTF_8)
        assertTrue(json.contains("Alice \\\"Wonder\\\""))
        assertTrue(json.contains("Line 1\\nLine 2"))
        assertTrue(json.contains("Plain, text"))
    }

    @Test
    fun compactJsonFlag_producesMinifiedJson() {
        val csv = "a,b\n1,2\n"
        val outFile = tempFolder.newFile("compact.json")
        DataDocumentConverter.convert(
            sourceText = csv,
            sourceName = "data.csv",
            targetFormat = "json",
            options = DataConversionOptions(prettyPrint = false),
            outputFile = outFile
        ) {}
        val json = outFile.readText(Charsets.UTF_8)
        assertFalse(json.contains("\n"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun malformedCsvUnclosedQuote_isRejected() {
        val badCsv = "id,name\n1,\"unclosed"
        val outFile = tempFolder.newFile("bad.json")
        DataDocumentConverter.convert(badCsv, "bad.csv", "json", DataConversionOptions(), outFile) {}
    }

    @Test
    fun jsonToXmlAndYaml_outputsValidMarkupAndBlocksCsvFormulaInjection() {
        val json = "[{\"formula\":\"=SUM(A1:A2)\",\"city\":\"Bengaluru\"}]"
        val xmlOut = tempFolder.newFile("out.xml")
        DataDocumentConverter.convert(json, "items.json", "xml", DataConversionOptions(), xmlOut) {}
        val xmlText = xmlOut.readText(Charsets.UTF_8)
        assertTrue(xmlText.contains("<root>") && xmlText.contains("<city>Bengaluru</city>"))

        val csvOut = tempFolder.newFile("out.csv")
        DataDocumentConverter.convert(json, "items.json", "csv", DataConversionOptions(), csvOut) {}
        val csvText = csvOut.readText(Charsets.UTF_8)
        assertTrue(csvText.contains("'=SUM(A1:A2)"))
    }

    @Test
    fun markdownToHtml_sanitizesJavascriptLinks() {
        val md = "# Title\n[Click](javascript:alert(1)) [Docs](https://example.org)"
        val outHtml = tempFolder.newFile("doc.html")
        DataDocumentConverter.convert(md, "readme.md", "html", DataConversionOptions(), outHtml) {}
        val html = outHtml.readText(Charsets.UTF_8)
        assertFalse(html.contains("javascript:alert"))
        assertTrue(html.contains("https://example.org"))
        assertTrue(html.contains("<h1>Title</h1>"))
    }

    @Test
    fun htmlToTxt_stripsScriptsStylesAndTags() {
        val html = "<html><head><style>body{}</style><script>evil()</script></head><body><h1>Hi &amp; Bye</h1></body></html>"
        val outTxt = tempFolder.newFile("page.txt")
        DataDocumentConverter.convert(html, "page.html", "txt", DataConversionOptions(), outTxt) {}
        val txt = outTxt.readText(Charsets.UTF_8).trim()
        assertFalse(txt.contains("evil"))
        assertTrue(txt.contains("Hi & Bye"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun htmlToMarkdown_isExplicitlyRejected() {
        val outMd = tempFolder.newFile("excluded.md")
        DataDocumentConverter.convert("<h1>Test</h1>", "page.html", "md", DataConversionOptions(), outMd) {}
    }

    @Test
    fun markdownToHtml_rendersListsBlockquotesAndInlineCode() {
        val md = "# Heading\n- First `code` item\n- **Bold** item\n> Offline quote"
        val outHtml = tempFolder.newFile("rich.html")
        DataDocumentConverter.convert(md, "notes.md", "html", DataConversionOptions(), outHtml) {}
        val html = outHtml.readText(Charsets.UTF_8)
        assertTrue(html.contains("<ul>") && html.contains("<li>First <code>code</code> item</li>"))
        assertTrue(html.contains("<li><b>Bold</b> item</li>"))
        assertTrue(html.contains("<blockquote>Offline quote</blockquote>"))
    }

    @Test
    fun markdownToTxt_stripsFormattingAndKeepsReadableLinks() {
        val md = "# Summary\n**Fast** and `offline` [Site](https://example.org)\n- Item one"
        val outTxt = tempFolder.newFile("notes.txt")
        DataDocumentConverter.convert(md, "notes.md", "txt", DataConversionOptions(), outTxt) {}
        val txt = outTxt.readText(Charsets.UTF_8)
        assertFalse(txt.contains("**"))
        assertFalse(txt.contains("`"))
        assertTrue(txt.contains("Summary"))
        assertTrue(txt.contains("Fast and offline Site (https://example.org)"))
        assertTrue(txt.contains("• Item one"))
    }

    @Test
    fun bomPrefixedJsonAndEmptyJsonYamlAndHtmlFragment_areHandledCleanly() {
        val bomJson = "\uFEFF{\"nested\":[],\"emptyObj\":{}}"
        val yamlOut = tempFolder.newFile("bom.yaml")
        DataDocumentConverter.convert(bomJson, "bom.json", "yaml", DataConversionOptions(), yamlOut) {}
        val yaml = yamlOut.readText(Charsets.UTF_8)
        assertTrue(yaml.contains("nested: []"))
        assertTrue(yaml.contains("emptyObj: {}"))

        val emptyArrYaml = tempFolder.newFile("empty_arr.yaml")
        DataDocumentConverter.convert("[]", "empty.json", "yaml", DataConversionOptions(), emptyArrYaml) {}
        assertTrue(emptyArrYaml.readText(Charsets.UTF_8).trim() == "[]")

        val fragmentHtmlOut = tempFolder.newFile("fragment.html")
        DataDocumentConverter.convert("<p>Hello fragment</p>", "frag.html", "html", DataConversionOptions(), fragmentHtmlOut) {}
        val wrappedHtml = fragmentHtmlOut.readText(Charsets.UTF_8)
        assertTrue(wrappedHtml.contains("<html", ignoreCase = true))
        assertTrue(wrappedHtml.contains("<p>Hello fragment</p>"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyJsonArrayToCsv_isRejectedCleanly() {
        val outCsv = tempFolder.newFile("empty.csv")
        DataDocumentConverter.convert("[]", "empty.json", "csv", DataConversionOptions(), outCsv) {}
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankTextDocument_isRejectedCleanly() {
        val outHtml = tempFolder.newFile("blank.html")
        DataDocumentConverter.convert("   \n  ", "blank.txt", "html", DataConversionOptions(), outHtml) {}
    }

    @Test
    fun jsonToCsv_keepsKeysThatOnlyLaterRecordsHave() {
        val json = Json.parseToJsonElement("""[{"a":1},{"a":2,"b":3}]""")
        assertEquals("a,b\n1,\n2,3", DataDocumentConverter.jsonToCsv(json))
    }

    @Test
    fun jsonToCsv_leavesSignedNumbersAloneButStillGuardsFormulas() {
        val json = Json.parseToJsonElement("""[{"n":-5,"f":"=1+1","g":"-2+3"}]""")
        assertEquals("n,f,g\n-5,'=1+1,'-2+3", DataDocumentConverter.jsonToCsv(json))
    }

    @Test
    fun csvToJson_keepsRepeatedColumns() {
        val rows = DataDocumentConverter.csvToJson("id,id,id_2\n1,2,3")
        assertEquals("""[{"id":"1","id_2":"2","id_2_2":"3"}]""", rows.toString())
    }
}
