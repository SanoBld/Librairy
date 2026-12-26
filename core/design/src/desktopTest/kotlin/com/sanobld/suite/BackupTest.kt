package com.sanobld.suite

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.data.BadBackup
import com.sanobld.suite.data.Backup
import com.sanobld.suite.data.BackupSpec
import com.sanobld.suite.data.BackupWriter
import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.DoublePref
import com.sanobld.suite.data.IntPref
import com.sanobld.suite.data.ListPref
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.StringPref
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupTest {
    private val fs = FileSystem.SYSTEM
    private val temp = Files.createTempDirectory("backup").toString().toPath()
    private val spec = BackupSpec(folders = listOf("recordings"), exclude = setOf("app_offline_areas"))

    private fun store(name: String): SettingsStore = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { temp / "$name.preferences_pb" }, scope)
    }

    private fun file(path: Path, text: String) {
        fs.createDirectories(path.parent!!)
        fs.write(path) { writeUtf8(text) }
    }

    private fun read(path: Path) = fs.read(path) { readUtf8() }

    private fun backup(app: String, values: Map<String, Any>, root: Path): ByteArray {
        val buffer = Buffer()
        val writer = BackupWriter(buffer)
        Backup.writeApp(writer, app, values, root, spec)
        writer.finish()
        return buffer.readByteArray()
    }

    @Test
    fun savedDataComesBackOnAnotherInstall() = runBlocking {
        val old = temp / "old"
        val before = store("before")
        before.put(StringPref("app_text"), "héllo")
        before.put(BoolPref("app_on"), true)
        before.put(IntPref("app_count"), 7)
        before.put(DoublePref("app_scale"), 1.25)
        before.put(ListPref("app_places"), listOf("a", "b"))
        before.put(StringPref("maps_traffic_key"), "private")
        before.put(StringPref("cloud_refresh_token"), "private")
        before.put(StringPref("app_offline_areas"), "lyon")
        before.flush()
        file(old / "recordings" / "1.wav", "sound")
        file(old / "recordings" / "sub" / "2.json", "{}")
        file(old / "recordings" / "3.part", "half")
        file(old / "cloud.json", "token")
        val bytes = backup("app", before.asMap(), old)
        assertFalse("private" in bytes.decodeToString())
        assertFalse("token" in bytes.decodeToString())

        val new = temp / "new"
        val after = store("after")
        after.put(StringPref("app_text"), "default")
        after.put(StringPref("app_gone"), "set after the backup")
        after.put(StringPref("maps_traffic_key"), "kept")
        file(new / "recordings" / "9.wav", "newer")

        Backup.unpack(Buffer().write(bytes), temp / "work")
        Backup.stage(temp / "work" / "app", new)
        assertTrue(Backup.applyPending(after, new, spec))

        assertEquals("héllo", after.get(StringPref("app_text")))
        assertEquals(true, after.get(BoolPref("app_on")))
        assertEquals(7, after.get(IntPref("app_count")))
        assertEquals(1.25, after.get(DoublePref("app_scale")))
        assertEquals(listOf("a", "b"), after.get(ListPref("app_places")))
        assertEquals("kept", after.get(StringPref("maps_traffic_key")))
        assertFalse(after.contains(StringPref("app_gone")))
        assertEquals("sound", read(new / "recordings" / "1.wav"))
        assertEquals("{}", read(new / "recordings" / "sub" / "2.json"))
        assertEquals("newer", read(new / "recordings" / "9.wav"))
        assertFalse(fs.exists(new / "recordings" / "3.part"))
        assertFalse(fs.exists(new / "cloud.json"))
        // Once only
        assertFalse(Backup.applyPending(after, new, spec))
    }

    @Test
    fun aBackupOfSeveralAppsIsCutInOnePerApp() {
        val root = temp / "root"
        file(root / "recordings" / "1.wav", "sound")
        val buffer = Buffer()
        val writer = BackupWriter(buffer)
        Backup.writeApp(writer, "recorder", mapOf("a" to "1"), root, spec)
        Backup.writeApp(writer, "clock", mapOf("b" to "2"), root, BackupSpec())
        writer.finish()

        val parts = Backup.split(buffer, temp / "parts", accept = { it != "unknown" })
        assertEquals(setOf("recorder", "clock"), parts.keys)
        val clock = fs.read(parts.getValue("clock")) { readByteArray() }.decodeToString()
        assertFalse("sound" in clock)

        // An app cannot slip data of another one into the whole backup
        val whole = Buffer()
        val joined = BackupWriter(whole)
        fs.read(parts.getValue("recorder")) { Backup.append(joined, this, "clock") }
        joined.finish()
        assertEquals(emptySet(), Backup.unpack(whole, temp / "nothing"))
    }

    @Test
    fun aWrongOrHostileFileIsRefused() {
        assertFailsWith<BadBackup> { Backup.unpack(Buffer().writeUtf8("PK not a backup"), temp / "a") }
        for (name in listOf("app/files/recordings/../../x", "app/files/recordings//x", "../app/settings.json", "app/other", "app/files/x")) {
            val buffer = Buffer()
            val writer = BackupWriter(buffer)
            writer.entry(name, 1, Buffer().writeUtf8("x"))
            writer.finish()
            assertFailsWith<BadBackup>(name) { Backup.unpack(buffer, temp / "b") }
        }
        // A file cut short
        file(temp / "r" / "recordings" / "1.wav", "sound")
        val whole = backup("app", emptyMap(), temp / "r")
        assertFailsWith<java.io.IOException> { Backup.unpack(Buffer().write(whole, 0, whole.size - 6), temp / "c") }
    }

    @Test
    fun aFolderThatIsNotDeclaredIsNotWritten() = runBlocking {
        val buffer = Buffer()
        val writer = BackupWriter(buffer)
        writer.entry("app/settings.json", 2, Buffer().writeUtf8("{}"))
        writer.entry("app/files/datastore/settings.preferences_pb", 1, Buffer().writeUtf8("x"))
        writer.finish()
        Backup.unpack(buffer, temp / "work")
        Backup.stage(temp / "work" / "app", temp / "to")
        Backup.applyPending(store("s"), temp / "to", spec)
        assertFalse(fs.exists(temp / "to" / "datastore"))
    }
}
