package com.sanobld.suite.maps.data

import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.data.ListPref
import com.sanobld.suite.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.math.floor
import kotlin.time.Clock

/**
 * An area kept on the device: its corners, its size and when it was downloaded (seconds since 1970).
 */
data class OfflineArea(val name: String, val south: Double, val west: Double, val north: Double, val east: Double, val bytes: Long, val saved: Long) {
    fun write() = listOf(name.replace('|', ' '), south, west, north, east, bytes, saved).joinToString("|")

    /** Older than a month: worth downloading again. */
    fun old(now: Long = Clock.System.now().epochSeconds) = now - saved > 30 * 86_400

    fun tiles(): List<TileId> = tilesOf(south, west, north, east)

    companion object {
        fun read(line: String): OfflineArea? {
            val p = line.split('|')
            if (p.size != 7) return null
            return OfflineArea(
                p[0], p[1].toDoubleOrNull() ?: return null, p[2].toDoubleOrNull() ?: return null, p[3].toDoubleOrNull() ?: return null,
                p[4].toDoubleOrNull() ?: return null, p[5].toLongOrNull() ?: return null, p[6].toLongOrNull() ?: return null,
            )
        }
    }
}

/** Every square of the data needed to look at these corners, from far away to close up. */
fun tilesOf(south: Double, west: Double, north: Double, east: Double): List<TileId> = buildList {
    for (z in 0..14) {
        val n = 1 shl z
        fun cell(v: Double) = floor(v * n).toInt().coerceIn(0, n - 1)
        for (x in cell(worldX(west))..cell(worldX(east))) for (y in cell(worldY(north))..cell(worldY(south))) {
            add(TileId(z, x, y))
            // Never count past what may be downloaded anyway
            if (size > OfflineMaps.MOST_TILES) return@buildList
        }
    }
}

/** What is being downloaded. */
data class Download(val name: String, val done: Int, val total: Int)

val OfflinePref = ListPref("maps_offline")

/**
 * The areas downloaded to look at the map without a network. The terms of OpenFreeMap set the bounds: each
 * download is asked by the person, holds at most 3000 squares and 50 MB, four requests at a time at the most.
 */
class OfflineMaps(
    private val backend: Backend,
    val folder: String?,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) {
    private val _download = MutableStateFlow<Download?>(null)
    val download: StateFlow<Download?> = _download
    private var job: Job? = null

    fun areas(): List<OfflineArea> = settings.get(OfflinePref).mapNotNull(OfflineArea::read)

    /** Downloads, or downloads again, [area]. [result] says how it went: null when well, else a text key. */
    fun fetch(area: OfflineArea, result: (String?) -> Unit) {
        val dir = folder ?: return result("maps_offline_failed")
        if (_download.value != null) return
        val tiles = area.tiles()
        if (tiles.size > MOST_TILES) return result("maps_offline_too_big")
        _download.value = Download(area.name, 0, tiles.size)
        job = scope.launch {
            var problem: String? = null
            var bytes = 0L
            try {
                val template = backend.tileTemplate()
                val gate = Semaphore(3)
                var done = 0
                for (group in tiles.chunked(24)) {
                    val got = coroutineScope {
                        group.map { id ->
                            async {
                                gate.withPermit {
                                    val data = backend.tile(template.replace("{z}", "${id.z}").replace("{x}", "${id.x}").replace("{y}", "${id.y}"))
                                        ?: throw IllegalStateException("no tile")
                                    withContext(IoDispatcher) {
                                        FileSystem.SYSTEM.createDirectories(dir.toPath())
                                        FileSystem.SYSTEM.write(path(dir, id)) { write(data) }
                                    }
                                    data.size.toLong()
                                }
                            }
                        }.awaitAll()
                    }
                    bytes += got.sum()
                    done += group.size
                    _download.value = Download(area.name, done, tiles.size)
                    if (bytes > MOST_BYTES) {
                        problem = "maps_offline_too_big"
                        break
                    }
                }
                if (problem == null) {
                    val kept = area.copy(bytes = bytes, saved = Clock.System.now().epochSeconds)
                    settings.put(OfflinePref, areas().filter { it.name != area.name }.map { it.write() } + kept.write())
                } else delete(area)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                problem = "maps_offline_failed"
            } finally {
                _download.value = null
            }
            result(problem)
        }
    }

    fun cancel() {
        job?.cancel()
        _download.value = null
    }

    /** Forgets [area] and removes the squares no other area needs. */
    fun delete(area: OfflineArea) {
        val others = areas().filter { it.name != area.name }
        settings.put(OfflinePref, others.map { it.write() })
        val dir = folder ?: return
        val needed = others.flatMapTo(HashSet()) { it.tiles() }
        for (id in area.tiles()) if (id !in needed) runCatching { FileSystem.SYSTEM.delete(path(dir, id), mustExist = false) }
    }

    private fun path(dir: String, id: TileId) = "$dir/${id.z}-${id.x}-${id.y}.pbf".toPath()

    companion object {
        const val MOST_TILES = 3000
        const val MOST_BYTES = 50_000_000L
    }
}
