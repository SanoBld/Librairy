@file:OptIn(ExperimentalResourceApi::class, ExperimentalLayoutApi::class)

package com.sanobld.suite.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.L
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.platformKey
import com.sanobld.suite.core.tx
import com.sanobld.suite.library.resources.Res
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3DialogButtons
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3SearchField
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.components.segmentedGroupShape
import com.sanobld.suite.ui.components.settingsRowContainerColor
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingsNote
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection
import com.sanobld.suite.update.PackageKind
import com.sanobld.suite.update.ReleaseNotes
import com.sanobld.suite.update.UpdatePlatform
import com.sanobld.suite.update.VersionList
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.roundToInt

internal val library = Library()

internal fun displayName(app: CatalogApp): String = StringTable.getOrNull("tx_name_${app.id}") ?: app.fileName

private fun description(app: CatalogApp): String = StringTable.getOrNull("tx_app_${app.id}") ?: app.description

/** "12,3 Mo" in the words of the language. */
internal fun sizeText(bytes: Long): String {
    fun one(value: Double) = ((value * 10).roundToInt() / 10.0).toString().removeSuffix(".0")
    return when {
        bytes >= 1_000_000_000 -> tx("lib_gb", mapOf("n" to one(bytes / 1e9)))
        bytes >= 1_000_000 -> tx("lib_mb", mapOf("n" to one(bytes / 1e6)))
        else -> tx("lib_kb", mapOf("n" to (bytes / 1000).toString()))
    }
}

/** Reads the device and the sources once, and again after a trip to the system installer. */
@Composable
private fun Fresh(state: Library) {
    val visible by AppVisibility.visible.collectAsState()
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        state.readInstalled()
        if (!state.data.value.answered) state.refresh()
    }
}

/** The list every tab of Librairy is made of: centred on wide screens, above the navigation bar. */
@Composable
private fun PageList(content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 760.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

private enum class Show(val key: String) { All("lib_all"), Installed("lib_on_device"), Updates("lib_to_update") }

/** Every app: what it is, whether it is installed, and the button that fits. */
@Composable
fun LibraryPage(state: Library = library) {
    val data by state.data.collectAsState()
    val scope = rememberCoroutineScope()
    var show by rememberSaveable { mutableStateOf(Show.All) }
    Fresh(state)

    val nav = currentNav()
    TabPage("Librairy", actions = {
        IconButton(onClick = { nav.push("suite_backup") { SuiteBackupPage(it) } }) {
            Icon(Icons.Rounded.SettingsBackupRestore, tx("bk_all_title"))
        }
        IconButton(onClick = { scope.launch { state.readInstalled(); state.refresh() } }, enabled = !data.loading) {
            Icon(Icons.Rounded.Refresh, tx("upd_check"))
        }
    }) {
        val updates = data.apps.filter { data.hasUpdate(it) }
        val shown = when (show) {
            Show.All -> data.apps
            Show.Installed -> data.apps.filter { it.id in data.installed }
            Show.Updates -> updates
        }
        PageList {
            item {
                val problem = data.problem
                val text = when {
                    problem != null -> tx(problem)
                    data.loading -> tx("upd_checking")
                    !data.answered -> tx("upd_not_checked")
                    updates.isNotEmpty() -> tx("lib_updates", mapOf("n" to updates.size.toString()))
                    data.releases.values.all { it.isEmpty() } -> tx("upd_nothing")
                    else -> tx("lib_all_latest")
                }
                Text(
                    text,
                    Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Show.entries.forEach { M3Chip(tx(it.key), show == it, { _ -> show = it }) }
                }
            }
            if (shown.isEmpty()) {
                item { SettingsNote(Icons.Rounded.CheckCircle, tx(if (show == Show.Updates) "lib_no_update" else "lib_none"), tone = 1) }
            }
            group(shown.filter { it.inSuite }, "lib_suite", data, state, nav)
            group(shown.filter { !it.inSuite }, "lib_others", data, state, nav)
        }
    }
}

private fun LazyListScope.group(apps: List<CatalogApp>, title: String, data: LibraryData, state: Library, nav: NavController) {
    if (apps.isEmpty()) return
    item(key = title) { GroupTitle(tx(title)) }
    itemsIndexed(apps, key = { _, app -> app.id }) { i, app -> AppRow(app, data, state, nav, i == 0, i == apps.lastIndex) }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** A card of a group, joined to its neighbours like every list of the suite. */
@Composable
private fun Tile(first: Boolean, last: Boolean, highlight: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = segmentedGroupShape(first, last, pressed = false)
    val color = if (highlight) scheme.primaryContainer else scheme.settingsRowContainerColor()
    if (onClick != null) {
        Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = shape, color = color, content = content)
    } else {
        Surface(modifier = Modifier.fillMaxWidth(), shape = shape, color = color, content = content)
    }
}

/** The logo of an app of the suite; the first letter for the others. */
@Composable
private fun Logo(app: CatalogApp, size: Int = 48) {
    val icon by produceState<ImageBitmap?>(null, app.id) {
        value = if (app.added) null else runCatching { Res.readBytes("files/icons/${app.id}.png").decodeToImageBitmap() }.getOrNull()
    }
    val picture = icon
    val scheme = MaterialTheme.colorScheme
    if (picture != null) {
        Image(picture, null, Modifier.size(size.dp).clip(MaterialTheme.shapes.large))
    } else {
        Box(Modifier.size(size.dp).clip(MaterialTheme.shapes.large).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Text(displayName(app).take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = scheme.onSecondaryContainer)
        }
    }
}

/** One line that says where the app stands. */
private fun status(app: CatalogApp, data: LibraryData): Pair<String, Boolean>? {
    val problem = data.appProblems[app.id]
    val latest = data.latest(app)?.version.orEmpty()
    val mine = data.installed[app.id]
    return when {
        problem != null -> tx(problem) to true
        data.hasUpdate(app) -> tx("upd_available", mapOf("v" to latest)) to false
        mine != null -> tx("lib_installed", mapOf("v" to mine)) to false
        // Said only when the source answered: a refusal of GitHub is not a missing file
        app.source.key in data.releases && data.history(app).isEmpty() -> tx("lib_no_file") to false
        else -> null
    }
}

@Composable
private fun AppRow(app: CatalogApp, data: LibraryData, state: Library, nav: NavController, first: Boolean, last: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val update = data.hasUpdate(app)
    Tile(first, last, highlight = update, onClick = { nav.push("app_${app.id}") { AppDetails(it, app.id, state) } }) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(app)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(displayName(app), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = status(app, data)
                    Text(
                        line?.first ?: description(app),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (line?.second == true) scheme.error else scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                MainButton(app, data, state)
            }
            data.progress[app.id]?.let { p ->
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** The one thing to do next: install, update or open. */
@Composable
private fun MainButton(app: CatalogApp, data: LibraryData, state: Library) {
    val mine = data.installed[app.id]
    val update = data.hasUpdate(app)
    val latest = data.latest(app)
    val page = UpdatePlatform.systemKind() == PackageKind.None
    val busy = app.id in data.progress
    when {
        update -> Button(onClick = { state.install(app) }, enabled = !busy) { Text(tx(if (page) "upd_page" else "lib_update")) }
        // Nothing to open when only the download is remembered
        mine != null && app.downloaded.isEmpty() -> OutlinedButton(onClick = { Installed.open(app) }) { Text(tx("lib_open")) }
        mine == null && latest != null -> Button(onClick = { state.install(app) }, enabled = !busy) { Text(tx(if (page) "upd_page" else "lib_install")) }
    }
}

/** Everything about one app, and everything that can be done with it. */
@Composable
internal fun AppDetails(nav: NavController, id: String, state: Library) {
    val data by state.data.collectAsState()
    val scope = rememberCoroutineScope()
    var remove by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    val app = data.apps.firstOrNull { it.id == id }
    Fresh(state)
    if (app == null) {
        LaunchedEffect(Unit) { nav.pop() }
        return
    }
    SettingsPageFrame(nav, displayName(app)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Logo(app, 88)
            if (description(app).isNotEmpty()) Text(description(app), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            status(app, data)?.let { (text, bad) ->
                Text(text, style = MaterialTheme.typography.labelLarge, color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            data.progress[app.id]?.let { p -> LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth()) }
            MainButton(app, data, state)
        }
        if (!app.inSuite && app != LastStats) SettingsNote(Icons.Rounded.Info, tx("lib_trust"))
        val news = data.latest(app)?.notes.orEmpty()
        if (news.isNotBlank()) {
            GroupTitle(tx("upd_notes"))
            Tile(first = true, last = true) { Box(Modifier.padding(16.dp)) { ReleaseNotes(news) } }
        }
        val mine = data.installed[app.id]
        SettingsSection(tx("lib_manage")) {
            if (data.history(app).any { it.version.isNotEmpty() }) {
                row { SettingActionRow(Icons.Rounded.History, tx("upd_history"), onClick = { nav.push("versions_${app.id}") { AppVersions(it, app, state) } }) }
            }
            row { SettingActionRow(Icons.Rounded.Link, tx("lib_source"), subtitle = app.source.pageUrl, onClick = { M3Overlay.openUrl(app.source.pageUrl) }) }
            data.sizes[app.id]?.let { size -> row { SettingActionRow(Icons.Rounded.Storage, tx("lib_size"), subtitle = sizeText(size)) } }
            if (mine != null && Installed.hasDetails && app.packageName.isNotEmpty()) {
                row { SettingActionRow(Icons.Rounded.Info, tx("lib_system"), subtitle = tx("lib_system_s"), onClick = { Installed.details(app) }) }
            }
            if (mine != null && app.downloaded.isEmpty() && Installed.canUninstall(app)) {
                row {
                    SettingActionRow(Icons.Rounded.Delete, tx("lib_uninstall"), danger = true, onClick = {
                        if (Installed.confirmsUninstall) Installed.uninstall(app) else remove = true
                    })
                }
            }
            if (app.added) row { SettingActionRow(Icons.Rounded.PlaylistRemove, tx("lib_forget"), subtitle = tx("lib_forget_s"), danger = true, onClick = { forget = true }) }
        }
    }
    if (remove) {
        Confirm(tx("lib_uninstall"), tx("lib_uninstall_q", mapOf("name" to displayName(app))), { remove = false }) { Installed.uninstall(app) }
    }
    if (forget) {
        Confirm(tx("lib_forget"), tx("lib_forget_q", mapOf("name" to displayName(app))), { forget = false }) { scope.launch { state.forget(app) } }
    }
}

@Composable
private fun Confirm(title: String, text: String, close: () -> Unit, yes: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { M3DialogButtons(L.commonCancel, close, title, { close(); yes() }) },
    )
}

/** Every version of one app that can still be downloaded. */
@Composable
internal fun AppVersions(nav: NavController, app: CatalogApp, state: Library) {
    val data by state.data.collectAsState()
    SettingsPageFrame(nav, displayName(app)) {
        val versions = data.history(app)
        if (versions.isEmpty()) Text(tx("upd_nothing"))
        VersionList(versions, data.installed[app.id], data.progress[app.id], data.appProblems[app.id]) { state.install(app, it) }
    }
}

/** Search on the sites that publish apps, or paste an address, and add what you want to the list. */
@Composable
fun DiscoverPage(state: Library = library) {
    val data by state.data.collectAsState()
    val search by state.search.collectAsState()
    val scope = rememberCoroutineScope()
    // F-Droid only publishes Android apps
    val all = remember {
        listOfNotNull(SourceKind.GitHub, SourceKind.GitLab, SourceKind.Codeberg, SourceKind.FDroid.takeIf { platformKey().startsWith("android") })
    }
    var off by rememberSaveable { mutableStateOf("") }
    val kinds = all.filter { it.name !in off.split(',') }
    Fresh(state)
    TabPage(tx("lib_discover")) {
        PageList {
            item {
                M3SearchField(
                    tx("lib_search_hint"),
                    onChanged = {},
                    initial = search.query,
                    padding = PaddingValues(bottom = 8.dp),
                    onSearch = { q -> scope.launch { state.search(q, kinds) } },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    all.forEach { kind ->
                        M3Chip(kind.label, kind in kinds, { on ->
                            val rest = off.split(',').filter { it.isNotEmpty() && it != kind.name }
                            off = (if (on) rest else rest + kind.name).joinToString(",")
                        })
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            when {
                search.running -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                search.problem != null -> item { Text(tx(search.problem!!), color = MaterialTheme.colorScheme.error) }
                !search.done -> item { EmptyState(Icons.Rounded.Search, tx("lib_discover_title"), tx("lib_discover_s"), Modifier.padding(top = 24.dp)) }
                search.results.isEmpty() -> item { SettingsNote(Icons.Rounded.Search, tx("lib_no_result"), tone = 1) }
            }
            if (search.failed.isNotEmpty() && search.results.isNotEmpty()) {
                item { SettingsNote(Icons.Rounded.Info, tx("lib_failed", mapOf("list" to search.failed.joinToString { it.label })), tone = 1) }
            }
            itemsIndexed(search.results) { i, found ->
                val listed = data.apps.any { it.source.key == found.source.key }
                Tile(i == 0, i == search.results.lastIndex) {
                    Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(found.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val where = listOfNotNull(found.source.kind.label, found.source.ref.takeIf { found.source.kind != SourceKind.Link }, "★ ${found.stars}".takeIf { found.stars > 0 })
                            Text(where.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (found.description.isNotEmpty()) {
                                Text(found.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        IconButton(onClick = { M3Overlay.openUrl(found.source.pageUrl) }) { Icon(Icons.Rounded.Link, tx("lib_source")) }
                        IconButton(onClick = { scope.launch { state.add(found) } }, enabled = !listed) {
                            Icon(if (listed) Icons.Rounded.CheckCircle else Icons.Rounded.Add, tx(if (listed) "lib_added" else "lib_add"))
                        }
                    }
                }
            }
            if (search.results.isNotEmpty()) item { SettingsNote(Icons.Rounded.Info, tx("lib_trust")) }
        }
    }
}

/** What the apps and the downloads take, and what can be freed. */
@Composable
fun StoragePage(state: Library = library) {
    val data by state.data.collectAsState()
    val nav = currentNav()
    Fresh(state)
    TabPage(tx("lib_storage")) {
        val installed = data.apps.filter { it.id in data.installed }.sortedByDescending { data.sizes[it.id] ?: 0 }
        PageList {
            item {
                Tile(first = true, last = true) {
                    Column(Modifier.padding(20.dp)) {
                        Text(sizeText(data.sizes.values.sum()), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                        Text(tx("lib_apps_take", mapOf("n" to installed.size.toString())), style = MaterialTheme.typography.bodyMedium)
                        data.free?.let { Text(tx("lib_free", mapOf("size" to sizeText(it))), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                GroupTitle(tx("lib_downloads"))
                Tile(first = true, last = true) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Download, null)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(sizeText(data.downloads), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(tx("lib_downloads_s"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = { state.clearDownloads() }, enabled = data.downloads > 0 && data.progress.isEmpty()) { Text(tx("lib_clear")) }
                    }
                }
                if (installed.isNotEmpty()) GroupTitle(tx("lib_on_device"))
            }
            itemsIndexed(installed, key = { _, a -> a.id }) { i, app ->
                Tile(i == 0, i == installed.lastIndex, onClick = { nav.push("app_${app.id}") { AppDetails(it, app.id, state) } }) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Logo(app, 40)
                        Spacer(Modifier.width(14.dp))
                        Text(displayName(app), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(data.sizes[app.id]?.let(::sizeText) ?: "—", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
