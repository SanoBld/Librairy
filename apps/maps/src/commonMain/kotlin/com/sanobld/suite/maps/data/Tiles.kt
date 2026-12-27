package com.sanobld.suite.maps.data

import com.sanobld.suite.core.IoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.time.Clock
import kotlin.time.TimeSource

data class TileId(val z: Int, val x: Int, val y: Int) {
    fun parent() = TileId(z - 1, x shr 1, y shr 1)
}

/**
 * Tiles in memory and on disk. [get] answers at once with what is there and asks for the rest;
 * [version] changes each time a tile arrives, so that the map is drawn again.
 * Everything but the reading and the network runs on the thread of the screen.
 */
class TileStore<T : Any>(
    private val backend: Backend,
    private val folder: String?,
    private val decode: (ByteArray) -> T,
    private val scope: CoroutineScope,
    private val screen: kotlin.coroutines.CoroutineContext = Dispatchers.Main,
    /** Address of a tile. */
    private val address: suspend (TileId) -> String = { id ->
        backend.tileTemplate().replace("{z}", "${id.z}").replace("{x}", "${id.x}").replace("{y}", "${id.y}")
    },
    private val extension: String = "pbf",
    /** The squares downloaded on purpose, looked at first and never pruned. */
    private val downloaded: String? = null,
    /** Tiles kept in memory: more than a screen can show. */
    private val held: Int = 140,
) {
    private val memory = LinkedHashMap<TileId, T>()
    private val asked = mutableSetOf<TileId>()
    private val failed = mutableMapOf<TileId, TimeSource.Monotonic.ValueTimeMark>()
    private val gate = Semaphore(4)
    private val changes = MutableStateFlow(0)
    val version: StateFlow<Int> = changes

    fun get(id: TileId): T? {
        val found = memory.remove(id)
        if (found != null) {
            memory[id] = found // Most recently used last
            return found
        }
        if (id in asked || failed[id]?.let { it.elapsedNow().inWholeSeconds < 20 } == true) return null
        // A fast scroll asks for many tiles: the ones still waiting are asked again if still on screen
        if (asked.size > 64) return null
        asked += id
        scope.launch(screen) {
            try {
                val tile = withContext(IoDispatcher) { gate.withPermit { load(id) } }
                if (tile == null) {
                    failed[id] = TimeSource.Monotonic.markNow()
                } else {
                    memory[id] = tile
                    while (memory.size > held) memory.remove(memory.keys.first())
                    changes.value++
                }
            } finally {
                asked -= id
            }
        }
        return null
    }

    /** Only what is already in memory. */
    fun peek(id: TileId): T? = memory[id]

    private suspend fun load(id: TileId): T? = try {
        val file = folder?.let { "$it/${id.z}-${id.x}-${id.y}.$extension".toPath() }
        fun read(f: okio.Path) = if (FileSystem.SYSTEM.exists(f)) FileSystem.SYSTEM.read(f) { readByteArray() } else null
        val kept = file?.let(::read)
        // A square seen more than a month ago is asked again, the old one serves without a network
        val stale = kept != null && file != null &&
            Clock.System.now().toEpochMilliseconds() - (FileSystem.SYSTEM.metadata(file).lastModifiedAtMillis ?: 0) > 30L * 86_400_000
        fun own() = downloaded?.let { read("$it/${id.z}-${id.x}-${id.y}.$extension".toPath()) }
        val fresh = if (kept != null && !stale) kept else own() ?: try {
            backend.tile(address(id))?.also { if (file != null) keep(file, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val bytes = fresh ?: kept
        bytes?.let(decode)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private var written = 0

    /** The disk keeps about 200 MB of the areas seen last, so they show without a network. */
    private fun keep(file: okio.Path, bytes: ByteArray) {
        runCatching {
            val fs = FileSystem.SYSTEM
            val dir = file.parent!!
            fs.createDirectories(dir)
            fs.write(file) { write(bytes) }
            if (written++ % 200 == 0) {
                val all = fs.list(dir).map { it to fs.metadata(it) }.sortedByDescending { it.second.lastModifiedAtMillis ?: 0 }
                var total = 0L
                for ((path, info) in all) {
                    total += info.size ?: 0
                    if (total > 200_000_000) fs.delete(path)
                }
            }
        }
    }

    /** Reads again what is asked: what is on the device has changed. */
    fun forget() {
        memory.clear()
        failed.clear()
        changes.value++
    }

    fun clear() {
        memory.clear()
        failed.clear()
        folder?.let { dir -> runCatching { FileSystem.SYSTEM.list(dir.toPath()).forEach { FileSystem.SYSTEM.delete(it) } } }
        changes.value++
    }
}
