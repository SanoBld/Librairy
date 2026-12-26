package com.sanobld.suite.files

import io.ktor.client.HttpClient
import com.sanobld.suite.files.data.CloudStore
import com.sanobld.suite.files.data.CloudKind
import com.sanobld.suite.files.data.Cloud
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.appDataDirectory
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.IntPref
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.StringPref
import com.sanobld.suite.files.data.Archives
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.FileEngine
import com.sanobld.suite.files.data.Outcome
import com.sanobld.suite.files.data.Progress
import com.sanobld.suite.files.data.Resolve
import com.sanobld.suite.files.data.SortKey
import com.sanobld.suite.files.data.Trash
import com.sanobld.suite.files.data.Trashed
import com.sanobld.suite.files.data.archiveBaseName
import com.sanobld.suite.files.data.formatSize
import com.sanobld.suite.files.data.freeName
import com.sanobld.suite.ui.components.M3Overlay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.time.Clock

object FilesPrefs {
    val showHidden = BoolPref("files_show_hidden", false)
    val grid = BoolPref("files_grid", false)
    /** Lower lines, to see more files at once. */
    val compact = BoolPref("files_compact", false)
    val sort = StringPref("files_sort", "name")
    val ascending = BoolPref("files_sort_ascending", true)
    val foldersFirst = BoolPref("files_folders_first", true)
    val swipe = BoolPref("files_swipe", true)
    /** What a swipe does, toward each side: the id of a [SwipeKind]. */
    val swipeLeft = StringPref("files_swipe_left", "delete")
    val swipeRight = StringPref("files_swipe_right", "select")
    val confirmTrash = BoolPref("files_confirm_trash", false)
    /** The archive goes to the trash once everything in it has been unpacked. */
    val extractTrash = BoolPref("files_extract_trash", false)
    val homeCategories = BoolPref("files_home_categories", true)
    val homePlaces = BoolPref("files_home_places", true)
    val homeCloud = BoolPref("files_home_cloud", true)
    val homeRecents = BoolPref("files_home_recents", true)
    val homeNewest = BoolPref("files_home_newest", false)
    /** The sections of the home screen, from the top. */
    val homeOrder = StringPref("files_home_order", "")
    /** The system folders taken off the quick access. */
    val homeHidden = StringPref("files_home_hidden", "")
    /** The pane beside the list on a wide screen. */
    val preview = BoolPref("files_preview", true)
    /** The line that says how to use the list has been read. */
    val tipSeen = BoolPref("files_tip_seen", false)
    /** Days an item stays in the trash; 0 keeps it until the trash is emptied. */
    val trashDays = IntPref("files_trash_days", 30)
    val favorites = StringPref("files_favorites", "[]")
    val recents = StringPref("files_recents", "[]")
    val pages = StringPref("files_pages", "[]")
    /** The folders kept in step with an online folder. */
    val sync = StringPref("files_sync", "[]")
}

/** Files waiting to be pasted. */
/** What a swipe on a row can do. */
enum class SwipeKind(val id: String) { Delete("delete"), Select("select"), Favorite("favorite"), Share("share"), None("none") }

class Clip(val paths: List<String>, val move: Boolean)

/** A long task on screen. [total] is 0 while it cannot be known. */
class Work(val title: String, val name: String = "", val done: Long = 0, val total: Long = 0)

/** A name already taken during a copy: the screen asks, then completes [answer]. */
class Conflict(val existing: Entry, val answer: CompletableDeferred<Pair<Resolve, Boolean>>)

/** A folder being looked at. [root] is where going up stops and leads back to the home screen. */
data class Location(val path: String, val root: String)

/** What the screens share: where we are, what is selected, what runs. */
class Explorer(
    val engine: FileEngine,
    val settings: SettingsStore,
    private val scope: CoroutineScope,
    val volumeList: () -> List<Volume> = ::volumes,
    trashFallback: String = appDataDirectory() + "/trash",
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    /** False in tests: files are then handled on the calling thread. */
    private val background: Boolean = true,
    /** The private folder of the app: the online accounts and the copies of online files. */
    val dataDir: String = appDataDirectory(),
    private val cloudHttp: () -> HttpClient = ::cloudHttpClient,
) {
    private val cloudStore by lazy { CloudStore(engine.fs, "$dataDir/cloud.json") }
    private val http by lazy { cloudHttp() }
    private val clouds = HashMap<CloudKind, Cloud>()

    fun cloud(kind: CloudKind): Cloud = clouds.getOrPut(kind) { Cloud(kind, cloudStore, http, clock) }

    /** A folder just chosen to be kept online, synchronized as soon as the card of the previous step is gone. */
    var syncAfter by mutableStateOf<com.sanobld.suite.files.data.SyncPair?>(null)
    /** When each folder was last synchronized by opening it. */
    val syncedAt = HashMap<String, Long>()
    val now: Long get() = clock()

    /** A long task of another part of the app, with its card of progress. */
    fun task(title: String, block: suspend CoroutineScope.(progress: (String, Long, Long) -> Unit) -> Unit) =
        run(title) { block { name, done, total -> work = Work(title, name, done, total) } }

    val trash = Trash(
        engine,
        // The system drive of a computer keeps its trash with the data of the app, not at its top
        roots = { volumeList().filter { it.kind != VolumeKind.Root && it.kind != VolumeKind.Home && it.kind != VolumeKind.Cloud && PlatformCaps.name != "ios" }.map { it.path } },
        fallback = trashFallback,
        clock = clock,
    )

    var location by mutableStateOf<Location?>(null)
        private set
    /** 1 when the last move went deeper, -1 when it came back: the screens slide that way. */
    var direction by mutableIntStateOf(1)
        private set
    /** Set while another app waits for files to be chosen. */
    var pick by mutableStateOf<Request.Pick?>(null)

    var selection by mutableStateOf<Set<String>>(emptySet())
    var clip by mutableStateOf<Clip?>(null)
    var work by mutableStateOf<Work?>(null)
        private set
    var conflict by mutableStateOf<Conflict?>(null)
        private set
    /** Goes up after every change, so that lists read the disk again. */
    var revision by mutableIntStateOf(0)
        private set
    /** What just went to the trash, while it can be taken back with one touch. */
    var undo by mutableStateOf<List<Trashed>?>(null)
        private set
    private var undoJob: Job? = null
    private var job: Job? = null
    /** Where the list of each folder was left, to come back to the same line. */
    val scrolls = HashMap<String, Pair<Int, Int>>()

    fun open(path: String, root: String? = null) {
        val from = location
        val inside = root ?: from?.root?.takeIf { engine.isInside(path, it) } ?: rootOf(path)
        direction = if (from == null || path.length >= from.path.length) 1 else -1
        selection = emptySet()
        location = Location(path, inside)
    }

    private fun rootOf(path: String): String =
        volumeList().map { it.path }.filter { engine.isInside(path, it) }.maxByOrNull { it.length } ?: path

    /** One level up; from a root, back home. */
    fun up() {
        val at = location ?: return
        direction = -1
        selection = emptySet()
        val parent = engine.parent(at.path)
        location = if (at.path == at.root || parent == null) null else Location(parent, at.root)
    }

    fun home() {
        direction = -1
        selection = emptySet()
        location = null
    }

    fun refresh() {
        revision++
    }

    fun toggle(path: String) {
        selection = if (path in selection) selection - path else selection + path
    }

    val sortKey: SortKey get() = SortKey.entries.firstOrNull { it.id == settings.get(FilesPrefs.sort) } ?: SortKey.Name

    // ── Favourites and recent files ──────────────────────────────────────────

    private val json = Json

    fun paths(pref: StringPref): List<String> = decodePaths(settings.get(pref))

    fun decodePaths(text: String): List<String> = runCatching { json.decodeFromString(ListSerializer(String.serializer()), text) }.getOrDefault(emptyList())

    internal fun save(pref: StringPref, list: List<String>) = settings.put(pref, json.encodeToString(ListSerializer(String.serializer()), list))

    private fun leftPages() = paths(FilesPrefs.pages)

    /** The page a long document was left at, 0 for a new one. */
    fun pageLeftAt(path: String): Int = leftPages().firstOrNull { it.substringAfter('|') == path }?.substringBefore('|')?.toIntOrNull() ?: 0

    /** The last fifty documents read, each with its page. */
    fun leavePageAt(path: String, page: Int) {
        val others = leftPages().filter { it.substringAfter('|') != path }
        save(FilesPrefs.pages, (if (page > 0) listOf("$page|$path") + others else others).take(50))
    }

    fun toggleFavorite(path: String) {
        val now = paths(FilesPrefs.favorites)
        save(FilesPrefs.favorites, if (path in now) now - path else now + path)
    }

    fun opened(path: String) = save(FilesPrefs.recents, (listOf(path) + (paths(FilesPrefs.recents) - path)).take(20))

    fun clearRecents() = save(FilesPrefs.recents, emptyList())

    // ── Work on files ────────────────────────────────────────────────────────

    val busy: Boolean get() = job?.isActive == true

    fun cancel() {
        conflict?.answer?.cancel()
        job?.cancel()
    }

    /** Runs one long task at a time. The lists are read again when it ends, however it ends. */
    private fun run(title: String, block: suspend CoroutineScope.() -> Unit) {
        if (busy) {
            M3Overlay.toast(tx("files_busy"))
            return
        }
        work = Work(title)
        job = scope.launch {
            try {
                if (background) withContext(IoDispatcher) { block() } else block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                M3Overlay.toast(tx("files_error", mapOf("message" to (e.message ?: e.toString()))))
            } finally {
                work = null
                conflict = null
                revision++
            }
        }
    }

    private fun report(result: Outcome, ok: String) {
        if (result.failed.isNotEmpty()) {
            M3Overlay.toast(tx("files_failed", mapOf("names" to result.failed.take(3).joinToString() + if (result.failed.size > 3) "…" else "", "count" to "${result.failed.size}")))
        } else {
            M3Overlay.toast(ok)
        }
    }

    private suspend fun ask(existing: Entry, remembered: Array<Resolve?>): Resolve {
        remembered[0]?.let { return it }
        val answer = CompletableDeferred<Pair<Resolve, Boolean>>()
        conflict = Conflict(existing, answer)
        val (choice, all) = answer.await()
        conflict = null
        if (all) remembered[0] = choice
        return choice
    }

    fun paste(destination: String) {
        val clip = clip ?: return
        if (clip.move) this.clip = null
        transfer(clip.paths, destination, clip.move)
    }

    fun transfer(paths: List<String>, destination: String, move: Boolean) {
        val title = tx(if (move) "files_moving" else "files_copying")
        run(title) {
            val remembered = arrayOfNulls<Resolve>(1)
            val result = engine.transfer(
                paths, destination, move,
                ask = { ask(it, remembered) },
                isCancelled = { !isActive },
                progress = { p: Progress -> work = Work(title, p.current, p.doneBytes, p.totalBytes) },
            )
            filesChanged(result.done + if (move) paths else emptyList())
            report(result, tx(if (move) "files_moved" else "files_copied"))
        }
    }

    /** To the trash, with a button to take it back. */
    fun trash(paths: List<String>) {
        selection = emptySet()
        run(tx("files_deleting")) {
            val failed = mutableListOf<String>()
            val items = trash.put(paths, failed) { !isActive }
            filesChanged(paths)
            if (failed.isNotEmpty()) report(Outcome(emptyList(), failed, 0), "")
            else if (items.isNotEmpty()) offerUndo(items)
        }
    }

    private fun offerUndo(items: List<Trashed>) {
        undoJob?.cancel()
        undo = items
        undoJob = scope.launch {
            delay(7000)
            undo = null
        }
    }

    fun undoLast() {
        val items = undo ?: return
        dismissUndo()
        restore(items)
    }

    fun dismissUndo() {
        undoJob?.cancel()
        undo = null
    }

    fun restore(items: List<Trashed>) = run(tx("files_restoring")) {
        val back = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (item in items) {
            ensureActive()
            work = Work(tx("files_restoring"), item.name)
            trash.restore(item)?.let { back += it } ?: run { failed += item.name }
        }
        filesChanged(back)
        report(Outcome(back, failed, 0), tx("files_restored"))
    }

    fun purge(items: List<Trashed>) = run(tx("files_deleting")) {
        for (item in items) {
            ensureActive()
            work = Work(tx("files_deleting"), item.name)
            trash.purge(item)
        }
    }

    /** Deletes without the trash. The screen has asked first. */
    fun deleteForever(paths: List<String>) {
        selection = emptySet()
        run(tx("files_deleting")) {
            val result = engine.delete(paths, { !isActive }) { work = Work(tx("files_deleting"), it) }
            filesChanged(paths)
            report(result, tx("files_deleted"))
        }
    }

    fun compress(paths: List<String>, folder: String, name: String, trashAfter: Boolean = false) {
        selection = emptySet()
        run(tx("files_compressing")) {
            val target = engine.child(folder, freeName(if (name.endsWith(".zip", true)) name else "$name.zip", false) { engine.exists(engine.child(folder, it)) })
            Archives.zip(engine.fs, paths, target, { !isActive }) { done, total, file -> work = Work(tx("files_compressing"), file, done, total) }
            filesChanged(listOf(target))
            // Only once the archive is whole, and to the trash: the originals can still be taken back
            if (trashAfter && isActive) putAway(paths) else M3Overlay.toast(tx("files_compressed"))
        }
    }

    /**
     * Unpacks each archive next to itself, in a new folder named after it ([name] for a single one). With
     * [trashAfter], an archive goes to the trash, but only after all of it came out.
     */
    fun extract(archives: List<String>, name: String? = null, trashAfter: Boolean = settings.get(FilesPrefs.extractTrash)) {
        selection = emptySet()
        run(tx("files_extracting")) {
            var count = 0
            val done = mutableListOf<String>()
            try {
                for (archive in archives) {
                    val folder = engine.parent(archive) ?: continue
                    val file = archive.substringAfterLast('/').substringAfterLast('\\')
                    val wanted = name?.takeIf { archives.size == 1 } ?: archiveBaseName(file)
                    val target = engine.child(folder, freeName(wanted, true) { engine.exists(engine.child(folder, it)) })
                    try {
                        count += Archives.extract(engine.fs, archive, target, { !isActive }) { work = Work(tx("files_extracting"), it) }
                        filesChanged(listOf(target))
                        if (isActive) done += archive
                    } catch (e: Throwable) {
                        // Half an unpacked folder is worse than none
                        engine.delete(listOf(target))
                        throw e
                    }
                }
                M3Overlay.toast(tx("files_extracted", mapOf("count" to "$count")))
            } finally {
                if (trashAfter && done.isNotEmpty()) putAway(done)
            }
        }
    }

    fun extract(archive: String) = extract(listOf(archive))

    private suspend fun putAway(paths: List<String>) {
        val failed = mutableListOf<String>()
        // Asked for before the work was stopped: what came out whole is still cleared away
        val items = withContext(NonCancellable) { trash.put(paths, failed) { false } }
        filesChanged(paths)
        if (failed.isNotEmpty()) report(Outcome(emptyList(), failed, 0), "") else if (items.isNotEmpty()) offerUndo(items)
    }

    /** A second copy beside each one, under a free name. */
    fun duplicate(paths: List<String>) {
        selection = emptySet()
        run(tx("files_copying")) {
            val title = tx("files_copying")
            for ((folder, here) in paths.groupBy { engine.parent(it) }) {
                if (folder == null) continue
                val result = engine.transfer(
                    here, folder, false,
                    ask = { Resolve.KeepBoth },
                    isCancelled = { !isActive },
                    progress = { p: Progress -> work = Work(title, p.current, p.doneBytes, p.totalBytes) },
                )
                filesChanged(result.done)
                if (result.failed.isNotEmpty()) report(result, "")
            }
        }
    }

    /** "Name (1).jpg", "Name (2).jpg"… in the order given. Each keeps its own ending. */
    fun renameAll(paths: List<String>, base: String) {
        selection = emptySet()
        run(tx("files_rename")) {
            val changed = mutableListOf<String>()
            val failed = mutableListOf<String>()
            var number = 0
            for (path in paths) {
                val entry = engine.entry(path) ?: continue
                val folder = engine.parent(path) ?: continue
                val ending = if (entry.dir || entry.extension.isEmpty()) "" else "." + entry.name.substringAfterLast('.')
                var name: String
                do {
                    number++
                    name = "$base ($number)$ending"
                } while (engine.exists(engine.child(folder, name)))
                try {
                    changed += listOf(path, engine.rename(path, name))
                } catch (e: Exception) {
                    failed += entry.name
                }
            }
            filesChanged(changed)
            if (failed.isNotEmpty()) report(Outcome(emptyList(), failed, 0), "")
        }
    }

    fun purgeOld() = scope.launch {
        if (background) withContext(IoDispatcher) { trash.purgeOlderThan(settings.get(FilesPrefs.trashDays)) }
        else trash.purgeOlderThan(settings.get(FilesPrefs.trashDays))
    }

    /** A path as a person says it: the name of the storage instead of its system folder. */
    fun displayPath(path: String): String {
        val volume = volumeList().filter { it.kind != VolumeKind.Root && engine.isInside(path, it.path) }.maxByOrNull { it.path.length } ?: return path
        val rest = path.removePrefix(volume.path).replace('\\', '/').trim('/')
        return listOf(com.sanobld.suite.files.ui.volumeName(volume), rest).filter { it.isNotEmpty() }.joinToString("/")
    }

    /** Sizes written the way of the language. */
    fun size(bytes: Long): String {
        val code = LocaleManager.code.value
        val units = if (code == "fr") listOf("o", "Ko", "Mo", "Go", "To") else listOf("B", "KB", "MB", "GB", "TB")
        return formatSize(bytes, comma = code in setOf("fr", "es", "pt", "de", "it", "ru"), units = units)
    }
}

/** The one explorer of the running app. Tests put theirs with [install]. */
object Files {
    private var current: Explorer? = null

    val explorer: Explorer
        get() = current ?: SuiteContainer.instance.let { c ->
            Explorer(FileEngine(systemFs, ::setModified), c.settings, c.appScope).also {
                current = it
                it.purgeOld()
                it.clearCloudCache()
            }
        }

    fun install(explorer: Explorer) {
        current = explorer
    }
}
