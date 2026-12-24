package com.sanobld.suite.files.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.files.Explorer
import com.sanobld.suite.files.Files
import com.sanobld.suite.files.FilesPrefs
import com.sanobld.suite.files.Location
import com.sanobld.suite.files.Volume
import com.sanobld.suite.files.VolumeKind
import com.sanobld.suite.files.canShare
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.SortKey
import com.sanobld.suite.files.data.canExtract
import com.sanobld.suite.files.data.sortEntries
import com.sanobld.suite.files.hasFileAccess
import com.sanobld.suite.files.openWithSystem
import com.sanobld.suite.files.places
import com.sanobld.suite.files.rememberAccessRequest
import com.sanobld.suite.files.shareFiles
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.LocalNavController
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.theme.LocalNoAnimations
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.LocalStyleMotion
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.withContext

@Composable
fun BrowseTab() {
    val explorer = Files.explorer
    var access by remember { mutableStateOf(hasFileAccess()) }
    val request = rememberAccessRequest { access = hasFileAccess(); explorer.refresh() }
    val active = LocalPageActive.current
    // Coming back from the settings of the system: look again
    LaunchedEffect(active) { if (active) access = hasFileAccess() }

    if (!access) {
        TabPage(tx("files_app")) {
            EmptyState(Icons.Rounded.Lock, tx("files_access"), tx("files_access_s"), Modifier.padding(bottom = LocalBottomBarSpace.current)) {
                androidx.compose.material3.Button(request) { Text(tx("files_access_allow")) }
            }
        }
        return
    }

    PlatformBackHandler(active && (explorer.selection.isNotEmpty() || explorer.location != null)) {
        if (explorer.selection.isNotEmpty()) explorer.selection = emptySet() else explorer.up()
    }

    val motion = LocalStyleMotion.current
    val still = LocalReducedMotion.current
    val none = LocalNoAnimations.current
    val dense = androidx.compose.ui.platform.LocalDensity.current
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    AnimatedContent(
        targetState = explorer.location,
        transitionSpec = {
            val way = explorer.direction * if (rtl) -1 else 1
            when {
                none -> ContentTransform(fadeIn(tween(0)), fadeOut(tween(0)))
                still -> fadeIn(tween(100)) togetherWith fadeOut(tween(100))
                // Nothing: a short fade and a 24 dp move on one curve
                motion.plain -> {
                    val shift = with(dense) { motion.pageShift.dp.roundToPx() }
                    (fadeIn(tween(motion.pageInMs, easing = motion.easing)) + slideInHorizontally(tween(motion.pageInMs, easing = motion.easing)) { way * shift }) togetherWith
                        (fadeOut(tween(motion.pageOutMs, easing = motion.easing)) + slideOutHorizontally(tween(motion.pageOutMs, easing = motion.easing)) { -way * shift })
                }
                // Material: the folder comes from the side with a spring, the one left drifts and fades
                else -> (slideInHorizontally(spring) { way * it / 3 } + fadeIn(tween(250, delayMillis = 60))) togetherWith
                    (slideOutHorizontally(spring) { -way * it / 6 } + fadeOut(tween(120)))
            }
        },
        label = "folder",
    ) { at ->
        if (at == null) Home(explorer) else Folder(explorer, at)
    }
    if (active) WorkHost(explorer)
}

// ── Home ─────────────────────────────────────────────────────────────────────

private val categories = listOf(Kind.Image, Kind.Video, Kind.Audio, Kind.Document, Kind.Archive, Kind.Apk)

fun categoryName(kind: Kind): String = when (kind) {
    Kind.Image -> tx("files_images")
    Kind.Video -> tx("files_videos")
    Kind.Audio -> tx("files_audio")
    Kind.Document -> tx("files_documents")
    Kind.Archive -> tx("files_archives")
    Kind.Apk -> tx("files_apks")
    Kind.Text -> tx("files_texts")
    Kind.Folder -> tx("files_folders")
    Kind.Other -> tx("files_others")
}

fun volumeName(v: Volume): String = when (v.kind) {
    VolumeKind.Internal -> tx("files_internal")
    VolumeKind.Card -> v.label.ifBlank { tx("files_card") }
    VolumeKind.Usb -> v.label.ifBlank { tx("files_usb") }
    VolumeKind.Home -> tx("files_home_folder")
    VolumeKind.Root -> tx("files_computer")
    VolumeKind.Drive -> v.label
}

private fun volumeIcon(kind: VolumeKind): ImageVector = when (kind) {
    VolumeKind.Internal -> Icons.Rounded.Smartphone
    VolumeKind.Card -> Icons.Rounded.SdStorage
    VolumeKind.Usb -> Icons.Rounded.Usb
    VolumeKind.Home -> Icons.Rounded.Home
    else -> Icons.Rounded.Storage
}

fun placeName(id: String): String = when (id) {
    "downloads" -> tx("files_downloads")
    "camera" -> tx("files_camera")
    "pictures" -> tx("files_images")
    "movies" -> tx("files_videos")
    "music" -> tx("files_music")
    else -> tx("files_documents")
}

@Composable
private fun Home(explorer: Explorer) {
    val nav = LocalNavController.current
    val disks by produceState(emptyList<Volume>(), explorer.revision) { value = withContext(IoDispatcher) { explorer.volumeList() } }
    val shortcuts = remember(explorer.revision) { places() }
    val favoritesText by explorer.settings.collectAsState(FilesPrefs.favorites)
    val recentsText by explorer.settings.collectAsState(FilesPrefs.recents)
    val favorites by produceState(emptyList<Entry>(), favoritesText, explorer.revision) {
        value = withContext(IoDispatcher) { explorer.decodePaths(favoritesText).mapNotNull { explorer.engine.entry(it) } }
    }
    val recents by produceState(emptyList<Entry>(), recentsText, explorer.revision) {
        value = withContext(IoDispatcher) { explorer.decodePaths(recentsText).mapNotNull { explorer.engine.entry(it) }.take(8) }
    }
    TabPage(
        tx("files_app"),
        actions = { IconButton({ openSearch(nav, null) }) { Icon(Icons.Rounded.Search, tx("files_search")) } },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomBarSpace.current + 16.dp)) {
            items(disks, key = { "v" + it.path }) { v -> VolumeCard(explorer, v) { explorer.open(v.path, v.path) } }
            item("categories") {
                SectionTitle(tx("files_categories"))
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in categories.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (kind in row) Tile(iconOf(kind, !nothing), categoryName(kind), Modifier.weight(1f)) { openSearch(nav, kind) }
                    }
                }
            }
            if (shortcuts.isNotEmpty()) {
                item("places") {
                    SectionTitle(tx("files_places"))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in shortcuts) Tile(iconOf(Kind.Folder, !nothing), placeName(p.id), Modifier.width(112.dp)) { explorer.open(p.path) }
                    }
                }
            }
            if (favorites.isNotEmpty()) {
                item("favorites") { SectionTitle(tx("files_favorites")) }
                items(favorites, key = { "f" + it.path }) { e -> FileRow(explorer, e, showPlace = true, onClick = { openEntry(explorer, nav, e) }) }
            }
            if (recents.isNotEmpty()) {
                item("recents") {
                    SectionTitle(tx("files_recent")) {
                        androidx.compose.material3.TextButton({ explorer.clearRecents() }) { Text(tx("files_clear")) }
                    }
                }
                items(recents, key = { "r" + it.path }) { e -> FileRow(explorer, e, showPlace = true, onClick = { openEntry(explorer, nav, e) }) }
            }
        }
    }
}

@Composable
private fun VolumeCard(explorer: Explorer, v: Volume, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dots = nothing
    val used = if (v.total > 0) 1f - v.free.toFloat() / v.total else 0f
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).m3Clickable(onClick, shape = MaterialTheme.shapes.large),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerHigh,
        border = if (dots) androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant) else null,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(volumeIcon(v.kind), null, tint = scheme.primary)
                Text(volumeName(v), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
            }
            if (v.total > 0) {
                // The one big number of the screen: what is left on the main storage
                if (v.kind == VolumeKind.Internal || v.kind == VolumeKind.Home) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val parts = explorer.size(v.free).split(' ')
                        Text(parts[0], style = if (dots) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displayMedium, color = scheme.onSurface)
                        Text(tx("files_free_unit", mapOf("unit" to parts.getOrElse(1) { "" })), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
                    }
                }
                SpaceBar(used)
                Text(
                    tx("files_used_of", mapOf("used" to explorer.size(v.total - v.free), "total" to explorer.size(v.total))),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dots = nothing
    Surface(
        modifier.m3Clickable(onClick, shape = MaterialTheme.shapes.medium),
        shape = MaterialTheme.shapes.medium,
        color = if (dots) scheme.surfaceContainer else scheme.secondaryContainer,
        border = if (dots) androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant) else null,
    ) {
        Column(Modifier.padding(vertical = 16.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = if (dots) scheme.onSurface else scheme.onSecondaryContainer)
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

// ── A folder ─────────────────────────────────────────────────────────────────

/** Opens a file: a picture or a text here, an archive as a list, the rest with the app of the system. */
fun openEntry(explorer: Explorer, nav: NavController, e: Entry, siblings: List<Entry> = listOf(e)) {
    if (e.dir) {
        explorer.open(e.path)
        return
    }
    explorer.opened(e.path)
    when {
        e.kind == Kind.Image && e.extension !in setOf("svg", "tif", "tiff", "heic", "heif", "avif") -> openViewer(nav, e, siblings.filter { it.kind == Kind.Image })
        e.kind == Kind.Text && e.size <= 2_000_000 -> openText(nav, e)
        canExtract(e.name) -> openArchive(nav, e)
        else -> if (!openWithSystem(e.path)) M3Overlay.toast(tx("files_no_app"))
    }
}

private class Listing(val entries: List<Entry>, val failed: Boolean)

@Composable
private fun Folder(explorer: Explorer, at: Location) {
    val nav = LocalNavController.current
    val settings = explorer.settings
    val showHidden by settings.collectAsState(FilesPrefs.showHidden)
    val grid by settings.collectAsState(FilesPrefs.grid)
    val sortId by settings.collectAsState(FilesPrefs.sort)
    val ascending by settings.collectAsState(FilesPrefs.ascending)
    val foldersFirst by settings.collectAsState(FilesPrefs.foldersFirst)
    val swipe by settings.collectAsState(FilesPrefs.swipe)
    val favoritesText by settings.collectAsState(FilesPrefs.favorites)

    val listing by produceState<Listing?>(null, at.path, explorer.revision) {
        value = withContext(IoDispatcher) {
            runCatching { Listing(explorer.engine.list(at.path), false) }.getOrElse { Listing(emptyList(), true) }
        }
    }
    val entries = remember(listing, showHidden, sortId, ascending, foldersFirst) {
        val key = SortKey.entries.firstOrNull { it.id == sortId } ?: SortKey.Name
        sortEntries(listing?.entries.orEmpty().filter { showHidden || !it.hidden }, key, ascending, foldersFirst)
    }
    val selected = entries.filter { it.path in explorer.selection }
    val selecting = selected.isNotEmpty()
    val haptic = rememberHaptics()
    val name = at.path.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { "/" }
    val root = remember(at.root) { explorer.volumeList().firstOrNull { it.path == at.root } }
    // At the top of a storage the path below already names it, and its name would be cut here
    val title = if (at.path == at.root) tx("files_app") else name

    var naming by remember { mutableStateOf<String?>(null) } // "folder", "file", "rename", "zip"
    var confirmDelete by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<List<Entry>?>(null) }

    fun click(e: Entry) {
        if (selecting) explorer.toggle(e.path) else openEntry(explorer, nav, e, entries)
    }
    fun long(e: Entry) {
        haptic(M3Haptic.Medium)
        explorer.toggle(e.path)
    }

    // Keyboard of a computer
    val focus = remember { FocusRequester() }
    val active = LocalPageActive.current
    LaunchedEffect(active, naming) { if (active && naming == null) runCatching { focus.requestFocus() } }
    val keys = Modifier.focusRequester(focus).onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val command = event.isCtrlPressed || event.isMetaPressed
        val picked = explorer.selection.toList()
        when {
            command && event.key == Key.A -> { explorer.selection = entries.map { it.path }.toSet(); true }
            command && event.key == Key.C && picked.isNotEmpty() -> { explorer.clip = com.sanobld.suite.files.Clip(picked, false); explorer.selection = emptySet(); true }
            command && event.key == Key.X && picked.isNotEmpty() -> { explorer.clip = com.sanobld.suite.files.Clip(picked, true); explorer.selection = emptySet(); true }
            command && event.key == Key.V && explorer.clip != null -> { explorer.paste(at.path); true }
            command && event.key == Key.F -> { openSearch(nav, null, at.path); true }
            command && event.isShiftPressed && event.key == Key.N -> { naming = "folder"; true }
            event.key == Key.Delete && picked.isNotEmpty() -> { if (event.isShiftPressed) confirmDelete = true else explorer.trash(picked); true }
            event.key == Key.F2 && picked.size == 1 -> { naming = "rename"; true }
            event.key == Key.Backspace -> { explorer.up(); true }
            event.key == Key.Escape && picked.isNotEmpty() -> { explorer.selection = emptySet(); true }
            event.key == Key.F5 -> { explorer.refresh(); true }
            else -> false
        }
    }.focusable()

    TabPage(
        title,
        keys,
        actions = {
            IconButton({ openSearch(nav, null, at.path) }) { Icon(Icons.Rounded.Search, tx("files_search")) }
            SortMenu(explorer)
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            Breadcrumb(explorer, at, root)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val bottom = PaddingValues(bottom = LocalBottomBarSpace.current + 88.dp)
                val saved = explorer.scrolls[at.path]
                when {
                    listing == null -> Loading()
                    listing?.failed == true -> EmptyState(Icons.Rounded.Lock, tx("files_unreadable"), tx("files_unreadable_s"))
                    entries.isEmpty() -> EmptyState(iconOf(Kind.Folder, !nothing), tx("files_empty"), tx("files_empty_s"))
                    grid -> {
                        val state = rememberLazyGridState(saved?.first ?: 0, saved?.second ?: 0)
                        LaunchedEffect(state) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { explorer.scrolls[at.path] = it } }
                        LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), state, contentPadding = bottom) {
                            items(entries, key = { it.path }) { e ->
                                GridItem(e, e.path in explorer.selection, Modifier.animateItem(), onClick = { click(e) }, onLong = { long(e) })
                            }
                        }
                    }
                    else -> {
                        val state = rememberLazyListState(saved?.first ?: 0, saved?.second ?: 0)
                        LaunchedEffect(state) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { explorer.scrolls[at.path] = it } }
                        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = bottom) {
                            items(entries, key = { it.path }) { e ->
                                Box(Modifier.animateItem()) {
                                    SwipeRow(
                                        enabled = swipe && !selecting,
                                        deleteLabel = tx("files_delete"),
                                        onDelete = { explorer.trash(listOf(e.path)) },
                                        onSelect = { long(e) },
                                    ) {
                                        FileRow(explorer, e, selected = e.path in explorer.selection, onClick = { click(e) }, onLong = { long(e) })
                                    }
                                }
                            }
                        }
                    }
                }
                if (!selecting && explorer.clip == null) NewButton(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = LocalBottomBarSpace.current + 16.dp)) { naming = it }
            }
            val bars = Modifier.padding(bottom = LocalBottomBarSpace.current)
            UndoBar(explorer, if (selecting || explorer.clip != null) Modifier else bars)
            AnimatedVisibility(selecting, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                SelectionBar(
                    explorer, selected, entries, favoritesText.let { explorer.decodePaths(it) }, bars,
                    onRename = { naming = "rename" }, onZip = { naming = "zip" }, onDeleteForever = { confirmDelete = true }, onDetails = { details = selected },
                )
            }
            AnimatedVisibility(!selecting && explorer.clip != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                PasteBar(explorer, at.path, bars) { naming = "folder" }
            }
        }
    }

    fun taken(n: String) = explorer.engine.exists(explorer.engine.child(at.path, n))
    fun safely(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            M3Overlay.toast(tx("files_error", mapOf("message" to (e.message ?: e.toString()))))
        }
        explorer.refresh()
    }
    when (naming) {
        "folder" -> NameDialog(tx("files_new_folder"), "", tx("files_create"), ::taken, { naming = null }) {
            naming = null
            safely { explorer.engine.createFolder(at.path, it) }
        }
        "file" -> NameDialog(tx("files_new_file"), ".txt", tx("files_create"), ::taken, { naming = null }) {
            naming = null
            safely { explorer.engine.createFile(at.path, it) }
        }
        "rename" -> selected.singleOrNull()?.let { e ->
            NameDialog(tx("files_rename"), e.name, tx("files_rename"), { !it.equals(e.name, ignoreCase = true) && taken(it) }, { naming = null }) {
                naming = null
                explorer.selection = emptySet()
                safely {
                    val new = explorer.engine.rename(e.path, it)
                    com.sanobld.suite.files.filesChanged(listOf(e.path, new))
                }
            }
        }
        "zip" -> NameDialog(tx("files_compress"), (selected.singleOrNull()?.name?.substringBeforeLast('.') ?: name) + ".zip", tx("files_compress"), { false }, { naming = null }) {
            naming = null
            explorer.compress(selected.map { e -> e.path }, at.path, it)
        }
    }
    if (confirmDelete) {
        ConfirmDialog(tx("files_delete_forever"), tx("files_delete_forever_s", mapOf("count" to "${explorer.selection.size}")), tx("files_delete"), onDismiss = { confirmDelete = false }) {
            explorer.deleteForever(explorer.selection.toList())
        }
    }
    details?.let { DetailsDialog(explorer, it) { details = null } }
}

@Composable
private fun Breadcrumb(explorer: Explorer, at: Location, root: Volume?) {
    val scheme = MaterialTheme.colorScheme
    val parts = remember(at) {
        generateSequence(at.path) { if (it == at.root) null else explorer.engine.parent(it) }.toList().reversed()
    }
    val scroll = rememberScrollState()
    LaunchedEffect(at.path, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ explorer.home() }) { Icon(Icons.Rounded.Home, tx("files_home")) }
        for (p in parts) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            val last = p == at.path
            val label = if (p == at.root && root != null) volumeName(root) else p.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { "/" }
            Text(
                label,
                Modifier.m3Clickable({ if (!last) explorer.open(p, at.root) }, shape = CircleShape)
                    .background(if (last) scheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = if (last) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun isolate(text: String) = "\u2068$text\u2069"

fun entryDetail(explorer: Explorer, e: Entry, showPlace: Boolean): String {
    if (showPlace) return explorer.displayPath(explorer.engine.parent(e.path).orEmpty())
    val date = isolate(dateText(e.modified))
    return if (e.dir) date else listOf(isolate(explorer.size(e.size)), date).filter { it.length > 2 }.joinToString("  ·  ")
}

@Composable
fun FileRow(
    explorer: Explorer,
    e: Entry,
    selected: Boolean = false,
    showPlace: Boolean = false,
    onClick: () -> Unit,
    onLong: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)
            .m3Clickable(onClick, onLongClick = onLong, shape = MaterialTheme.shapes.medium)
            .background(if (selected) scheme.secondaryContainer else scheme.surface)
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FileBadge(e, selected = selected)
        Column(Modifier.weight(1f)) {
            Text(
                e.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                color = if (e.hidden) scheme.onSurfaceVariant else scheme.onSurface,
            )
            Text(entryDetail(explorer, e, showPlace), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis)
        }
        trailing()
    }
}

@Composable
private fun GridItem(e: Entry, selected: Boolean, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.padding(4.dp)
            .m3Clickable(onClick, onLongClick = onLong, shape = MaterialTheme.shapes.medium)
            .background(if (selected) scheme.secondaryContainer else scheme.surface)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val picture = if (selected) null else rememberPicture(e.path, e.kind, e.modified, 256)
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            if (picture != null) {
                androidx.compose.foundation.Image(picture, null, Modifier.fillMaxSize().clip(MaterialTheme.shapes.small), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            } else {
                FileBadge(e, 64.dp, selected)
            }
        }
        Text(e.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SortMenu(explorer: Explorer) {
    val settings = explorer.settings
    var open by remember { mutableStateOf(false) }
    val sortId by settings.collectAsState(FilesPrefs.sort)
    val ascending by settings.collectAsState(FilesPrefs.ascending)
    val showHidden by settings.collectAsState(FilesPrefs.showHidden)
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.Sort, tx("files_sort")) }
        DropdownMenu(open, { open = false }) {
            val grid by settings.collectAsState(FilesPrefs.grid)
            DropdownMenuItem(
                text = { Text(if (grid) tx("files_as_list") else tx("files_as_grid")) },
                leadingIcon = { Icon(if (grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView, null) },
                onClick = { settings.put(FilesPrefs.grid, !grid); open = false },
            )
            HorizontalDivider()
            for (key in SortKey.entries) {
                val label = when (key) {
                    SortKey.Name -> tx("files_sort_name")
                    SortKey.Date -> tx("files_sort_date")
                    SortKey.Size -> tx("files_sort_size")
                    SortKey.Type -> tx("files_sort_type")
                }
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = { if (sortId == key.id) Text(if (ascending) "↑" else "↓") },
                    onClick = {
                        // The same line again turns the order round
                        if (sortId == key.id) settings.put(FilesPrefs.ascending, !ascending) else {
                            settings.put(FilesPrefs.sort, key.id)
                            settings.put(FilesPrefs.ascending, key == SortKey.Name || key == SortKey.Type)
                        }
                        open = false
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(tx("files_hidden")) },
                trailingIcon = { androidx.compose.material3.Checkbox(showHidden, null) },
                onClick = { settings.put(FilesPrefs.showHidden, !showHidden); open = false },
            )
            DropdownMenuItem(text = { Text(tx("files_refresh")) }, onClick = { explorer.refresh(); open = false })
        }
    }
}

@Composable
private fun NewButton(modifier: Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        ExtendedFloatingActionButton(
            onClick = { open = true },
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text(tx("files_new")) },
            shape = if (nothing) CircleShape else MaterialTheme.shapes.large,
        )
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text(tx("files_new_folder")) }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) }, onClick = { open = false; onPick("folder") })
            DropdownMenuItem(text = { Text(tx("files_new_file")) }, leadingIcon = { Icon(Icons.Rounded.NoteAdd, null) }, onClick = { open = false; onPick("file") })
        }
    }
}

/** An icon over its word, for the bars at the bottom. */
@Composable
private fun BarButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.m3Clickable(onClick, shape = RoundedCornerShape(16.dp)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SelectionBar(
    explorer: Explorer,
    selected: List<Entry>,
    all: List<Entry>,
    favorites: List<String>,
    modifier: Modifier,
    onRename: () -> Unit,
    onZip: () -> Unit,
    onDeleteForever: () -> Unit,
    onDetails: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    val paths = selected.map { it.path }
    fun take(move: Boolean) {
        explorer.clip = com.sanobld.suite.files.Clip(paths, move)
        explorer.selection = emptySet()
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ explorer.selection = emptySet() }) { Icon(Icons.Rounded.Close, tx("files_cancel")) }
                Text(tx("files_selected", mapOf("count" to "${selected.size}")), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                androidx.compose.material3.TextButton({ explorer.selection = all.map { it.path }.toSet() }) { Text(tx("files_select_all")) }
            }
            Row {
                BarButton(Icons.Rounded.ContentCopy, tx("files_copy"), Modifier.weight(1f)) { take(false) }
                BarButton(Icons.AutoMirrored.Rounded.DriveFileMove, tx("files_move"), Modifier.weight(1f)) { take(true) }
                BarButton(Icons.Rounded.Delete, tx("files_delete"), Modifier.weight(1f)) {
                    // Inside the trash there is nowhere softer to go
                    if (paths.any { explorer.trash.contains(it) }) onDeleteForever() else explorer.trash(paths)
                }
                if (canShare && selected.none { it.dir }) {
                    BarButton(Icons.Rounded.Share, tx("files_share"), Modifier.weight(1f)) { if (!shareFiles(paths)) M3Overlay.toast(tx("files_no_app")) }
                }
                Box(Modifier.weight(1f)) {
                    BarButton(Icons.Rounded.MoreVert, tx("files_more"), Modifier.fillMaxWidth()) { more = true }
                    DropdownMenu(more, { more = false }) {
                        @Composable
                        fun item(label: String, action: () -> Unit) = DropdownMenuItem(text = { Text(label) }, onClick = { more = false; action() })
                        val one = selected.singleOrNull()
                        if (one != null) {
                            item(tx("files_rename"), onRename)
                            if (!one.dir) item(tx("files_open_with")) { if (!openWithSystem(one.path)) M3Overlay.toast(tx("files_no_app")) }
                            if (!one.dir && canExtract(one.name)) item(tx("files_extract")) { explorer.extract(one.path) }
                            item(tx("files_copy_path")) { M3Overlay.copy(one.path, tx("files_path_copied")); explorer.selection = emptySet() }
                        }
                        val starred = paths.all { it in favorites }
                        item(tx(if (starred) "files_unfavorite" else "files_favorite")) {
                            paths.filter { starred || it !in favorites }.forEach(explorer::toggleFavorite)
                            explorer.selection = emptySet()
                        }
                        item(tx("files_compress"), onZip)
                        item(tx("files_details"), onDetails)
                        item(tx("files_delete_forever"), onDeleteForever)
                    }
                }
            }
        }
    }
}

@Composable
private fun PasteBar(explorer: Explorer, folder: String, modifier: Modifier, onNewFolder: () -> Unit) {
    val clip = explorer.clip
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ explorer.clip = null }) { Icon(Icons.Rounded.Close, tx("files_cancel")) }
            val count = "${clip?.paths?.size ?: 0}"
            Text(
                tx(if (clip?.move == true) "files_to_move" else "files_to_copy", mapOf("count" to count)),
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
            )
            IconButton(onNewFolder) { Icon(Icons.Rounded.CreateNewFolder, tx("files_new_folder")) }
            androidx.compose.material3.Button({ explorer.paste(folder) }) {
                Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tx("files_paste"))
            }
        }
    }
}
