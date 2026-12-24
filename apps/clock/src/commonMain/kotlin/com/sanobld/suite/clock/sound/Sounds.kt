package com.sanobld.suite.clock.sound

import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.core.appDataDirectory
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.SettingsStore
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/**
 * A sound the person can pick. The id says where it comes from:
 * "tone:dawn" (made by the app), "file:xyz.mp3" (imported), "system:<address>" (Android), "silent".
 */
class SoundChoice(val id: String, val title: String)

sealed interface SoundSource {
    class Wav(val name: String, val bytes: () -> ByteArray) : SoundSource
    class File(val path: String) : SoundSource
    class System(val address: String) : SoundSource
}

expect fun deviceFiles(): FileSystem

object Sounds {
    const val SILENT = "silent"
    private const val MAX_BYTES = 30 * 1024 * 1024

    private fun folder(): Path = appDataDirectory().toPath() / "sounds"

    fun tones(): List<SoundChoice> = Tone.entries.map { SoundChoice("tone:${it.id}", tx("clock_tone_${it.id}")) }

    fun imported(settings: SettingsStore): List<SoundChoice> =
        settings.get(ClockPrefs.sounds).lines().filter { '|' in it }.map { SoundChoice("file:" + it.substringBefore('|'), it.substringAfter('|')) }

    /** Null for silence. An unknown id gives the first tone: an alarm must never be silent by accident. */
    fun source(id: String): SoundSource? = when {
        id == SILENT -> null
        id.startsWith("file:") -> SoundSource.File((folder() / id.removePrefix("file:")).toString())
        id.startsWith("system:") -> SoundSource.System(id.removePrefix("system:"))
        else -> (Tone.entries.firstOrNull { "tone:${it.id}" == id } ?: Tone.Dawn).source()
    }

    /** Title of [id] for a settings row. System sounds are looked up in [system]. */
    fun title(id: String, settings: SettingsStore, system: List<SoundChoice>): String = when (id) {
        "" -> tx("clock_sound_default")
        SILENT -> tx("clock_sound_silent")
        else -> (tones() + imported(settings) + system).firstOrNull { it.id == id }?.title ?: tx("clock_sound_unknown")
    }

    /** Keeps a copy of the file. Null when it is too big or cannot be written. */
    fun import(settings: SettingsStore, name: String, bytes: ByteArray): SoundChoice? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        val extension = name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5).ifEmpty { "bin" }
        val title = name.substringBeforeLast('.').replace('|', ' ').replace('\n', ' ').trim().ifEmpty { tx("clock_sound") }
        // Same content, same file: importing twice does not fill the device
        val file = bytes.contentHashCode().toUInt().toString(16) + "-" + bytes.size + "." + extension
        return try {
            deviceFiles().createDirectories(folder())
            deviceFiles().write(folder() / file) { write(bytes) }
            val lines = settings.get(ClockPrefs.sounds).lines().filter { '|' in it && it.substringBefore('|') != file }
            settings.put(ClockPrefs.sounds, (lines + "$file|$title").joinToString("\n"))
            SoundChoice("file:$file", title)
        } catch (_: Exception) {
            null
        }
    }

    fun delete(settings: SettingsStore, id: String) {
        val file = id.removePrefix("file:")
        settings.put(ClockPrefs.sounds, settings.get(ClockPrefs.sounds).lines().filter { '|' in it && it.substringBefore('|') != file }.joinToString("\n"))
        runCatching { deviceFiles().delete(folder() / file) }
    }
}
