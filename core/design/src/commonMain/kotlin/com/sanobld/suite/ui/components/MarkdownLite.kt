package com.sanobld.suite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

private const val LINK_TAG = "URL"

/** Small markdown text for release notes and news. See [MarkdownParser] for what it understands. */
@Composable
fun MarkdownLite(
    text: String,
    style: TextStyle,
    linkColor: Color,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(text) { MarkdownParser.parse(text) }
    val scheme = MaterialTheme.colorScheme
    val baseSize: TextUnit = if (style.fontSize.isSpecified) style.fontSize else 14.sp
    Column(modifier.fillMaxWidth()) {
        for (block in blocks) {
            when (block) {
                is MdBlock.Blank -> Spacer(Modifier.height(6.dp))
                // Pictures are not fetched inside the apps: a link opens them
                is MdBlock.Image -> MdText(inlineText(block.url, style, linkColor), style)
                is MdBlock.Rule -> HorizontalDivider(Modifier.padding(vertical = 6.dp))
                is MdBlock.Code -> Text(
                    block.text,
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceContainerHighest).horizontalScroll(rememberScrollState()).padding(10.dp),
                    style = style.copy(fontFamily = FontFamily.Monospace),
                )
                is MdBlock.Header -> {
                    val extra = when (block.level) { 1 -> 4; 2 -> 2; else -> 1 }
                    MdText(
                        inlineText(block.text, style, linkColor),
                        style.copy(fontWeight = FontWeight.ExtraBold, fontSize = (baseSize.value + extra).sp),
                        Modifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                }
                is MdBlock.Quote -> Box(
                    Modifier
                        .padding(bottom = 4.dp)
                        .padding(start = 0.dp),
                ) {
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(3.dp).fillMaxSize().background(linkColor))
                        MdText(inlineText(block.text, style, linkColor), style, Modifier.padding(start = 10.dp))
                    }
                }
                is MdBlock.Numbered -> Row(Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                    Text("${block.number}.  ", style = style)
                    MdText(inlineText(block.text, style, linkColor), style, Modifier.weight(1f))
                }
                is MdBlock.Bullet -> Row(Modifier.padding(start = (4 + 16 * block.depth).dp, bottom = 4.dp)) {
                    Text(when (block.done) { true -> "☑  "; false -> "☐  "; null -> "•  " }, style = style)
                    MdText(inlineText(block.text, style, linkColor), style, Modifier.weight(1f))
                }
                is MdBlock.Paragraph -> MdText(
                    inlineText(block.text, style, linkColor), style, Modifier.padding(bottom = 2.dp),
                )
                is MdBlock.Table -> MarkdownTable(block, style, linkColor, baseSize, scheme.outlineVariant.copy(alpha = 0.5f), scheme.surfaceContainerHighest)
            }
        }
    }
}

/** Builds the styled text of one line: bold, italic, code, links… */
private fun inlineText(line: String, style: TextStyle, linkColor: Color): AnnotatedString =
    buildAnnotatedString { appendInline(line, linkColor) }

private fun AnnotatedString.Builder.appendInline(line: String, linkColor: Color) {
    for (seg in MarkdownParser.inline(line)) {
        // Signs can be inside one another (**==a==**): what is inside is read again
        fun styled(span: SpanStyle) = withStyle(span) { if (seg.text == line) append(seg.text) else appendInline(seg.text, linkColor) }
        when (seg.type) {
            MdInlineType.Plain -> append(seg.text)
            MdInlineType.Url -> {
                pushStringAnnotation(LINK_TAG, seg.url ?: seg.text)
                val span = SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)
                // The text of a bare address is the address: reading it again would never end
                withStyle(span) { if (seg.url == null) append(seg.text) else appendInline(seg.text, linkColor) }
                pop()
            }
            MdInlineType.Bold -> styled(SpanStyle(fontWeight = FontWeight.ExtraBold))
            MdInlineType.Italic -> styled(SpanStyle(fontStyle = FontStyle.Italic))
            MdInlineType.Underline -> styled(SpanStyle(textDecoration = TextDecoration.Underline))
            MdInlineType.Strike -> styled(SpanStyle(textDecoration = TextDecoration.LineThrough))
            MdInlineType.Mark -> styled(SpanStyle(background = linkColor.copy(alpha = 0.28f)))
            MdInlineType.Code -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(seg.text) }
        }
    }
}

/** Text where a tap on a link opens the address. */
@Composable
private fun MdText(text: AnnotatedString, style: TextStyle, modifier: Modifier = Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        style = style,
        modifier = modifier.pointerInput(text) {
            detectTapGestures { pos ->
                val result = layout ?: return@detectTapGestures
                val offset = result.getOffsetForPosition(pos)
                val hit = text.getStringAnnotations(LINK_TAG, offset, offset).firstOrNull()
                if (hit != null) M3Overlay.openUrl(MarkdownParser.cleanUrl(hit.item))
            }
        },
        onTextLayout = { layout = it },
    )
}

@Composable
private fun MarkdownTable(
    table: MdBlock.Table,
    style: TextStyle,
    linkColor: Color,
    baseSize: TextUnit,
    border: Color,
    headerBg: Color,
) {
    val cellStyle = style.copy(fontSize = (baseSize.value - 1f).sp)
    val shape = RoundedCornerShape(16.dp)
    val columns = table.header.size
    Box(Modifier.padding(top = 2.dp, bottom = 8.dp).horizontalScroll(rememberScrollState())) {
        Row(Modifier.clip(shape).border(1.dp, border, shape).height(IntrinsicSize.Min)) {
            for (c in 0 until columns) {
                Column(Modifier.width(IntrinsicSize.Max)) {
                    Box(Modifier.fillMaxWidth().background(headerBg).border(0.5.dp, border).padding(horizontal = 8.dp, vertical = 6.dp)) {
                        MdText(inlineText(table.header[c], cellStyle, linkColor), cellStyle.copy(fontWeight = FontWeight.Bold))
                    }
                    for (r in table.rows) {
                        Box(Modifier.fillMaxWidth().border(0.5.dp, border).padding(horizontal = 8.dp, vertical = 6.dp)) {
                            val cell = if (c < r.size) r[c] else ""
                            MdText(inlineText(cell, cellStyle, linkColor), cellStyle.copy(fontWeight = FontWeight.Normal))
                        }
                    }
                }
            }
        }
    }
}
