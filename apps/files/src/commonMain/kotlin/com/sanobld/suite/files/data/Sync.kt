package com.sanobld.suite.files.data

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import okio.Path.Companion.toPath

/** A folder of the device that is also kept online. */
data class SyncPair(val kind: CloudKind, val remoteId: String, val local: String) {
    /** The path comes last: it is the only part that may hold the separator. */
    fun encode() = "${kind.id}|$remoteId|$local"

    companion object {
        fun decode(text: String): SyncPair? {
            val parts = text.split('|', limit = 3)
            val kind = CloudKind.entries.firstOrNull { it.id == parts[0] }
            return if (parts.size == 3 && kind != null) SyncPair(kind, parts[1], parts[2]) else null
        }
    }
}

class SyncResult(var sent: Int = 0, var received: Int = 0, var kept: Int = 0)

/**
 * Makes a folder of the device and an online folder hold the same files. It never deletes: a file removed on one side
 * stays on the other and is not brought back. A file changed on both sides is kept twice.
 *
 * What was last seen of each file is written in [stateFile]; that is how a change, or a removal, is told from a
 * file that is simply new.
 */
class FolderSync(
    private val cloud: Cloud,
    private val engine: FileEngine,
    private val stateFile: String,
    /** The name under which the online version of a file changed on both sides is kept. */
    private val copyName: (String) -> String,
    private val progress: (name: String, done: Long, total: Long) -> Unit = { _, _, _ -> },
    private val goneMessage: String = "gone",
) {
    private val format = MapSerializer(String.serializer(), String.serializer())
    private val state: MutableMap<String, String> = runCatching {
        Json.decodeFromString(format, engine.fs.read(stateFile.toPath()) { readUtf8() }).toMutableMap()
    }.getOrDefault(mutableMapOf())
    private val result = SyncResult()

    suspend fun run(local: String, remoteId: String): SyncResult {
        // An absent folder (a card taken out) must not look like an empty one
        check(engine.entry(local)?.dir == true) { local }
        // Files sent into a folder that was thrown away would be deleted with it
        check(cloud.alive(remoteId)) { goneMessage }
        try {
            folder(local, remoteId, "")
        } finally {
            save()
        }
        return result
    }

    private fun save() {
        stateFile.toPath().parent?.let { engine.fs.createDirectories(it) }
        engine.fs.write(stateFile.toPath()) { writeUtf8(Json.encodeToString(format, state)) }
    }

    private fun skipped(name: String) = name.startsWith(".") || name.endsWith(".part")

    private fun seen(local: Entry, remote: CloudEntry) = "${local.size},${local.modified},${remote.size},${remote.modified}"

    private suspend fun folder(local: String, remoteId: String, at: String) {
        // Documents that only exist online (Google Docs) have no file to keep in step
        val remote = cloud.list(remoteId).filter { it.export == null && !skipped(it.name) }
            .sortedByDescending { it.modified }.distinctBy { it.name }.associateBy { it.name }
        val here = engine.list(local).filter { !it.link && !skipped(it.name) }.associateBy { it.name }
        /** Files sent in this folder: what the service says of them is read once, afterwards. */
        val sent = mutableListOf<String>()

        suspend fun send(file: Entry, replace: String?) {
            cloud.upload(remoteId, file.name, engine.fs, file.path, replace) { progress(file.name, it, file.size) }
            result.sent++
            sent += file.name
        }
        suspend fun receive(file: CloudEntry, name: String) {
            val target = engine.child(local, name)
            cloud.download(file, engine.fs, target) { progress(file.name, it, file.size) }
            result.received++
            engine.entry(target)?.let { if (name == file.name) state[at + name] = seen(it, file) }
        }

        for (name in (here.keys + remote.keys).sorted()) {
            val mine = here[name]
            val theirs = remote[name]
            val before = state[at + name]
            val known = before?.split(',')?.map { it.toLongOrNull() ?: 0 }?.takeIf { it.size == 4 }
            when {
                mine != null && theirs != null -> when {
                    mine.dir && theirs.dir -> {
                        state[at + name] = "dir"
                        folder(mine.path, theirs.id, "$at$name/")
                    }
                    // A file on one side and a folder on the other: neither is touched
                    mine.dir || theirs.dir -> result.kept++
                    else -> {
                        val changedHere = known == null || known[0] != mine.size || known[1] != mine.modified
                        val changedThere = known == null || known[2] != theirs.size || known[3] != theirs.modified
                        when {
                            // Met for the first time with the same size: taken as the same file
                            known == null && mine.size == theirs.size -> state[at + name] = seen(mine, theirs)
                            changedHere && changedThere -> {
                                val other = copyName(name).let { wanted -> freeName(wanted, false) { engine.exists(engine.child(local, it)) || it in remote } }
                                receive(theirs, other)
                                engine.entry(engine.child(local, other))?.let { send(it, null) }
                                send(mine, theirs.id)
                                result.kept++
                            }
                            changedHere -> send(mine, theirs.id)
                            changedThere -> receive(theirs, name)
                        }
                    }
                }
                mine != null -> when {
                    mine.dir -> if (before == null) {
                        val made = cloud.createFolder(remoteId, name)
                        state[at + name] = "dir"
                        folder(mine.path, made, "$at$name/")
                    }
                    // Removed online and untouched here: it stays here, and is not sent back
                    known == null || known[0] != mine.size || known[1] != mine.modified -> send(mine, null)
                }
                theirs != null -> when {
                    theirs.dir -> if (before == null) {
                        val target = engine.child(local, name)
                        engine.fs.createDirectories(target.toPath())
                        state[at + name] = "dir"
                        folder(target, theirs.id, "$at$name/")
                    }
                    known == null || known[2] != theirs.size || known[3] != theirs.modified -> receive(theirs, name)
                }
            }
        }
        if (sent.isNotEmpty()) {
            val after = cloud.list(remoteId).sortedByDescending { it.modified }.distinctBy { it.name }.associateBy { it.name }
            for (name in sent) {
                val mine = engine.entry(engine.child(local, name)) ?: continue
                after[name]?.let { state[at + name] = seen(mine, it) }
            }
        }
        save()
    }
}

/** A short file name for a path, to keep one state per synchronized folder. */
fun syncStateName(pair: SyncPair): String = "${pair.kind.id}-${pair.local.encodeUtf8().sha256().hex().take(16)}.json"
