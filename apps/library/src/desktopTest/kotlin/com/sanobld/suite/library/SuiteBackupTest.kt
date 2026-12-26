package com.sanobld.suite.library

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.data.Backup
import com.sanobld.suite.data.BackupDescriptor
import com.sanobld.suite.data.BackupSpec
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.StringPref
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SuiteBackupTest {
    private val fs = FileSystem.SYSTEM
    private val temp = Files.createTempDirectory("suite").toString().toPath()

    /** A settings file written then let go, like the one of an app that is closed. */
    private suspend fun settings(path: Path, value: String) {
        val job = Job()
        val store = PreferenceDataStoreFactory.createWithPath(scope = CoroutineScope(Dispatchers.IO + job)) { path }
        store.edit { it[stringPreferencesKey("name")] = value }
        job.cancelAndJoin()
    }

    @Test
    fun everyAppIsSavedAndPutBack() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val store = SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { temp / "own.preferences_pb" }, scope)
        SuiteBootstrap.start(LibraryApp, store, scope)

        val all = temp / "from"
        fs.createDirectories(all / "recorder" / "recordings")
        settings(all / "recorder" / "settings.preferences_pb", "mine")
        BackupDescriptor.write(all / "recorder", BackupSpec(folders = listOf("recordings")))
        fs.write(all / "recorder" / "recordings" / "1.wav") { writeUtf8("sound") }

        val file = Buffer()
        val saved = SuiteFolders(all, all / "library").save(file)
        assertEquals(2, saved.done.size, saved.done.toString())

        val to = temp / "to"
        fs.createDirectories(to / "library")
        val restored = SuiteFolders(to, to / "library").restore(file)
        assertEquals(2, restored.done.size)
        assertTrue(restored.reopen)
        // The recorder applies it when it starts
        assertTrue(Backup.hasPending(to / "recorder"))
        val job = Job()
        val their = SettingsStore.create(
            PreferenceDataStoreFactory.createWithPath(scope = CoroutineScope(Dispatchers.IO + job)) { to / "recorder" / "settings.preferences_pb" },
            CoroutineScope(Dispatchers.IO + job),
        )
        assertTrue(Backup.applyPending(their, to / "recorder", BackupSpec(folders = listOf("recordings"))))
        assertEquals("mine", their.get(StringPref("name")))
        assertEquals("sound", fs.read(to / "recorder" / "recordings" / "1.wav") { readUtf8() })
        assertTrue(SuiteContainer.instance.settings === store)
    }
}
