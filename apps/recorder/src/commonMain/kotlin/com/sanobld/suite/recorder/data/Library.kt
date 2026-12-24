package com.sanobld.suite.recorder.data

import com.sanobld.suite.recorder.audio.Keeps
import com.sanobld.suite.recorder.audio.LevelMeter
import com.sanobld.suite.recorder.audio.Levels
import com.sanobld.suite.recorder.audio.WavReader
import com.sanobld.suite.recorder.audio.cutWav
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import kotlin.time.Clock

/** How long the bin keeps a recording. */
const val BIN_DAYS = 30
private const val DAY_MS = 24 * 3600 * 1000L

/** The files of the device. */
expect val deviceFiles: FileSystem

/**
 * The recordings, one set of files each: <id>.wav (sound), <id>.levels (waveform) and <id>.json (the rest).
 * The sound is written first: a .wav alone is a recording cut short, and [load] brings it back.
 */
class Library(private val fs: FileSystem, private val dir: Path, private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() }) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _all = MutableStateFlow<List<Recording>>(emptyList())

    /** Every recording, those of the bin included. */
    val all: StateFlow<List<Recording>> = _all

    fun wav(id: String): Path = dir / "$id.wav"
    private fun levelsFile(id: String): Path = dir / "$id.levels"
    private fun infoFile(id: String): Path = dir / "$id.json"

    fun get(id: String): Recording? = _all.value.firstOrNull { it.id == id }

    /** Reads the folder. [recoveredTitle] names a recording that was cut short. */
    fun load(recoveredTitle: () -> String) {
        fs.createDirectories(dir)
        val files = fs.list(dir)
        files.filter { it.name.endsWith(".part") }.forEach { fs.delete(it, mustExist = false) }
        val found = files.filter { it.name.endsWith(".wav") }.mapNotNull { path ->
            val id = path.name.removeSuffix(".wav")
            runCatching { json.decodeFromString(Recording.serializer(), fs.read(infoFile(id)) { readUtf8() }) }.getOrNull() ?: recover(id, recoveredTitle)
        }
        val limit = now() - BIN_DAYS * DAY_MS
        val (old, kept) = found.partition { it.deletedAt != null && it.deletedAt < limit }
        old.forEach { deleteFiles(it.id) }
        _all.value = kept
    }

    private fun recover(id: String, title: () -> String): Recording? {
        val duration = runCatching { WavReader(fs, wav(id)).let { r -> r.format.msOf(r.frames).also { r.close() } } }.getOrDefault(0)
        if (duration < 500) {
            deleteFiles(id)
            return null
        }
        val created = id.substringBefore('-').toLongOrNull() ?: now()
        return Recording(id, title(), created, duration).also(::save)
    }

    /** A name for the files of a new recording. It starts with the time, so that a recovered recording keeps its date. */
    fun newId(): String = "${now()}-${Random.nextInt(0x1000, 0x10000).toString(16)}"

    /** "Recording 4" after "Recording 3". */
    fun nextTitle(base: String): String {
        val last = _all.value.mapNotNull { r -> r.title.takeIf { it.startsWith("$base ") }?.substring(base.length + 1)?.toIntOrNull() }.maxOrNull() ?: 0
        return "$base ${last + 1}"
    }

    fun add(recording: Recording, levels: Levels) {
        saveLevels(recording.id, levels)
        save(recording)
        _all.update { list -> list.filter { it.id != recording.id } + recording }
    }

    fun update(id: String, change: (Recording) -> Recording) {
        var changed: Recording? = null
        _all.update { list -> list.map { r -> if (r.id == id) change(r).also { changed = it } else r } }
        changed?.let(::save)
    }

    fun moveToBin(id: String) = update(id) { it.copy(deletedAt = now()) }
    fun restore(id: String) = update(id) { it.copy(deletedAt = null) }

    fun deleteForever(id: String) {
        _all.update { list -> list.filter { it.id != id } }
        deleteFiles(id)
    }

    fun emptyBin() = _all.value.filter { it.deletedAt != null }.forEach { deleteForever(it.id) }

    fun deleteFiles(id: String) = listOf(infoFile(id), levelsFile(id), wav(id)).forEach { fs.delete(it, mustExist = false) }

    fun levels(id: String): Levels {
        runCatching { return Levels(fs.read(levelsFile(id)) { readByteArray() }) }
        val levels = Levels()
        runCatching {
            val reader = WavReader(fs, wav(id))
            val meter = LevelMeter(reader.format, levels::add)
            val buffer = ShortArray(reader.format.sampleRate * reader.format.channels)
            var at = 0L
            while (at < reader.frames) {
                val n = reader.read(at, buffer)
                if (n == 0) break
                meter.feed(buffer, n * reader.format.channels)
                at += n
            }
            reader.close()
            saveLevels(id, levels)
        }
        return levels
    }

    /** Keeps only [keeps]. With [copyTitle] the result is a new recording and the old one does not change. */
    fun cut(id: String, keeps: Keeps, copyTitle: String?, onProgress: (Float) -> Unit = {}): Recording {
        val old = checkNotNull(get(id))
        val part = dir / "$id.part"
        try {
            val levels = cutWav(fs, wav(id), part, keeps, onProgress)
            val result = old.copy(
                id = if (copyTitle != null) newId() else id,
                title = copyTitle ?: old.title,
                createdAt = if (copyTitle != null) now() else old.createdAt,
                favorite = copyTitle == null && old.favorite,
                durationMs = keeps.durationMs,
                markers = old.markers.mapNotNull(keeps::map),
                transcript = old.transcript?.cut(keeps)?.takeIf { it.segments.isNotEmpty() },
            )
            fs.atomicMove(part, wav(result.id))
            add(result, levels)
            return result
        } finally {
            fs.delete(part, mustExist = false)
        }
    }

    private fun saveLevels(id: String, levels: Levels) = fs.write(levelsFile(id)) { write(levels.toByteArray()) }

    private fun save(r: Recording) {
        // Two steps, so that a full disk never leaves half a file
        val part = dir / "${r.id}.json.part"
        fs.write(part) { writeUtf8(json.encodeToString(Recording.serializer(), r)) }
        fs.atomicMove(part, infoFile(r.id))
    }
}
