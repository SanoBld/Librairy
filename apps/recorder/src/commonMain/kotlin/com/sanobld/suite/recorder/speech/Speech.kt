package com.sanobld.suite.recorder.speech

import com.sanobld.suite.recorder.audio.LEVEL_MS
import com.sanobld.suite.recorder.audio.Levels
import com.sanobld.suite.recorder.audio.SILENCE_LEVEL
import com.sanobld.suite.recorder.data.Segment

/** Rate of the sound every engine gets: mono, samples from -1 to 1. */
const val SPEECH_RATE = 16_000

/** Turns speech into text on the device itself. Every call comes from one background thread. */
interface SpeechEngine {
    /** False when the engine comes with the system. */
    val needsModel: Boolean

    /** [model] is the path of the model file, or null. [language] has two letters. Throws when it cannot start. */
    suspend fun open(model: String?, language: String)

    /** Text of less than 30 s of sound. The times start at the beginning of [samples]. */
    suspend fun transcribe(samples: FloatArray): List<Segment>
    fun close()
}

/** The engine of this device, or null when it has none. */
expect fun createSpeechEngine(): SpeechEngine?

/** Reads [url] from byte [from] and gives it piece by piece. Throws when it fails. */
expect fun download(url: String, from: Long, onData: (ByteArray, Int) -> Unit)

/** Speech models of whisper.cpp, compressed. A bigger one is slower and makes fewer mistakes. */
enum class SpeechModel(val key: String, val bytes: Long, val sha256: String) {
    Tiny("tiny", 32_152_673, "818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7"),
    Base("base", 59_707_625, "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898"),
    Small("small", 190_085_487, "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb");

    val fileName: String get() = "ggml-$key-q5_1.bin"

    /** One fixed version of the files, checked with [sha256] after the download. */
    val url: String get() = "https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/$fileName"

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Base
    }
}

private const val LONGEST_MS = 28_000L
private const val SHORTEST_MS = 16_000L

/**
 * Pieces of sound to give to the engine, in ms. Each is cut at the quietest moment, so no word is split. Pieces with
 * no speech are left out: they would take time, and the engine makes up words in silence.
 */
fun speechPieces(levels: Levels, durationMs: Long): List<LongRange> {
    val out = ArrayList<LongRange>()
    var start = 0L
    while (start < durationMs) {
        var end = durationMs
        if (end - start > LONGEST_MS) {
            val from = ((start + SHORTEST_MS) / LEVEL_MS).toInt()
            val to = ((start + LONGEST_MS) / LEVEL_MS).toInt()
            // Three levels together: a pause, not the closing of a "p"
            val quiet = (from until to).minByOrNull { levels[it - 1] + levels[it] + levels[it + 1] } ?: to
            end = quiet * LEVEL_MS + LEVEL_MS / 2
        }
        val loud = ((start / LEVEL_MS).toInt()..(end / LEVEL_MS).toInt()).count { levels[it] >= SILENCE_LEVEL }
        if (loud >= 3) out += start..end
        start = end
    }
    return out
}

/** Whisper writes "[Musique]" or "(rires)" for sounds that are not words. */
internal fun isNoise(text: String): Boolean {
    val t = text.trim()
    return t.none { it.isLetterOrDigit() } || (t.first() in "[(*♪" && t.last() in "])*♪")
}

/** Groups single words into sentences: a new one after a pause, a full stop or 12 s. */
internal fun sentences(words: List<Segment>): List<Segment> {
    val out = ArrayList<Segment>()
    for (w in words) {
        val last = out.lastOrNull()
        val new = last == null || w.start - last.end > 800 || last.text.last() in ".?!。？！؟" || w.end - last.start > 12_000
        if (new) out += w else out[out.lastIndex] = last.copy(end = w.end, text = last.text + " " + w.text)
    }
    return out
}
