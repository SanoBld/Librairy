package com.sanobld.suite.files.data

import kotlinx.coroutines.CancellationException
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

/** What to do when the destination already holds a file of the same name. */
enum class Resolve { Replace, Skip, KeepBoth }

/** Told while a copy runs. [current] is the name of the file being written. */
class Progress(val doneBytes: Long, val totalBytes: Long, val doneFiles: Int, val totalFiles: Int, val current: String)

/** What happened. [failed] are the names that could not be handled, [done] the paths now in place. */
class Outcome(val done: List<String>, val failed: List<String>, val skipped: Int)

class Totals(var bytes: Long = 0, var files: Int = 0, var folders: Int = 0)

/**
 * Everything done to files, on any system. Symbolic links are never followed: deleting a link removes the link
 * and not what it points to. A copy is written next to its target first, so a stop or a failure never leaves a
 * half file under the real name, and a move only deletes a source once its copy is complete.
 *
 * [isCancelled] is asked between files and between blocks. [touched] keeps the date of a copied file.
 */
class FileEngine(
    val fs: FileSystem,
    private val touched: (path: String, modified: Long) -> Unit = { _, _ -> },
) {
    fun entry(path: String): Entry? = entry(path.toPath())

    private fun entry(p: Path): Entry? {
        val m = runCatching { fs.metadataOrNull(p) }.getOrNull() ?: return null
        val link = m.symlinkTarget != null
        // A link is described by what it points to, but stays marked as a link
        val t = if (!link) m else runCatching { fs.metadataOrNull(fs.canonicalize(p)) }.getOrNull() ?: m
        return Entry(
            path = p.toString(),
            name = p.name,
            dir = t.isDirectory,
            size = if (t.isDirectory) 0 else t.size ?: 0,
            modified = t.lastModifiedAtMillis ?: 0,
            link = link,
        )
    }

    fun exists(path: String): Boolean = fs.exists(path.toPath())

    /** The content of a folder. Throws when the folder itself cannot be read. */
    fun list(path: String): List<Entry> = fs.list(path.toPath()).mapNotNull { entry(it) }

    fun listOrEmpty(path: String): List<Entry> = runCatching { list(path) }.getOrDefault(emptyList())

    fun child(folder: String, name: String): String = (folder.toPath() / name).toString()

    fun parent(path: String): String? = path.toPath().parent?.toString()

    fun createFolder(folder: String, name: String): String {
        val p = folder.toPath() / name
        if (fs.exists(p)) throw IOException("exists")
        fs.createDirectory(p)
        return p.toString()
    }

    fun createFile(folder: String, name: String): String {
        val p = folder.toPath() / name
        if (fs.exists(p)) throw IOException("exists")
        fs.write(p, mustCreate = true) {}
        return p.toString()
    }

    fun rename(path: String, name: String): String {
        val from = path.toPath()
        val to = from.parent!! / name
        if (from == to) return path
        // On a storage that ignores case, "a.txt" to "A.txt" is the same file: go through another name
        if (from.name.equals(name, ignoreCase = true)) {
            val tmp = from.parent!! / ".rename-${from.name.hashCode()}"
            fs.atomicMove(from, tmp)
            fs.atomicMove(tmp, to)
        } else {
            if (fs.exists(to)) throw IOException("exists")
            fs.atomicMove(from, to)
        }
        return to.toString()
    }

    /** Size and count of everything under [paths]. */
    fun totals(paths: List<String>, isCancelled: () -> Boolean = { false }): Totals {
        val t = Totals()
        fun visit(p: Path) {
            stop(isCancelled)
            val m = runCatching { fs.metadataOrNull(p) }.getOrNull() ?: return
            when {
                m.symlinkTarget != null -> t.files++
                m.isDirectory -> {
                    t.folders++
                    runCatching { fs.list(p) }.getOrDefault(emptyList()).forEach(::visit)
                }
                else -> {
                    t.files++
                    t.bytes += m.size ?: 0
                }
            }
        }
        paths.forEach { visit(it.toPath()) }
        return t
    }

    /** Deletes for good. A link is removed, its target stays. */
    fun delete(paths: List<String>, isCancelled: () -> Boolean = { false }, onItem: (String) -> Unit = {}): Outcome {
        val done = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (path in paths) {
            stop(isCancelled)
            onItem(path.toPath().name)
            try {
                deleteTree(path.toPath(), isCancelled)
                done += path
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed += path.toPath().name
            }
        }
        return Outcome(done, failed, 0)
    }

    private fun deleteTree(p: Path, isCancelled: () -> Boolean) {
        stop(isCancelled)
        val m = fs.metadataOrNull(p) ?: return
        if (m.isDirectory && m.symlinkTarget == null) fs.list(p).forEach { deleteTree(it, isCancelled) }
        fs.delete(p)
    }

    /** True when [destination] is [source] itself or lies inside it. */
    fun isInside(destination: String, source: String): Boolean {
        var p: Path? = canonical(destination.toPath())
        val s = canonical(source.toPath())
        while (p != null) {
            if (p == s) return true
            p = p.parent
        }
        return false
    }

    private fun canonical(p: Path): Path = runCatching { fs.canonicalize(p) }.getOrDefault(p)

    /**
     * Copies or moves [sources] into [destination]. [ask] is called for every name already taken.
     * For folders, [Resolve.Replace] merges them; a file never replaces a folder, both are kept.
     */
    suspend fun transfer(
        sources: List<String>,
        destination: String,
        move: Boolean,
        ask: suspend (Entry) -> Resolve,
        isCancelled: () -> Boolean = { false },
        progress: (Progress) -> Unit = {},
    ): Outcome {
        val total = totals(sources, isCancelled)
        var doneBytes = 0L
        var doneFiles = 0
        var skipped = 0
        var lastReport = -1L
        val failed = mutableListOf<String>()
        val done = mutableListOf<String>()
        val dest = destination.toPath()

        fun report(name: String, force: Boolean) {
            // Not more than one report per half percent: the screen does not need each block
            val step = if (total.bytes > 0) doneBytes * 200 / total.bytes else doneFiles.toLong()
            if (force || step != lastReport) {
                lastReport = step
                progress(Progress(doneBytes, total.bytes, doneFiles, total.files, name))
            }
        }

        fun copyFile(from: Path, to: Path, modified: Long) {
            val part = to.parent!! / ".${to.name.take(80)}.part"
            try {
                fs.source(from).buffer().use { input ->
                    fs.sink(part).buffer().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            stop(isCancelled)
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            doneBytes += n
                            report(from.name, false)
                        }
                    }
                }
                fs.atomicMove(part, to)
                if (modified > 0) touched(to.toString(), modified)
            } catch (e: Throwable) {
                runCatching { fs.delete(part, mustExist = false) }
                throw e
            }
        }

        /** Returns true when everything under [from] arrived, so a move may remove it. */
        suspend fun one(from: Path, folder: Path, top: Boolean): Boolean {
            stop(isCancelled)
            val source = entry(from) ?: run { failed += from.name; return false }
            var to = folder / source.name
            val sameFolder = canonical(folder) == canonical(from.parent ?: folder)
            if (sameFolder) {
                if (move) return true
                to = folder / freeName(source.name, source.dir) { fs.exists(folder / it) }
            }
            val there = fs.metadataOrNull(to)
            var merge = false
            val bothFolders = there != null && there.isDirectory && source.dir && !source.link && there.symlinkTarget == null
            // Inside a folder being merged, folders of the same name merge too: only files are asked about
            if (bothFolders && !top && !sameFolder) merge = true
            else if (there != null && !sameFolder) {
                val choice = ask(entry(to) ?: source)
                stop(isCancelled)
                val sameKind = there.isDirectory == source.dir && !source.link && there.symlinkTarget == null
                when {
                    choice == Resolve.Skip -> {
                        skipped++
                        return false
                    }
                    choice == Resolve.Replace && sameKind -> merge = source.dir
                    else -> to = folder / freeName(source.name, source.dir) { fs.exists(folder / it) }
                }
            }
            try {
                // On the same storage a move is a rename: instant, whatever the size
                if (move && !merge && !fs.exists(to)) {
                    val renamed = runCatching { fs.atomicMove(from, to) }.isSuccess
                    if (renamed) {
                        val t = totals(listOf(to.toString()))
                        doneBytes += t.bytes
                        doneFiles += t.files
                        report(source.name, true)
                        if (top) done += to.toString()
                        return true
                    }
                }
                if (source.link) {
                    val target = fs.metadata(from).symlinkTarget!!
                    fs.createSymlink(to, target)
                    doneFiles++
                } else if (source.dir) {
                    if (!merge) fs.createDirectory(to)
                    var all = true
                    for (c in fs.list(from)) if (!one(c, to, false)) all = false
                    if (top) done += to.toString()
                    // A folder is only removed when nothing was left behind in it
                    if (move && all) fs.delete(from)
                    return all
                } else {
                    copyFile(from, to, source.modified)
                    doneFiles++
                    report(source.name, true)
                }
                if (move) fs.delete(from)
                if (top) done += to.toString()
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed += source.name
                return false
            }
        }

        report("", true)
        for (s in sources) {
            val from = s.toPath()
            val m = fs.metadataOrNull(from)
            if (m != null && m.isDirectory && m.symlinkTarget == null && isInside(destination, s)) {
                failed += from.name
                continue
            }
            one(from, dest, true)
        }
        report("", true)
        return Outcome(done, failed, skipped)
    }

    private fun stop(isCancelled: () -> Boolean) {
        if (isCancelled()) throw CancellationException("stopped")
    }

    /** First [limit] bytes of a text file, and whether there is more. */
    fun readText(path: String, limit: Long = 512 * 1024): Pair<String, Boolean> = fs.source(path.toPath()).buffer().use { src ->
        val more = src.request(limit + 1)
        val bytes = if (more) src.readByteString(limit) else src.readByteString()
        bytes.utf8() to more
    }

    /** Writes a text file whole: next to it first, so the old content survives a failure. */
    fun writeText(path: String, text: String) {
        val to = path.toPath()
        val part = to.parent!! / ".${to.name.take(80)}.part"
        fs.write(part) { writeUtf8(text) }
        fs.atomicMove(part, to)
    }
}
