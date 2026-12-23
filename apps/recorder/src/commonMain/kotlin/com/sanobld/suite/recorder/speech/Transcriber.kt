package com.sanobld.suite.recorder.speech

import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.recorder.audio.Resampler
import com.sanobld.suite.recorder.audio.WavReader
import com.sanobld.suite.recorder.data.Library
import com.sanobld.suite.recorder.data.Segment
import com.sanobld.suite.recorder.data.Transcript
import com.sanobld.suite.recorder.data.deviceFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okio.HashingSink
import okio.Path
import okio.blackholeSink
import okio.buffer
import okio.use

/** What the transcriber does now. [progress] goes from 0 to 1. */
data class SpeechWork(val recordingId: String?, val downloading: Boolean, val progress: Float, val model: SpeechModel? = null)

class Transcriber(
    private val scope: CoroutineScope,
    private val library: Library,
    private val modelsDir: Path,
    private val newEngine: () -> SpeechEngine?,
    private val onError: (String) -> Unit,
    private val fetch: (String, Long, (ByteArray, Int) -> Unit) -> Unit = ::download,
) {
    private val _work = MutableStateFlow<SpeechWork?>(null)
    private val _models = MutableStateFlow(emptySet<SpeechModel>())
    private var job: Job? = null
    private val engine by lazy(newEngine)

    /** Null when nothing is being done. */
    val work: StateFlow<SpeechWork?> = _work

    /** Models on this device. */
    val models: StateFlow<Set<SpeechModel>> = _models
    val available: Boolean get() = engine != null
    val needsModel: Boolean get() = engine?.needsModel == true

    fun load() {
        _models.value = SpeechModel.entries.filter { deviceFiles.metadataOrNull(file(it))?.size == it.bytes }.toSet()
    }

    /** Writes the text of a recording, after the download of the model when it is missing. One at a time. */
    fun transcribe(id: String, language: String, model: SpeechModel) = start(id) {
        val e = checkNotNull(engine)
        if (e.needsModel) ensureModel(model, id)
        _work.value = SpeechWork(id, false, 0f)
        val text = run(e, id, language, if (e.needsModel) file(model).toString() else null)
        library.update(id) { it.copy(transcript = Transcript(language, text)) }
        if (text.isEmpty()) onError("recorder_no_speech")
    }

    fun downloadModel(model: SpeechModel) = start(null) { ensureModel(model, null) }

    fun deleteModel(model: SpeechModel) {
        if (_work.value != null) return
        deviceFiles.delete(file(model), mustExist = false)
        deviceFiles.delete(part(model), mustExist = false)
        load()
    }

    fun cancel() {
        job?.cancel()
    }

    private fun start(id: String?, block: suspend () -> Unit) {
        if (_work.value != null) return
        _work.value = SpeechWork(id, false, 0f)
        job = scope.launch(IoDispatcher) {
            try {
                block()
            } catch (_: CancellationException) {
            } catch (_: Throwable) {
                onError(if (_work.value?.downloading == true) "recorder_err_download" else "recorder_err_speech")
            } finally {
                _work.value = null
            }
        }
    }

    private suspend fun run(engine: SpeechEngine, id: String, language: String, model: String?): List<Segment> {
        val recording = checkNotNull(library.get(id))
        val pieces = speechPieces(library.levels(id), recording.durationMs)
        if (pieces.isEmpty()) return emptyList()
        val out = ArrayList<Segment>()
        val reader = WavReader(deviceFiles, library.wav(id))
        try {
            engine.open(model, language)
            for (piece in pieces) {
                currentCoroutineContext().ensureActive()
                engine.transcribe(reader.speech(piece)).filterNot { isNoise(it.text) }.forEach { s ->
                    val start = (piece.first + s.start).coerceIn(piece)
                    out += Segment(start, (piece.first + s.end).coerceIn(start, piece.last), s.text.trim())
                }
                _work.value = SpeechWork(id, false, piece.last.toFloat() / recording.durationMs)
            }
        } finally {
            engine.close()
            reader.close()
        }
        return out
    }

    private fun file(m: SpeechModel) = modelsDir / m.fileName
    private fun part(m: SpeechModel) = modelsDir / "${m.fileName}.part"

    private suspend fun ensureModel(model: SpeechModel, id: String?) {
        if (deviceFiles.metadataOrNull(file(model))?.size == model.bytes) return
        val context = currentCoroutineContext()
        deviceFiles.createDirectories(modelsDir)
        val part = part(model)
        // A download that stopped goes on from where it was
        val have = deviceFiles.metadataOrNull(part)?.size?.takeIf { it < model.bytes } ?: 0L.also { deviceFiles.delete(part, mustExist = false) }
        _work.value = SpeechWork(id, true, have.toFloat() / model.bytes, model)
        var done = have
        deviceFiles.appendingSink(part).buffer().use { sink ->
            fetch(model.url, have) { data, n ->
                context.ensureActive()
                sink.write(data, 0, n)
                done += n
                _work.value = SpeechWork(id, true, (done.toFloat() / model.bytes).coerceAtMost(1f), model)
            }
        }
        val hash = HashingSink.sha256(blackholeSink())
        deviceFiles.source(part).buffer().use { it.readAll(hash) }
        if (hash.hash.hex() != model.sha256) {
            deviceFiles.delete(part)
            error("Damaged download")
        }
        deviceFiles.atomicMove(part, file(model))
        load()
    }
}

/** This part of the recording, as the engines want it. */
private fun WavReader.speech(piece: LongRange): FloatArray {
    val from = format.framesOf(piece.first)
    val count = (format.framesOf(piece.last) - from).toInt()
    val pcm = ShortArray(count * format.channels)
    read(from, pcm, count)
    val mono = FloatArray(count) { i -> (0 until format.channels).sumOf { pcm[i * format.channels + it].toInt() } / (32768f * format.channels) }
    val resampler = Resampler(format.sampleRate, SPEECH_RATE)
    return resampler.process(mono) + resampler.finish()
}
