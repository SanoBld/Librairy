package com.sanobld.suite.files

import android.graphics.drawable.Icon
import android.content.pm.ShortcutManager
import android.content.pm.ShortcutInfo
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.content.FileProvider
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.core.IoDispatcher
import kotlinx.coroutines.withContext
import java.io.File

@Composable
actual fun Immersive(hidden: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    val controller = remember(window) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(controller) {
        val status = controller.isAppearanceLightStatusBars
        val navigation = controller.isAppearanceLightNavigationBars
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars = status
            controller.isAppearanceLightNavigationBars = navigation
        }
    }
    LaunchedEffect(hidden) {
        // White icons: what is behind them is black
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        if (hidden) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

private const val HANDLED = "suite.files.handled"

/** What the shortcuts of the home screen send back. */
internal const val OPEN = "com.sanobld.suite.files.OPEN"
internal const val OPEN_PATH = "path"

private fun shortcut(path: String, label: String): ShortcutInfo {
    val app = AndroidPlatform.app
    val start = app.packageManager.getLaunchIntentForPackage(app.packageName)!!
    val intent = Intent(OPEN).setComponent(start.component).putExtra(OPEN_PATH, path)
    return ShortcutInfo.Builder(app, path)
        .setShortLabel(label.ifBlank { File(path).name.ifBlank { "/" } })
        .setIcon(Icon.createWithResource(app, app.applicationInfo.icon))
        .setIntent(intent)
        .build()
}

actual val canPin: Boolean
    get() = AndroidPlatform.app.getSystemService(ShortcutManager::class.java)?.isRequestPinShortcutSupported == true

actual fun pin(path: String, label: String, dir: Boolean): Boolean = runCatching {
    AndroidPlatform.app.getSystemService(ShortcutManager::class.java).requestPinShortcut(shortcut(path, label), null)
}.getOrDefault(false)

actual fun publishShortcuts(folders: List<Pair<String, String>>) {
    runCatching {
        val manager = AndroidPlatform.app.getSystemService(ShortcutManager::class.java)
        manager.dynamicShortcuts = folders.take(manager.maxShortcutCountPerActivity.coerceAtMost(4)).map { (path, label) -> shortcut(path, label) }
    }
}

@Composable
actual fun ReceiveRequests(onRequest: (Request) -> Unit) {
    val activity = LocalView.current.context as? ComponentActivity ?: return
    val latest by rememberUpdatedState(onRequest)
    var intent by remember(activity) { mutableStateOf(activity.intent) }
    DisposableEffect(activity) {
        val listener = Consumer<Intent> { activity.intent = it; intent = it }
        activity.addOnNewIntentListener(listener)
        onDispose { activity.removeOnNewIntentListener(listener) }
    }
    LaunchedEffect(intent) {
        val asked = intent ?: return@LaunchedEffect
        if (asked.getBooleanExtra(HANDLED, false) || asked.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return@LaunchedEffect
        // Marked before anything is read: the other tabs listen too and must not take it a second time
        asked.putExtra(HANDLED, true)
        val request = withContext(IoDispatcher) { runCatching { read(asked) }.getOrNull() }
        if (request is Request.Pick) activity.lifecycle.addObserver(LifecycleEventObserver { _, event ->
            // Left without choosing: the files are no longer asked for
            if (event == Lifecycle.Event.ON_DESTROY) Files.explorer.pick = null
        })
        request?.let(latest)
    }
}

internal fun read(intent: Intent): Request? {
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
    return when (intent.action) {
        OPEN -> intent.getStringExtra(OPEN_PATH)?.let { path ->
            when {
                File(path).isDirectory -> Request.Browse(path)
                File(path).isFile -> Request.Show(path, copy = false)
                else -> null
            }
        }
        Intent.ACTION_GET_CONTENT -> Request.Pick(intent.type ?: "*/*", intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        DownloadManager.ACTION_VIEW_DOWNLOADS -> Request.Browse(downloads)
        Intent.ACTION_VIEW -> {
            val uri = intent.data
            when {
                intent.type in setOf(DocumentsContract.Document.MIME_TYPE_DIR, "resource/folder", "inode/directory") -> Request.Browse(folderOf(uri) ?: downloads)
                uri == null -> null
                else -> fileOf(uri, intent.type)
            }
        }
        else -> null
    }
}

/** "primary:Download/x" of the documents of Android, or a plain path. */
private fun folderOf(uri: Uri?): String? {
    if (uri == null) return null
    if (uri.scheme == "file") return uri.path?.takeIf { File(it).isDirectory }
    val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrElse { runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() } ?: return null
    val storage = id.substringBefore(':')
    @Suppress("DEPRECATION")
    val top = if (storage == "primary") Environment.getExternalStorageDirectory().absolutePath else "/storage/$storage"
    return File(top, id.substringAfter(':', "")).takeIf { it.isDirectory }?.absolutePath
}

/** The file itself when it can be read where it is, else a copy of what the other app lends. */
private fun fileOf(uri: Uri, type: String?): Request.Show? {
    val app = AndroidPlatform.app
    if (uri.scheme == "file") {
        val path = uri.path ?: return null
        if (File(path).isFile && File(path).canRead()) return Request.Show(path, copy = false)
    }
    var name: String? = null
    var real: String? = null
    runCatching {
        app.contentResolver.query(uri, null, null, null, null)?.use {
            if (it.moveToFirst()) {
                it.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { i -> i >= 0 }?.let { i -> name = it.getString(i) }
                it.getColumnIndex("_data").takeIf { i -> i >= 0 }?.let { i -> real = it.getString(i) }
            }
        }
    }
    real?.let { if (File(it).isFile && File(it).canRead()) return Request.Show(it, copy = false) }
    // The name comes from the other app: only its last part is kept
    var safe = (name ?: uri.lastPathSegment ?: "file").substringAfterLast('/').substringAfterLast('\\').trim('.').ifBlank { "file" }.takeLast(120)
    if ('.' !in safe) MimeTypeMap.getSingleton().getExtensionFromMimeType(type ?: app.contentResolver.getType(uri))?.let { safe += ".$it" }
    val folder = File(app.cacheDir, "opened").apply { deleteRecursively(); mkdirs() }
    val copy = File(folder, safe)
    app.contentResolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } } ?: return null
    return Request.Show(copy.absolutePath, copy = true)
}

actual fun leave() {
    AndroidPlatform.activity?.finish()
}

actual fun answerPick(paths: List<String>) {
    val activity = AndroidPlatform.activity ?: return
    if (paths.isEmpty()) {
        activity.setResult(Activity.RESULT_CANCELED)
    } else {
        val uris = paths.map { FileProvider.getUriForFile(activity, activity.packageName + ".files", File(it)) }
        val answer = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        answer.data = uris.first()
        answer.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        activity.setResult(Activity.RESULT_OK, answer)
    }
    activity.finish()
}
