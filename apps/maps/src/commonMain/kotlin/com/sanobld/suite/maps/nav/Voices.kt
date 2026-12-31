package com.sanobld.suite.maps.nav

import kotlinx.coroutines.flow.StateFlow

/**
 * A natural voice that runs on the device, downloaded once. One pack (Supertonic 3, OpenRAIL-M) speaks every
 * language of the app but Chinese, which has its own (Piper, CC0 recordings).
 */
class VoiceModel(
    val id: String, val female: Boolean, val number: Int, val pack: VoicePack,
    /** Which of the voices of the pack. */
    val sid: Int,
    /** How fast it talks: the men are slower, their words ran into one another. */
    val speed: Float = 1.05f,
)

class VoicePack(
    /** Name of its archive among the models of sherpa-onnx. */
    val archive: String,
    val languages: Set<String>, val megabytes: Int,
    /** SHA-256 of the archive: anything else is refused. */
    val sha256: String,
)

private val Many = VoicePack(
    "sherpa-onnx-supertonic-3-tts-int8-2026-05-11", setOf("ar", "de", "en", "es", "fr", "it", "ja", "pt", "ru"), 129,
    "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427",
)
private val Chinese = VoicePack(
    "vits-piper-zh_CN-chaowen-medium-int8", setOf("zh"), 14,
    "f5f7c8628427fbb259ea4b7ec1a9a822a0c04e3f267071f0abfa0610371d9e0c",
)

val VoiceModels = listOf(
    VoiceModel("f1", female = true, 1, Many, sid = 0),
    VoiceModel("f2", female = true, 2, Many, sid = 1),
    VoiceModel("m1", female = false, 1, Many, sid = 6, speed = 0.98f),
    VoiceModel("m2", female = false, 2, Many, sid = 5, speed = 0.98f),
    VoiceModel("zh", female = false, 1, Chinese, sid = 0, speed = 0.95f),
)

/** What runs the neural voices; only Android has one for now. */
interface VoicePacks {
    /** Enough memory and a 64 bit processor: elsewhere the voice of the phone is kept. */
    fun capable(): Boolean
    fun installed(pack: VoicePack): Boolean
    /** The pack being downloaded (its archive) and how far, 0 to 1. */
    val progress: StateFlow<Pair<String, Float>?>
    fun install(pack: VoicePack, done: (Boolean) -> Unit)
    fun remove(pack: VoicePack)
    /** Says [text]; [otherwise] runs if this voice cannot after all. */
    fun speak(voice: VoiceModel, text: String, language: String, volume: Float, otherwise: () -> Unit)
    fun stop()
    /** Makes the sound of [text] ahead of time, so that it starts at once when asked. */
    fun prepare(voice: VoiceModel, text: String, language: String) {}
    /** Loads the voice before it is needed. */
    fun warm(voice: VoiceModel)
    /** Stops and frees what the voice holds in memory. */
    fun rest()
}

object Voices {
    var packs: VoicePacks? = null

    /** The chosen voice, if it speaks [language] and is on the device. */
    fun ready(id: String, language: String): VoiceModel? =
        VoiceModels.firstOrNull { it.id == id && language.take(2) in it.pack.languages && packs?.installed(it.pack) == true }
}
