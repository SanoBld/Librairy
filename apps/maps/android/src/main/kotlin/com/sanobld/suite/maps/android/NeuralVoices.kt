package com.sanobld.suite.maps.android

import android.app.ActivityManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.sanobld.suite.maps.nav.VoiceModel
import com.sanobld.suite.maps.nav.VoiceModels
import com.sanobld.suite.maps.nav.VoicePack
import com.sanobld.suite.maps.nav.VoicePacks
import kotlinx.coroutines.flow.MutableStateFlow
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Natural voices run by sherpa-onnx, on the device. The speech is made on its own thread, one sentence at a time:
 * a newer sentence drops the older one. Anything that goes wrong hands the sentence to the voice of the phone.
 */
class NeuralVoices(private val context: Context) : VoicePacks {
    private val folder = File(context.filesDir, "voices")
    private val speaking = Executors.newSingleThreadExecutor()
    private val downloading = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    /** The latest sentence asked: one still waiting when another comes is dropped. */
    private val turn = AtomicInteger()
    /** Moves when the voice is told to be silent, the only thing that cuts a sentence being said. */
    private val silenced = AtomicInteger()
    private var loaded: Pair<String, OfflineTts>? = null

    init {
        // Packs of an earlier version that nothing asks for anymore
        downloading.execute {
            val known = VoiceModels.map { it.pack.archive }.toSet()
            folder.listFiles()?.filter { it.name !in known }?.forEach { it.deleteRecursively() }
        }
    }
    @Volatile private var track: AudioTrack? = null

    override val progress = MutableStateFlow<Pair<String, Float>?>(null)

    override fun capable(): Boolean {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        // The model and its engine take some 150 MB while speaking: left to phones of 4 GB and more
        return Build.SUPPORTED_64_BIT_ABIS.isNotEmpty() && memory.totalMem > 3_300_000_000L
    }

    private fun home(pack: VoicePack) = File(folder, pack.archive)

    override fun installed(pack: VoicePack) = File(home(pack), "ready").exists()

    override fun install(pack: VoicePack, done: (Boolean) -> Unit) {
        if (progress.value != null) return
        progress.value = pack.archive to 0f
        downloading.execute {
            val archive = File(context.cacheDir, "${pack.archive}.tar.bz2")
            val ok = runCatching {
                download(pack, archive)
                unpack(archive, home(pack))
                File(home(pack), "ready").writeText("1")
            }.onFailure { home(pack).deleteRecursively() }.isSuccess
            archive.delete()
            progress.value = null
            main.post { done(ok) }
        }
    }

    private fun download(pack: VoicePack, into: File) {
        val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/${pack.archive}.tar.bz2"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        try {
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: (pack.megabytes * 1_000_000L)
            val hash = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var shown = 0f
            connection.inputStream.use { from ->
                into.outputStream().use { to ->
                    val piece = ByteArray(64 * 1024)
                    while (true) {
                        val n = from.read(piece)
                        if (n < 0) break
                        read += n
                        check(read < 160_000_000L) { "too big" }
                        hash.update(piece, 0, n)
                        to.write(piece, 0, n)
                        val done = (read.toFloat() / total).coerceAtMost(1f)
                        if (done - shown >= 0.02f) {
                            shown = done
                            progress.value = pack.archive to done
                        }
                    }
                }
            }
            // Only the very archive that was checked when the app was made
            check(hash.digest().joinToString("") { "%02x".format(it) } == pack.sha256) { "not the expected file" }
        } finally {
            connection.disconnect()
        }
    }

    private fun unpack(archive: File, into: File) {
        into.deleteRecursively()
        into.mkdirs()
        val root = into.canonicalPath + File.separator
        TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                // The first folder of the archive bears its name: left out
                val name = entry.name.substringAfter('/')
                if (name.isEmpty()) continue
                val file = File(into, name)
                check(file.canonicalPath.startsWith(root)) { "outside" }
                if (entry.isDirectory) file.mkdirs()
                else if (entry.isFile) {
                    file.parentFile?.mkdirs()
                    file.outputStream().use { tar.copyTo(it) }
                }
            }
        }
    }

    override fun remove(pack: VoicePack) {
        // Gone for the screen at once; the files follow once nothing is speaking with them
        File(home(pack), "ready").delete()
        speaking.execute {
            if (loaded?.first == pack.archive) release()
            home(pack).deleteRecursively()
        }
    }

    private fun release() {
        made.clear()
        loaded?.second?.release()
        loaded = null
    }

    /** More cores, sooner said; two are left to the map. */
    private val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 4)

    private fun engine(pack: VoicePack): OfflineTts {
        loaded?.takeIf { it.first == pack.archive }?.let { return it.second }
        release()
        val home = home(pack)
        // The native library stops the app on a missing file rather than failing: look before
        fun file(name: String) = File(home, name).also { check(it.length() > 0) { "missing $name" } }.path
        val model = if (supertonic(pack)) {
            OfflineTtsModelConfig(
                supertonic = OfflineTtsSupertonicModelConfig(
                    durationPredictor = file("duration_predictor.int8.onnx"), textEncoder = file("text_encoder.int8.onnx"),
                    vectorEstimator = file("vector_estimator.int8.onnx"), vocoder = file("vocoder.int8.onnx"),
                    ttsJson = file("tts.json"), unicodeIndexer = file("unicode_indexer.bin"), voiceStyle = file("voice.bin"),
                ),
                numThreads = threads,
            )
        } else {
            val onnx = home.listFiles { f -> f.name.endsWith(".onnx") }!!.first()
            OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(model = onnx.path, lexicon = file("lexicon.txt"), tokens = file("tokens.txt")),
                numThreads = threads,
            )
        }
        val rules = if (supertonic(pack)) "" else listOf("phone.fst", "date.fst", "number.fst").joinToString(",") { file(it) }
        return OfflineTts(assetManager = null, config = OfflineTtsConfig(model = model, ruleFsts = rules)).also { loaded = pack.archive to it }
    }

    private fun supertonic(pack: VoicePack) = "supertonic" in pack.archive

    override fun speak(voice: VoiceModel, text: String, language: String, volume: Float, otherwise: () -> Unit) {
        val mine = turn.incrementAndGet()
        val allowed = silenced.get()
        speaking.execute {
            if (turn.get() != mine) return@execute
            runCatching {
                val audio = audio(voice, text, language)
                if (turn.get() == mine) play(audio.first, audio.second, volume, allowed)
            }.onFailure { main.post(otherwise) }
        }
    }

    /** The last sentences made, kept in case they are asked: only the speaking thread touches them. */
    private val made = object : LinkedHashMap<String, Pair<FloatArray, Int>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Pair<FloatArray, Int>>) = size > 5
    }

    private fun audio(voice: VoiceModel, text: String, language: String): Pair<FloatArray, Int> {
        val key = "${voice.id}|$language|$text"
        made[key]?.let { return it }
        val tts = engine(voice.pack)
        val audio = if (supertonic(voice.pack)) {
            // Five steps: clear, and several times faster than speech on a recent phone
            tts.generateWithConfig(text, GenerationConfig(sid = voice.sid, numSteps = 5, speed = voice.speed, extra = mapOf("lang" to language.take(2))))
        } else {
            tts.generate(text, voice.sid, voice.speed)
        }
        return (audio.samples to audio.sampleRate).also { made[key] = it }
    }

    override fun prepare(voice: VoiceModel, text: String, language: String) {
        speaking.execute { runCatching { audio(voice, text, language) } }
    }

    private fun play(samples: FloatArray, rate: Int, volume: Float, allowed: Int) {
        if (samples.isEmpty()) return
        val audio = context.getSystemService(AudioManager::class.java)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        // Music is lowered while the sentence is said
        val focus = if (Build.VERSION.SDK_INT >= 26) AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build() else null
        if (Build.VERSION.SDK_INT >= 26) audio.requestAudioFocus(focus!!)
        // A little silence around the words: the speakers of a car or a headset wake up late and close early
        val before = rate / 8
        val pcm = ShortArray(before + samples.size + rate / 4)
        for (i in samples.indices) pcm[before + i] = (samples[i].coerceIn(-1f, 1f) * 32767).toInt().toShort()
        val out = AudioTrack(
            attributes,
            AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            pcm.size * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
        try {
            out.write(pcm, 0, pcm.size)
            out.setVolume(volume)
            track = out
            out.play()
            // Until the last sample is out, not for the length of the sentence: the output starts late
            val most = pcm.size * 1000L / rate + 2_000
            var waited = 0L
            while (out.playbackHeadPosition < pcm.size && waited < most && silenced.get() == allowed) {
                Thread.sleep(40)
                waited += 40
            }
        } finally {
            track = null
            out.release()
            if (Build.VERSION.SDK_INT >= 26) audio.abandonAudioFocusRequest(focus!!)
        }
    }

    private fun quiet() {
        runCatching { track?.pause() }
    }

    override fun warm(voice: VoiceModel) {
        speaking.execute { runCatching { engine(voice.pack) } }
    }

    override fun rest() {
        stop()
        speaking.execute { release() }
    }

    override fun stop() {
        turn.incrementAndGet()
        silenced.incrementAndGet()
        quiet()
    }
}
