package com.sanobld.suite.files.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.files.Explorer
import com.sanobld.suite.files.FilesPrefs
import com.sanobld.suite.files.canShare
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.SortKey
import com.sanobld.suite.files.mediaFacts
import com.sanobld.suite.files.openPdf
import com.sanobld.suite.files.shareFiles
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3LabelButton
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

internal val DateColumn = 112.dp
internal val TypeColumn = 88.dp
internal val SizeColumn = 80.dp

/** What kind of file, in a word: the extension says more than the family. */
fun typeName(e: Entry): String = if (e.dir) categoryName(Kind.Folder) else e.extension.uppercase().ifEmpty { categoryName(e.kind) }

/** A click with the second button of a mouse. */
fun Modifier.onRightClick(run: () -> Unit): Modifier = pointerInput(run) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed && event.changes.none { it.isConsumed }) {
                event.changes.forEach { it.consume() }
                run()
            }
        }
    }
}

/** The names over the columns of a wide list. Touching one sorts by it, touching it again turns the order. */
@Composable
internal fun ColumnsHeader(explorer: Explorer) {
    val settings = explorer.settings
    val sort by settings.collectAsState(FilesPrefs.sort)
    val ascending by settings.collectAsState(FilesPrefs.ascending)
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun column(key: SortKey, label: String, modifier: Modifier) {
            val on = sort == key.id
            M3LabelButton(
                label + if (on) (if (ascending) " ↑" else " ↓") else "",
                {
                    if (on) settings.put(FilesPrefs.ascending, !ascending) else {
                        settings.put(FilesPrefs.sort, key.id)
                        settings.put(FilesPrefs.ascending, key == SortKey.Name || key == SortKey.Type)
                    }
                },
                modifier, kind = M3ButtonKind.Text, height = 36.dp,
            )
        }
        Box(Modifier.weight(1f)) { column(SortKey.Name, tx("files_sort_name"), Modifier.padding(start = 48.dp)) }
        Box(Modifier.width(DateColumn)) { column(SortKey.Date, tx("files_sort_date"), Modifier) }
        Box(Modifier.width(TypeColumn)) { column(SortKey.Type, tx("files_sort_type"), Modifier) }
        Box(Modifier.width(SizeColumn), contentAlignment = Alignment.CenterEnd) { column(SortKey.Size, tx("files_sort_size"), Modifier) }
    }
}

/** The pane beside the list: what the file looks like, then what is known of it. */
@Composable
internal fun PreviewPane(explorer: Explorer, picked: List<Entry>, all: List<Entry>, modifier: Modifier, onOpen: (Entry) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.padding(start = 4.dp, end = 12.dp), shape = MaterialTheme.shapes.large, color = scheme.surfaceContainer, contentColor = scheme.onSurface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val one = picked.singleOrNull()
            when {
                one != null -> key(one.path) { OneFile(explorer, one, onOpen) }
                picked.isNotEmpty() -> {
                    Text(tx("files_selected", mapOf("count" to "${picked.size}")), style = MaterialTheme.typography.titleLarge)
                    Fact(tx("files_d_size"), explorer.size(picked.filter { !it.dir }.sumOf { it.size }))
                }
                else -> {
                    Text(tx("files_items", mapOf("count" to "${all.size}")), style = MaterialTheme.typography.titleLarge)
                    Fact(tx("files_d_size"), explorer.size(all.filter { !it.dir }.sumOf { it.size }))
                    Text(tx("files_preview_hint"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun OneFile(explorer: Explorer, e: Entry, onOpen: (Entry) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val picture = rememberPicture(e.path, e.kind, e.modified, 640)
    val page by produceState<ImageBitmap?>(null, e.path) {
        if (e.extension == "pdf") value = withContext(IoDispatcher) {
            runCatching { openPdf(e.path)?.let { pdf -> try { pdf.render(0, 640) } finally { pdf.close() } } }.getOrNull()
        }
    }
    val text by produceState<String?>(null, e.path) {
        if (e.kind == Kind.Text) value = withContext(IoDispatcher) {
            // The start only: a huge file costs no more than a small one
            runCatching { explorer.engine.fs.source(e.path.toPath()).buffer().use { it.request(1500); it.buffer.readUtf8(minOf(1500, it.buffer.size)) } }.getOrNull()
        }
    }
    val shown = picture ?: page
    Box(Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 320.dp), contentAlignment = Alignment.Center) {
        when {
            shown != null -> Image(shown, e.name, Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Fit)
            text != null -> Text(
                text.orEmpty(), Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(scheme.surface).padding(12.dp),
                style = MaterialTheme.typography.bodySmall, maxLines = 14, overflow = TextOverflow.Ellipsis,
            )
            else -> FileBadge(e, 96.dp)
        }
    }
    Text(e.name, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        M3LabelButton(tx("files_open"), { onOpen(e) }, height = 40.dp)
        val noApp = tx("files_no_app")
        if (canShare && !e.dir) M3LabelButton(tx("files_share"), { if (!shareFiles(listOf(e.path))) M3Overlay.toast(noApp) }, kind = M3ButtonKind.Tonal, height = 40.dp)
    }
    Spacer(Modifier.height(4.dp))
    Fact(tx("files_d_type"), typeName(e))
    if (!e.dir) Fact(tx("files_d_size"), explorer.size(e.size))
    if (e.modified > 0) Fact(tx("files_d_modified"), dateText(e.modified))
    val facts by produceState(emptyList<Pair<String, String>>(), e.path) { value = withContext(IoDispatcher) { runCatching { mediaFacts(e.path, e.kind) }.getOrDefault(emptyList()) } }
    for ((label, value) in facts) Fact(factName(label), value)
    Fact(tx("files_d_place"), explorer.displayPath(explorer.engine.parent(e.path).orEmpty()))
}
