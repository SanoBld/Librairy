package com.sanobld.suite.files.ui

import com.sanobld.suite.ui.theme.selectionRing
import com.sanobld.suite.ui.theme.selectedContainerColor
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.key
import com.sanobld.suite.ui.components.SwipeAction
import com.sanobld.suite.ui.components.SwipeRow
import com.sanobld.suite.files.syncPairs
import com.sanobld.suite.files.syncNow
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.sanobld.suite.ui.navigation.NavStyle
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.SuiteContainer
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.runtime.SideEffect
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.FileCopy
import com.sanobld.suite.files.data.archiveBaseName
import com.sanobld.suite.files.publishShortcuts
import com.sanobld.suite.files.pin
import com.sanobld.suite.files.canPin
import com.sanobld.suite.files.SwipeKind
import com.sanobld.suite.ui.settings.SettingsSection
import com.sanobld.suite.ui.components.settingsRowContainerColor
import com.sanobld.suite.ui.components.segmentedGroupShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.lazy.itemsIndexed
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.files.data.CloudKind
import com.sanobld.suite.files.rememberImport
import com.sanobld.suite.files.canImport
import androidx.compose.material.icons.rounded.Cloud
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.files.answerPick
import com.sanobld.suite.files.openWith
import com.sanobld.suite.files.canPlay
import com.sanobld.suite.files.data.newest
import com.sanobld.suite.files.data.Documents
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckBox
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
import androidx.compose.material3.Icon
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
    IncomingRequests(explorer)
    var access by remember { mutableStateOf(hasFileAccess()) }
    val request = rememberAccessRequest { access = hasFileAccess(); explorer.refresh() }
    val active = LocalPageActive.current
    // Coming back from the settings of the system: look again
    LaunchedEffect(active) { if (active) access = hasFileAccess() }

    if (!access) {
        TabPage(tx("files_app")) {
            EmptyState(Icons.Rounded.Lock, tx("files_access"), tx("files_access_s"), Modifier.padding(bottom = LocalBottomBarSpace.current)) {
                M3LabelButton(tx("files_access_allow"), request, icon = Icons.Rounded.Lock)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
    explorer.pick?.let { PickBanner(explorer, it) }
    Box(Modifier.weight(1f).fillMaxWidth()) {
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
    }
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
    VolumeKind.Cloud -> v.label
}

private fun volumeIcon(kind: VolumeKind): ImageVector = when (kind) {
    VolumeKind.Internal -> Icons.Rounded.Smartphone
    VolumeKind.Card -> Icons.Rounded.SdStorage
    VolumeKind.Usb -> Icons.Rounded.Usb
    VolumeKind.Home -> Icons.Rounded.Home
    VolumeKind.Cloud -> Icons.Rounded.Cloud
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
    val newest by produceState(emptyList<Entry>(), explorer.revision) {
        value = withContext(IoDispatcher) {
            // A computer has no camera folder to speak of: its usual folders, not the whole disk
            explorer.engine.newest(places().map { it.path }, 8)
        }
    }
    val showCategories by explorer.settings.collectAsState(FilesPrefs.homeCategories)
    val showPlaces by explorer.settings.collectAsState(FilesPrefs.homePlaces)
    val showCloud by explorer.settings.collectAsState(FilesPrefs.homeCloud)
    val showRecents by explorer.settings.collectAsState(FilesPrefs.homeRecents)
    val showNewest by explorer.settings.collectAsState(FilesPrefs.homeNewest)
    val orderText by explorer.settings.collectAsState(FilesPrefs.homeOrder)
    val hiddenText by explorer.settings.collectAsState(FilesPrefs.homeHidden)
    // Only the accounts that were added in the settings show here
    val accounts = remember(explorer.revision, showCloud) { if (showCloud) CloudKind.entries.filter { explorer.cloud(it).connected } else emptyList() }
    // A long press on the icon of the app: the downloads, then the favorite folders
    val downloads = placeName("downloads")
    LaunchedEffect(favorites, downloads) {
        val first = shortcuts.firstOrNull { it.id == "downloads" }?.let { it.path to downloads }
        publishShortcuts(listOfNotNull(first) + favorites.filter { it.dir }.map { it.path to it.name })
    }
    // Quick access: the folders of the system left in the settings, then the favorite folders
    val hidden = hiddenText.split(',').toSet()
    val quick = shortcuts.filter { it.id !in hidden }.map { it.path to placeName(it.id) } +
        favorites.filter { f -> f.dir && shortcuts.none { it.path == f.path && it.id !in hidden } }.map { it.path to it.name }
    val starred = favorites.filter { !it.dir }
    TabPage(
        tx("files_app"),
        actions = { ActionIcon(Icons.Rounded.Search, tx("files_search")) { openSearch(nav, null) } },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val across = if (maxWidth >= 540.dp) 6 else 3
            val disksAcross = if (maxWidth >= 720.dp) 2 else 1
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomBarSpace.current + 16.dp)) {
                // One group of cards, joined like the rows of the settings; two side by side on a wide screen
                if (disksAcross == 1) itemsIndexed(disks, key = { _, v -> "v" + v.path }) { i, v ->
                    VolumeCard(explorer, v, segmentedGroupShape(i == 0, i == disks.lastIndex, false)) { explorer.open(v.path, v.path) }
                } else items(disks.chunked(2), key = { "v" + it.first().path }) { pair ->
                    Row {
                        for (v in pair) Box(Modifier.weight(1f)) { VolumeCard(explorer, v, MaterialTheme.shapes.large) { explorer.open(v.path, v.path) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                for (section in homeSections(orderText)) when (section) {
                    HomeSection.Quick -> if (showPlaces && quick.isNotEmpty()) item(section.id) {
                        SectionTitle(tx("files_quick"))
                        TileGrid(quick, across) { (path, label), modifier -> Tile(iconOf(Kind.Folder, !nothing), label, modifier) { explorer.open(path) } }
                    }
                    HomeSection.Categories -> if (showCategories) item(section.id) {
                        SectionTitle(tx("files_categories"))
                        TileGrid(categories, across) { kind, modifier -> Tile(iconOf(kind, !nothing), categoryName(kind), modifier) { openSearch(nav, kind) } }
                    }
                    HomeSection.Cloud -> if (accounts.isNotEmpty()) item(section.id) {
                        SettingsSection(tx("files_cl_title"), Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                            for (kind in accounts) row { SettingActionRow(Icons.Rounded.Cloud, kind.title, onClick = { openCloud(nav, kind) }) }
                        }
                    }
                    HomeSection.Favorites -> if (starred.isNotEmpty()) {
                        item(section.id) { SectionTitle(tx("files_favorites")) }
                        items(starred, key = { "f" + it.path }) { e -> FileRow(explorer, e, showPlace = true, onClick = { openEntry(explorer, nav, e) }) }
                    }
                    HomeSection.Recents -> if (showRecents && recents.isNotEmpty()) {
                        item(section.id) {
                            SectionTitle(tx("files_recent")) {
                                M3LabelButton(tx("files_clear"), { explorer.clearRecents() }, kind = M3ButtonKind.Text, height = 40.dp)
                            }
                        }
                        items(recents.take(5), key = { "r" + it.path }) { e -> FileRow(explorer, e, showPlace = true, onClick = { openEntry(explorer, nav, e) }) }
                    }
                    HomeSection.Newest -> if (showNewest && newest.isNotEmpty()) {
                        item(section.id) { SectionTitle(tx("files_newest")) }
                        items(newest, key = { "n" + it.path }) { e -> FileRow(explorer, e, showPlace = true, onClick = { openEntry(explorer, nav, e, newest) }) }
                    }
                }
                item("customize") {
                    Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                        M3LabelButton(tx("files_customize"), { openHomeSettings(nav) }, kind = M3ButtonKind.Text, height = 40.dp)
                    }
                }
            }
        }
    }
}

/** Tiles in lines of [across], the last line keeping the same widths. */
@Composable
private fun <T> TileGrid(all: List<T>, across: Int, tile: @Composable (T, Modifier) -> Unit) {
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (line in all.chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (one in line) tile(one, Modifier.weight(1f))
            repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun VolumeCard(explorer: Explorer, v: Volume, shape: Shape, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dots = nothing
    val used = if (v.total > 0) 1f - v.free.toFloat() / v.total else 0f
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).m3Clickable(onClick, shape = shape),
        shape = shape,
        color = scheme.settingsRowContainerColor(),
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
        Column(Modifier.padding(vertical = 16.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = if (dots) scheme.onSurface else scheme.onSecondaryContainer)
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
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
    val asked = explorer.pick
    if (asked != null) {
        if (asked.multiple) explorer.toggle(e.path) else {
            explorer.pick = null
            answerPick(listOf(e.path))
        }
        return
    }
    explorer.opened(e.path)
    when {
        e.kind == Kind.Image && e.extension !in setOf("tif", "tiff") -> openViewer(nav, e, siblings.filter { it.kind == Kind.Image })
        e.extension == "pdf" -> openPdfViewer(nav, e)
        (e.kind == Kind.Video || e.kind == Kind.Audio) && canPlay -> openPlayer(nav, e, siblings.filter { it.kind == e.kind })
        Documents.reads(e.name) -> openDocument(nav, e)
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
    val pickingOne = explorer.pick?.multiple == false
    val haptic = rememberHaptics()
    val name = at.path.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { "/" }
    val root = remember(at.root) { explorer.volumeList().firstOrNull { it.path == at.root } }
    // At the top of a storage the path below already names it, and its name would be cut here
    val title = if (at.path == at.root) tx("files_app") else name

    var naming by remember { mutableStateOf<String?>(null) } // "folder", "file", "rename", "zip", "extract"
    var confirmTrash by remember { mutableStateOf<List<String>?>(null) }
    val askTrash by settings.collectAsState(FilesPrefs.confirmTrash)
    val left by settings.collectAsState(FilesPrefs.swipeLeft)
    val right by settings.collectAsState(FilesPrefs.swipeRight)
    val tipSeen by settings.collectAsState(FilesPrefs.tipSeen)
    val extractTrash by settings.collectAsState(FilesPrefs.extractTrash)
    fun trash(paths: List<String>) = if (askTrash) confirmTrash = paths else explorer.trash(paths)
    var confirmDelete by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val syncText by settings.collectAsState(FilesPrefs.sync)
    val pair = remember(syncText, at.path) { explorer.syncPairs().firstOrNull { it.local == at.path } }
    // Opening a folder kept online brings it up to date, at most every five minutes
    LaunchedEffect(pair) {
        if (pair != null && explorer.now - (explorer.syncedAt[at.path] ?: 0) > 300_000 && explorer.work == null) {
            explorer.syncedAt[at.path] = explorer.now
            explorer.syncNow(pair)
        }
    }
    var details by remember { mutableStateOf<List<Entry>?>(null) }

    val failed = tx("files_import_failed")
    val done = tx("files_imported")
    val import = rememberImport(at.path) { count ->
        M3Overlay.toast(if (count < 0) failed else done)
        explorer.refresh()
    }
    val previewOn by settings.collectAsState(FilesPrefs.preview)
    var wide by remember { mutableStateOf(false) }
    val pane = wide && previewOn && explorer.pick == null
    var focused by remember(at.path) { mutableStateOf<String?>(null) }
    val shown = entries.firstOrNull { it.path == focused }

    fun click(e: Entry) {
        when {
            selecting -> explorer.toggle(e.path)
            // With the pane open, a first touch shows the file there and a second one opens it, as on a computer
            pane && !e.dir && focused != e.path -> focused = e.path
            else -> openEntry(explorer, nav, e, entries)
        }
    }
    fun long(e: Entry) {
        if (pickingOne) return click(e)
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
            event.key == Key.Delete && picked.isNotEmpty() -> { if (event.isShiftPressed) confirmDelete = true else trash(picked); true }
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
            if (wide) ActionIcon(Icons.Rounded.ViewSidebar, tx("files_preview")) { settings.put(FilesPrefs.preview, !previewOn) }
            ActionIcon(Icons.Rounded.Search, tx("files_search")) { openSearch(nav, null, at.path) }
            FolderMenu(explorer, if (explorer.pick == null) newActions(import) { naming = it } + syncActions(explorer, pair, at.path != at.root) { choosing = true } else emptyList())
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
          val room = maxWidth >= 720.dp
          SideEffect { wide = room }
          Row(Modifier.fillMaxSize()) {
          Column(Modifier.weight(1f).fillMaxHeight()) {
            Breadcrumb(explorer, at, root)
            if (pair != null) SyncLine(pair) { explorer.syncNow(pair) }
            // Said once, to whoever opens a folder for the first time
            if (!tipSeen && entries.isNotEmpty() && explorer.pick == null) Tip(swipe && !grid) { settings.put(FilesPrefs.tipSeen, true) }
            // The names of the columns, which also sort
            if (wide && !grid && entries.isNotEmpty()) ColumnsHeader(explorer)
            fun create() {
                if (selecting || explorer.pick != null) return
                haptic(M3Haptic.Medium)
                creating = true
            }
            Box(Modifier.weight(1f).fillMaxWidth().onRightClick { create() }.pointerInput(selecting) { detectTapGestures(onLongPress = { create() }) }) {
                val bottom = PaddingValues(bottom = LocalBottomBarSpace.current + 16.dp)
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
                                GridItem(e, e.path in explorer.selection || (pane && e.path == focused), Modifier.animateItem().onRightClick { long(e) }, onClick = { click(e) }, onLong = { long(e) })
                            }
                        }
                    }
                    else -> {
                        val state = rememberLazyListState(saved?.first ?: 0, saved?.second ?: 0)
                        LaunchedEffect(state) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { explorer.scrolls[at.path] = it } }
                        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = bottom) {
                            items(entries, key = { it.path }) { e ->
                                Box(Modifier.animateItem().onRightClick { long(e) }) {
                                    val starred = e.path in explorer.decodePaths(favoritesText)
                                    val words = listOf(tx("files_delete"), tx("files_select"), tx(if (starred) "files_unfavorite" else "files_favorite"), tx("files_share"))
                                    // The same swipe as in every app of the suite; each side does what the settings say
                                    val scheme = MaterialTheme.colorScheme
                                    fun action(id: String): Pair<String, SwipeAction>? {
                                        fun soft(label: String, icon: ImageVector, run: () -> Unit) = label to SwipeAction(icon, scheme.primary, scheme.onPrimary, run = run)
                                        return when (SwipeKind.entries.firstOrNull { it.id == id }) {
                                            // With a question first, the row stays until the answer
                                            SwipeKind.Delete -> words[0] to SwipeAction(Icons.Rounded.Delete, scheme.error, scheme.onError, leaves = !askTrash) { trash(listOf(e.path)) }
                                            SwipeKind.Select -> soft(words[1], Icons.Rounded.CheckBox) { long(e) }
                                            SwipeKind.Favorite -> soft(words[2], if (starred) Icons.Rounded.StarOutline else Icons.Rounded.Star) { explorer.toggleFavorite(e.path) }
                                            SwipeKind.Share -> if (canShare && !e.dir) soft(words[3], Icons.Rounded.Share) { if (!shareFiles(listOf(e.path))) M3Overlay.toast(tx("files_no_app")) } else null
                                            else -> null
                                        }
                                    }
                                    val usable = swipe && !selecting && explorer.pick == null
                                    val toStart = if (usable) action(left) else null
                                    val toEnd = if (usable) action(right) else null
                                    // A new row after each change: one that left and could not be deleted comes back
                                    key(explorer.revision) {
                                    SwipeRow(
                                        toEnd?.second, toStart?.second,
                                        Modifier.padding(horizontal = 8.dp, vertical = 2.dp).semantics { customActions = listOfNotNull(toStart, toEnd).map { (label, a) -> CustomAccessibilityAction(label) { a.run(); true } } },
                                        shape = MaterialTheme.shapes.medium,
                                    ) {
                                        FileRow(
                                            explorer, e, selected = e.path in explorer.selection, focused = pane && e.path == focused,
                                            columns = wide, framed = false, onClick = { click(e) }, onLong = { long(e) },
                                        )
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.Center)) { ActionMenu(creating, { creating = false }, newActions(import) { naming = it }) }
            }
            // Over a floating tab bar, the bars of the selection float too
            val floats = NavStyle.floats(NavStyle.resolve(SuiteContainer.instance.settings.collectAsState(Prefs.navStyle).value))
            val card = if (floats) Modifier.padding(horizontal = 12.dp).clip(MaterialTheme.shapes.large) else Modifier
            val bars = Modifier.padding(bottom = LocalBottomBarSpace.current).then(card)
            UndoBar(explorer, if (selecting || explorer.clip != null) Modifier else bars)
            AnimatedVisibility(selecting && explorer.pick == null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                SelectionBar(
                    explorer, selected, entries, favoritesText.let { explorer.decodePaths(it) }, bars,
                    onRename = { naming = "rename" }, onZip = { naming = "zip" }, onExtract = { naming = "extract" }, onOpenText = { openText(nav, it) }, onTrash = ::trash, onDeleteForever = { confirmDelete = true }, onDetails = { details = selected },
                )
            }
            AnimatedVisibility(!selecting && explorer.clip != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                PasteBar(explorer, at.path, bars) { naming = "folder" }
            }
          }
          AnimatedVisibility(pane, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
              PreviewPane(explorer, if (selecting) selected else listOfNotNull(shown), entries, Modifier.width(320.dp).fillMaxHeight().padding(bottom = LocalBottomBarSpace.current)) { openEntry(explorer, nav, it, entries) }
          }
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
        "rename" -> if (selected.size > 1) {
            // Several at once: one name, then a number each
            NameDialog(tx("files_rename"), name, tx("files_rename"), { false }, { naming = null }) {
                naming = null
                explorer.renameAll(selected.map { e -> e.path }, it)
            }
        } else selected.singleOrNull()?.let { e ->
            NameDialog(tx("files_rename"), e.name, tx("files_rename"), { !it.equals(e.name, ignoreCase = true) && taken(it) }, { naming = null }) {
                naming = null
                explorer.selection = emptySet()
                safely {
                    val new = explorer.engine.rename(e.path, it)
                    com.sanobld.suite.files.filesChanged(listOf(e.path, new))
                }
            }
        }
        "zip" -> ArchiveDialog(tx("files_compress"), (selected.singleOrNull()?.name?.substringBeforeLast('.') ?: name) + ".zip", tx("files_compress"), tx("files_zip_trash"), false, { naming = null }) { zip, trashAfter ->
            naming = null
            explorer.compress(selected.map { e -> e.path }, at.path, zip.orEmpty(), trashAfter)
        }
        "extract" -> ArchiveDialog(tx("files_extract"), selected.singleOrNull()?.let { archiveBaseName(it.name) }, tx("files_extract"), tx("files_extract_trash"), extractTrash, { naming = null }) { folder, trashAfter ->
            naming = null
            explorer.extract(selected.map { e -> e.path }, folder, trashAfter)
        }
    }
    confirmTrash?.let { gone ->
        ConfirmDialog(tx("files_delete"), tx("files_trash_confirm", mapOf("count" to "${gone.size}")), tx("files_delete"), onDismiss = { confirmTrash = null }) { explorer.trash(gone) }
    }
    if (confirmDelete) {
        ConfirmDialog(tx("files_delete_forever"), tx("files_delete_forever_s", mapOf("count" to "${explorer.selection.size}")), tx("files_delete"), onDismiss = { confirmDelete = false }) {
            explorer.deleteForever(explorer.selection.toList())
        }
    }
    details?.let { DetailsDialog(explorer, it) { details = null } }
    if (choosing) SyncDialog(explorer, nav, at.path, name) { choosing = false }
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
        ActionIcon(Icons.Rounded.Home, tx("files_home")) { explorer.home() }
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
    focused: Boolean = false,
    columns: Boolean = false,
    framed: Boolean = true,
    onClick: () -> Unit,
    onLong: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val compact by explorer.settings.collectAsState(FilesPrefs.compact)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (framed) 8.dp else 0.dp, vertical = if (framed) 2.dp else 0.dp)
            .m3Clickable(onClick, onLongClick = onLong, shape = MaterialTheme.shapes.medium)
            .background(if (selected) selectedContainerColor() else if (focused) scheme.surfaceContainerHigh else scheme.surface)
            .selectionRing(selected, MaterialTheme.shapes.medium)
            .heightIn(min = if (compact) 48.dp else 64.dp)
            .padding(horizontal = 12.dp, vertical = if (compact) 2.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FileBadge(e, if (compact) 36.dp else 44.dp, selected = selected)
        Column(Modifier.weight(1f)) {
            Text(
                e.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                color = if (e.hidden) scheme.onSurfaceVariant else scheme.onSurface,
            )
            if (!columns) Text(entryDetail(explorer, e, showPlace), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis)
        }
        if (columns) {
            val style = MaterialTheme.typography.bodyMedium
            Text(dateText(e.modified), Modifier.width(DateColumn), style = style, color = scheme.onSurfaceVariant, maxLines = 1)
            Text(typeName(e), Modifier.width(TypeColumn), style = style, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (e.dir) "" else explorer.size(e.size), Modifier.width(SizeColumn), style = style, color = scheme.onSurfaceVariant, maxLines = 1, textAlign = TextAlign.End)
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
            .background(if (selected) selectedContainerColor() else scheme.surface)
            .selectionRing(selected, MaterialTheme.shapes.medium)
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

/** What can be made or brought into the folder. */
@Composable
private fun newActions(onImport: () -> Unit, onPick: (String) -> Unit): List<MenuAction> {
    val words = listOf(tx("files_new_folder"), tx("files_new_file"), tx("files_import"))
    return listOfNotNull(
        MenuAction(words[0], Icons.Rounded.CreateNewFolder) { onPick("folder") },
        MenuAction(words[1], Icons.Rounded.NoteAdd) { onPick("file") },
        if (canImport) MenuAction(words[2], Icons.Rounded.Cloud) { onImport() } else null,
    )
}

@Composable
private fun FolderMenu(explorer: Explorer, create: List<MenuAction>) {
    val settings = explorer.settings
    var open by remember { mutableStateOf(false) }
    val sortId by settings.collectAsState(FilesPrefs.sort)
    val ascending by settings.collectAsState(FilesPrefs.ascending)
    val showHidden by settings.collectAsState(FilesPrefs.showHidden)
    val grid by settings.collectAsState(FilesPrefs.grid)
    val names = mapOf(SortKey.Name to tx("files_sort_name"), SortKey.Date to tx("files_sort_date"), SortKey.Size to tx("files_sort_size"), SortKey.Type to tx("files_sort_type"))
    Box {
        ActionIcon(Icons.Rounded.MoreVert, tx("files_folder_menu")) { open = true }
        ActionMenu(open, { open = false }, buildList {
            addAll(create)
            add(MenuAction(if (grid) tx("files_as_list") else tx("files_as_grid"), if (grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView) { settings.put(FilesPrefs.grid, !grid) })
            for (key in SortKey.entries) {
                val on = sortId == key.id
                val label = names.getValue(key) + if (on) (if (ascending) "  ↑" else "  ↓") else ""
                add(MenuAction(label, Icons.Rounded.Sort, checked = on) {
                    // The same line again turns the order round
                    if (on) settings.put(FilesPrefs.ascending, !ascending) else {
                        settings.put(FilesPrefs.sort, key.id)
                        settings.put(FilesPrefs.ascending, key == SortKey.Name || key == SortKey.Type)
                    }
                })
            }
            add(MenuAction(tx("files_hidden"), if (showHidden) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank) { settings.put(FilesPrefs.showHidden, !showHidden) })
            add(MenuAction(tx("files_refresh"), Icons.Rounded.Refresh) { explorer.refresh() })
        })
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
    onExtract: () -> Unit,
    onOpenText: (Entry) -> Unit,
    onTrash: (List<String>) -> Unit,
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
        BoxWithConstraints(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
          // Lying down, a phone has little height: the count and the buttons share one line
          val wide = maxWidth >= 540.dp
          val count = @Composable { grow: Modifier ->
            Row(grow, verticalAlignment = Alignment.CenterVertically) {
                ActionIcon(Icons.Rounded.Close, tx("files_cancel")) { explorer.selection = emptySet() }
                Text(tx("files_selected", mapOf("count" to "${selected.size}")), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                M3LabelButton(tx("files_select_all"), { explorer.selection = all.map { it.path }.toSet() }, kind = M3ButtonKind.Text, height = 40.dp)
            }
          }
          Column {
            if (!wide) count(Modifier)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (wide) count(Modifier.weight(1f))
                val each = if (wide) Modifier.width(72.dp) else Modifier.weight(1f)
                BarButton(Icons.Rounded.ContentCopy, tx("files_copy"), each) { take(false) }
                BarButton(Icons.AutoMirrored.Rounded.DriveFileMove, tx("files_move"), each) { take(true) }
                BarButton(Icons.Rounded.Delete, tx("files_delete"), each) {
                    // Inside the trash there is nowhere softer to go
                    if (paths.any { explorer.trash.contains(it) }) onDeleteForever() else onTrash(paths)
                }
                if (canShare && selected.none { it.dir }) {
                    BarButton(Icons.Rounded.Share, tx("files_share"), each) { if (!shareFiles(paths)) M3Overlay.toast(tx("files_no_app")) }
                }
                Box(each) {
                    BarButton(Icons.Rounded.MoreVert, tx("files_more"), Modifier.fillMaxWidth()) { more = true }
                    val one = selected.singleOrNull()
                    val starred = paths.all { it in favorites }
                    val words = listOf(tx("files_rename"), tx("files_open_with"), tx("files_extract"), tx("files_copy_path"), tx("files_compress"), tx("files_details"), tx("files_delete_forever"))
                    val star = tx(if (starred) "files_unfavorite" else "files_favorite")
                    val copied = tx("files_path_copied")
                    val noApp = tx("files_no_app")
                    val twice = tx("files_duplicate")
                    val home = tx("files_pin")
                    val invert = tx("files_invert")
                    val between = tx("files_between")
                    val asText = tx("files_as_text")
                    ActionMenu(more, { more = false }, buildList {
                        if (one != null) {
                            add(MenuAction(words[0], Icons.Rounded.DriveFileRenameOutline) { onRename() })
                            if (!one.dir) add(MenuAction(words[1], Icons.AutoMirrored.Rounded.OpenInNew) { if (!openWith(one.path)) M3Overlay.toast(noApp) })
                                                        add(MenuAction(words[3], Icons.Rounded.Link) { M3Overlay.copy(one.path, copied); explorer.selection = emptySet() })
                        }
                        if (selected.size > 1) add(MenuAction(words[0], Icons.Rounded.DriveFileRenameOutline) { onRename() })
                        if (selected.all { !it.dir && canExtract(it.name) }) add(MenuAction(words[2], Icons.Rounded.Unarchive) { onExtract() })
                        add(MenuAction(invert, Icons.Rounded.FlipToBack) { explorer.selection = all.map { it.path }.toSet() - explorer.selection })
                        // Everything from the first picked to the last
                        if (selected.size > 1) add(MenuAction(between, Icons.Rounded.UnfoldMore) {
                            val places = all.indices.filter { all[it].path in explorer.selection }
                            explorer.selection = all.subList(places.first(), places.last() + 1).map { it.path }.toSet()
                        })
                        if (one != null && !one.dir) add(MenuAction(asText, Icons.Rounded.Notes) { explorer.selection = emptySet(); onOpenText(one) })
                        add(MenuAction(twice, Icons.Rounded.FileCopy) { explorer.duplicate(paths) })
                        if (one != null && canPin) add(MenuAction(home, Icons.Rounded.AddToHomeScreen) { explorer.selection = emptySet(); if (!pin(one.path, one.name, one.dir)) M3Overlay.toast(noApp) })
                        add(MenuAction(star, if (starred) Icons.Rounded.StarOutline else Icons.Rounded.Star) {
                            paths.filter { starred || it !in favorites }.forEach(explorer::toggleFavorite)
                            explorer.selection = emptySet()
                        })
                        add(MenuAction(words[4], Icons.Rounded.FolderZip) { onZip() })
                        add(MenuAction(words[5], Icons.Rounded.Info) { onDetails() })
                        add(MenuAction(words[6], Icons.Rounded.DeleteForever) { onDeleteForever() })
                    })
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
            ActionIcon(Icons.Rounded.Close, tx("files_cancel")) { explorer.clip = null }
            val count = "${clip?.paths?.size ?: 0}"
            Text(
                tx(if (clip?.move == true) "files_to_move" else "files_to_copy", mapOf("count" to count)),
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
            )
            ActionIcon(Icons.Rounded.CreateNewFolder, tx("files_new_folder"), onClick = onNewFolder)
            M3LabelButton(tx("files_paste"), { explorer.paste(folder) }, icon = Icons.Rounded.ContentPaste, height = 44.dp)
        }
    }
}

/** How the list is used, in one card. */
@Composable
private fun Tip(swipes: Boolean, onRead: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = MaterialTheme.shapes.large, color = scheme.tertiaryContainer) {
        BoxWithConstraints(Modifier.padding(start = 16.dp, end = 8.dp)) {
            val text = tx(if (swipes) "files_tip_swipe" else "files_tip")
            val ok = tx("files_tip_ok")
            if (maxWidth >= 540.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onTertiaryContainer)
                    M3LabelButton(ok, onRead, kind = M3ButtonKind.Text, height = 40.dp)
                }
            } else {
                Column(Modifier.padding(top = 12.dp)) {
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onTertiaryContainer)
                    M3LabelButton(ok, onRead, Modifier.align(Alignment.End), kind = M3ButtonKind.Text, height = 40.dp)
                }
            }
        }
    }
}
