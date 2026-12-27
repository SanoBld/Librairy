package com.sanobld.suite.files.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path.Companion.toPath

/** A deleted file, waiting. [stored] is where it is now, [original] where it was. */
@Serializable
data class Trashed(
    val id: String,
    val original: String,
    val name: String,
    val deletedAt: Long,
    val size: Long,
    val dir: Boolean,
    val root: String = "",
) {
    fun stored(): String = (root.toPath() / "files" / id / name).toString()
}

/**
 * One trash per storage, so that deleting is a rename and takes no time: [roots] are the storages that carry
 * their own (their top folder), [fallback] is used for everything else. Each item has its own small record,
 * so a failure can never lose the whole list.
 */
class Trash(
    private val engine: FileEngine,
    private val roots: () -> List<String>,
    private val fallback: String,
    private val clock: () -> Long,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val fs get() = engine.fs
    private var counter = 0

    fun folders(): List<String> = (roots().map { (it.toPath() / FOLDER).toString() } + fallback).distinct()

    private fun folderFor(path: String): String {
        val best = roots().filter { engine.isInside(path, it) }.maxByOrNull { it.length }
        return best?.let { (it.toPath() / FOLDER).toString() } ?: fallback
    }

    /** True for the trash itself and what it holds: deleting there is for good. */
    fun contains(path: String): Boolean = folders().any { fs.exists(it.toPath()) && engine.isInside(path, it) }

    /** Moves [paths] to the trash and returns their records. Names that could not be moved go to [failed]. */
    suspend fun put(paths: List<String>, failed: MutableList<String> = mutableListOf(), isCancelled: () -> Boolean = { false }): List<Trashed> {
        val out = mutableListOf<Trashed>()
        for (path in paths) {
            val entry = engine.entry(path) ?: continue
            val folder = folderFor(path).toPath()
            val id = "${clock()}-${counter++}-${entry.name.hashCode().toUInt()}"
            try {
                // A folder that holds the trash cannot go into it
                require(!engine.isInside(folder.toString(), path) || entry.link)
                val size = if (entry.dir && !entry.link) engine.totals(listOf(path), isCancelled).bytes else entry.size
                fs.createDirectories(folder / "files" / id)
                fs.createDirectories(folder / "info")
                // Keeps the gallery from showing what was deleted
                if (!fs.exists(folder / ".nomedia")) fs.write(folder / ".nomedia") {}
                val item = Trashed(id, path, entry.name, clock(), size, entry.dir, folder.toString())
                // The record first: if the app stops in between, the item is still found
                fs.write(folder / "info" / "$id.json") { writeUtf8(json.encodeToString(Trashed.serializer(), item)) }
                val moved = engine.transfer(listOf(path), (folder / "files" / id).toString(), move = true, ask = { Resolve.Replace }, isCancelled = isCancelled)
                if (moved.failed.isEmpty() && !fs.exists(path.toPath())) {
                    out += item
                } else {
                    failed += entry.name
                    // Whatever did move stays listed, so it can be put back
                    if (fs.list(folder / "files" / id).isEmpty()) forget(item) else out += item
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                failed += entry.name
                runCatching { if (fs.listOrNull(folder / "files" / id).isNullOrEmpty()) fs.deleteRecursively(folder / "files" / id) }
                runCatching { if (!fs.exists(folder / "files" / id)) fs.delete(folder / "info" / "$id.json") }
            }
        }
        return out
    }

    /** Newest first. A record whose file is gone is dropped. */
    fun list(): List<Trashed> = folders().flatMap { folder ->
        val info = folder.toPath() / "info"
        fs.listOrNull(info).orEmpty().mapNotNull { file ->
            val item = runCatching { json.decodeFromString(Trashed.serializer(), fs.read(file) { readUtf8() }) }.getOrNull() ?: return@mapNotNull null
            val here = item.copy(root = folder)
            if (fs.exists(here.stored().toPath())) here else {
                runCatching { fs.delete(file) }
                null
            }
        }
    }.sortedByDescending { it.deletedAt }

    /** Puts an item back where it was, under another name when that one is taken. Returns the new path. */
    suspend fun restore(item: Trashed): String? {
        val parent = item.original.toPath().parent ?: return null
        fs.createDirectories(parent)
        val name = freeName(item.name, item.dir) { fs.exists(parent / it) }
        var from = item.stored()
        if (name != item.name) from = engine.rename(from, name)
        val result = engine.transfer(listOf(from), parent.toString(), move = true, ask = { Resolve.KeepBoth })
        if (result.failed.isNotEmpty()) return null
        forget(item)
        return (parent / name).toString()
    }

    fun purge(item: Trashed) = forget(item)

    fun empty() = list().forEach(::forget)

    /** Removes what has waited more than [days]. 0 keeps everything. */
    fun purgeOlderThan(days: Int) {
        if (days <= 0) return
        val limit = clock() - days * 86_400_000L
        list().filter { it.deletedAt < limit }.forEach(::forget)
    }

    private fun forget(item: Trashed) {
        engine.delete(listOf((item.root.toPath() / "files" / item.id).toString()))
        runCatching { fs.delete(item.root.toPath() / "info" / "${item.id}.json", mustExist = false) }
    }

    companion object {
        const val FOLDER = ".LibrairyTrash"
    }
}
