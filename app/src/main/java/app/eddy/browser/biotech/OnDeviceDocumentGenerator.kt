package app.eddy.browser.biotech

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

sealed interface MdDocBlock {
    data class Heading(val level: Int, val text: String) : MdDocBlock
    data class Paragraph(val text: String) : MdDocBlock
    data class ListBlock(val ordered: Boolean, val items: List<String>) : MdDocBlock
    data class Quote(val text: String) : MdDocBlock
    data class Code(val lang: String, val content: String) : MdDocBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdDocBlock
    data object HorizontalRule : MdDocBlock
}

/**
 * Pure-Android multi-format scientific document exporter.
 * Produces valid OOXML (.docx, .xlsx, .pptx), multi-page PDF (.pdf),
 * standalone HTML5 (.html), and Markdown (.md) completely offline.
 */
object OnDeviceDocumentGenerator {

    val SUPPORTED_FORMATS = listOf("docx", "pdf", "xlsx", "pptx", "html", "md")

    fun mimeTypeFor(format: String): String = when (format.lowercase(Locale.US).trimStart('.')) {
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "pdf" -> "application/pdf"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "html" -> "text/html"
        else -> "text/markdown"
    }

    fun generateDocument(
        context: Context,
        title: String,
        markdown: String,
        format: String = "docx",
        author: String = "STARK BioGen",
        subtitle: String = "",
    ): GeneratedDocumentResult {
        val outDir = File(context.filesDir, "stark_artifacts").apply { mkdirs() }
        return generateDocumentToDirectory(
            outputDir = outDir,
            title = title,
            markdown = markdown,
            format = format,
            author = author,
            subtitle = subtitle,
            androidContext = context,
        )
    }

    fun generateDocumentToDirectory(
        outputDir: File,
        title: String,
        markdown: String,
        format: String = "docx",
        author: String = "STARK BioGen",
        subtitle: String = "",
        androidContext: Context? = null,
    ): GeneratedDocumentResult {
        outputDir.mkdirs()
        val ext = format.trim().lowercase(Locale.US).trimStart('.')
            .takeIf { it in SUPPORTED_FORMATS } ?: "docx"
        val cleanTitle = title.ifBlank { "STARK BioGen Report" }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val filename = "${slug(cleanTitle)}_$ts.$ext"
        val outFile = File(outputDir, filename)

        val bytes = when (ext) {
            "docx" -> buildDocxBytes(cleanTitle, markdown, author, subtitle)
            "pdf" -> buildPdfBytes(cleanTitle, markdown, author, subtitle, useAndroidPdf = androidContext != null)
            "xlsx" -> buildXlsxBytes(cleanTitle, markdown, author)
            "pptx" -> buildPptxBytes(cleanTitle, markdown, author, subtitle)
            "html" -> buildHtmlBytes(cleanTitle, markdown, author)
            else -> "# $cleanTitle\n\n$markdown\n".toByteArray(Charsets.UTF_8)
        }

        outFile.writeBytes(bytes)
        return GeneratedDocumentResult(
            filename = filename,
            format = ext,
            sizeBytes = bytes.size.toLong(),
            downloadUrl = outFile.absolutePath,
            localFilePath = outFile.absolutePath,
            source = "on_device",
        )
    }

    fun parseMarkdownBlocks(md: String): List<MdDocBlock> {
        val lines = md.replace("\r\n", "\n").split("\n")
        val blocks = mutableListOf<MdDocBlock>()
        var i = 0
        val n = lines.size

        val headingRegex = Regex("^(#{1,4})\\s+(.+)$")
        val hrRegex = Regex("^(-{3,}|\\*{3,}|_{3,})$")
        val tableSepRegex = Regex("^\\s*\\|?[\\s:-]+\\|[\\s|:-]*$")
        val ulRegex = Regex("^[-*+]\\s+(.+)$")
        val olRegex = Regex("^\\d+\\.\\s+(.+)$")

        while (i < n) {
            val stripped = lines[i].trim()
            if (stripped.isEmpty()) {
                i++
                continue
            }

            if (stripped.startsWith("```")) {
                val lang = stripped.removePrefix("```").trim().ifBlank { "code" }
                val codeLines = mutableListOf<String>()
                i++
                while (i < n && !lines[i].trim().startsWith("```")) {
                    codeLines += lines[i]
                    i++
                }
                i++
                blocks += MdDocBlock.Code(lang, codeLines.joinToString("\n"))
                continue
            }

            val hm = headingRegex.find(stripped)
            if (hm != null) {
                blocks += MdDocBlock.Heading(hm.groupValues[1].length, hm.groupValues[2].trim())
                i++
                continue
            }

            if (hrRegex.matches(stripped)) {
                blocks += MdDocBlock.HorizontalRule
                i++
                continue
            }

            if (stripped.contains("|") && i + 1 < n && tableSepRegex.matches(lines[i + 1].trim())) {
                fun splitRow(r: String): List<String> =
                    r.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

                val headers = splitRow(stripped)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < n && lines[i].contains("|") && lines[i].trim().isNotEmpty()) {
                    val row = splitRow(lines[i]).toMutableList()
                    while (row.size < headers.size) row += ""
                    rows += row.take(headers.size)
                    i++
                }
                blocks += MdDocBlock.Table(headers, rows)
                continue
            }

            if (stripped.startsWith(">")) {
                val qLines = mutableListOf<String>()
                while (i < n && lines[i].trim().startsWith(">")) {
                    qLines += lines[i].trim().removePrefix(">").trim()
                    i++
                }
                blocks += MdDocBlock.Quote(qLines.joinToString(" "))
                continue
            }

            if (ulRegex.matches(stripped) || olRegex.matches(stripped)) {
                val ordered = olRegex.matches(stripped)
                val items = mutableListOf<String>()
                while (i < n) {
                    val s = lines[i].trim()
                    val mOl = olRegex.find(s)
                    val mUl = ulRegex.find(s)
                    if (ordered && mOl != null) {
                        items += mOl.groupValues[1].trim()
                        i++
                    } else if (!ordered && mUl != null) {
                        items += mUl.groupValues[1].trim()
                        i++
                    } else {
                        break
                    }
                }
                blocks += MdDocBlock.ListBlock(ordered, items)
                continue
            }

            val pLines = mutableListOf(stripped)
            i++
            while (i < n) {
                val nxt = lines[i].trim()
                if (nxt.isEmpty() ||
                    nxt.startsWith("#") ||
                    nxt.startsWith("```") ||
                    nxt.startsWith(">") ||
                    hrRegex.matches(nxt) ||
                    ulRegex.matches(nxt) ||
                    olRegex.matches(nxt) ||
                    (nxt.contains("|") && i + 1 < n && tableSepRegex.matches(lines[i + 1].trim()))
                ) {
                    break
                }
                pLines += nxt
                i++
            }
            blocks += MdDocBlock.Paragraph(pLines.joinToString(" "))
        }
        return blocks
    }

    // -----------------------------------------------------------------------
    // 1. OOXML Word (.docx)
    // -----------------------------------------------------------------------

    fun buildDocxBytes(title: String, markdown: String, author: String = "STARK BioGen", subtitle: String = ""): ByteArray {
        val metaLine = subtitle.ifBlank { "Generated by $author · ${utcTimestamp()}" }
        val blocks = parseMarkdownBlocks(markdown)
        val bodyXml = buildString {
            // Document Title
            append(
                """
                <w:p>
                  <w:pPr><w:spacing w:after="80"/></w:pPr>
                  <w:r><w:rPr><w:b/><w:sz w:val="40"/><w:color w:val="111827"/></w:rPr><w:t xml:space="preserve">${xmlEscape(title)}</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:spacing w:after="200"/></w:pPr>
                  <w:r><w:rPr><w:sz w:val="19"/><w:color w:val="6B7280"/></w:rPr><w:t xml:space="preserve">${xmlEscape(metaLine)}</w:t></w:r>
                </w:p>
                """.trimIndent(),
            )

            for (b in blocks) {
                when (b) {
                    is MdDocBlock.Heading -> {
                        val sizeHalfPt = when (b.level) {
                            1 -> 30
                            2 -> 25
                            else -> 22
                        }
                        append(
                            """
                            <w:p>
                              <w:pPr><w:spacing w:before="200" w:after="90"/></w:pPr>
                              <w:r><w:rPr><w:b/><w:sz w:val="$sizeHalfPt"/><w:color w:val="1E3A5F"/></w:rPr><w:t xml:space="preserve">${xmlEscape(stripInline(b.text))}</w:t></w:r>
                            </w:p>
                            """.trimIndent(),
                        )
                    }
                    is MdDocBlock.Paragraph -> {
                        append("<w:p><w:pPr><w:spacing w:after=\"120\"/></w:pPr>${docxInlineRuns(b.text)}</w:p>")
                    }
                    is MdDocBlock.ListBlock -> {
                        b.items.forEachIndexed { idx, item ->
                            val prefix = if (b.ordered) "${idx + 1}. " else "• "
                            append(
                                """
                                <w:p>
                                  <w:pPr><w:ind w:left="360"/><w:spacing w:after="70"/></w:pPr>
                                  <w:r><w:rPr><w:b/><w:color w:val="C86445"/></w:rPr><w:t xml:space="preserve">${xmlEscape(prefix)}</w:t></w:r>
                                  ${docxInlineRuns(item)}
                                </w:p>
                                """.trimIndent(),
                            )
                        }
                    }
                    is MdDocBlock.Quote -> {
                        append(
                            """
                            <w:p>
                              <w:pPr><w:ind w:left="420"/><w:shd w:val="clear" w:color="auto" w:fill="FAF5F2"/><w:spacing w:before="80" w:after="100"/></w:pPr>
                              <w:r><w:rPr><w:i/><w:color w:val="4B5563"/></w:rPr><w:t xml:space="preserve">${xmlEscape(stripInline(b.text))}</w:t></w:r>
                            </w:p>
                            """.trimIndent(),
                        )
                    }
                    is MdDocBlock.Code -> {
                        append(
                            """
                            <w:p>
                              <w:pPr><w:ind w:left="240"/><w:shd w:val="clear" w:color="auto" w:fill="F3F4F6"/><w:spacing w:before="80" w:after="120"/></w:pPr>
                              <w:r><w:rPr><w:rFonts w:ascii="Courier New" w:hAnsi="Courier New"/><w:sz w:val="18"/><w:color w:val="111827"/></w:rPr><w:t xml:space="preserve">${xmlEscape(b.content)}</w:t></w:r>
                            </w:p>
                            """.trimIndent(),
                        )
                    }
                    is MdDocBlock.Table -> {
                        append("<w:tbl><w:tblPr><w:tblBorders>")
                        listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { side ->
                            append("<w:$side w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"D1D5DB\"/>")
                        }
                        append("</w:tblBorders></w:tblPr>")
                        // Header row
                        append("<w:tr>")
                        b.headers.forEach { h ->
                            append(
                                "<w:tc><w:tcPr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"1E3A5F\"/></w:tcPr>" +
                                    "<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"20\"/><w:color w:val=\"FFFFFF\"/></w:rPr>" +
                                    "<w:t xml:space=\"preserve\">${xmlEscape(stripInline(h))}</w:t></w:r></w:p></w:tc>",
                            )
                        }
                        append("</w:tr>")
                        b.rows.forEachIndexed { rIdx, row ->
                            val bg = if (rIdx % 2 == 1) "F9FAFB" else "FFFFFF"
                            append("<w:tr>")
                            b.headers.indices.forEach { cIdx ->
                                val cell = row.getOrElse(cIdx) { "" }
                                append(
                                    "<w:tc><w:tcPr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$bg\"/></w:tcPr>" +
                                        "<w:p><w:r><w:rPr><w:sz w:val=\"20\"/><w:color w:val=\"1F2937\"/></w:rPr>" +
                                        "<w:t xml:space=\"preserve\">${xmlEscape(stripInline(cell))}</w:t></w:r></w:p></w:tc>",
                                )
                            }
                            append("</w:tr>")
                        }
                        append("</w:tbl><w:p><w:pPr><w:spacing w:after=\"100\"/></w:pPr></w:p>")
                    }
                    MdDocBlock.HorizontalRule -> {
                        append("<w:p><w:pPr><w:pBdr><w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"1\" w:color=\"E5E7EB\"/></w:pBdr></w:pPr></w:p>")
                    }
                }
            }
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $bodyXml
    <w:sectPr>
      <w:pgSz w:w="12240" w:h="15840"/>
      <w:pgMar w:top="1200" w:right="1200" w:bottom="1200" w:left="1200"/>
    </w:sectPr>
  </w:body>
</w:document>""".trimIndent()

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>""".trimIndent()

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>""".trimIndent()

        return writeZipEntries(
            mapOf(
                "[Content_Types].xml" to contentTypes.toByteArray(Charsets.UTF_8),
                "_rels/.rels" to rels.toByteArray(Charsets.UTF_8),
                "word/document.xml" to documentXml.toByteArray(Charsets.UTF_8),
            ),
        )
    }

    private fun docxInlineRuns(text: String): String {
        val pattern = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`|\\*[^*]+\\*)")
        val sb = StringBuilder()
        var last = 0
        for (m in pattern.findAll(text)) {
            if (m.range.first > last) {
                val plain = text.substring(last, m.range.first)
                sb.append("<w:r><w:rPr><w:sz w:val=\"22\"/><w:color w:val=\"1F2937\"/></w:rPr><w:t xml:space=\"preserve\">${xmlEscape(plain)}</w:t></w:r>")
            }
            val tok = m.value
            when {
                tok.startsWith("**") && tok.endsWith("**") -> {
                    val inner = tok.substring(2, tok.length - 2)
                    sb.append("<w:r><w:rPr><w:b/><w:sz w:val=\"22\"/><w:color w:val=\"111827\"/></w:rPr><w:t xml:space=\"preserve\">${xmlEscape(inner)}</w:t></w:r>")
                }
                tok.startsWith("`") && tok.endsWith("`") -> {
                    val inner = tok.substring(1, tok.length - 1)
                    sb.append("<w:r><w:rPr><w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\"/><w:sz w:val=\"20\"/><w:color w:val=\"9A3412\"/></w:rPr><w:t xml:space=\"preserve\">${xmlEscape(inner)}</w:t></w:r>")
                }
                tok.startsWith("*") && tok.endsWith("*") -> {
                    val inner = tok.substring(1, tok.length - 1)
                    sb.append("<w:r><w:rPr><w:i/><w:sz w:val=\"22\"/><w:color w:val=\"1F2937\"/></w:rPr><w:t xml:space=\"preserve\">${xmlEscape(inner)}</w:t></w:r>")
                }
            }
            last = m.range.last + 1
        }
        if (last < text.length) {
            sb.append("<w:r><w:rPr><w:sz w:val=\"22\"/><w:color w:val=\"1F2937\"/></w:rPr><w:t xml:space=\"preserve\">${xmlEscape(text.substring(last))}</w:t></w:r>")
        }
        if (sb.isEmpty()) {
            sb.append("<w:r><w:t xml:space=\"preserve\"></w:t></w:r>")
        }
        return sb.toString()
    }

    // -----------------------------------------------------------------------
    // 2. OOXML Excel (.xlsx)
    // -----------------------------------------------------------------------

    fun buildXlsxBytes(title: String, markdown: String, author: String = "STARK BioGen"): ByteArray {
        val blocks = parseMarkdownBlocks(markdown)
        val tables = blocks.filterIsInstance<MdDocBlock.Table>()

        val sheets = mutableListOf<Pair<String, String>>()
        // Sheet 1: Summary
        val summaryRows = mutableListOf<List<String>>()
        summaryRows += listOf(title, "")
        summaryRows += listOf("Generated by $author", utcTimestamp())
        summaryRows += listOf("Section / Block", "Content")
        for (b in blocks) {
            when (b) {
                is MdDocBlock.Heading -> summaryRows += listOf("H${b.level}", stripInline(b.text))
                is MdDocBlock.Paragraph -> summaryRows += listOf("Paragraph", stripInline(b.text))
                is MdDocBlock.ListBlock -> b.items.forEach { summaryRows += listOf("Item", stripInline(it)) }
                is MdDocBlock.Quote -> summaryRows += listOf("Quote", stripInline(b.text))
                is MdDocBlock.Code -> summaryRows += listOf("Code (${b.lang})", b.content.take(400))
                else -> Unit
            }
        }
        sheets += "Summary" to buildWorksheetXml(summaryRows, headerRowIndex = 3)

        tables.forEachIndexed { idx, tbl ->
            val tblRows = mutableListOf<List<String>>()
            tblRows += tbl.headers.map { stripInline(it) }
            tbl.rows.forEach { r -> tblRows += r.map { stripInline(it) } }
            sheets += "Table_${idx + 1}" to buildWorksheetXml(tblRows, headerRowIndex = 1)
        }

        val entries = linkedMapOf<String, ByteArray>()
        val sheetOverrides = StringBuilder()
        val sheetRefs = StringBuilder()
        val wbRels = StringBuilder()

        sheets.forEachIndexed { idx, (name, xml) ->
            val num = idx + 1
            entries["xl/worksheets/sheet$num.xml"] = xml.toByteArray(Charsets.UTF_8)
            sheetOverrides.append("<Override PartName=\"/xl/worksheets/sheet$num.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
            sheetRefs.append("<sheet name=\"${xmlEscape(name)}\" sheetId=\"$num\" r:id=\"rId$num\"/>")
            wbRels.append("<Relationship Id=\"rId$num\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet$num.xml\"/>")
        }
        val styleRelId = sheets.size + 1
        wbRels.append("<Relationship Id=\"rId$styleRelId\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")

        entries["[Content_Types].xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  $sheetOverrides
</Types>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["_rels/.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["xl/_rels/workbook.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  $wbRels
</Relationships>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["xl/workbook.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>$sheetRefs</sheets>
</workbook>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["xl/styles.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><color rgb="FF1F2937"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1E3A5F"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>""".trimIndent().toByteArray(Charsets.UTF_8)

        return writeZipEntries(entries)
    }

    private fun buildWorksheetXml(rows: List<List<String>>, headerRowIndex: Int): String {
        val rowsXml = buildString {
            rows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                val styleAttr = if (rowNum == headerRowIndex) " s=\"1\"" else ""
                append("<row r=\"$rowNum\">")
                row.forEachIndexed { cIdx, rawVal ->
                    val colRef = excelColName(cIdx) + rowNum
                    val numVal = if (rowNum > headerRowIndex) rawVal.toDoubleOrNull() else null
                    if (numVal != null && numVal.isFinite()) {
                        append("<c r=\"$colRef\"$styleAttr><v>$numVal</v></c>")
                    } else {
                        append("<c r=\"$colRef\"$styleAttr t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlEscape(rawVal)}</t></is></c>")
                    }
                }
                append("</row>")
            }
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$rowsXml</sheetData>
</worksheet>""".trimIndent()
    }

    private fun excelColName(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    // -----------------------------------------------------------------------
    // 3. OOXML PowerPoint (.pptx)
    // -----------------------------------------------------------------------

    private data class SlideSection(
        val heading: String,
        val bullets: MutableList<String> = mutableListOf(),
        var table: MdDocBlock.Table? = null,
    )

    fun buildPptxBytes(title: String, markdown: String, author: String = "STARK BioGen", subtitle: String = ""): ByteArray {
        val blocks = parseMarkdownBlocks(markdown)
        val sections = mutableListOf<SlideSection>()
        var cur = SlideSection("Overview")
        for (b in blocks) {
            when (b) {
                is MdDocBlock.Heading -> {
                    if (cur.bullets.isNotEmpty() || cur.table != null) sections += cur
                    cur = SlideSection(stripInline(b.text))
                }
                is MdDocBlock.Paragraph -> cur.bullets += stripInline(b.text)
                is MdDocBlock.ListBlock -> cur.bullets += b.items.map { stripInline(it) }
                is MdDocBlock.Quote -> cur.bullets += stripInline(b.text)
                is MdDocBlock.Code -> cur.bullets += b.content.lines().take(6).joinToString(" | ")
                is MdDocBlock.Table -> if (cur.table == null) cur.table = b
                MdDocBlock.HorizontalRule -> Unit
            }
        }
        if (cur.bullets.isNotEmpty() || cur.table != null) sections += cur
        if (sections.isEmpty()) sections += SlideSection("Summary", mutableListOf("Compiled from STARK BioGen workspace."))

        val slides = mutableListOf<String>()
        val metaLine = subtitle.ifBlank { "Generated by $author · ${utcTimestamp()}" }
        slides += buildPptxCoverSlideXml(title, metaLine)
        sections.take(12).forEach { sec ->
            slides += buildPptxContentSlideXml(sec)
        }

        val entries = linkedMapOf<String, ByteArray>()
        val slideOverrides = StringBuilder()
        val sldIdList = StringBuilder()
        val presRels = StringBuilder()
        val slideRel = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>""".trimIndent().toByteArray(Charsets.UTF_8)

        slides.forEachIndexed { idx, xml ->
            val num = idx + 1
            entries["ppt/slides/slide$num.xml"] = xml.toByteArray(Charsets.UTF_8)
            entries["ppt/slides/_rels/slide$num.xml.rels"] = slideRel
            slideOverrides.append("<Override PartName=\"/ppt/slides/slide$num.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>")
            sldIdList.append("<p:sldId id=\"${256 + idx}\" r:id=\"rId$num\"/>")
            presRels.append("<Relationship Id=\"rId$num\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide$num.xml\"/>")
        }
        val masterRelId = slides.size + 1
        presRels.append("<Relationship Id=\"rId$masterRelId\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/>")

        entries["[Content_Types].xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
  <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
  $slideOverrides
</Types>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["_rels/.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["ppt/_rels/presentation.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  $presRels
</Relationships>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["ppt/presentation.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId$masterRelId"/></p:sldMasterIdLst>
  <p:sldIdLst>$sldIdList</p:sldIdLst>
  <p:sldSz cx="12192000" cy="6858000"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["ppt/slideMasters/slideMaster1.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["ppt/slideMasters/_rels/slideMaster1.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["ppt/slideLayouts/slideLayout1.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
</p:sldLayout>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["ppt/slideLayouts/_rels/slideLayout1.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>""".trimIndent().toByteArray(Charsets.UTF_8)

        entries["ppt/theme/theme1.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="StarkTheme">
  <a:themeElements>
    <a:clrScheme name="Stark">
      <a:dk1><a:srgbClr val="1B1A19"/></a:dk1><a:lt1><a:srgbClr val="FAFAF8"/></a:lt1>
      <a:dk2><a:srgbClr val="1E3A5F"/></a:dk2><a:lt2><a:srgbClr val="F3F2EE"/></a:lt2>
      <a:accent1><a:srgbClr val="D97757"/></a:accent1><a:accent2><a:srgbClr val="4ADE80"/></a:accent2>
      <a:accent3><a:srgbClr val="60A5FA"/></a:accent3><a:accent4><a:srgbClr val="1E3A5F"/></a:accent4>
      <a:accent5><a:srgbClr val="6B7280"/></a:accent5><a:accent6><a:srgbClr val="111827"/></a:accent6>
      <a:hlink><a:srgbClr val="2563EB"/></a:hlink><a:folHlink><a:srgbClr val="7C3AED"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="StarkFonts"><a:majorFont><a:latin typeface="Calibri"/></a:majorFont><a:minorFont><a:latin typeface="Calibri"/></a:minorFont></a:fontScheme>
    <a:fmtScheme name="StarkFmt"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme>
  </a:themeElements>
</a:theme>""".trimIndent().toByteArray(Charsets.UTF_8)

        return writeZipEntries(entries)
    }

    private fun buildPptxCoverSlideXml(title: String, meta: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="1B1A19"/></a:solidFill></p:bgPr></p:bg>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="CoverText"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="822960" y="2011680"/><a:ext cx="10515600" cy="2400000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody>
          <a:bodyPr wrap="square"/>
          <a:p><a:r><a:rPr lang="en-US" sz="3800" b="1"><a:solidFill><a:srgbClr val="ECEAE5"/></a:solidFill></a:rPr><a:t>${xmlEscape(title.take(120))}</a:t></a:r></a:p>
          <a:p><a:r><a:rPr lang="en-US" sz="1600"><a:solidFill><a:srgbClr val="DA7756"/></a:solidFill></a:rPr><a:t>${xmlEscape(meta)}</a:t></a:r></a:p>
        </p:txBody>
      </p:sp>
    </p:spTree>
  </p:cSld>
</p:sld>""".trimIndent()

    private fun buildPptxContentSlideXml(sec: SlideSection): String {
        val bodyShape = if (sec.table != null) {
            val tbl = sec.table!!
            val cols = tbl.headers.size.coerceIn(1, 6)
            val rows = (tbl.rows.take(7).size + 1)
            val colW = 10700000L / cols
            val gridCols = (0 until cols).joinToString("") { "<a:gridCol w=\"$colW\"/>" }
            val headerXml = "<a:tr h=\"480000\">" + (0 until cols).joinToString("") { c ->
                "<a:tc><a:txBody><a:bodyPr/><a:p><a:r><a:rPr sz=\"1200\" b=\"1\"><a:solidFill><a:srgbClr val=\"FFFFFF\"/></a:solidFill></a:rPr><a:t>${xmlEscape(stripInline(tbl.headers[c]))}</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val=\"1E3A5F\"/></a:solidFill></a:tcPr></a:tc>"
            } + "</a:tr>"
            val dataRowsXml = tbl.rows.take(rows - 1).joinToString("") { r ->
                "<a:tr h=\"420000\">" + (0 until cols).joinToString("") { c ->
                    "<a:tc><a:txBody><a:bodyPr/><a:p><a:r><a:rPr sz=\"1100\"><a:solidFill><a:srgbClr val=\"1F2937\"/></a:solidFill></a:rPr><a:t>${xmlEscape(stripInline(r.getOrElse(c) { "" }))}</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val=\"FFFFFF\"/></a:solidFill></a:tcPr></a:tc>"
                } + "</a:tr>"
            }
            """
            <p:graphicFrame>
              <p:nvGraphicFramePr><p:cNvPr id="3" name="Table"/><p:cNvGraphicFramePr/><p:nvPr/></p:nvGraphicFramePr>
              <p:xfrm><a:off x="685800" y="1463040"/><a:ext cx="10700000" cy="4389120"/></p:xfrm>
              <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/table">
                <a:tbl><a:tblPr/><a:tblGrid>$gridCols</a:tblGrid>$headerXml$dataRowsXml</a:tbl>
              </a:graphicData></a:graphic>
            </p:graphicFrame>
            """.trimIndent()
        } else {
            val paragraphs = sec.bullets.take(8).joinToString("") { line ->
                "<a:p><a:pPr marL=\"228600\" indent=\"-228600\"/><a:r><a:rPr lang=\"en-US\" sz=\"1600\"><a:solidFill><a:srgbClr val=\"1F2937\"/></a:solidFill></a:rPr><a:t>• ${xmlEscape(line.take(220))}</a:t></a:r></a:p>"
            }.ifBlank { "<a:p><a:r><a:rPr sz=\"1600\"/><a:t>Summary findings compiled on-device.</a:t></a:r></a:p>" }
            """
            <p:sp>
              <p:nvSpPr><p:cNvPr id="3" name="Body"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>
              <p:spPr><a:xfrm><a:off x="731520" y="1417320"/><a:ext cx="10700000" cy="4754880"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
              <p:txBody><a:bodyPr wrap="square"/>$paragraphs</p:txBody>
            </p:sp>
            """.trimIndent()
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="FAFAF8"/></a:solidFill></p:bgPr></p:bg>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="685800" y="502920"/><a:ext cx="10789920" cy="731520"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr wrap="square"/><a:p><a:r><a:rPr lang="en-US" sz="2600" b="1"><a:solidFill><a:srgbClr val="1E3A5F"/></a:solidFill></a:rPr><a:t>${xmlEscape(sec.heading.take(96))}</a:t></a:r></a:p></p:txBody>
      </p:sp>
      $bodyShape
    </p:spTree>
  </p:cSld>
</p:sld>""".trimIndent()
    }

    // -----------------------------------------------------------------------
    // 4. Multi-page PDF (.pdf) — Android PdfDocument + Pure-JVM PDF 1.4 Fallback
    // -----------------------------------------------------------------------

    fun buildPdfBytes(
        title: String,
        markdown: String,
        author: String = "STARK BioGen",
        subtitle: String = "",
        useAndroidPdf: Boolean = true,
    ): ByteArray {
        if (useAndroidPdf) {
            val androidBytes = runCatching { buildAndroidPdfBytes(title, markdown, author, subtitle) }.getOrNull()
            if (androidBytes != null && androidBytes.isNotEmpty()) return androidBytes
        }
        return buildMinimalPdfBytes(title, markdown, author, subtitle)
    }

    private fun buildAndroidPdfBytes(title: String, markdown: String, author: String, subtitle: String): ByteArray {
        val pageW = 612
        val pageH = 792
        val margin = 48f
        val maxTextW = pageW - margin * 2

        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        var y = 62f

        val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(17, 24, 39); textSize = 18f; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD) }
        val pMeta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(107, 114, 128); textSize = 9.5f }
        val pH1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 58, 95); textSize = 13.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val pH2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(200, 100, 69); textSize = 11.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val pBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(31, 41, 55); textSize = 10.5f }
        val pCode = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(17, 24, 39); textSize = 8.5f; typeface = Typeface.MONOSPACE }
        val pCodeBg = Paint().apply { color = Color.rgb(243, 244, 246) }

        fun nextPage() {
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            canvas = page.canvas
            y = 56f
        }

        fun drawWrapped(text: String, paint: Paint, indent: Float = 0f, lineH: Float = 15f) {
            val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return
            var cur = StringBuilder()
            val avail = (maxTextW - indent).coerceAtLeast(80f)
            for (w in words) {
                val cand = if (cur.isEmpty()) w else "$cur $w"
                if (paint.measureText(cand) > avail && cur.isNotEmpty()) {
                    if (y + lineH > pageH - margin) nextPage()
                    canvas.drawText(cur.toString(), margin + indent, y, paint)
                    y += lineH
                    cur = StringBuilder(w)
                } else {
                    cur = StringBuilder(cand)
                }
            }
            if (cur.isNotEmpty()) {
                if (y + lineH > pageH - margin) nextPage()
                canvas.drawText(cur.toString(), margin + indent, y, paint)
                y += lineH
            }
        }

        drawWrapped(title, pTitle, lineH = 22f)
        drawWrapped(subtitle.ifBlank { "Generated by $author · ${utcTimestamp()}" }, pMeta, lineH = 14f)
        y += 8f

        for (b in parseMarkdownBlocks(markdown)) {
            when (b) {
                is MdDocBlock.Heading -> {
                    y += 6f
                    drawWrapped(stripInline(b.text), if (b.level <= 2) pH1 else pH2, lineH = 17f)
                    y += 2f
                }
                is MdDocBlock.Paragraph -> {
                    drawWrapped(stripInline(b.text), pBody, lineH = 15f)
                    y += 5f
                }
                is MdDocBlock.ListBlock -> {
                    b.items.forEachIndexed { idx, item ->
                        val bullet = if (b.ordered) "${idx + 1}. " else "• "
                        drawWrapped("$bullet${stripInline(item)}", pBody, indent = 12f, lineH = 14.5f)
                    }
                    y += 4f
                }
                is MdDocBlock.Quote -> {
                    drawWrapped("“${stripInline(b.text)}”", pMeta, indent = 16f, lineH = 14f)
                    y += 4f
                }
                is MdDocBlock.Code -> {
                    val codeLines = b.content.lines()
                    val blockH = (codeLines.size * 12f + 12f).coerceAtMost(pageH - margin * 2)
                    if (y + blockH > pageH - margin) nextPage()
                    canvas.drawRect(margin, y - 10f, pageW - margin, y + codeLines.size * 12f, pCodeBg)
                    codeLines.forEach { cl ->
                        if (y + 12f > pageH - margin) nextPage()
                        canvas.drawText(cl.take(92), margin + 8f, y, pCode)
                        y += 12f
                    }
                    y += 8f
                }
                is MdDocBlock.Table -> {
                    val cols = b.headers.size.coerceAtLeast(1)
                    val colW = maxTextW / cols
                    if (y + 20f > pageH - margin) nextPage()
                    b.headers.forEachIndexed { idx, h ->
                        canvas.drawText(stripInline(h).take(18), margin + idx * colW, y, pH2)
                    }
                    y += 15f
                    b.rows.take(40).forEach { row ->
                        if (y + 14f > pageH - margin) nextPage()
                        row.take(cols).forEachIndexed { idx, c ->
                            canvas.drawText(stripInline(c).take(18), margin + idx * colW, y, pBody)
                        }
                        y += 14f
                    }
                    y += 8f
                }
                MdDocBlock.HorizontalRule -> {
                    y += 4f
                    canvas.drawLine(margin, y, pageW - margin, y, pMeta)
                    y += 8f
                }
            }
        }

        pdf.finishPage(page)
        return ByteArrayOutputStream().use { bos ->
            pdf.writeTo(bos)
            pdf.close()
            bos.toByteArray()
        }
    }

    /** Pure-JVM PDF 1.4 builder used as fallback and for JVM unit tests without Robolectric. */
    private fun buildMinimalPdfBytes(title: String, markdown: String, author: String, subtitle: String): ByteArray {
        val lines = mutableListOf<String>()
        lines += title.take(80)
        lines += subtitle.ifBlank { "Generated by $author · ${utcTimestamp()}" }.take(88)
        lines += ""
        parseMarkdownBlocks(markdown).forEach { b ->
            when (b) {
                is MdDocBlock.Heading -> {
                    lines += ""
                    lines += stripInline(b.text).take(86)
                }
                is MdDocBlock.Paragraph -> lines += stripInline(b.text).chunked(88)
                is MdDocBlock.ListBlock -> b.items.forEachIndexed { i, it ->
                    val prefix = if (b.ordered) "${i + 1}. " else "- "
                    lines += (prefix + stripInline(it)).chunked(86)
                }
                is MdDocBlock.Quote -> lines += ("> " + stripInline(b.text)).chunked(86)
                is MdDocBlock.Code -> lines += b.content.lines().map { "  $it".take(88) }
                is MdDocBlock.Table -> {
                    lines += b.headers.joinToString(" | ") { stripInline(it) }.take(88)
                    b.rows.forEach { r -> lines += r.joinToString(" | ") { stripInline(it) }.take(88) }
                }
                MdDocBlock.HorizontalRule -> lines += "---"
            }
        }

        val streamContent = buildString {
            append("BT\n/F1 10 Tf\n50 750 Td\n13 TL\n")
            lines.take(52).forEach { line ->
                val safe = line.map { ch -> if (ch.code in 32..126) ch else ' ' }.joinToString("")
                    .replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                append("($safe) Tj T*\n")
            }
            append("ET")
        }

        val obj1 = "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n"
        val obj2 = "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n"
        val obj3 = "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n"
        val obj4 = "4 0 obj << /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >> stream\n$streamContent\nendstream endobj\n"
        val obj5 = "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n"

        val out = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        for (obj in listOf(obj1, obj2, obj3, obj4, obj5)) {
            offsets += out.length
            out.append(obj)
        }
        val xrefPos = out.length
        out.append("xref\n0 6\n0000000000 65535 f \n")
        offsets.forEach { off -> out.append(String.format(Locale.US, "%010d 00000 n \n", off)) }
        out.append("trailer << /Size 6 /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        return out.toString().toByteArray(Charsets.US_ASCII)
    }

    // -----------------------------------------------------------------------
    // 5. Standalone Styled HTML5 (.html)
    // -----------------------------------------------------------------------

    fun buildHtmlBytes(title: String, markdown: String, author: String = "STARK BioGen"): ByteArray {
        val parts = parseMarkdownBlocks(markdown).joinToString("\n") { b ->
            when (b) {
                is MdDocBlock.Heading -> "<h${b.level}>${htmlEscape(stripInline(b.text))}</h${b.level}>"
                is MdDocBlock.Paragraph -> "<p>${htmlEscape(stripInline(b.text))}</p>"
                is MdDocBlock.ListBlock -> {
                    val tag = if (b.ordered) "ol" else "ul"
                    val lis = b.items.joinToString("") { "<li>${htmlEscape(stripInline(it))}</li>" }
                    "<$tag>$lis</$tag>"
                }
                is MdDocBlock.Quote -> "<blockquote>${htmlEscape(stripInline(b.text))}</blockquote>"
                is MdDocBlock.Code -> "<pre><code>${htmlEscape(b.content)}</code></pre>"
                is MdDocBlock.Table -> {
                    val ths = b.headers.joinToString("") { "<th>${htmlEscape(stripInline(it))}</th>" }
                    val trs = b.rows.joinToString("") { r ->
                        "<tr>" + r.joinToString("") { "<td>${htmlEscape(stripInline(it))}</td>" } + "</tr>"
                    }
                    "<table><thead><tr>$ths</tr></thead><tbody>$trs</tbody></table>"
                }
                MdDocBlock.HorizontalRule -> "<hr/>"
            }
        }
        val doc = """<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>${htmlEscape(title)}</title>
<style>body{font-family:Georgia,serif;max-width:840px;margin:40px auto;padding:0 24px;color:#1f2937;line-height:1.7;background:#faf9f6}
h1,h2,h3{color:#1e3a5f}pre{background:#1b1a19;color:#eceae5;padding:14px;border-radius:8px;overflow:auto}
table{border-collapse:collapse;width:100%;margin:16px 0}th,td{border:1px solid #d1d5db;padding:8px 10px;text-align:left}
th{background:#1e3a5f;color:#fff}blockquote{border-left:3px solid #da7756;margin:12px 0;padding-left:14px;color:#4b5563}</style>
</head><body><h1>${htmlEscape(title)}</h1><p style="color:#6b7280;font-size:13px">Generated by ${htmlEscape(author)} · ${utcTimestamp()}</p>$parts</body></html>"""
        return doc.toByteArray(Charsets.UTF_8)
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private fun writeZipEntries(entries: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            entries.forEach { (path, data) ->
                zos.putNextEntry(ZipEntry(path))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private fun stripInline(text: String): String = text
        .replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "$1 ($2)")
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("\\*(.+?)\\*"), "$1")
        .replace(Regex("`([^`]+)`"), "$1")

    private fun slug(text: String): String =
        text.trim().replace(Regex("[^a-zA-Z0-9_-]+"), "_").trim('_').take(48).ifBlank { "STARK_Document" }

    private fun xmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun htmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun utcTimestamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date())
}
