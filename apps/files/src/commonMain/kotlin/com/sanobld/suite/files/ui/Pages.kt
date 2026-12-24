package com.sanobld.suite.files.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.files.Files
import com.sanobld.suite.files.FilesPrefs
import com.sanobld.suite.files.canShare
import com.sanobld.suite.files.data.ArchiveItem
import com.sanobld.suite.files.data.Archives
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.Query
import com.sanobld.suite.files.data.search
import com.sanobld.suite.files.data.sortEntries
import com.sanobld.suite.files.data.SortKey
import com.sanobld.suite.files.shareFiles
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3SearchField
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.theme.LocalPageActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

fun openSearch(nav: NavController, kind: Kind?, folder: String? = null) {
    nav.push("files_search_${kind?.name}_$folder") { SearchPage(it, kind, folder) }
}

fun openViewer(nav: NavController, e: Entry, all: List<Entry>) {
    nav.push("files_view_${e.path}") { ViewerPage(it, e, all.ifEmpty { listOf(e) }) }
}

fun openText(nav: NavController, e: Entry) {
    nav.push("files_text_${e.path}") { TextPage(it, e) }
}

fun openArchive(nav: NavController, e: Entry) {
    nav.push("files_archive_${e.path}") { ArchivePage(it, e) }
}

private val sizes = listOf(0L, 1_048_576L, 104_857_600L, 1_073_741_824L)
private val ages = listOf(0, 1, 7, 30, 365)

private fun ageName(days: Int): String = when (days) {
    1 -> tx("files_age_day")
    7 -> tx("files_age_week")
    30 -> tx("files_age_month")
    365 -> tx("files_age_year")
    else -> tx("files_age_any")
}

/** Search by name, type, size and date, in one folder or everywhere. With a type and no words: the category. */
@Composable
private fun SearchPage(nav: NavController, start: Kind?, folder: String?) {
    val explorer = Files.explorer
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(start) }
    var size by remember { mutableStateOf(0) }
    var age by remember { mutableStateOf(0) }
    val hidden by explorer.settings.collectAsState(FilesPrefs.showHidden)
    var found by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var running by remember { mutableStateOf(false) }
    val asked = text.isNotBlank() || kind != null || size > 0 || age > 0

    LaunchedEffect(text, kind, size, age, hidden, explorer.revision) {
        if (!asked) {
            found = emptyList()
            running = false
            return@LaunchedEffect
        }
        delay(200) // Not one search per letter
        running = true
        val since = if (ages[age] == 0) 0 else kotlin.time.Clock.System.now().toEpochMilliseconds() - ages[age] * 86_400_000L
        val partial = MutableStateFlow<List<Entry>>(emptyList())
        found = withContext(IoDispatcher) {
            val roots = folder?.let { listOf(it) } ?: explorer.volumeList().map { it.path }.filter { it != "/" }
            explorer.engine.search(roots, Query(text, kind, sizes[size], since, hidden), { !isActive }) { partial.value = it }
        }
        running = false
    }
    val sorted = remember(found, text, kind) {
        // A category is read newest first, a search by name
        if (text.isBlank()) sortEntries(found, SortKey.Date, ascending = false, foldersFirst = false) else sortEntries(found, SortKey.Name, true)
    }

    PageScaffold(kind?.let { categoryName(it) } ?: tx("files_search"), onBack = { nav.pop() }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            M3SearchField(tx("files_search_hint"), { text = it })
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in listOf(Kind.Folder, Kind.Image, Kind.Video, Kind.Audio, Kind.Document, Kind.Text, Kind.Archive, Kind.Apk)) {
                    M3Chip(categoryName(k), kind == k, { kind = if (it) k else null })
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                M3Chip(if (size == 0) tx("files_size_any") else "> " + explorer.size(sizes[size]), size != 0, { size = (size + 1) % sizes.size })
                M3Chip(ageName(ages[age]), age != 0, { age = (age + 1) % ages.size })
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !asked -> EmptyState(Icons.Rounded.Search, tx("files_search"), tx("files_search_s"))
                    sorted.isEmpty() && running -> Loading()
                    sorted.isEmpty() -> EmptyState(Icons.Rounded.Search, tx("files_no_result"), tx("files_no_result_s"))
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(sorted, key = { it.path }) { e ->
                            FileRow(
                                explorer, e, showPlace = true,
                                onClick = {
                                    if (e.dir) {
                                        explorer.open(e.path)
                                        nav.selectTab(0)
                                        nav.popToRoot()
                                    } else openEntry(explorer, nav, e, sorted)
                                },
                                onLong = {
                                    // Shows the file where it is, selected
                                    explorer.open(explorer.engine.parent(e.path) ?: return@FileRow)
                                    explorer.selection = setOf(e.path)
                                    nav.selectTab(0)
                                    nav.popToRoot()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    if (LocalPageActive.current) WorkHost(explorer)
}

/** Full screen pictures: swipe for the next one, pinch or double tap to zoom. */
@Composable
private fun ViewerPage(nav: NavController, first: Entry, all: List<Entry>) {
    val explorer = Files.explorer
    var images by remember { mutableStateOf(all) }
    val pager = rememberPagerState(all.indexOfFirst { it.path == first.path }.coerceAtLeast(0)) { images.size }
    val current = images.getOrNull(pager.currentPage) ?: return
    var zoomed by remember(pager.currentPage) { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    PageScaffold(
        current.name, onBack = { nav.pop() }, actionCount = if (canShare) 2 else 1,
        actions = {
            if (canShare) IconButton({ shareFiles(listOf(current.path)) }) { Icon(Icons.Rounded.Share, tx("files_share")) }
            IconButton({ delete = true }) { Icon(Icons.Rounded.Delete, tx("files_delete")) }
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = !zoomed) { index ->
            val e = images.getOrNull(index) ?: return@HorizontalPager
            val picture = rememberPicture(e.path, Kind.Image, e.modified, 2048)
            var scale by remember(e.path) { mutableStateOf(1f) }
            var shift by remember(e.path) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
            val transform = rememberTransformableState { zoom, pan, _ ->
                scale = (scale * zoom).coerceIn(1f, 8f)
                shift = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else shift + pan
                zoomed = scale > 1f
            }
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(e.path) {
                        detectTapGestures(onDoubleTap = {
                            scale = if (scale > 1f) 1f else 3f
                            shift = androidx.compose.ui.geometry.Offset.Zero
                            zoomed = scale > 1f
                        })
                    }
                    .transformable(transform, canPan = { scale > 1f }),
                contentAlignment = Alignment.Center,
            ) {
                if (picture == null) Loading() else Image(
                    picture, e.name,
                    Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = shift.x; translationY = shift.y },
                    contentScale = ContentScale.Fit,
                )
            }
        }
        UndoBar(explorer, Modifier.navigationBarsPadding())
        }
    }
    if (delete) {
        ConfirmDialog(tx("files_delete"), tx("files_trash_ask", mapOf("name" to current.name)), tx("files_delete"), onDismiss = { delete = false }) {
            explorer.trash(listOf(current.path))
            if (images.size == 1) nav.pop() else images = images - current
        }
    }
    if (LocalPageActive.current) WorkHost(explorer)
}

/** Reads a text, and writes it back when asked. A file too long to hold whole is only read. */
@Composable
private fun TextPage(nav: NavController, e: Entry) {
    val explorer = Files.explorer
    val loaded by produceState<Pair<String, Boolean>?>(null, e.path) {
        value = withContext(IoDispatcher) { runCatching { explorer.engine.readText(e.path) }.getOrNull() ?: ("" to true) }
    }
    var text by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var leave by remember { mutableStateOf(false) }
    LaunchedEffect(loaded) {
        text = loaded?.first
        saved = loaded?.first
    }
    // A cut file, or one that is not UTF-8 text, would be damaged by saving it
    val writable = loaded?.let { !it.second && '\uFFFD' !in it.first } == true
    val changed = text != saved
    fun save() {
        val value = text ?: return
        try {
            explorer.engine.writeText(e.path, value)
            saved = value
            explorer.refresh()
            M3Overlay.toast(tx("files_saved"))
        } catch (x: Exception) {
            M3Overlay.toast(tx("files_error", mapOf("message" to (x.message ?: x.toString()))))
        }
    }
    com.sanobld.suite.ui.navigation.PlatformBackHandler(changed && LocalPageActive.current) { leave = true }
    PageScaffold(
        e.name, onBack = { if (changed) leave = true else nav.pop() }, actionCount = if (writable) 1 else 0,
        actions = {
            if (writable) {
                if (!editing) IconButton({ editing = true }) { Icon(Icons.Rounded.Edit, tx("files_edit")) }
                else IconButton({ save() }, enabled = changed) { Icon(Icons.Rounded.Save, tx("files_save")) }
            }
        },
    ) { inner ->
        val value = text
        if (value == null) Loading(Modifier.padding(inner)) else {
            val style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (editing) {
                BasicTextField(
                    value, { text = it },
                    Modifier.fillMaxSize().padding(inner).navigationBarsPadding().imePadding().padding(16.dp),
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            } else {
                // By blocks of lines: one very long text would be slow to lay out
                val blocks = remember(value) { value.lineSequence().chunked(40).map { it.joinToString("\n") }.toList() }
                androidx.compose.foundation.text.selection.SelectionContainer {
                    LazyColumn(Modifier.fillMaxSize().padding(inner), contentPadding = PaddingValues(16.dp)) {
                        items(blocks.size) { Text(blocks[it], style = style) }
                        if (loaded?.second == true) item { Text(tx("files_cut"), Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }
                    }
                }
            }
        }
    }
    if (leave) {
        ConfirmDialog(tx("files_discard"), tx("files_discard_s"), tx("files_discard_yes"), onDismiss = { leave = false }) { nav.pop() }
    }
}

/** What an archive holds, and the button that unpacks it. */
@Composable
private fun ArchivePage(nav: NavController, e: Entry) {
    val explorer = Files.explorer
    var failed by remember { mutableStateOf(false) }
    val items by produceState<List<ArchiveItem>?>(null, e.path) {
        value = withContext(IoDispatcher) {
            runCatching { Archives.contents(explorer.engine.fs, e.path, 2000) }.getOrElse { failed = true; emptyList() }
        }
    }
    PageScaffold(e.name, onBack = { nav.pop() }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val list = items
                when {
                    list == null -> Loading()
                    failed -> EmptyState(Icons.Rounded.Unarchive, tx("files_bad_archive"), tx("files_bad_archive_s"))
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        items(list) { item ->
                            val entry = Entry(item.name, item.name, item.dir, item.size)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Icon(iconOf(entry.kind, !nothing), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(item.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (!item.dir && item.size > 0) Text(explorer.size(item.size), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
            if (!failed) {
                Button(
                    { explorer.extract(e.path); nav.pop() },
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                ) { Text(tx("files_extract_here")) }
            }
        }
    }
}
