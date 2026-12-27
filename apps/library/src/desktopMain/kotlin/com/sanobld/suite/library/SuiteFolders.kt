package com.sanobld.suite.library

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.data.Backup
import com.sanobld.suite.data.BackupDescriptor
import com.sanobld.suite.data.BackupWriter
import com.sanobld.suite.data.OwnBackup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

/** The data folders of the apps: [all] holds one folder per app, [own] is the one of Librairy. */
internal class SuiteFolders(private val all: Path, private val own: Path, private val fs: FileSystem = FileSystem.SYSTEM) {

    suspend fun save(sink: BufferedSink): SuiteBackupResult {
        val writer = BackupWriter(sink)
        OwnBackup.add(writer)
        val done = mutableListOf("Librairy")
        val left = mutableListOf<String>()
        for (app in Catalog) {
            val folder = all / app.id
            if (!fs.exists(folder / SETTINGS)) continue
            val spec = BackupDescriptor.read(folder, fs)?.spec()
            if (spec == null) {
                left += "${appName(app.id)} (${com.sanobld.suite.core.tx("bk_update_first")})"
                continue
            }
            Backup.writeApp(writer, app.id, settings(folder / SETTINGS), folder, spec, fs)
            done += appName(app.id)
        }
        writer.finish()
        return SuiteBackupResult(false, done, left)
    }

    /** The other apps apply what is put in their folder when they start. */
    suspend fun restore(source: BufferedSource): SuiteBackupResult {
        val work = own / "restore-work"
        fs.deleteRecursively(work, mustExist = false)
        try {
            val ids = Catalog.map { it.id } + "library"
            val found = Backup.unpack(source, work, fs) { it in ids }
            for (app in found - "library") Backup.stage(work / app, all / app, fs)
            if ("library" in found) {
                Backup.stage(work / "library", own, fs)
                val container = com.sanobld.suite.SuiteContainer.instance
                Backup.applyPending(container.settings, own, container.app.backup, fs)
            }
            val others = (found - "library").map(::appName)
            return SuiteBackupResult(true, listOfNotNull("Librairy".takeIf { "library" in found }) + others, emptyList(), reopen = others.isNotEmpty())
        } finally {
            fs.deleteRecursively(work, mustExist = false)
        }
    }

    /** Reads a copy: two programs must not hold the same settings file, and the app may be running. */
    private suspend fun settings(file: Path): Map<String, Any> {
        fs.createDirectories(own)
        val copy = own / "settings-read.preferences_pb"
        fs.copy(file, copy)
        val job = Job()
        try {
            val store = PreferenceDataStoreFactory.createWithPath(scope = CoroutineScope(Dispatchers.IO + job)) { copy.toString().toPath() }
            return store.data.first().asMap().entries.associate { it.key.name to it.value }
        } finally {
            job.cancelAndJoin()
            fs.delete(copy, mustExist = false)
        }
    }

    private companion object {
        const val SETTINGS = "settings.preferences_pb"
    }
}
