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
        if (asked.size > 48) return null
        asked += id
        scope.launch(screen) {
            try {
                val tile = withContext(IoDispatcher) { gate.withPermit { load(id) } }
                if (tile == null) {
                    failed[id] = TimeSource.Monotonic.markNow()
                } else {
                    memory[id] = tile
                    while (memory.size > 96) memory.remove(memory.keys.first())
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
        val kept = file?.takeIf { FileSystem.SYSTEM.exists(it) }?.let { f -> FileSystem.SYSTEM.read(f) { readByteArray() } }
        val bytes = kept ?: backend.tile(address(id))?.also { if (file != null) keep(file, it) }
        bytes?.let(decode)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private var written = 0

    /** The disk keeps about 50 MB of the areas seen last, so they show without a network. */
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
                    if (total > 50_000_000) fs.delete(path)
                }
            }
        }
    }

    fun clear() {
        memory.clear()
        failed.clear()
        folder?.let { dir -> runCatching { FileSystem.SYSTEM.list(dir.toPath()).forEach { FileSystem.SYSTEM.delete(it) } } }
        changes.value++
    }
}
