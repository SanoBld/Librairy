package com.sanobld.suite.ui

import com.sanobld.suite.ui.components.MarkdownParser
import com.sanobld.suite.ui.components.MdBlock
import com.sanobld.suite.ui.components.MdInline
import com.sanobld.suite.ui.components.MdInlineType
import kotlin.test.Test
import kotlin.test.assertEquals

class MarkdownParserTest {
    private fun types(line: String) = MarkdownParser.inline(line).map { it.type }

    @Test
    fun readsTheSignsOfALine() {
        assertEquals(listOf(MdInline(MdInlineType.Underline, "x")), MarkdownParser.inline("__x__"))
        assertEquals(listOf(MdInlineType.Mark), types("==a=="))
        assertEquals(listOf(MdInlineType.Strike), types("~~a~~"))
        assertEquals(listOf(MdInlineType.Bold), types("**==a==**"))
    }

    @Test
    fun readsTheHtmlGitHubAccepts() {
        val blocks = MarkdownParser.parse("<!-- hidden -->\n<mark>a</mark> and <ins>b</ins><br>c")
        assertEquals(MdBlock.Paragraph("==a== and __b__\nc"), blocks.last())
        assertEquals("a and b\nc", MarkdownParser.plain("<mark>a</mark> and <ins>b</ins><br>c"))
    }

    @Test
    fun readsBlocks() {
        val text = "## Title\n\n| App | Android |\n|---|---|\n| **Map** | [ARM64](https://x/a.apk) |\n\n  - [x] done\n---\n```\ncode\n```"
        assertEquals(
            listOf(
                MdBlock.Header(2, "Title"),
                MdBlock.Blank,
                MdBlock.Table(listOf("App", "Android"), listOf(listOf("**Map**", "[ARM64](https://x/a.apk)"))),
                MdBlock.Blank,
                MdBlock.Bullet("done", 1, true),
                MdBlock.Rule,
                MdBlock.Code("code"),
            ),
            MarkdownParser.parse(text),
        )
    }
}
