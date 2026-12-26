@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.files

import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.sanobld.suite.files.data.Block
import com.sanobld.suite.files.data.Documents
import com.sanobld.suite.files.data.Archives
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.canExtract
import com.sanobld.suite.ui.theme.DesignStyle
import okio.FileSystem
import okio.Path.Companion.toPath
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun zip(file: File, vararg parts: Pair<String, String>): String {
    ZipOutputStream(file.outputStream()).use { z ->
        for ((name, text) in parts) {
            z.putNextEntry(ZipEntry(name))
            z.write(text.encodeToByteArray())
            z.closeEntry()
        }
    }
    return file.path
}

private fun docx(file: File) = zip(
    file,
    "word/document.xml" to """<?xml version="1.0"?><w:document><w:body>
        <w:p><w:pPr><w:pStyle w:val="Titre1"/></w:pPr><w:r><w:t>Compte rendu</w:t></w:r></w:p>
        <w:p><w:r><w:t xml:space="preserve">Du texte </w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>en gras &amp; plus</w:t></w:r></w:p>
        <w:p><w:pPr><w:numPr/></w:pPr><w:r><w:t>Un point</w:t></w:r></w:p>
        <w:tbl><w:tr><w:tc><w:p><w:r><w:t>Nom</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>Prix</w:t></w:r></w:p></w:tc></w:tr>
        <w:tr><w:tc><w:p><w:r><w:t>Pain</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>1,20</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
        </w:body></w:document>""",
)

private fun pdf(file: File, pages: Int) {
    PDDocument().use { document ->
        repeat(pages) { i ->
            val page = PDPage().also(document::addPage)
            PDPageContentStream(document, page).use {
                it.beginText()
                it.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 48f)
                it.newLineAtOffset(72f, 680f)
                it.showText("Page ${i + 1}")
                it.endText()
            }
        }
        document.save(file)
    }
}

class DocumentsTest {
    private val folder = java.nio.file.Files.createTempDirectory("docs").toFile()
    private fun read(path: String) = Documents.read(FileSystem.SYSTEM, path)

    @Test
    fun word() {
        val blocks = read(docx(File(folder, "a.docx"))).single().blocks
        assertEquals(Block.Heading(1, "Compte rendu"), blocks[0])
        val text = blocks[1] as Block.Paragraph
        assertEquals("Du texte en gras & plus", text.runs.joinToString("") { it.text })
        assertTrue(text.runs.last().bold)
        assertTrue((blocks[2] as Block.Paragraph).bullet)
        assertEquals(listOf(listOf("Nom", "Prix"), listOf("Pain", "1,20")), (blocks[3] as Block.Table).rows)
    }

    @Test
    fun excelWithSharedTextsDatesAndGaps() {
        val path = zip(
            File(folder, "a.xlsx"),
            "xl/workbook.xml" to """<workbook><sheets><sheet name="Mars" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""",
            "xl/sharedStrings.xml" to """<sst><si><t>Loyer</t></si></sst>""",
            "xl/styles.xml" to """<styleSheet><cellXfs><xf numFmtId="0"/><xf numFmtId="14"/></cellXfs></styleSheet>""",
            "xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1"><v>650</v></c><c r="D1" s="1"><v>45292</v></c></row></sheetData></worksheet>""",
        )
        val sheet = read(path).single()
        assertEquals("Mars", sheet.title)
        assertEquals(listOf(listOf("Loyer", "", "650", "2024-01-01")), (sheet.blocks.single() as Block.Table).rows)
    }

    @Test
    fun slidesComeInTheirOrder() {
        fun slide(title: String) = """<p:sld><p:sp><p:nvPr><p:ph type="title"/></p:nvPr><a:p><a:r><a:t>$title</a:t></a:r></a:p></p:sp></p:sld>"""
        val slides = read(zip(File(folder, "a.pptx"), "ppt/slides/slide10.xml" to slide("Fin"), "ppt/slides/slide2.xml" to slide("Début")))
        assertEquals(listOf("Début", "Fin"), slides.map { (it.blocks.single() as Block.Heading).text })
    }

    @Test
    fun openDocumentText() {
        val path = zip(File(folder, "a.odt"), "content.xml" to """<office:document-content><text:h text:outline-level="2">Titre</text:h><text:p>Une<text:s/>ligne</text:p></office:document-content>""")
        val blocks = read(path).single().blocks
        assertEquals(Block.Heading(2, "Titre"), blocks[0])
        assertEquals("Une ligne", (blocks[1] as Block.Paragraph).runs.single().text)
    }

    @Test
    fun csvAndMarkdown() {
        assertEquals(listOf(listOf("a", "b;c", "d\"e"), listOf("1", "2", "3")), Documents.csv("a;\"b;c\";\"d\"\"e\"\r\n1;2;3\n"))
        val md = Documents.markdown("# T\n\nun **mot**\n\n- point\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n```\ncode\n```")
        assertEquals(Block.Heading(1, "T"), md[0])
        assertTrue((md[1] as Block.Paragraph).runs[1].bold)
        assertTrue((md[2] as Block.Paragraph).bullet)
        assertEquals(2, (md[3] as Block.Table).rows.size)
        assertTrue((md[4] as Block.Paragraph).code)
    }

    @Test
    fun booksFollowTheirOwnOrder() {
        val path = zip(
            File(folder, "a.epub"),
            "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="O/book.opf"/></rootfiles></container>""",
            "O/book.opf" to """<package><manifest><item id="a" href="a.xhtml"/><item id="b" href="b.xhtml"/></manifest><spine><itemref idref="b"/><itemref idref="a"/></spine></package>""",
            "O/a.xhtml" to "<html><body><p>Fin</p></body></html>",
            "O/b.xhtml" to "<html><head><style>p { }</style></head><body><h1>D&eacute;but</h1><p>Un <b>mot</b></p></body></html>",
        )
        val book = read(path)
        assertEquals(Block.Heading(1, "Début"), book[0].blocks[0])
        assertEquals("Fin", (book[1].blocks.single() as Block.Paragraph).runs.single().text)
    }

    @Test
    fun webPagesRunNothing() {
        val blocks = Documents.markup("<html><script>if (a < b) alert(1)</script><ul><li>Un</li></ul></html>")
        assertEquals("Un", (blocks.single() as Block.Paragraph).runs.joinToString("") { it.text })
    }

    @Test
    fun richText() {
        val blocks = Documents.rtf("{\\rtf1\\ansi{\\fonttbl{\\f0 Arial;}}\\f0 Caf\\'e9\\par Deux\\par}")
        assertEquals(listOf("Café", "Deux"), blocks.map { (it as Block.Paragraph).runs.single().text })
    }

    @Test
    fun sevenZipAndXzAreUnpacked() {
        val seven = File(folder, "a.7z")
        org.apache.commons.compress.archivers.sevenz.SevenZOutputFile(seven).use { out ->
            for (name in listOf("dossier/a.txt", "../dehors.txt")) {
                val entry = org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry().apply { this.name = name }
                out.putArchiveEntry(entry)
                out.write("bonjour".encodeToByteArray())
                out.closeArchiveEntry()
            }
        }
        assertTrue(canExtract(seven.name))
        val target = File(folder, "out")
        assertEquals(1, Archives.extract(FileSystem.SYSTEM, seven.path, target.path, { false }) {})
        assertEquals("bonjour", File(target, "dossier/a.txt").readText())
        assertTrue(!File(folder, "dehors.txt").exists())
        val xz = File(folder, "note.txt.xz")
        org.apache.commons.compress.compressors.xz.XZCompressorOutputStream(xz.outputStream()).use { it.write("x".encodeToByteArray()) }
        Archives.extract(FileSystem.SYSTEM, xz.path, File(folder, "xz").path, { false }) {}
        assertEquals("x", File(folder, "xz/note.txt").readText())
    }

    @Test
    fun svgIsDrawn() {
        val svg = File(folder, "a.svg").apply { writeText("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="red"/></svg>""") }
        assertNotNull(loadPicture(svg.path, Kind.Image, 64))
    }

    @Test
    fun pdfPagesAreDrawn() {
        val file = File(folder, "a.pdf").also { pdf(it, 3) }
        val open = assertNotNull(openPdf(file.path))
        assertEquals(3, open.count)
        assertEquals(400, assertNotNull(open.render(0, 400)).width)
        open.close()
        assertNull(open.render(0, 400))
        assertNull(openPdf(File(folder, "bad.pdf").apply { writeText("not a pdf") }.path))
    }
}

class ViewersTest {
    private fun screens(style: DesignStyle, dark: Boolean) = filesTest(style, dark) { root, explorer ->
        val name = style.key + if (dark) "_dark" else ""
        val paper = File(root, "Documents/Guide.pdf").also { pdf(it, 4) }
        val word = docx(File(root, "Documents/Compte rendu.docx"))
        explorer.open(File(root, "Documents").path, root.path)
        settle()
        tap("Guide.pdf")
        settle()
        assertTrue(onAllNodesWithText("\u20681 / 4\u2069").fetchSemanticsNodes().isNotEmpty())
        shot("${name}_pdf")
        back()
        tap(File(word).name)
        await("Compte rendu")
        assertTrue(onAllNodesWithText("Pain").fetchSemanticsNodes().isNotEmpty())
        shot("${name}_document")
        back()
        explorer.open(File(root, "Pictures").path, root.path)
        settle()
        tap("IMG_1.png")
        settle()
        assertTrue(onAllNodesWithContentDescription("Pivoter").fetchSemanticsNodes().isNotEmpty())
        shot("${name}_picture")
    }

    private fun androidx.compose.ui.test.DesktopComposeUiTest.back() {
        onAllNodesWithContentDescription("Retour")[onAllNodesWithContentDescription("Retour").fetchSemanticsNodes().lastIndex].performClick()
        settle()
        settle()
    }

    @Test
    fun material() = screens(DesignStyle.Material, dark = false)

    @Test
    fun nothing() = screens(DesignStyle.entries.first { it != DesignStyle.Material }, dark = true)
}

class GesturesTest {
    @Test
    fun aPictureSwipesUpForItsInfoAndDownToClose() = filesTest { root, explorer ->
        explorer.open(File(root, "Pictures").path, root.path)
        settle()
        tap("IMG_1.png")
        fun open() = onAllNodesWithContentDescription("Pivoter").fetchSemanticsNodes().isNotEmpty()
        assertTrue(open())
        onNodeWithContentDescription("IMG_1.png").performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.3f) }
        settle()
        await("Dimensions")
        assertTrue(onAllNodesWithText("320 × 240").fetchSemanticsNodes().isNotEmpty())
        shot("gesture_info")
    }

    @Test
    fun aPictureIsPulledDownToClose() = filesTest { root, explorer ->
        explorer.open(File(root, "Pictures").path, root.path)
        settle()
        tap("IMG_1.png")
        onNodeWithContentDescription("IMG_1.png").performTouchInput { swipeDown(startY = bottom * 0.3f, endY = bottom * 0.8f) }
        settle()
        settle()
        assertTrue(onAllNodesWithContentDescription("Pivoter").fetchSemanticsNodes().isEmpty())
    }
}
