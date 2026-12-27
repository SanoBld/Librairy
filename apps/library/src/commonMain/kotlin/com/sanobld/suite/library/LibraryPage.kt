@file:OptIn(ExperimentalResourceApi::class)

package com.sanobld.suite.library

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.platformKey
import com.sanobld.suite.core.tx
import com.sanobld.suite.library.resources.Res
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.components.segmentedGroupShape
import com.sanobld.suite.ui.components.settingsRowContainerColor
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.update.Releases
import com.sanobld.suite.update.VersionList
import com.sanobld.suite.update.PackageKind
import com.sanobld.suite.update.UpdatePlatform
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

private val library = Library()

/** Every app of the suite: what it is, whether it is installed, and the button that fits. */
@Composable
fun LibraryPage(state: Library = library) {
    val data by state.data.collectAsState()
    val scope = rememberCoroutineScope()
    val visible by AppVisibility.visible.collectAsState()
    // Coming back from the system installer: what is installed has changed
    LaunchedEffect(visible) { if (visible) state.readInstalled() }
    LaunchedEffect(Unit) { if (!state.data.value.answered) state.refresh() }

    val nav = currentNav()
    TabPage("Librairy", actions = {
        IconButton(onClick = { nav.push("suite_backup") { SuiteBackupPage(it) } }) {
            Icon(Icons.Rounded.SettingsBackupRestore, tx("bk_all_title"))
        }
        IconButton(onClick = { scope.launch { state.readInstalled(); state.refresh() } }, enabled = !data.loading) {
            Icon(Icons.Rounded.Refresh, tx("upd_check"))
        }
    }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + LocalBottomBarSpace.current),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    val updates = Catalog.count { data.hasUpdate(it) }
                    val problem = data.problem
                    val text = when {
                        problem != null -> tx(problem)
                        data.loading -> tx("upd_checking")
                        !data.answered -> tx("upd_not_checked")
                        data.latest == null -> tx("upd_nothing")
                        updates > 0 -> tx("lib_updates", mapOf("n" to updates.toString()))
                        else -> tx("lib_latest", mapOf("v" to data.latest!!.version))
                    }
                    Text(
                        text,
                        Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                itemsIndexed(Catalog, key = { _, app -> app.id }) { i, app -> AppCard(app, data, state, i == 0, i == Catalog.lastIndex) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppCard(app: CatalogApp, data: LibraryData, state: Library, first: Boolean, last: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val icon by produceState<ImageBitmap?>(null, app.id) {
        value = runCatching { Res.readBytes("files/icons/${app.id}.png").decodeToImageBitmap() }.getOrNull()
    }
    val nav = currentNav()
    val mine = data.installed[app.id]
    val update = data.hasUpdate(app)
    Card(
        Modifier.fillMaxWidth(),
        // Grouped like every list of the suite
        shape = segmentedGroupShape(first, last, pressed = false),
        colors = CardDefaults.cardColors(containerColor = if (update) scheme.primaryContainer else scheme.settingsRowContainerColor()),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val picture = icon
                if (picture != null) Image(picture, null, Modifier.size(56.dp).clip(MaterialTheme.shapes.large)) else Spacer(Modifier.size(56.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(StringTable.getOrNull("tx_name_${app.id}") ?: app.fileName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        StringTable.getOrNull("tx_app_${app.id}") ?: app.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    val problem = data.appProblems[app.id]
                    val line = when {
                        problem != null -> tx(problem)
                        update -> tx("upd_available", mapOf("v" to data.latest!!.version))
                        mine != null -> tx("lib_installed", mapOf("v" to mine))
                        else -> null
                    }
                    if (line != null) {
                        Text(line, style = MaterialTheme.typography.labelMedium, color = if (problem != null) scheme.error else scheme.primary)
                    }
                }
            }
            val progress = data.progress[app.id]
            if (progress != null) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            } else {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    val latest = data.latest
                    if (data.history.isNotEmpty()) TextButton(onClick = { nav.push("versions_${app.id}") { AppVersions(it, app, state) } }) { Text(tx("upd_history")) }
                    if (mine != null && Installed.canUninstall) TextButton(onClick = { Installed.uninstall(app) }) { Text(tx("lib_uninstall")) }
                    if (mine != null) OutlinedButton(onClick = { Installed.open(app) }) { Text(tx("lib_open")) }
                    if (latest != null && (mine == null || update)) {
                        val label = when {
                            UpdatePlatform.systemKind() == PackageKind.None -> "upd_page"
                            update -> "lib_update"
                            else -> "lib_install"
                        }
                        Button(onClick = { state.install(app) }) { Text(tx(label)) }
                    }
                }
            }
        }
    }
}

/** Every version of one app that can still be downloaded. */
@Composable
internal fun AppVersions(nav: NavController, app: CatalogApp, state: Library) {
    val data by state.data.collectAsState()
    val name = StringTable.getOrNull("tx_name_${app.id}") ?: app.fileName
    SettingsPageFrame(nav, name) {
        val versions = Releases.history(data.history, app.fileName, platformKey(), UpdatePlatform.systemKind())
        if (versions.isEmpty()) Text(tx("upd_nothing"))
        VersionList(versions, data.installed[app.id], data.progress[app.id], data.appProblems[app.id]) { state.install(app, it) }
    }
}
