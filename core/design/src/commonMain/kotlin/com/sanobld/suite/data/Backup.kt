package com.sanobld.suite.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.sanobld.suite.SuiteContainer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/**
 * What an app puts in a backup, on top of its settings (which are always saved).
 *
 * Only what is listed here leaves the app folder: a file that is not in [folders] (a sign-in token, a cache, a
 * downloaded model) is never copied.
 */
class BackupSpec(
    /** Folders of the app data folder to save whole ("recordings"). */
    val folders: List<String> = emptyList(),
    /** Settings never saved and never replaced by a restore. See [isSecret] for those left out by their name. */
    val exclude: Set<String> = emptySet(),
    /** True while a restore would lose something (a recording being made). */
    val busy: () -> Boolean = { false },
    /** After a restore, before the app is closed: tell the system about the new data (plan the alarms again). */
    val onRestored: (SuiteContainer) -> Unit = {},
) {
    fun keeps(key: String): Boolean = key !in exclude && !isSecret(key) && !key.startsWith("suite_update_")

    companion object {
        /** Keys and tokens stay on their device: a backup file is not encrypted. */
        fun isSecret(key: String): Boolean = key.endsWith("_key") || listOf("token", "secret", "password").any { it in key.lowercase() }
    }
}

/** The file is not a backup, or it is damaged. */
class BadBackup(message: String) : IOException(message)

private const val MAGIC = "SUITEBK1"
private const val SETTINGS = "settings.json"
private const val MAX_NAME = 2_000
private const val MAX_SETTINGS = 30L * 1024 * 1024

/**
 * Writes a backup: a plain list of named files. Names are "<app>/settings.json" and "<app>/files/<folder>/...".
 * Each entry is its name length, its name, its size and its bytes; a zero length ends the list.
 */
class BackupWriter(private val sink: BufferedSink) {
    init {
        sink.writeUtf8(MAGIC)
    }

    fun entry(name: String, size: Long, content: BufferedSource) {
        val bytes = name.encodeToByteArray()
        sink.writeInt(bytes.size)
        sink.write(bytes)
        sink.writeLong(size)
        // Exactly [size] bytes, so a file that grows while it is read cannot break the list
        sink.write(content, size)
    }

    fun finish() {
        sink.writeInt(0)
        sink.flush()
    }
}

object Backup {
    const val EXTENSION = "suitebackup"

    /** Folder of a restore that waits for the app to start. */
    private const val PENDING = "restore-pending"

    /** Adds one app: its settings and the folders of [spec] found under [root]. */
    fun writeApp(writer: BackupWriter, appId: String, values: Map<String, Any>, root: Path, spec: BackupSpec, fs: FileSystem = FileSystem.SYSTEM) {
        val json = okio.Buffer().writeUtf8(encode(values.filterKeys(spec::keeps)))
        writer.entry("$appId/$SETTINGS", json.size, json)
        for (folder in spec.folders) {
            val top = root / folder
            if (fs.metadataOrNull(top)?.isDirectory != true) continue
            for (file in fs.listRecursively(top).sorted()) {
                val meta = fs.metadataOrNull(file) ?: continue
                // ".part" files are half written; a link could lead outside the folder
                if (!meta.isRegularFile || meta.symlinkTarget != null || file.name.endsWith(".part")) continue
                val relative = file.segments.drop(top.segments.size).joinToString("/")
                fs.source(file).buffer().use { writer.entry("$appId/files/$folder/$relative", meta.size ?: 0, it) }
            }
        }
    }

    /**
     * Unpacks a backup into [into]/<app>/, for the apps [accept] says yes to. Returns their ids.
     * The whole file is read and checked before anything of the person's is touched.
     */
    fun unpack(source: BufferedSource, into: Path, fs: FileSystem = FileSystem.SYSTEM, accept: (String) -> Boolean = { true }): Set<String> {
        val apps = linkedSetOf<String>()
        entries(source) { app, name, size ->
            if (!accept(app)) return@entries source.skip(size)
            var target = into
            name.split('/').forEach { target /= it }
            fs.createDirectories(target.parent!!)
            fs.sink(target).buffer().use { it.write(source, size) }
            apps += app
        }
        return apps
    }

    /**
     * Writes one backup per app, [into]/<app>.part, out of a backup of several. Returns the files by app.
     * What the Librairy app hands to each app holds nothing of the others.
     */
    fun split(source: BufferedSource, into: Path, fs: FileSystem = FileSystem.SYSTEM, accept: (String) -> Boolean = { true }): Map<String, Path> {
        val files = linkedMapOf<String, Path>()
        val open = linkedMapOf<String, Pair<BufferedSink, BackupWriter>>()
        fs.createDirectories(into)
        try {
            entries(source) { app, name, size ->
                if (!accept(app)) return@entries source.skip(size)
                val writer = open.getOrPut(app) {
                    val file = into / "$app.part"
                    files[app] = file
                    val sink = fs.sink(file).buffer()
                    sink to BackupWriter(sink)
                }.second
                writer.entry(name, size, source)
            }
            open.values.forEach { it.second.finish() }
        } finally {
            open.values.forEach { it.first.close() }
        }
        return files
    }

    /** Adds to [writer] what the backup [source] holds for [app], and nothing else it might claim to hold. */
    fun append(writer: BackupWriter, source: BufferedSource, app: String) {
        entries(source) { owner, name, size -> if (owner == app) writer.entry(name, size, source) else source.skip(size) }
    }

    /** Reads a backup and checks each entry. [each] must consume exactly the [size] bytes of its entry. */
    private fun entries(source: BufferedSource, each: (app: String, name: String, size: Long) -> Unit) {
        if (!source.request(MAGIC.length.toLong()) || source.readUtf8(MAGIC.length.toLong()) != MAGIC) throw BadBackup("not a backup")
        while (true) {
            val length = source.readInt()
            if (length == 0) break
            if (length !in 1..MAX_NAME) throw BadBackup("name")
            val name = source.readUtf8(length.toLong())
            val size = source.readLong()
            val parts = name.split('/')
            // A name must stay inside the folder it is unpacked in
            if (size < 0 || parts.size < 2 || parts.any { it.isEmpty() || it == "." || it == ".." || '\\' in it }) throw BadBackup("entry $name")
            val app = parts[0]
            if (!app.all { it.isLetterOrDigit() }) throw BadBackup("app $app")
            val settings = parts.size == 2 && parts[1] == SETTINGS
            val file = parts.size > 3 && parts[1] == "files"
            if (!settings && !file || settings && size > MAX_SETTINGS) throw BadBackup("entry $name")
            each(app, name, size)
        }
    }

    /** Puts one unpacked app (unpacked)/<app> in the data folder of that app, to be applied when it starts. */
    fun stage(unpacked: Path, root: Path, fs: FileSystem = FileSystem.SYSTEM) {
        fs.createDirectories(root)
        val pending = root / PENDING
        fs.deleteRecursively(pending, mustExist = false)
        move(unpacked, pending, fs)
    }

    fun hasPending(root: Path, fs: FileSystem = FileSystem.SYSTEM): Boolean = fs.exists(root / PENDING / SETTINGS)

    /**
     * Applies a staged restore: the settings take the place of the current ones (secrets stay), and the files are
     * added to the folders. A file that is not in the backup is kept.
     */
    suspend fun applyPending(settings: SettingsStore, root: Path, spec: BackupSpec, fs: FileSystem = FileSystem.SYSTEM): Boolean {
        val pending = root / PENDING
        if (!hasPending(root, fs)) return false
        val values = decode(fs.read(pending / SETTINGS) { readUtf8() }).filterKeys(spec::keeps)
        for (folder in spec.folders) {
            val from = pending / "files" / folder
            if (!fs.exists(from)) continue
            for (file in fs.listRecursively(from).toList()) {
                if (fs.metadataOrNull(file)?.isRegularFile != true) continue
                var target = root / folder
                file.segments.drop(from.segments.size).forEach { target /= it }
                fs.createDirectories(target.parent!!)
                move(file, target, fs)
            }
        }
        settings.putAll { current ->
            current.asMap().keys.filter { spec.keeps(it.name) }.forEach { current.remove(it) }
            values.forEach { (name, value) ->
                when (value) {
                    is Boolean -> current[booleanPreferencesKey(name)] = value
                    is Int -> current[intPreferencesKey(name)] = value
                    is Long -> current[longPreferencesKey(name)] = value
                    is Float -> current[floatPreferencesKey(name)] = value
                    is Double -> current[doublePreferencesKey(name)] = value
                    is String -> current[stringPreferencesKey(name)] = value
                    is Set<*> -> current[stringSetPreferencesKey(name)] = value.map { it.toString() }.toSet()
                }
            }
        }
        settings.flush()
        fs.deleteRecursively(pending, mustExist = false)
        return true
    }

    /** Moves a file or a folder; copies it when it is on another disk. */
    private fun move(from: Path, to: Path, fs: FileSystem) {
        try {
            fs.atomicMove(from, to)
        } catch (_: IOException) {
            if (fs.metadata(from).isDirectory) {
                fs.createDirectories(to)
                fs.list(from).forEach { move(it, to / it.name, fs) }
                fs.delete(from)
            } else {
                fs.copy(from, to)
                fs.delete(from)
            }
        }
    }

    /** Settings as JSON, each value with its type: {"name": {"b": true}}. */
    fun encode(values: Map<String, Any>): String = buildJsonObject {
        values.entries.sortedBy { it.key }.forEach { (name, v) ->
            val typed = when (v) {
                is Boolean -> "b" to JsonPrimitive(v)
                is Int -> "i" to JsonPrimitive(v)
                is Long -> "l" to JsonPrimitive(v)
                is Float -> "f" to JsonPrimitive(v)
                is Double -> "d" to JsonPrimitive(v)
                is String -> "s" to JsonPrimitive(v)
                is Set<*> -> "set" to JsonArray(v.map { JsonPrimitive(it.toString()) })
                else -> return@forEach
            }
            put(name, buildJsonObject { put(typed.first, typed.second) })
        }
    }.toString()

    fun decode(text: String): Map<String, Any> = try {
        Json.parseToJsonElement(text).jsonObject.mapValues { (_, element) ->
            val (type, v) = (element as JsonObject).entries.single()
            when (type) {
                "b" -> v.jsonPrimitive.boolean
                "i" -> v.jsonPrimitive.int
                "l" -> v.jsonPrimitive.long
                "f" -> v.jsonPrimitive.float
                "d" -> v.jsonPrimitive.double
                "s" -> v.jsonPrimitive.content
                "set" -> v.jsonArray.map { it.jsonPrimitive.content }.toSet()
                else -> throw BadBackup("type $type")
            }
        }
    } catch (e: IllegalArgumentException) {
        throw BadBackup(e.message ?: "settings")
    } catch (e: NoSuchElementException) {
        throw BadBackup(e.message ?: "settings")
    }
}
