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
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.sanobld.suite.maps.nav.VoiceModel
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
 * Piper voices run by sherpa-onnx, on the device. The speech is made on its own thread, one sentence at a time:
 * a newer sentence drops the older one. Anything that goes wrong hands the sentence to the voice of the phone.
 */
class NeuralVoices(private val context: Context) : VoicePacks {
    private val folder = File(context.filesDir, "voices")
    private val speaking = Executors.newSingleThreadExecutor()
    private val downloading = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val turn = AtomicInteger()
    private var loaded: Pair<String, OfflineTts>? = null
    @Volatile private var track: AudioTrack? = null

    override val progress = MutableStateFlow<Pair<String, Float>?>(null)

    override fun capable(): Boolean {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        // The model and its engine take some 150 MB while speaking: left to phones of 4 GB and more
        return Build.SUPPORTED_64_BIT_ABIS.isNotEmpty() && memory.totalMem > 3_300_000_000L
    }

    private fun home(voice: VoiceModel) = File(folder, voice.model)

    override fun installed(voice: VoiceModel) = File(home(voice), "ready").exists()

    override fun install(voice: VoiceModel, done: (Boolean) -> Unit) {
        if (progress.value != null) return
        progress.value = voice.id to 0f
        downloading.execute {
            val archive = File(context.cacheDir, "${voice.model}.tar.bz2")
            val ok = runCatching {
                download(voice, archive)
                unpack(archive, home(voice))
                File(home(voice), "ready").writeText("1")
            }.onFailure { home(voice).deleteRecursively() }.isSuccess
            archive.delete()
            progress.value = null
            main.post { done(ok) }
        }
    }

    private fun download(voice: VoiceModel, into: File) {
        val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-${voice.model}-int8.tar.bz2"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        try {
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: (voice.megabytes * 1_000_000L)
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
                        check(read < 120_000_000L) { "too big" }
                        hash.update(piece, 0, n)
                        to.write(piece, 0, n)
                        val done = (read.toFloat() / total).coerceAtMost(1f)
                        if (done - shown >= 0.02f) {
                            shown = done
                            progress.value = voice.id to done
                        }
                    }
                }
            }
            // Only the very archive that was checked when the app was made
            check(hash.digest().joinToString("") { "%02x".format(it) } == voice.sha256) { "not the expected file" }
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

    override fun remove(voice: VoiceModel) {
        // Gone for the screen at once; the files follow once nothing is speaking with them
        File(home(voice), "ready").delete()
        speaking.execute {
            if (loaded?.first == voice.id) release()
            home(voice).deleteRecursively()
        }
    }

    private fun release() {
        loaded?.second?.release()
        loaded = null
    }

    private fun engine(voice: VoiceModel): OfflineTts {
        loaded?.takeIf { it.first == voice.id }?.let { return it.second }
        release()
        val home = home(voice)
        val model = home.listFiles { f -> f.name.endsWith(".onnx") }!!.first()
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(model = model.path, tokens = File(home, "tokens.txt").path, dataDir = File(home, "espeak-ng-data").path),
                numThreads = 2,
            ),
        )
        // The native library stops the app on a bad file rather than failing: look before
        check(File(home, "tokens.txt").length() > 0 && File(home, "espeak-ng-data/phontab").exists())
        return OfflineTts(assetManager = null, config = config).also { loaded = voice.id to it }
    }

    override fun speak(voice: VoiceModel, text: String, volume: Float, otherwise: () -> Unit) {
        val mine = turn.incrementAndGet()
        quiet()
        speaking.execute {
            if (turn.get() != mine) return@execute
            runCatching {
                val tts = engine(voice)
                val audio = tts.generate(text, voice.sid, 1.0f)
                if (turn.get() == mine) play(audio.samples, audio.sampleRate, volume, mine)
            }.onFailure { main.post(otherwise) }
        }
    }

    private fun play(samples: FloatArray, rate: Int, volume: Float, mine: Int) {
        if (samples.isEmpty()) return
        val audio = context.getSystemService(AudioManager::class.java)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        // Music is lowered while the sentence is said
        val focus = if (Build.VERSION.SDK_INT >= 26) AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build() else null
        if (Build.VERSION.SDK_INT >= 26) audio.requestAudioFocus(focus!!)
        val pcm = ShortArray(samples.size) { (samples[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() }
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
            val millis = pcm.size * 1000L / rate
            var waited = 0L
            while (waited < millis && turn.get() == mine) {
                Thread.sleep(50)
                waited += 50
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

    override fun stop() {
        turn.incrementAndGet()
        quiet()
    }
}
