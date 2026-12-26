package com.sanobld.suite.data

import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.appDataDirectory
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Overlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** The backup of the running app. */
object OwnBackup {
    private fun root(): Path = appDataDirectory().toPath()

    fun write(sink: BufferedSink) {
        val writer = BackupWriter(sink)
        add(writer)
        writer.finish()
    }

    fun add(writer: BackupWriter) {
        val container = SuiteContainer.instance
        Backup.writeApp(writer, container.app.id, container.settings.asMap(), root(), container.app.backup)
    }

    /** True when the backup held this app and it is now restored. The app must then be closed and opened again. */
    suspend fun restore(source: BufferedSource): Boolean {
        val container = SuiteContainer.instance
        val work = root() / "restore-work"
        val fs = FileSystem.SYSTEM
        fs.deleteRecursively(work, mustExist = false)
        try {
            val id = container.app.id
            if (id !in Backup.unpack(source, work) { it == id }) return false
            Backup.stage(work / id, root())
        } finally {
            fs.deleteRecursively(work, mustExist = false)
        }
        Backup.applyPending(container.settings, root(), container.app.backup)
        container.app.backup.onRestored(container)
        container.settings.flush()
        return true
    }
}

/** "horloge-2026-12-26.suitebackup" */
fun backupFileName(what: String): String {
    val today = kotlin.time.Clock.System.now().toString().take(10)
    val safe = what.lowercase().replace(Regex("[^\\p{L}0-9]+"), "-").trim('-')
    return "$safe-$today.${Backup.EXTENSION}"
}

/** Runs a save or a restore off the screen's thread, to the end even if the page is left, then calls [done]. */
fun runBackup(done: (Throwable?) -> Unit, work: suspend () -> Unit) {
    M3Overlay.toast(tx("bk_working"))
    SuiteContainer.instance.appScope.launch {
        val error = try {
            withContext(IoDispatcher) { work() }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            e
        }
        withContext(Dispatchers.Main) { done(error) }
    }
}
