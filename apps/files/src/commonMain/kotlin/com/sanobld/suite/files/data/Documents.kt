package com.sanobld.suite.files.data

import okio.FileSystem
import okio.Path.Companion.toPath

/** A piece of text with one look. */
data class Run(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)

/** What a document is made of, once its layout is left aside. */
sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block
    data class Paragraph(val runs: List<Run>, val bullet: Boolean = false, val code: Boolean = false) : Block
    data class Table(val rows: List<List<String>>) : Block
}

/** A sheet of a workbook, a slide of a presentation, or the whole text ([title] empty). */
data class Section(val title: String, val blocks: List<Block>)

/**
 * Reads Word, Excel, PowerPoint, OpenDocument, CSV and Markdown files to show their content.
 * The page layout, pictures and formulas of the office are not reproduced.
 */
object Documents {
    private const val MAX_PART = 30_000_000
    private const val MAX_BLOCKS = 5000
    private const val MAX_ROWS = 2000
    private const val MAX_COLUMNS = 60

    private val extensions = setOf("docx", "xlsx", "pptx", "odt", "ods", "odp", "csv", "tsv", "md", "markdown", "epub", "rtf", "html", "htm", "fb2")

    fun reads(name: String): Boolean = extensionOf(name) in extensions

    /** Throws when the file is damaged, locked with a password or too big. */
    fun read(fs: FileSystem, path: String): List<Section> {
        val extension = extensionOf(path.substringAfterLast('/').substringAfterLast('\\'))
        fun text(): String {
            require((fs.metadata(path.toPath()).size ?: 0) <= 5_000_000) { "too big" }
            return fs.read(path.toPath()) { readUtf8() }.removePrefix("\uFEFF")
        }
        fun part(name: String): String? = Archives.read(fs, path, name, MAX_PART)?.decodeToString()
        fun required(name: String): String = requireNotNull(part(name)) { "missing $name" }
        return when (extension) {
            "csv", "tsv" -> listOf(Section("", listOf(Block.Table(csv(text(), extension == "tsv")))))
            "md", "markdown" -> listOf(Section("", markdown(text())))
            "rtf" -> listOf(Section("", rtf(text())))
            "html", "htm", "fb2" -> listOf(Section("", markup(text())))
            "epub" -> epub(::part, ::required)
            "docx" -> listOf(Section("", word(required("word/document.xml"))))
            "pptx" -> {
                val slides = Archives.names(fs, path, 5000)
                    .mapNotNull { n -> Regex("ppt/slides/slide(\\d+)\\.xml").matchEntire(n)?.let { it.groupValues[1].toInt() to n } }
                    .sortedBy { it.first }
                require(slides.isNotEmpty()) { "no slide" }
                slides.mapIndexed { i, (_, name) -> Section("${i + 1}", slide(required(name))) }
            }
            "xlsx" -> workbook(::part, ::required)
            "odt", "ods", "odp" -> openDocument(required("content.xml"), extension)
            else -> error("unknown")
        }
    }

    // ── Word ──

    private fun word(source: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val runs = mutableListOf<Run>()
        var style = ""
        var bullet = false
        var bold = false
        var italic = false
        var inText = false
        var inProperties = false
        var depth = 0
        var rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        for (t in xml(source)) {
            if (blocks.size >= MAX_BLOCKS) break
            when (t) {
                is Xml.Open -> when (t.name) {
                    "w:tbl" -> if (depth++ == 0) rows = mutableListOf()
                    "w:tr" -> if (depth == 1) row = mutableListOf()
                    "w:tc" -> if (depth == 1) cell.clear()
                    "w:pStyle" -> style = t.attributes["w:val"].orEmpty()
                    "w:numPr" -> bullet = true
                    "w:r" -> { bold = false; italic = false }
                    "w:rPr" -> inProperties = true
                    "w:b" -> if (inProperties) bold = t.attributes["w:val"] !in setOf("0", "false")
                    "w:i" -> if (inProperties) italic = t.attributes["w:val"] !in setOf("0", "false")
                    "w:t" -> inText = true
                    "w:tab" -> if (!inProperties) runs += Run("\t")
                    "w:br" -> runs += Run("\n")
                }
                is Xml.Chars -> if (inText) runs += Run(t.text, bold, italic)
                is Xml.Close -> when (t.name) {
                    "w:t" -> inText = false
                    "w:rPr" -> inProperties = false
                    "w:p" -> {
                        val all = runs.joinToString("") { it.text }
                        if (depth > 0) {
                            if (all.isNotBlank()) cell.append(if (cell.isEmpty()) "" else "\n").append(all)
                        } else if (all.isNotBlank()) {
                            val level = Regex("(?i)(?:heading|titre|ttulo|berschrift)\\s*(\\d)").find(style)?.groupValues?.get(1)?.toInt()
                                ?: if (style.equals("Title", true) || style.equals("Titre", true)) 1 else 0
                            blocks += if (level > 0) Block.Heading(level, all) else Block.Paragraph(runs.toList(), bullet)
                        }
                        runs.clear()
                        style = ""
                        bullet = false
                    }
                    "w:tc" -> if (depth == 1 && row.size < MAX_COLUMNS) row += cell.toString()
                    "w:tr" -> if (depth == 1 && rows.size < MAX_ROWS) rows += row.toList()
                    "w:tbl" -> if (--depth == 0 && rows.isNotEmpty()) blocks += Block.Table(rows.toList())
                }
            }
        }
        return blocks
    }

    // ── PowerPoint ──

    private fun slide(source: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val line = StringBuilder()
        var inText = false
        var title = false
        for (t in xml(source)) {
            when (t) {
                is Xml.Open -> when (t.name) {
                    "p:sp" -> title = false
                    "p:ph" -> title = t.attributes["type"] in setOf("title", "ctrTitle")
                    "a:t" -> inText = true
                    "a:br" -> line.append('\n')
                }
                is Xml.Chars -> if (inText) line.append(t.text)
                is Xml.Close -> when (t.name) {
                    "a:t" -> inText = false
                    "a:p" -> {
                        if (line.isNotBlank() && blocks.size < MAX_BLOCKS) {
                            blocks += if (title) Block.Heading(2, line.toString()) else Block.Paragraph(listOf(Run(line.toString())))
                        }
                        line.clear()
                    }
                }
            }
        }
        return blocks
    }

    // ── Excel ──

    private fun workbook(part: (String) -> String?, required: (String) -> String): List<Section> {
        val shared = mutableListOf<String>()
        part("xl/sharedStrings.xml")?.let { source ->
            val s = StringBuilder()
            var inText = false
            var phonetic = false
            for (t in xml(source)) when (t) {
                is Xml.Open -> when (t.name) {
                    "si" -> s.clear()
                    "rPh" -> phonetic = true
                    "t" -> inText = !phonetic
                }
                is Xml.Chars -> if (inText) s.append(t.text)
                is Xml.Close -> when (t.name) {
                    "t" -> inText = false
                    "rPh" -> phonetic = false
                    "si" -> shared += s.toString()
                }
            }
        }
        // A date is a number with a date format: the styles say which cells are
        val custom = mutableSetOf<Int>()
        val dates = mutableListOf<Boolean>()
        part("xl/styles.xml")?.let { source ->
            var inCells = false
            for (t in xml(source)) when (t) {
                is Xml.Open -> when (t.name) {
                    "numFmt" -> {
                        val code = t.attributes["formatCode"].orEmpty().replace(Regex("\"[^\"]*\"|\\[[^]]*]|\\\\."), "")
                        if (code.any { it in "ydYD" }) t.attributes["numFmtId"]?.toIntOrNull()?.let { custom += it }
                    }
                    "cellXfs" -> inCells = true
                    "xf" -> if (inCells) {
                        val id = t.attributes["numFmtId"]?.toIntOrNull() ?: 0
                        dates += id in 14..17 || id == 22 || id in custom
                    }
                }
                is Xml.Close -> if (t.name == "cellXfs") inCells = false
                else -> {}
            }
        }
        val targets = mutableMapOf<String, String>()
        part("xl/_rels/workbook.xml.rels")?.let { source ->
            for (t in xml(source)) if (t is Xml.Open && t.name == "Relationship") {
                val target = t.attributes["Target"].orEmpty()
                targets[t.attributes["Id"].orEmpty()] = if (target.startsWith("/")) target.drop(1) else "xl/$target"
            }
        }
        val sheets = xml(required("xl/workbook.xml")).filterIsInstance<Xml.Open>().filter { it.name == "sheet" }.toList()
        require(sheets.isNotEmpty()) { "no sheet" }
        return sheets.take(50).mapIndexed { index, sheet ->
            val name = targets[sheet.attributes["r:id"]] ?: "xl/worksheets/sheet${index + 1}.xml"
            val rows = mutableListOf<List<String>>()
            var row = mutableListOf<String>()
            var type = ""
            var date = false
            var column = 0
            var inValue = false
            val value = StringBuilder()
            for (t in xml(part(name).orEmpty())) {
                if (rows.size >= MAX_ROWS) break
                when (t) {
                    is Xml.Open -> when (t.name) {
                        "row" -> row = mutableListOf()
                        "c" -> {
                            type = t.attributes["t"].orEmpty()
                            date = dates.getOrElse(t.attributes["s"]?.toIntOrNull() ?: 0) { false }
                            val letters = t.attributes["r"].orEmpty().takeWhile { it.isLetter() }
                            column = if (letters.isEmpty()) row.size else letters.fold(0) { n, c -> n * 26 + (c.uppercaseChar() - 'A' + 1) } - 1
                            value.clear()
                        }
                        "v", "t" -> inValue = true
                    }
                    is Xml.Chars -> if (inValue) value.append(t.text)
                    is Xml.Close -> when (t.name) {
                        "v", "t" -> inValue = false
                        "c" -> if (column in 0 until MAX_COLUMNS && value.isNotEmpty()) {
                            while (row.size < column) row += ""
                            val raw = value.toString()
                            row += when {
                                type == "s" -> shared.getOrElse(raw.toIntOrNull() ?: -1) { "" }
                                type == "b" -> if (raw == "1") "TRUE" else "FALSE"
                                date && (type == "" || type == "n") -> excelDate(raw)
                                type == "" || type == "n" -> number(raw)
                                else -> raw
                            }
                        }
                        "row" -> rows += row.toList()
                    }
                }
            }
            Section(sheet.attributes["name"].orEmpty(), listOf(Block.Table(rows)))
        }
    }

    /** 0.30000000000000004 is shown as the office shows it: 0.3. */
    private fun number(raw: String): String {
        val v = raw.toDoubleOrNull() ?: return raw
        if (kotlin.math.abs(v) >= 1e12 || raw.length < 12) return raw
        val rounded = kotlin.math.round(v * 1e9) / 1e9
        return if (rounded == kotlin.math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
    }

    /** Days since the end of 1899, the count of Excel. */
    private fun excelDate(raw: String): String {
        val v = raw.toDoubleOrNull() ?: return raw
        if (v < 1 || v > 2_958_465) return raw
        val day = kotlinx.datetime.LocalDate.fromEpochDays(v.toInt() - 25_569)
        return day.toString()
    }

    // ── OpenDocument ──

    private fun openDocument(source: String, extension: String): List<Section> {
        val sections = mutableListOf<Section>()
        var blocks = mutableListOf<Block>()
        var title = ""
        val line = StringBuilder()
        var level = 0
        var list = 0
        var paragraphs = 0
        var tables = 0
        var rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        var repeat = 1
        val cell = StringBuilder()
        var count = 0
        fun flush() {
            if (blocks.isNotEmpty()) sections += Section(title, blocks.toList())
            blocks = mutableListOf()
        }
        for (t in xml(source)) {
            if (count >= MAX_BLOCKS) break
            when (t) {
                is Xml.Open -> when (t.name) {
                    "draw:page" -> { flush(); title = "${sections.size + 1}" }
                    "table:table" -> if (tables++ == 0) {
                        rows = mutableListOf()
                        if (extension == "ods") { flush(); title = t.attributes["table:name"].orEmpty() }
                    }
                    "table:table-row" -> row = mutableListOf()
                    "table:table-cell" -> {
                        cell.clear()
                        repeat = t.attributes["table:number-columns-repeated"]?.toIntOrNull() ?: 1
                    }
                    "text:list-item" -> list++
                    "text:h" -> { paragraphs++; level = t.attributes["text:outline-level"]?.toIntOrNull() ?: 1 }
                    "text:p" -> paragraphs++
                    "text:s" -> repeat(t.attributes["text:c"]?.toIntOrNull()?.coerceIn(1, 100) ?: 1) { line.append(' ') }
                    "text:tab" -> line.append('\t')
                    "text:line-break" -> line.append('\n')
                }
                is Xml.Chars -> if (paragraphs > 0) line.append(t.text)
                is Xml.Close -> when (t.name) {
                    "text:h", "text:p" -> if (--paragraphs <= 0) {
                        paragraphs = 0
                        if (tables > 0) {
                            if (line.isNotBlank()) cell.append(if (cell.isEmpty()) "" else "\n").append(line)
                        } else if (line.isNotBlank()) {
                            blocks += if (t.name == "text:h") Block.Heading(level, line.toString()) else Block.Paragraph(listOf(Run(line.toString())), list > 0)
                            count++
                        }
                        line.clear()
                    }
                    "text:list-item" -> list--
                    // An empty cell repeated to the edge of the sheet is not content
                    "table:table-cell" -> if (tables == 1) repeat(if (cell.isEmpty()) repeat.coerceAtMost(MAX_COLUMNS) else repeat.coerceAtMost(20)) { if (row.size < MAX_COLUMNS) row += cell.toString() }
                    "table:table-row" -> if (tables == 1 && rows.size < MAX_ROWS) rows += row.dropLastWhile { it.isEmpty() }
                    "table:table" -> if (--tables == 0) {
                        val kept = rows.dropLastWhile { it.isEmpty() }
                        if (kept.isNotEmpty()) blocks += Block.Table(kept)
                    }
                }
            }
        }
        flush()
        return sections.ifEmpty { listOf(Section("", emptyList())) }
    }

    // ── Books, web pages, rich text ──

    /** The chapters in the order the book gives them. */
    private fun epub(part: (String) -> String?, required: (String) -> String): List<Section> {
        val container = xml(required("META-INF/container.xml")).filterIsInstance<Xml.Open>().first { it.name == "rootfile" }
        val opf = container.attributes.getValue("full-path")
        val base = opf.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val files = mutableMapOf<String, String>()
        val order = mutableListOf<String>()
        for (t in xml(required(opf))) if (t is Xml.Open) when (t.name.substringAfter(':')) {
            "item" -> files[t.attributes["id"].orEmpty()] = t.attributes["href"].orEmpty()
            "itemref" -> order += t.attributes["idref"].orEmpty()
        }
        var left = MAX_BLOCKS
        val sections = mutableListOf<Section>()
        for (id in order) {
            val href = files[id] ?: continue
            val source = part(base + href.substringBefore('#').replace("%20", " ")) ?: continue
            val blocks = markup(source).take(left)
            if (blocks.isEmpty()) continue
            left -= blocks.size
            sections += Section("${sections.size + 1}", blocks)
            if (left <= 0 || sections.size >= 200) break
        }
        require(sections.isNotEmpty()) { "empty book" }
        return sections
    }

    private val entities = Regex("&(nbsp|eacute|egrave|agrave|ccedil|ecirc|rsquo|hellip|mdash|ndash|laquo|raquo|copy);")
    private val entity = mapOf("nbsp" to "\u00A0", "eacute" to "é", "egrave" to "è", "agrave" to "à", "ccedil" to "ç", "ecirc" to "ê", "rsquo" to "’", "hellip" to "…", "mdash" to "—", "ndash" to "–", "laquo" to "«", "raquo" to "»", "copy" to "©")

    /** The text of a web page or book chapter: headings, paragraphs and lists. Nothing is run or fetched. */
    internal fun markup(source: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val runs = mutableListOf<Run>()
        var bold = 0
        var italic = 0
        var hidden = 0
        var level = 0
        var bullet = false
        var pre = 0
        fun flush() {
            val all = runs.joinToString("") { it.text }.trim()
            if (all.isNotEmpty() && blocks.size < MAX_BLOCKS) {
                blocks += if (level > 0) Block.Heading(level, all) else Block.Paragraph(runs.toList(), bullet, pre > 0)
            }
            runs.clear()
        }
        // Scripts hold "<" signs that are not tags: they are cut out before reading
        val clean = source.replace(Regex("(?is)<(script|style)\\b.*?</\\1\\s*>"), "")
        for (t in xml(clean)) {
            if (blocks.size >= MAX_BLOCKS) break
            when (t) {
                is Xml.Open -> when (val name = t.name.lowercase()) {
                    "head", "binary" -> hidden++
                    "p", "div", "tr", "section", "blockquote" -> flush()
                    "br" -> runs += Run("\n")
                    "li" -> { flush(); bullet = true }
                    "b", "strong" -> bold++
                    "i", "em", "emphasis" -> italic++
                    "pre" -> { flush(); pre++ }
                    "td", "th" -> if (runs.isNotEmpty()) runs += Run("  ")
                    "h1", "h2", "h3", "h4", "h5", "h6" -> { flush(); level = name[1].digitToInt() }
                    "title" -> if (hidden == 0) { flush(); level = 2 }
                }
                is Xml.Chars -> if (hidden == 0) {
                    var text = entities.replace(t.text) { entity.getValue(it.groupValues[1]) }
                    if (pre == 0) text = text.replace(Regex("[ \\t\\r\\n]+"), " ")
                    if (text.isNotBlank() || runs.isNotEmpty()) runs += Run(text, bold > 0, italic > 0, pre > 0)
                }
                is Xml.Close -> when (t.name.lowercase()) {
                    "head", "binary" -> hidden--
                    "p", "div", "tr", "section", "blockquote", "title" -> { flush(); level = 0 }
                    "li" -> { flush(); bullet = false }
                    "b", "strong" -> bold--
                    "i", "em", "emphasis" -> italic--
                    "pre" -> { flush(); pre-- }
                    "h1", "h2", "h3", "h4", "h5", "h6" -> { flush(); level = 0 }
                }
            }
        }
        flush()
        return blocks
    }

    /** Rich text: the words and the paragraphs; fonts, pictures and colours are left out. */
    internal fun rtf(source: String): List<Block> {
        require(source.startsWith("{\\rtf")) { "not rtf" }
        val blocks = mutableListOf<Block>()
        val line = StringBuilder()
        val token = Regex("""\\'([0-9a-fA-F]{2})|\\([a-zA-Z]+)(-?\d+)? ?|\\(.)|([{}])|([^\\{}\r\n]+)""")
        // Groups that hold tables of fonts, pictures and the like, not text
        val skipped = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer", "themedata", "datastore", "listtable", "listoverridetable", "generator")
        val groups = mutableListOf<Boolean>()
        var skip = false
        fun flush() {
            if (line.isNotBlank() && blocks.size < MAX_BLOCKS) blocks += Block.Paragraph(listOf(Run(line.toString())))
            line.clear()
        }
        var fallback = 0
        for (m in token.findAll(source)) {
            val (hex, word, number, symbol, brace, plain) = m.destructured
            when {
                brace == "{" -> groups += skip
                brace == "}" -> skip = groups.removeLastOrNull() ?: false
                symbol == "*" -> skip = true
                word in skipped -> skip = true
                skip -> {}
                word == "par" || word == "row" -> flush()
                word == "line" -> line.append('\n')
                word == "tab" || word == "cell" -> line.append('\t')
                word == "u" -> {
                    number.toIntOrNull()?.let { line.append((if (it < 0) it + 65536 else it).toChar()) }
                    fallback = 1
                }
                hex.isNotEmpty() -> if (fallback > 0) fallback-- else line.append(hex.toInt(16).toChar())
                symbol in listOf("\\", "{", "}") -> line.append(symbol)
                plain.isNotEmpty() -> {
                    line.append(plain.drop(fallback))
                    fallback = 0
                }
            }
        }
        flush()
        return blocks
    }

    // ── CSV and Markdown ──

    internal fun csv(source: String, tabs: Boolean = false): List<List<String>> {
        val first = source.substringBefore('\n')
        val separator = if (tabs) '\t' else listOf(',', ';', '\t').maxBy { c -> first.count { it == c } }
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() {
            if (row.size < MAX_COLUMNS) row += cell.toString()
            cell.clear()
        }
        while (i < source.length && rows.size < MAX_ROWS) {
            val c = source[i]
            when {
                quoted && c == '"' && source.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                !quoted && c == separator -> endCell()
                !quoted && c == '\n' -> { endCell(); rows += row.toList(); row = mutableListOf() }
                c != '\r' -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { endCell(); rows += row.toList() }
        return rows
    }

    private val inline = Regex("""\*\*(.+?)\*\*|__(.+?)__|`([^`]+)`|\*([^*\s][^*]*)\*|!?\[([^]]*)]\(([^)]*)\)""")

    private fun runs(line: String): List<Run> {
        val runs = mutableListOf<Run>()
        var at = 0
        for (m in inline.findAll(line)) {
            if (m.range.first > at) runs += Run(line.substring(at, m.range.first))
            val g = m.groups
            runs += when {
                g[1] != null -> Run(g[1]!!.value, bold = true)
                g[2] != null -> Run(g[2]!!.value, bold = true)
                g[3] != null -> Run(g[3]!!.value, code = true)
                g[4] != null -> Run(g[4]!!.value, italic = true)
                // A link keeps its words: a document never opens the network by itself
                else -> Run(g[5]!!.value.ifEmpty { g[6]!!.value })
            }
            at = m.range.last + 1
        }
        if (at < line.length) runs += Run(line.substring(at))
        return runs
    }

    internal fun markdown(source: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val paragraph = StringBuilder()
        val table = mutableListOf<List<String>>()
        var code: StringBuilder? = null
        fun flush() {
            if (paragraph.isNotEmpty()) blocks += Block.Paragraph(runs(paragraph.toString()))
            paragraph.clear()
            if (table.isNotEmpty()) blocks += Block.Table(table.toList())
            table.clear()
        }
        for (line in source.lineSequence()) {
            if (blocks.size >= MAX_BLOCKS) break
            val trimmed = line.trim()
            val block = code
            when {
                block != null -> if (trimmed.startsWith("```")) {
                    blocks += Block.Paragraph(listOf(Run(block.toString().trimEnd('\n'), code = true)), code = true)
                    code = null
                } else block.appendLine(line)
                trimmed.startsWith("```") -> { flush(); code = StringBuilder() }
                trimmed.isEmpty() -> flush()
                trimmed.startsWith("#") -> {
                    flush()
                    blocks += Block.Heading(trimmed.takeWhile { it == '#' }.length.coerceAtMost(6), trimmed.trimStart('#').trim())
                }
                trimmed.startsWith("|") -> {
                    if (paragraph.isNotEmpty()) flush()
                    // The line of dashes under the headings is not a row
                    if (!trimmed.all { it in "|-: " }) table += trimmed.trim('|').split('|').map { it.trim() }
                }
                Regex("^([-*+]|\\d+\\.)\\s+.*").matches(trimmed) -> {
                    flush()
                    blocks += Block.Paragraph(runs(trimmed.substringAfter(' ').trim()), bullet = true)
                }
                else -> {
                    if (table.isNotEmpty()) flush()
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(trimmed.removePrefix("> "))
                }
            }
        }
        code?.let { blocks += Block.Paragraph(listOf(Run(it.toString(), code = true)), code = true) }
        flush()
        return blocks
    }
}
