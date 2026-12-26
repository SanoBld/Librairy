package com.sanobld.suite.files.ui

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.tx
import com.sanobld.suite.files.Files
import com.sanobld.suite.files.canShare
import com.sanobld.suite.files.data.Block
import com.sanobld.suite.files.data.Documents
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Section
import com.sanobld.suite.files.data.extensionOf
import com.sanobld.suite.files.openWith
import com.sanobld.suite.files.shareFiles
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.theme.LocalPageActive
import kotlinx.coroutines.withContext

fun openDocument(nav: NavController, e: Entry, from: From = From()) {
    nav.push("files_doc_${e.path}") { DocumentPage(it, e, from) }
}

private class Loaded(val sections: List<Section>?)

/**
 * The content of an office or Markdown file, laid out for the screen rather than for paper. The bar leaves while
 * reading down and comes back on the way up.
 */
@Composable
private fun DocumentPage(nav: NavController, e: Entry, from: From) {
    val explorer = Files.explorer
    val loaded by produceState<Loaded?>(null, e.path, explorer.revision) {
        value = withContext(IoDispatcher) { Loaded(runCatching { Documents.read(explorer.engine.fs, e.path) }.getOrNull()) }
    }
    var chosen by remember { mutableStateOf(0) }
    var scale by remember { mutableStateOf(1f) }
    var bar by remember { mutableStateOf(true) }
    val editable = !from.copy && extensionOf(e.name) in setOf("md", "markdown", "csv", "tsv") && e.size <= 2_000_000
    fun close() {
        if (from.external) com.sanobld.suite.files.leave()
        nav.pop()
    }
    PlatformBackHandler(from.external && LocalPageActive.current) { close() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).statusBarsPadding()) {
            AnimatedVisibility(bar, enter = expandVertically(), exit = shrinkVertically()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val noApp = tx("files_no_app")
                    val words = listOf(tx("files_bigger"), tx("files_smaller"), tx("files_open_with"))
                    GluedBar(listOfNotNull(
                        Glued(Icons.AutoMirrored.Rounded.ArrowBack, tx("nav_back"), run = ::close),
                        if (canShare) Glued(Icons.Rounded.Share, tx("files_share")) { shareFiles(listOf(e.path)) } else null,
                        if (editable) Glued(Icons.Rounded.Edit, tx("files_edit")) { openText(nav, e) } else null,
                        Glued(Icons.Rounded.MoreVert, tx("files_more"), menu = listOfNotNull(
                            if (scale < 2f) MenuAction(words[0], Icons.Rounded.TextIncrease) { scale += 0.2f } else null,
                            if (scale > 0.8f) MenuAction(words[1], Icons.Rounded.TextDecrease) { scale -= 0.2f } else null,
                            MenuAction(words[2], Icons.AutoMirrored.Rounded.OpenInNew) { if (!openWith(e.path)) M3Overlay.toast(noApp) },
                        )),
                    ))
                    Text(e.name, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis)
                }
            }
            val sections = loaded?.sections
            when {
                loaded == null -> Loading()
                sections == null -> EmptyState(Icons.Rounded.Description, tx("files_cannot_show"), tx("files_cannot_show_s")) {
                    M3LabelButton(tx("files_open_with"), { openWith(e.path) })
                }
                sections.all { it.blocks.isEmpty() } -> EmptyState(Icons.Rounded.Description, tx("files_empty"), tx("files_cannot_show_s"))
                else -> {
                    if (sections.size > 1) {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            sections.forEachIndexed { i, s -> M3Chip(s.title.ifEmpty { "${i + 1}" }, i == chosen, { chosen = i }) }
                        }
                    }
                    Blocks(sections.getOrElse(chosen) { sections.first() }.blocks, scale, { scale = (scale * it).coerceIn(0.8f, 2.4f) }) { bar = it }
                }
            }
        }
    }
}

@Composable
private fun Blocks(blocks: List<Block>, scale: Float, onZoom: (Float) -> Unit, onBar: (Boolean) -> Unit) {
    val zoom by rememberUpdatedState(onZoom)
    val list = rememberLazyListState()
    LaunchedEffect(blocks) { list.scrollToItem(0) }
    LaunchedEffect(list) {
        var last = 0
        androidx.compose.runtime.snapshotFlow { list.firstVisibleItemIndex * 100_000 + list.firstVisibleItemScrollOffset }.collect { at ->
            if (at == 0 || at < last - 24) onBar(true) else if (at > last + 24) onBar(false)
            last = at
        }
    }
    // A table is one row of the list per line, so that a long sheet stays quick
    val rows = remember(blocks) {
        buildList {
            for (b in blocks) if (b is Block.Table) {
                val columns = b.rows.maxOfOrNull { it.size } ?: 0
                val widths = List(columns) { c -> (b.rows.take(200).maxOf { it.getOrElse(c) { "" }.length } * 8 + 24).coerceIn(64, 240) }
                val across = androidx.compose.foundation.ScrollState(0)
                b.rows.forEachIndexed { i, cells -> add(Line(cells, widths, across, i == 0)) }
            } else add(b)
        }
    }
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    fun androidx.compose.ui.text.TextStyle.sized() = copy(fontSize = fontSize * scale, lineHeight = lineHeight * scale)
    SelectionContainer {
        LazyColumn(
            // Two fingers change the size of the text, as in office readers; one finger scrolls
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).navigationBarsPadding().pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } >= 2) {
                            zoom(event.calculateZoom())
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
            list, contentPadding = PaddingValues(vertical = 12.dp)) {
            items(rows.size) { i ->
                when (val b = rows[i]) {
                    is Block.Heading -> Text(
                        b.text, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                        style = when (b.level) { 1 -> type.headlineMedium; 2 -> type.headlineSmall; else -> type.titleMedium }.sized(), color = scheme.primary,
                    )
                    is Block.Paragraph -> Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                            .then(if (b.code) Modifier.background(scheme.surfaceContainer, MaterialTheme.shapes.small).padding(12.dp) else Modifier),
                    ) {
                        if (b.bullet) Text("•  ", style = type.bodyLarge.sized())
                        Text(
                            buildAnnotatedString {
                                for (run in b.runs) withStyle(
                                    SpanStyle(
                                        fontWeight = if (run.bold) FontWeight.Bold else null,
                                        fontStyle = if (run.italic) FontStyle.Italic else null,
                                        fontFamily = if (run.code) FontFamily.Monospace else null,
                                    ),
                                ) { append(run.text) }
                            },
                            style = type.bodyLarge.sized(),
                        )
                    }
                    is Line -> Row(Modifier.horizontalScroll(b.across).padding(horizontal = 12.dp).height(IntrinsicSize.Min)) {
                        b.widths.forEachIndexed { c, width ->
                            Box(
                                Modifier.width((width * scale).dp).fillMaxHeight()
                                    .background(if (b.head) scheme.secondaryContainer else scheme.surface)
                                    .border(0.5.dp, scheme.outlineVariant).padding(8.dp),
                            ) {
                                Text(b.cells.getOrElse(c) { "" }, style = type.bodyMedium.sized(), color = if (b.head) scheme.onSecondaryContainer else scheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}

private class Line(val cells: List<String>, val widths: List<Int>, val across: androidx.compose.foundation.ScrollState, val head: Boolean)
