package com.sanobld.suite.maps.nav

import kotlinx.coroutines.flow.StateFlow

/**
 * A neural voice that runs on the device (Piper, https://github.com/rhasspy/piper), downloaded once. Only voices
 * whose recordings are free to share are listed: public domain, CC0, CC BY, CC BY-SA or Apache 2.0.
 */
class VoiceModel(
    val id: String, val language: String, val female: Boolean, val name: String,
    /** Name of its archive among the models of sherpa-onnx. */
    val model: String,
    val sid: Int, val megabytes: Int,
    /** SHA-256 of the archive: anything else is refused. */
    val sha256: String,
)

val VoiceModels = listOf(
    VoiceModel("fr-f", "fr", female = true, "Siwis", "fr_FR-siwis-medium", sid = 0, megabytes = 21,
        "3909cff9b3cfd4820c66aa13bf554315c82e34899c161f0b446ece372bc4b5ec"),
    VoiceModel("fr-m", "fr", female = false, "Pierre", "fr_FR-upmc-medium", sid = 1, megabytes = 23,
        "ec4930dd3778e19e6ea2bc0d16c5a50a82f428ba7ee43dceab1df7efbaf9f1d3"),
    VoiceModel("en-f", "en", female = true, "LJ", "en_US-ljspeech-medium", sid = 0, megabytes = 21,
        "24dc3bd77dd48c291e52c297878d3437c9492f245d823d7f6a06c4bbb67f4b6b"),
    VoiceModel("en-m", "en", female = false, "John", "en_US-john-medium", sid = 0, megabytes = 21,
        "2ea2f6cf88bba033be71c941d00cd4d2af35d23655b5d68b7fe8239d519f17b4"),
    VoiceModel("de-f", "de", female = true, "Kerstin", "de_DE-kerstin-low", sid = 0, megabytes = 21,
        "bcd8039667940cf2efc939b844f4b33d0823096572fcc1a8caaa2faa77f3379c"),
    VoiceModel("de-m", "de", female = false, "Thorsten", "de_DE-thorsten-medium", sid = 0, megabytes = 21,
        "07e240b7b9c1fc9211d5a69512f8cbe11b3286c2ed79c15c076ac6ed427fdf13"),
    VoiceModel("es-f", "es", female = true, "Claude", "es_MX-claude-high", sid = 0, megabytes = 21,
        "0f9fc9c07d2e17bdc0f5f33a657addae92085da85704cb86a861e59d32f3bbfa"),
    VoiceModel("es-m", "es", female = false, "Dave", "es_ES-davefx-medium", sid = 0, megabytes = 21,
        "8bb8ac1cefb727caec9bd9c6c3185c673c8b42c53bd29bb25d5a7715dac37125"),
    VoiceModel("pt-m", "pt", female = false, "Faber", "pt_BR-faber-medium", sid = 0, megabytes = 21,
        "dbc8b1d7d729fd417ea78a350ed35696c928770ac93513d3f507bd4e88eee3fd"),
    VoiceModel("ru-m", "ru", female = false, "Dmitri", "ru_RU-dmitri-medium", sid = 0, megabytes = 21,
        "7636793307f634ce54c6e65528a91a61683114f1a6635a08caf64ba6c54e6a63"),
)

/** What runs the neural voices; only Android has one for now. */
interface VoicePacks {
    /** Enough memory and a 64 bit processor: elsewhere the voice of the phone is kept. */
    fun capable(): Boolean
    fun installed(voice: VoiceModel): Boolean
    /** The voice being downloaded and how far, 0 to 1. */
    val progress: StateFlow<Pair<String, Float>?>
    fun install(voice: VoiceModel, done: (Boolean) -> Unit)
    fun remove(voice: VoiceModel)
    /** Says [text]; [otherwise] runs if this voice cannot after all. */
    fun speak(voice: VoiceModel, text: String, volume: Float, otherwise: () -> Unit)
    fun stop()
}

object Voices {
    var packs: VoicePacks? = null

    /** The chosen voice, if it speaks [language] and is on the device. */
    fun ready(id: String, language: String): VoiceModel? =
        VoiceModels.firstOrNull { it.id == id && it.language == language.take(2) && packs?.installed(it) == true }
}
