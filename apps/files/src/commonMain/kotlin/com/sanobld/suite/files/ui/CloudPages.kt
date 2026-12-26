package com.sanobld.suite.files.ui

import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.settings.SettingsSection
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.tx
import com.sanobld.suite.files.Explorer
import com.sanobld.suite.files.Files
import com.sanobld.suite.files.canImport
import com.sanobld.suite.files.canPlay
import com.sanobld.suite.files.clearCloudCache
import com.sanobld.suite.files.cloudCache
import com.sanobld.suite.files.data.Cloud
import com.sanobld.suite.files.data.CloudEntry
import com.sanobld.suite.files.data.CloudKind
import com.sanobld.suite.files.data.Documents
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.Loopback
import com.sanobld.suite.files.data.canSignInGoogle
import com.sanobld.suite.files.data.randomText
import com.sanobld.suite.files.downloadOnline
import com.sanobld.suite.files.openOnline
import com.sanobld.suite.files.openWith
import com.sanobld.suite.files.rememberImport
import com.sanobld.suite.files.uploadOnline
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3BarAction
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingTextRow
import com.sanobld.suite.ui.theme.LocalPageActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath

fun openCloud(nav: NavController, kind: CloudKind) {
    nav.push("files_cloud_${kind.id}") { CloudPage(it, kind) }
}

/** The sign-in of a service until it is done, then its top folder. */
@Composable
private fun CloudPage(nav: NavController, kind: CloudKind) {
    val explorer = Files.explorer
    val cloud = explorer.cloud(kind)
    var connected by remember { mutableStateOf(cloud.connected) }
    // Coming back to the page: the account may have been closed from a folder further down
    val active = LocalPageActive.current
    LaunchedEffect(active) { if (active) connected = cloud.connected }
    if (connected) CloudFolder(nav, cloud, cloud.rootId, kind.title, top = true) { connected = false }
    else CloudSetup(nav, explorer, cloud) { connected = true }
}

@Composable
private fun CloudSetup(nav: NavController, explorer: Explorer, cloud: Cloud, onConnected: () -> Unit) {
    val drive = cloud.kind == CloudKind.Drive
    var id by remember { mutableStateOf(cloud.clientId) }
    var secret by remember { mutableStateOf(cloud.secret) }
    var code by remember { mutableStateOf<com.sanobld.suite.files.data.DeviceCode?>(null) }
    var signing by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val done = tx("files_cl_done")

    fun connect() {
        signing?.cancel()
        code = null
        signing = scope.launch {
            try {
                if (drive) {
                    Loopback().use { server ->
                        val verifier = randomText()
                        val state = randomText()
                        M3Overlay.openUrl(cloud.googlePage(server.address, verifier, state))
                        val back = server.answer(done)
                        // Only the answer to this very request is taken
                        val got = back["code"]
                        if (got == null || back["state"] != state) throw com.sanobld.suite.files.data.CloudException(back["error"] ?: "state")
                        cloud.finishGoogle(got, server.address, verifier)
                    }
                } else {
                    val asked = cloud.startDevice()
                    code = asked
                    cloud.awaitDevice(asked)
                }
                explorer.refresh()
                onConnected()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                M3Overlay.toast(tx("files_error", mapOf("message" to (e.message ?: e.toString()))))
            } finally {
                signing = null
                code = null
            }
        }
    }

    PageScaffold(cloud.kind.title, onBack = { nav.pop() }) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (drive && !canSignInGoogle) {
                Text(tx("files_cl_ios"), style = MaterialTheme.typography.bodyLarge)
                return@Column
            }
            if (cloud.ready) {
                Text(tx("files_cl_one_touch", mapOf("name" to cloud.kind.title)), style = MaterialTheme.typography.bodyLarge)
            } else {
                SelectionContainer { Text(tx(if (drive) "files_cl_google_steps" else "files_cl_ms_steps"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                // Straight to the right page, not to the front door of the console
                M3LabelButton(
                    tx("files_cl_open_console"),
                    { M3Overlay.openUrl(if (drive) "https://console.cloud.google.com/auth/clients/create" else "https://entra.microsoft.com/#view/Microsoft_AAD_RegisteredApps/CreateApplicationBlade") },
                    kind = M3ButtonKind.Tonal, expand = true,
                )
                SettingsSection(cloud.kind.title) {
                    row { SettingTextRow(Icons.Rounded.Key, tx("files_cl_id"), tx("files_cl_missing"), id, { id = it.trim(); cloud.clientId = id }) }
                    if (drive) row { SettingTextRow(Icons.Rounded.Password, tx("files_cl_secret"), tx("files_cl_missing"), secret, { secret = it.trim(); cloud.secret = secret }) }
                }
            }
            val asked = code
            if (asked != null) {
                Text(tx("files_cl_code"), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                SelectionContainer(Modifier.align(Alignment.CenterHorizontally)) { Text(asked.userCode, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary) }
                M3LabelButton(tx("files_cl_copy_open"), { M3Overlay.copy(asked.userCode); M3Overlay.openUrl(asked.url) }, expand = true)
            }
            if (signing != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(tx("files_cl_waiting"), Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
            M3LabelButton(tx("files_cl_connect"), { connect() }, icon = Icons.Rounded.Cloud, expand = true, enabled = id.isNotEmpty() && (!drive || secret.isNotEmpty()))
        }
    }
}

private class CloudListing(val entries: List<CloudEntry>, val error: String? = null)

@Composable
private fun CloudFolder(nav: NavController, cloud: Cloud, folder: String, title: String, top: Boolean = false, onSignedOut: () -> Unit) {
    val explorer = Files.explorer
    var again by remember { mutableIntStateOf(0) }
    val listing by produceState<CloudListing?>(null, folder, again, explorer.revision) {
        value = withContext(IoDispatcher) {
            try {
                CloudListing(cloud.list(folder))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CloudListing(emptyList(), e.message ?: e.toString())
            }
        }
    }
    var naming by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CloudEntry?>(null) }
    var deleting by remember { mutableStateOf<CloudEntry?>(null) }
    var shown by remember { mutableStateOf<String?>(null) }

    // A downloaded file is shown from here, on the thread of the screen
    LaunchedEffect(shown) {
        val path = shown ?: return@LaunchedEffect
        shown = null
        val e = explorer.engine.entry(path) ?: return@LaunchedEffect
        val viewable = e.kind == Kind.Image || e.extension == "pdf" || ((e.kind == Kind.Video || e.kind == Kind.Audio) && canPlay) ||
            Documents.reads(e.name) || (e.kind == Kind.Text && e.size <= 2_000_000)
        if (viewable) openShown(explorer, nav, e, From(copy = true))
        else if (!openWith(path)) M3Overlay.toast(tx("files_no_app"))
    }

    fun change(block: suspend () -> Unit) = explorer.task(cloud.kind.title) { _ -> block() }

    // Files picked with the system are copied aside, sent, then removed
    val staging = remember { "${explorer.cloudCache(cloud)}/send" }
    val import = rememberImport(staging) { count ->
        if (count > 0) {
            val picked = explorer.engine.fs.list(staging.toPath()).map { it.toString() }
            explorer.uploadOnline(cloud, folder, picked) { explorer.engine.fs.deleteRecursively(staging.toPath(), mustExist = false) }
        } else if (count < 0) {
            M3Overlay.toast(tx("files_import_failed"))
        }
    }

    val clip = explorer.clip
    PageScaffold(
        title, onBack = { nav.pop() }, actionCount = if (top) 3 else 2,
        actions = {
            M3BarAction(Icons.Rounded.CreateNewFolder, tx("files_new_folder"), { naming = true })
            M3BarAction(Icons.Rounded.Refresh, tx("files_refresh"), { again++ })
            if (top) M3BarAction(Icons.AutoMirrored.Rounded.Logout, tx("files_cl_disconnect"), {
                cloud.signOut()
                explorer.clearCloudCache(cloud)
                explorer.refresh()
                onSignedOut()
            })
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val list = listing
                when {
                    list == null -> Loading()
                    list.error != null -> EmptyState(Icons.Rounded.Cloud, tx("files_unreadable"), list.error)
                    list.entries.isEmpty() -> EmptyState(iconOf(Kind.Folder, !nothing), tx("files_empty"), "")
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(list.entries, key = { it.id }) { file ->
                            fun open() {
                                if (file.dir) nav.push("files_cloud_${cloud.kind.id}_${file.id}") { CloudFolder(it, cloud, file.id, file.name, onSignedOut = {}) }
                                else explorer.openOnline(cloud, file) { shown = it }
                            }
                            FileRow(explorer, Entry("${cloud.kind.id}:${file.id}", file.name, file.dir, file.size, file.modified), onClick = { open() }, trailing = {
                                var menu by remember { mutableStateOf(false) }
                                Box {
                                    ActionIcon(Icons.Rounded.MoreVert, tx("files_more")) { menu = true }
                                    val words = listOf(tx("files_cl_download"), tx("files_rename"), tx("files_delete"))
                                    ActionMenu(menu, { menu = false }, listOf(
                                        MenuAction(words[0], Icons.Rounded.Download) { explorer.downloadOnline(cloud, file) },
                                        MenuAction(words[1], Icons.Rounded.DriveFileRenameOutline) { renaming = file },
                                        MenuAction(words[2], Icons.Rounded.Delete) { deleting = file },
                                    ))
                                }
                            })
                        }
                    }
                }
            }
            val bottom = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)
            if (clip != null) {
                M3LabelButton(
                    tx("files_cl_upload_here", mapOf("count" to "${clip.paths.size}")),
                    { explorer.uploadOnline(cloud, folder, clip.paths) { explorer.clip = null } },
                    bottom, icon = Icons.Rounded.ContentPaste, expand = true,
                )
            } else if (canImport) {
                M3LabelButton(tx("files_cl_upload"), import, bottom, icon = Icons.Rounded.Upload, expand = true)
            }
        }
    }

    val names = listing?.entries.orEmpty().map { it.name }.toSet()
    if (naming) NameDialog(tx("files_new_folder"), "", tx("files_create"), { it in names }, { naming = false }) { name ->
        naming = false
        change { cloud.createFolder(folder, name) }
    }
    renaming?.let { file ->
        NameDialog(tx("files_rename"), file.name, tx("files_rename"), { it in names && it != file.name }, { renaming = null }) { name ->
            renaming = null
            change { cloud.rename(file, name) }
        }
    }
    deleting?.let { file ->
        ConfirmDialog(tx("files_delete"), tx("files_cl_trash_confirm", mapOf("name" to file.name, "service" to cloud.kind.title)), tx("files_delete"), onDismiss = { deleting = null }) {
            change { cloud.delete(file) }
        }
    }
    if (LocalPageActive.current) WorkHost(explorer)
}
