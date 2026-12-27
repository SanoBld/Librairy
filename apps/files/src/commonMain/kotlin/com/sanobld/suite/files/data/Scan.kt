package com.sanobld.suite.files.data

import kotlin.time.Clock
import okio.HashingSource
import okio.Path.Companion.toPath
import okio.blackholeSink
import okio.buffer
import okio.use

/** What the search looks for. Empty [text] with a [kind] lists a whole category. */
data class Query(
    val text: String = "",
    val kind: Kind? = null,
    val minSize: Long = 0,
    val since: Long = 0,
    val hidden: Boolean = false,
) {
    fun matches(e: Entry): Boolean =
        (text.isBlank() || e.name.contains(text.trim(), ignoreCase = true)) &&
            (kind == null || e.kind == kind) &&
            (minSize <= 0 || (!e.dir && e.size >= minSize)) &&
            (since <= 0 || e.modified >= since)
}

/** Walks folders level by level. The trash and links are left out, a folder that refuses is passed over. */
fun FileEngine.walk(roots: List<String>, hidden: Boolean, isCancelled: () -> Boolean, visit: (Entry) -> Unit) {
    val queue = ArrayDeque<String>()
    val seen = HashSet<String>()
    roots.forEach { queue.add(it) }
    while (queue.isNotEmpty() && !isCancelled()) {
        val folder = queue.removeFirst()
        // A storage can sit inside another one: each folder once
        if (!seen.add(folder)) continue
        for (e in listOrEmpty(folder)) {
            if (e.name == Trash.FOLDER || (!hidden && e.hidden)) continue
            visit(e)
            if (e.dir && !e.link) queue.add(e.path)
        }
    }
}

fun FileEngine.search(roots: List<String>, query: Query, isCancelled: () -> Boolean = { false }, limit: Int = 2000, onFound: (List<Entry>) -> Unit): List<Entry> {
    val found = mutableListOf<Entry>()
    var sent = 0
    var seen = 0
    walk(roots, query.hidden, { isCancelled() || found.size >= limit }) { e ->
        if (query.matches(e) && found.size < limit) found += e
        // Results appear while the search goes on
        if (++seen % 400 == 0 && found.size > sent) {
            sent = found.size
            onFound(found.toList())
        }
    }
    onFound(found.toList())
    return found
}

/** Where the space of a storage goes. */
class Analysis(
    val byKind: Map<Kind, Long>,
    val largest: List<Entry>,
    /** Direct children of the root with everything they hold, biggest first. */
    val folders: List<Pair<Entry, Long>>,
    /** Files with the same content, biggest waste first. */
    val duplicates: List<List<Entry>>,
    val emptyFolders: List<Entry>,
    val files: Int,
    /** Downloads nobody has touched for three months. */
    val old: List<Entry> = emptyList(),
)

fun FileEngine.analyze(root: String, isCancelled: () -> Boolean = { false }, onStep: (files: Int) -> Unit = {}): Analysis {
    val byKind = HashMap<Kind, Long>()
    val largest = mutableListOf<Entry>()
    val bySize = HashMap<Long, MutableList<Entry>>()
    val folders = mutableListOf<Pair<Entry, Long>>()
    val empty = mutableListOf<Entry>()
    var files = 0
    val old = mutableListOf<Entry>()
    val before = Clock.System.now().toEpochMilliseconds() - 90L * 24 * 3600 * 1000

    fun add(e: Entry) {
        if (!e.dir && e.modified in 1 until before && e.path.replace('\\', '/').let { "/Download/" in it || "/Downloads/" in it }) old += e
        files++
        byKind[e.kind] = (byKind[e.kind] ?: 0) + e.size
        largest += e
        if (largest.size > 400) {
            largest.sortByDescending { it.size }
            largest.subList(100, largest.size).clear()
        }
        // Small files are not worth the reading: the space won back would be nothing
        if (e.size >= 16 * 1024) bySize.getOrPut(e.size) { mutableListOf() } += e
        if (files % 500 == 0) onStep(files)
    }

    for (top in listOrEmpty(root)) {
        if (isCancelled()) break
        if (top.name == Trash.FOLDER || top.link) continue
        if (!top.dir) {
            add(top)
            continue
        }
        var size = 0L
        var any = false
        walk(listOf(top.path), true, isCancelled) { e ->
            any = true
            if (!e.dir && !e.link) {
                size += e.size
                add(e)
            }
        }
        folders += top to size
        if (!any && listOrEmpty(top.path).isEmpty()) empty += top
    }

    val duplicates = mutableListOf<List<Entry>>()
    for (group in bySize.values) {
        if (group.size < 2 || isCancelled()) continue
        // Cheap test first (the first 64 KB), then the whole file
        for (start in group.groupBy { hash(it.path, 64 * 1024) }.values) {
            if (start.size < 2 || isCancelled()) continue
            start.groupBy { hash(it.path, Long.MAX_VALUE) }.forEach { (h, same) -> if (h != null && same.size > 1) duplicates += same.sortedBy { it.modified } }
        }
    }
    duplicates.sortByDescending { it.first().size * (it.size - 1) }
    return Analysis(byKind, largest.sortedByDescending { it.size }.take(50), folders.sortedByDescending { it.second }, duplicates.take(100), empty, files, old.sortedByDescending { it.size }.take(200))
}

private fun FileEngine.hash(path: String, limit: Long): String? = runCatching {
    val hashing = HashingSource.sha256(fs.source(path.toPath()))
    hashing.buffer().use { src ->
        if (limit == Long.MAX_VALUE) src.readAll(blackholeSink()) else {
            src.request(limit)
            src.skip(minOf(limit, src.buffer.size))
        }
    }
    hashing.hash.hex()
}.getOrNull()

/** The newest files of [folders], looked for a few levels deep only so that the home screen stays quick. */
fun FileEngine.newest(folders: List<String>, limit: Int, depth: Int = 4): List<Entry> {
    val found = mutableListOf<Entry>()
    val seen = mutableSetOf<String>()
    fun look(path: String, left: Int) {
        for (e in runCatching { list(path) }.getOrDefault(emptyList())) {
            if (e.hidden || e.link || !seen.add(e.path)) continue
            if (e.dir) { if (left > 0 && e.name != "Android") look(e.path, left - 1) } else found += e
        }
    }
    folders.forEach { look(it, depth) }
    return found.sortedByDescending { it.modified }.take(limit)
}
