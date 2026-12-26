package com.sanobld.suite.recorder

import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.SupportedLocales
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.StringPref
import com.sanobld.suite.recorder.audio.PcmFormat

/** Settings of the recorder, on top of the common ones. */
object RecorderPrefs {
    val quality = StringPref("recorder_quality", Quality.Standard.key)

    /** Language of the last transcription. Empty: the language of the app. */
    val language = StringPref("recorder_language")
    val model = StringPref("recorder_model", "base")

    /** Seconds waited before a recording starts. */
    val countdown = StringPref("recorder_countdown", "0")

    /** Order of the list, a [Sort] key. */
    /** Asks for a name as soon as a recording ends. */
    val askName = BoolPref("recorder_ask_name", false)
    val sort = StringPref("recorder_sort", Sort.Newest.key)
}

enum class Sort(val key: String) {
    Newest("newest"), Oldest("oldest"), Longest("longest"), Name("name");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Newest
    }
}

/** How a recording is made. The sound is not compressed, so its size only depends on this. */
enum class Quality(val key: String, val format: PcmFormat) {
    Voice("voice", PcmFormat(16_000, 1)),
    Standard("standard", PcmFormat(44_100, 1)),
    High("high", PcmFormat(48_000, 2));

    val bytesPerHour: Long get() = 3600L * format.sampleRate * format.frameBytes

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Standard
    }
}

fun SettingsStore.speechLanguage(): String = get(RecorderPrefs.language).ifEmpty { LocaleManager.code.value }

/** Languages offered for the transcription, with their own names. */
val speechLanguages: List<Pair<String, String>> = (
    SupportedLocales.map { it.code to it.nativeName } +
        listOf(
            "nl" to "Nederlands", "pl" to "Polski", "tr" to "Türkçe", "uk" to "Українська", "ro" to "Română",
            "el" to "Ελληνικά", "sv" to "Svenska", "cs" to "Čeština", "ko" to "한국어", "hi" to "हिन्दी", "vi" to "Tiếng Việt",
        )
    )
