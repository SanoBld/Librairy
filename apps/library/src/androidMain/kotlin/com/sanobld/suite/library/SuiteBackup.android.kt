package com.sanobld.suite.library

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BackupLink
import com.sanobld.suite.data.BadBackup
import com.sanobld.suite.data.Backup
import com.sanobld.suite.data.BackupWriter
import com.sanobld.suite.data.OwnBackup
import com.sanobld.suite.data.backupFileName
import com.sanobld.suite.data.rememberBackupOpener
import com.sanobld.suite.data.rememberBackupSaver
import com.sanobld.suite.data.runBackup
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import okio.buffer
import okio.use
import java.io.File

/** The apps are asked one after the other: each one shows its own question. Kept here across screen rotations. */
private class Run(val restore: Boolean, val queue: List<CatalogApp>, val done: List<String> = emptyList(), val left: List<String> = emptyList(), val asked: Boolean = false) {
    fun next(done: String? = null, left: String? = null) =
        Run(restore, queue.drop(1), if (done == null) this.done else this.done + done, if (left == null) this.left else this.left + left)

    fun asked() = Run(restore, queue, done, left, asked = true)
}

private const val TAG = "SuiteBackup"

private var run by mutableStateOf<Run?>(null)

/** The save being written, and what a restore found in its file. Outside the page, which is drawn again meanwhile. */
private var saved: Run? = null
private var found = emptySet<String>()
private var missing = emptyList<String>()

private val folder: File get() = File(AndroidPlatform.app.cacheDir, "backup")
private fun part(id: String) = File(folder, "$id.part")

/** Nothing of the other apps stays behind in the cache. */
private fun clean() {
    folder.deleteRecursively()
}

private fun request(app: CatalogApp, restore: Boolean) = Intent(if (restore) BackupLink.RESTORE else BackupLink.SAVE).setPackage(app.packageName)

/** An app installed before backups existed does not answer. */
private fun answers(app: CatalogApp) = AndroidPlatform.app.packageManager.resolveActivity(request(app, false), 0) != null

private fun left(id: String, why: String) = "${appName(id)} (${tx(why)})"

@Composable
actual fun rememberSuiteBackup(done: (result: SuiteBackupResult?, problem: String?) -> Unit): SuiteBackupActions? {
    val latestDone by rememberUpdatedState(done)

    fun end(result: SuiteBackupResult?, problem: String? = null) {
        run = null
        clean()
        latestDone(result, problem)
    }

    fun problemOf(error: Throwable) = tx(if (error is BadBackup) "bk_bad_file" else "bk_failed")

    // Save, last step: every part goes into the file the person chooses
    val save = rememberBackupSaver({ sink ->
        val writer = BackupWriter(sink)
        OwnBackup.add(writer)
        folder.listFiles().orEmpty().filter { it.name.endsWith(".part") }.sorted().forEach { file ->
            val id = file.name.removeSuffix(".part")
            FileSystem.SYSTEM.source(file.toOkioPath()).buffer().use { Backup.append(writer, it, id) }
        }
        writer.finish()
    }) { error ->
        val state = saved
        end(state?.let { SuiteBackupResult(false, listOf("Librairy") + it.done.map(::appName), it.left) }, error?.let(::problemOf))
    }

    // Restore, first step: the file is cut into one part per app
    val open = rememberBackupOpener({ source ->
        clean()
        val ids = Catalog.map { it.id } + "library"
        val files = Backup.split(source, folder.toOkioPath(), accept = { it in ids })
        found = files.keys
        missing = found.filter { id -> id != "library" && Catalog.first { it.id == id }.let { Installed.version(it) == null || !answers(it) } }
    }) { error ->
        if (error != null) {
            end(null, problemOf(error))
        } else {
            val apps = Catalog.filter { it.id in found && it.id !in missing }
            val skipped = missing.map { id -> left(id, if (Installed.version(Catalog.first { it.id == id }) == null) "bk_install_first" else "bk_update_first") }
            run = Run(true, apps, left = skipped)
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { answer ->
        val state = run ?: return@rememberLauncherForActivityResult
        val app = state.queue.firstOrNull() ?: return@rememberLauncherForActivityResult
        val ok = answer.resultCode == Activity.RESULT_OK && (state.restore || part(app.id).length() > 0)
        if (!ok) part(app.id).delete()
        run = when {
            ok -> state.next(done = app.id)
            answer.resultCode == BackupLink.RESULT_BUSY -> state.next(left = "${appName(app.id)} (${tx("bk_busy")})")
            else -> state.next(left = appName(app.id))
        }
    }

    val current = run
    LaunchedEffect(current) {
        if (current == null || current.asked) return@LaunchedEffect
        val app = current.queue.firstOrNull()
        if (app != null) {
            run = current.asked()
            try {
                folder.mkdirs()
                val file = part(app.id)
                if (!current.restore) file.writeBytes(ByteArray(0))
                val uri = FileProvider.getUriForFile(AndroidPlatform.app, BackupLink.authority(AndroidPlatform.app.packageName), file)
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or if (current.restore) 0 else Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                // In the clip data, not as the data of the intent: Android would then match it against the filter
                val intent = request(app, current.restore).addFlags(flags)
                intent.clipData = ClipData.newRawUri(null, uri)
                ask.launch(intent)
            } catch (e: Exception) {
                Log.w(TAG, "cannot ask ${app.id}", e)
                run = current.next(left = appName(app.id))
            }
        } else if (current.restore) {
            // Librairy's own settings last: restoring them does not close it
            val own = part("library")
            if (!own.exists()) {
                end(SuiteBackupResult(true, current.done.map(::appName), current.left))
            } else {
                run = null
                runBackup({ error ->
                    end(SuiteBackupResult(true, current.done.map(::appName) + listOfNotNull("Librairy".takeIf { error == null }), current.left))
                }) { FileSystem.SYSTEM.source(own.toOkioPath()).buffer().use { OwnBackup.restore(it) } }
            }
        } else {
            saved = current
            run = null
            save(backupFileName("librairy"))
        }
    }

    return SuiteBackupActions(tx("bk_all_note_android")) { restore ->
        if (restore) {
            open()
        } else {
            clean()
            folder.mkdirs()
            val installed = Catalog.filter { Installed.version(it) != null }
            val (able, old) = installed.partition(::answers)
            Log.i(TAG, "saving ${able.map { it.id }}, to update first ${old.map { it.id }}")
            run = Run(false, able, left = old.map { left(it.id, "bk_update_first") })
        }
    }
}
