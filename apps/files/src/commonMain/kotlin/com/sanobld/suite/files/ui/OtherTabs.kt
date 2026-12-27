package com.sanobld.suite.files.ui

import com.sanobld.suite.files.syncPairs
import com.sanobld.suite.files.syncNow
import com.sanobld.suite.files.stopSync
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Sync
import com.sanobld.suite.files.data.CloudKind
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DensitySmall
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Visibility
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.files.SwipeKind
import com.sanobld.suite.ui.settings.SettingHourFormatRow
import com.sanobld.suite.ui.settings.SettingActionRow
import androidx.compose.material.icons.rounded.Apps
import com.sanobld.suite.files.openAppSettings
import com.sanobld.suite.files.canBeDefault
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3ButtonKind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.files.Files
import com.sanobld.suite.files.FilesPrefs
import com.sanobld.suite.files.Volume
import com.sanobld.suite.files.data.Analysis
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.Trashed
import com.sanobld.suite.files.data.analyze
import com.sanobld.suite.files.hasFileAccess
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.LocalNavController
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingChoiceRow
import com.sanobld.suite.ui.settings.ChoiceOption
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.theme.LocalPageActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Where the space goes: by type, the biggest files and folders, copies and empty folders. */
@Composable
fun AnalyzeTab() {
    val explorer = Files.explorer
    IncomingRequests(explorer)
    val nav = LocalNavController.current
    val active = LocalPageActive.current
    var volume by remember { mutableIntStateOf(0) }
    var started by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Analysis?>(null) }
    var seen by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf("big") }
    var confirm by remember { mutableStateOf<Entry?>(null) }
    val disks by produceState(emptyList<Volume>(), explorer.revision, active) {
        value = withContext(IoDispatcher) { if (hasFileAccess()) explorer.volumeList().filter { it.path != "/" } else emptyList() }
    }
    val disk = disks.getOrNull(volume) ?: disks.firstOrNull()

    // Reads everything, so only when asked for
    LaunchedEffect(started, disk?.path) {
        if (started == 0 || disk == null) return@LaunchedEffect
        running = true
        seen = 0
        result = withContext(IoDispatcher) { explorer.engine.analyze(disk.path, { !isActive }) { seen = it } }
        running = false
    }

    TabPage(
        tx("files_tab_space"),
        actions = { if (result != null && !running) ActionIcon(Icons.Rounded.Refresh, tx("files_refresh")) { started++ } },
    ) {
        val found = result
        Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = if (explorer.undo == null) LocalBottomBarSpace.current + 24.dp else 0.dp)) {
            if (disks.size > 1) item("disks") {
                androidx.compose.foundation.layout.FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    disks.forEachIndexed { i, d -> M3Chip(volumeName(d), d == disk, { volume = i; result = null; started = 0 }) }
                }
            }
            if (disk != null && disk.total > 0) item("bar") {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val used = 1f - disk.free.toFloat() / disk.total
                    Text(if (nothing) "${(used * 100).toInt()}%" else "${(used * 100).toInt()} %", style = MaterialTheme.typography.displayLarge)
                    SpaceBar(used, height = 16.dp)
                    Text(tx("files_used_of", mapOf("used" to explorer.size(disk.total - disk.free), "total" to explorer.size(disk.total))), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when {
                running -> item("running") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Loading(Modifier.size(72.dp))
                        Text(tx("files_analyzing", mapOf("count" to "$seen")))
                    }
                }
                found == null -> item("start") {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(tx("files_analyze_s"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        M3LabelButton(tx("files_analyze"), { started++ }, enabled = disk != null)
                    }
                }
                else -> {
                    item("types") {
                        SectionTitle(tx("files_by_type"))
                        val total = found.byKind.values.sum().coerceAtLeast(1)
                        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            for ((kind, bytes) in found.byKind.entries.sortedByDescending { it.value }) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row {
                                        Text(categoryName(kind), Modifier.weight(1f))
                                        Text(explorer.size(bytes), style = MaterialTheme.typography.labelLarge)
                                    }
                                    SpaceBar(bytes.toFloat() / total, height = 8.dp)
                                }
                            }
                        }
                    }
                    item("choose") {
                        androidx.compose.foundation.layout.FlowRow(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((id, label) in listOf("big" to tx("files_biggest"), "folders" to tx("files_folders"), "copies" to tx("files_copies"), "empty" to tx("files_empty_folders"), "old" to tx("files_old"))) {
                                M3Chip(label, section == id, { section = id })
                            }
                        }
                    }
                    fun row(e: Entry, detail: String, key: String) = item(key) {
                        FileRow(
                            explorer, e.copy(size = e.size), showPlace = true,
                            onClick = { if (e.dir) { explorer.open(e.path); nav.selectTab(0) } else openEntry(explorer, nav, e) },
                            trailing = {
                                Text(detail, style = MaterialTheme.typography.labelLarge)
                                ActionIcon(Icons.Rounded.Delete, tx("files_delete")) { confirm = e }
                            },
                        )
                    }
                    fun nothingThere(empty: Boolean) {
                        if (empty) item("none") { Text(tx("files_nothing_here"), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    when (section) {
                        "big" -> {
                            found.largest.forEach { row(it, explorer.size(it.size), "b" + it.path) }
                            nothingThere(found.largest.isEmpty())
                        }
                        "folders" -> {
                            found.folders.forEach { (e, size) -> row(e, explorer.size(size), "d" + e.path) }
                            nothingThere(found.folders.isEmpty())
                        }
                        "copies" -> {
                            found.duplicates.forEachIndexed { i, group ->
                                item("g$i") { SectionTitle(tx("files_copy_group", mapOf("count" to "${group.size}", "size" to explorer.size(group.first().size)))) }
                                group.forEach { row(it, "", "c" + it.path) }
                            }
                            nothingThere(found.duplicates.isEmpty())
                        }
                        "old" -> {
                            found.old.forEach { row(it, explorer.size(it.size), "o" + it.path) }
                            nothingThere(found.old.isEmpty())
                        }
                        else -> {
                            found.emptyFolders.forEach { row(it, "", "e" + it.path) }
                            nothingThere(found.emptyFolders.isEmpty())
                        }
                    }
                }
            }
        }
        UndoBar(explorer, Modifier.padding(bottom = LocalBottomBarSpace.current))
        }
    }
    confirm?.let { e ->
        ConfirmDialog(tx("files_delete"), tx("files_trash_ask", mapOf("name" to e.name)), tx("files_delete"), onDismiss = { confirm = null }) {
            explorer.trash(listOf(e.path))
            // Takes it off the lists without reading everything again
            result = result?.let { r ->
                Analysis(
                    r.byKind, r.largest.filter { it.path != e.path }, r.folders.filter { it.first.path != e.path },
                    r.duplicates.map { g -> g.filter { it.path != e.path } }.filter { it.size > 1 }, r.emptyFolders.filter { it.path != e.path }, r.files,
                    r.old.filter { it.path != e.path },
                )
            }
        }
    }
    if (active) WorkHost(explorer)
}

@Composable
fun TrashTab() {
    val explorer = Files.explorer
    IncomingRequests(explorer)
    val active = LocalPageActive.current
    val days by explorer.settings.collectAsState(FilesPrefs.trashDays)
    val items by produceState<List<Trashed>?>(null, explorer.revision, active) {
        value = withContext(IoDispatcher) { if (hasFileAccess()) explorer.trash.list() else emptyList() }
    }
    var selection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var ask by remember { mutableStateOf<List<Trashed>?>(null) }
    val list = items.orEmpty()
    val picked = list.filter { it.id in selection }
    PlatformBackHandler(active && picked.isNotEmpty()) { selection = emptySet() }

    TabPage(
        tx("files_tab_trash"),
        actions = { if (list.isNotEmpty()) ActionIcon(Icons.Rounded.DeleteForever, tx(if (picked.isEmpty()) "files_empty_trash" else "files_delete_forever")) { ask = picked.ifEmpty { list } } },
    ) {
        Column(Modifier.fillMaxSize()) {
            if (list.isEmpty()) {
                if (items == null) Loading() else EmptyState(Icons.Rounded.Delete, tx("files_trash_empty"), tx("files_trash_empty_s"), Modifier.padding(bottom = LocalBottomBarSpace.current))
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = if (picked.isEmpty()) LocalBottomBarSpace.current + 16.dp else 0.dp)) {
                    item("note") {
                        Text(
                            tx("files_trash_note", mapOf("size" to explorer.size(list.sumOf { it.size }))) + " " +
                                if (days > 0) tx("files_trash_days", mapOf("days" to "$days")) else "",
                            Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(list, key = { it.id }) { t ->
                        val entry = Entry(t.stored(), t.name, t.dir, t.size, t.deletedAt)
                        fun toggle() {
                            selection = if (t.id in selection) selection - t.id else selection + t.id
                        }
                        FileRow(
                            explorer, entry, selected = t.id in selection, onClick = ::toggle, onLong = ::toggle,
                            trailing = { ActionIcon(Icons.Rounded.RestoreFromTrash, tx("files_restore")) { explorer.restore(listOf(t)); selection = selection - t.id } },
                        )
                        Text(
                            explorer.displayPath(t.original), Modifier.padding(start = 84.dp, end = 24.dp), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                        )
                    }
                }
                if (picked.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(16.dp).padding(bottom = LocalBottomBarSpace.current), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        M3LabelButton(tx("files_restore"), { explorer.restore(picked); selection = emptySet() }, Modifier.weight(1f), height = 48.dp)
                        M3LabelButton(tx("files_cancel"), { selection = emptySet() }, kind = M3ButtonKind.Outlined, height = 48.dp)
                    }
                }
            }
        }
    }
    ask?.let { gone ->
        ConfirmDialog(tx("files_delete_forever"), tx("files_delete_forever_s", mapOf("count" to "${gone.size}")), tx("files_delete"), onDismiss = { ask = null }) {
            explorer.purge(gone)
            selection = emptySet()
        }
    }
    if (active) WorkHost(explorer)
}

@Composable
fun FilesSettingsPage(nav: NavController) {
    val explorer = Files.explorer
    val settings = explorer.settings
    val hidden by settings.collectAsState(FilesPrefs.showHidden)
    val foldersFirst by settings.collectAsState(FilesPrefs.foldersFirst)
    val swipe by settings.collectAsState(FilesPrefs.swipe)
    val days by settings.collectAsState(FilesPrefs.trashDays)
    val left by settings.collectAsState(FilesPrefs.swipeLeft)
    val right by settings.collectAsState(FilesPrefs.swipeRight)
    val confirm by settings.collectAsState(FilesPrefs.confirmTrash)
    val extract by settings.collectAsState(FilesPrefs.extractTrash)
    if (LocalPageActive.current) WorkHost(explorer)
    SettingsPageFrame(nav, tx("files_settings")) {
        if (canBeDefault) {
            SettingsSection(tx("files_default")) {
                row { SettingActionRow(Icons.Rounded.Apps, tx("files_default_row"), subtitle = tx("files_default_s"), onClick = ::openAppSettings) }
            }
        }
        SettingsSection(tx("files_s_show")) {
            row { SettingSwitchRow(Icons.Rounded.Visibility, tx("files_hidden"), hidden, { settings.put(FilesPrefs.showHidden, it) }) }
            row { SettingSwitchRow(Icons.Rounded.Folder, tx("files_folders_first"), foldersFirst, { settings.put(FilesPrefs.foldersFirst, it) }) }
            row {
                val compact by settings.collectAsState(FilesPrefs.compact)
                SettingSwitchRow(Icons.Rounded.DensitySmall, tx("files_compact"), compact, { settings.put(FilesPrefs.compact, it) })
            }
            row { SettingHourFormatRow { explorer.refresh() } }
        }
        SettingsSection(tx("files_cl_title")) {
            for (kind in CloudKind.entries) row {
                val connected = remember(explorer.revision) { explorer.cloud(kind).connected }
                SettingActionRow(
                    Icons.Rounded.Cloud, kind.title,
                    subtitle = tx(if (connected) "files_cl_connected" else "files_cl_add"),
                    onClick = { openCloud(nav, kind) },
                )
            }
        }
        val syncText by settings.collectAsState(FilesPrefs.sync)
        val pairs = remember(syncText) { explorer.syncPairs() }
        if (pairs.isNotEmpty()) SettingsSection(tx("files_sync_title")) {
            for (pair in pairs) row {
                val stop = tx("files_sync_stop")
                SettingActionRow(
                    Icons.Rounded.Sync, pair.local.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\'),
                    subtitle = pair.kind.title + "  ·  " + explorer.displayPath(pair.local),
                    onClick = { explorer.syncNow(pair) },
                    trailing = { ActionIcon(Icons.Rounded.Close, stop) { explorer.stopSync(pair) } },
                )
            }
        }
        SettingsSection(tx("files_s_home")) {
            row { SettingActionRow(Icons.Rounded.Dashboard, tx("files_customize"), subtitle = tx("files_customize_s"), onClick = { openHomeSettings(nav) }) }
        }
        SettingsSection(tx("files_s_gestures")) {
            row { SettingSwitchRow(Icons.Rounded.Swipe, tx("files_swipe"), swipe, { settings.put(FilesPrefs.swipe, it) }) }
            if (swipe) {
                for ((pref, label, value) in listOf(
                    Triple(FilesPrefs.swipeLeft, "files_swipe_to_left", left),
                    Triple(FilesPrefs.swipeRight, "files_swipe_to_right", right),
                )) row {
                    val options = listOf(
                        ChoiceOption(SwipeKind.Delete.id, tx("files_delete")),
                        ChoiceOption(SwipeKind.Select.id, tx("files_select")),
                        ChoiceOption(SwipeKind.Favorite.id, tx("files_favorite")),
                        ChoiceOption(SwipeKind.Share.id, tx("files_share")),
                        ChoiceOption(SwipeKind.None.id, tx("files_nothing")),
                    )
                    SettingChoiceRow(Icons.Rounded.Swipe, tx(label), options, value, { settings.put(pref, it) })
                }
            }
        }
        SettingsSection(tx("files_s_files")) {
            row { SettingSwitchRow(Icons.Rounded.Delete, tx("files_confirm_trash"), confirm, { settings.put(FilesPrefs.confirmTrash, it) }) }
            row { SettingSwitchRow(Icons.Rounded.Unarchive, tx("files_extract_trash"), extract, { settings.put(FilesPrefs.extractTrash, it) }) }
            row {
                SettingChoiceRow(
                    Icons.Rounded.RestoreFromTrash, tx("files_trash_keep"),
                    listOf(7, 30, 90, 0).map { ChoiceOption("$it", if (it == 0) tx("files_forever") else tx("files_days", mapOf("days" to "$it"))) },
                    "$days", { settings.put(FilesPrefs.trashDays, it.toInt()) },
                )
            }
        }
        // Computers: the keys are listed, for they cannot be guessed
        if (PlatformCaps.name !in setOf("android", "ios")) {
            SettingsSection(tx("files_s_keys")) {
                for ((keys, label) in listOf(
                    "Ctrl/⌘ + C, X, V" to "files_keys_clip", "Ctrl/⌘ + A" to "files_select_all", "Ctrl/⌘ + F" to "files_search",
                    "Ctrl/⌘ + Shift + N" to "files_new_folder", "F2" to "files_rename", "Delete, Shift + Delete" to "files_delete",
                    "Backspace" to "files_keys_up", "F5" to "files_refresh",
                )) row { SettingActionRow(Icons.Rounded.Keyboard, tx(label), subtitle = keys, trailing = {}) }
            }
        }
    }
}
