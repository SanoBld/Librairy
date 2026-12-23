package com.sanobld.suite.recorder

import com.sanobld.suite.recorder.audio.Keeps
import com.sanobld.suite.recorder.audio.Levels
import com.sanobld.suite.recorder.audio.PcmFormat
import com.sanobld.suite.recorder.audio.Player
import com.sanobld.suite.recorder.audio.RecStatus
import com.sanobld.suite.recorder.audio.RecorderEngine
import com.sanobld.suite.recorder.audio.Resampler
import com.sanobld.suite.recorder.audio.Stretcher
import com.sanobld.suite.recorder.audio.WavReader
import com.sanobld.suite.recorder.audio.WavWriter
import com.sanobld.suite.recorder.audio.levelOf
import com.sanobld.suite.recorder.data.Library
import com.sanobld.suite.recorder.data.Recording
import com.sanobld.suite.recorder.data.Segment
import com.sanobld.suite.recorder.data.Transcript
import com.sanobld.suite.recorder.data.search
import com.sanobld.suite.recorder.speech.SpeechModel
import com.sanobld.suite.recorder.speech.Transcriber
import com.sanobld.suite.recorder.speech.sentences
import com.sanobld.suite.recorder.speech.speechPieces
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val fs = FileSystem.SYSTEM
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

class EngineTest {
    private val voice = PcmFormat(16_000, 1)

    private fun write(path: Path, format: PcmFormat, ms: Long) {
        val w = WavWriter(fs, path, format)
        w.write(tone(format.framesOf(ms).toInt() * format.channels, format.sampleRate))
        w.close()
    }

    @Test
    fun wavRoundTripAndCutShortFile() {
        val path = tempDir() / "a.wav"
        val w = WavWriter(fs, path, voice)
        val sound = tone(16_000, 16_000)
        w.write(sound)
        w.sync()
        // The app stops here: more sound, no new header
        w.write(sound, 8_000)
        val r = WavReader(fs, path)
        assertEquals(voice, r.format)
        assertEquals(24_000, r.frames)
        val back = ShortArray(16_000)
        r.read(0, back)
        assertContentEquals(sound, back)
        val edge = ShortArray(10) { 7 }
        r.read(-5, edge)
        assertEquals(0, edge[0].toInt())
        assertEquals(sound[1], edge[6])
        r.close()
        w.close()
    }

    @Test
    fun resamplerKeepsLengthAndPitch() {
        val input = FloatArray(48_000) { kotlin.math.sin(2 * kotlin.math.PI * 440 * it / 48_000).toFloat() }
        val r = Resampler(48_000, 16_000)
        val out = input.toList().chunked(997).flatMap { r.process(it.toFloatArray()).toList() } + r.finish().toList()
        assertTrue(abs(out.size - 16_000) < 20, "${out.size}")
        val crossings = (1 until 16_000).count { out[it - 1] < 0 && out[it] >= 0 }
        assertTrue(abs(crossings - 440) <= 2, "$crossings")
        assertTrue(out.subList(100, 15_900).maxOf { abs(it) } in 0.9f..1.1f)
    }

    @Test
    fun fasterKeepsThePitch() {
        val source = tone(160_000, 16_000, 220.0)
        val s = Stretcher(voice) { frame, into, n -> for (i in 0 until n) into[i] = source.getOrElse((frame + i).toInt()) { 0 } }
        val out = ArrayList<Short>()
        var place = 0.0
        while (place < 150_000) {
            out += s.next(place.toLong(), 2f).toList()
            place += s.hop * 2
        }
        assertTrue(abs(out.size - 75_000) < 1_000, "${out.size}")
        val crossings = (1 until 64_000).count { out[it - 1] < 0 && out[it] >= 0 }
        // 220 Hz for 4 s: the pitch did not double
        assertTrue(abs(crossings - 880) < 40, "$crossings")
    }

    @Test
    fun silencesAndPieces() {
        val levels = Levels()
        repeat(100) { levels.add((if (it in 20..59) 0 else 200).toByte()) }
        assertEquals(listOf(1150L..2850L), levels.silences())
        assertEquals(0f, levelOf(0))
        assertEquals(1f, levelOf(32768))
        val long = Levels()
        repeat(2400) { long.add((if (it % 500 in 480..499) 0 else 200).toByte()) }
        val pieces = speechPieces(long, 120_000)
        assertTrue(pieces.all { it.last - it.first <= 28_100 })
        assertEquals(120_000, pieces.last().last)
        // The first cut falls in the first pause
        assertTrue(pieces[0].last in 24_000..25_000, "${pieces[0]}")
        assertTrue(speechPieces(Levels(ByteArray(200)), 10_000).isEmpty())
    }

    @Test
    fun cutMovesMarkersAndWords() {
        val dir = tempDir()
        val library = Library(fs, dir)
        library.load { "x" }
        val id = library.newId()
        write(library.wav(id), voice, 10_000)
        val words = Transcript("fr", listOf(Segment(0, 4000, "un deux trois quatre"), Segment(6000, 10_000, "cinq six sept huit")))
        library.add(Recording(id, "A", 0, 10_000, markers = listOf(1000, 5000, 9000), transcript = words), library.levels(id))
        val copy = library.cut(id, Keeps.without(2000L..7000L, 10_000), "A (copie)")
        assertEquals(5000, copy.durationMs)
        assertEquals(listOf(1000L, 4000L), copy.markers)
        assertTrue("cinq" !in copy.transcript!!.text && "un" in copy.transcript!!.text && "huit" in copy.transcript!!.text)
        assertEquals(10_000, library.get(id)!!.durationMs)
        WavReader(fs, library.wav(copy.id)).also { assertEquals(80_000, it.frames) }.close()
        assertEquals(100, library.levels(copy.id).size)
        val same = library.cut(id, Keeps.only(1000L..3000L), null)
        assertEquals(id, same.id)
        assertEquals(2000, same.durationMs)
    }

    @Test
    fun libraryRecoversBinsAndSearches() {
        val dir = tempDir()
        var time = 1_000_000_000_000
        val library = Library(fs, dir) { time }
        library.load { "Récupéré 1" }
        val lost = library.newId()
        write(library.wav(lost), voice, 3000)
        val again = Library(fs, dir) { time }
        again.load { "Récupéré 1" }
        assertEquals("Récupéré 1", again.all.value.single().title)
        again.update(lost) { it.copy(title = "Réunion", transcript = Transcript("fr", listOf(Segment(0, 3000, "On parle du budget été")))) }
        assertEquals(1, again.all.value.search("reunion").size)
        val found = again.all.value.search("ETE").single()
        assertNotNull(found.excerpt)
        assertNotNull(found.atMs)
        assertTrue(again.all.value.search("zzz").isEmpty())
        again.moveToBin(lost)
        time += 31L * 24 * 3600 * 1000
        val later = Library(fs, dir) { time }
        later.load { "x" }
        assertTrue(later.all.value.isEmpty())
        assertTrue(fs.list(dir).isEmpty())
    }

    @Test
    fun recordsPausesAndSaves() = runBlocking {
        val library = Library(fs, tempDir())
        library.load { "x" }
        // A microphone that only knows 48 kHz stereo, while 16 kHz mono is asked
        val input = FakeInput(PcmFormat(48_000, 2), speed = 5)
        val errors = ArrayList<String>()
        val engine = RecorderEngine(scope, library, { input }, { "Enregistrement 1" }, errors::add)
        engine.start(voice)
        withTimeout(5000) { engine.elapsedMs.first { it >= 1000 } }
        engine.mark()
        engine.pause()
        withTimeout(5000) { engine.status.first { it == RecStatus.Paused } }
        val held = engine.elapsedMs.value
        delay(200)
        assertEquals(held, engine.elapsedMs.value)
        engine.resume()
        withTimeout(5000) { engine.elapsedMs.first { it >= held + 500 } }
        val saved = assertNotNull(engine.stop())
        assertTrue(input.closed)
        assertEquals(1, saved.markers.size)
        assertEquals(RecStatus.Idle, engine.status.value)
        WavReader(fs, library.wav(saved.id)).also { assertEquals(saved.durationMs, it.format.msOf(it.frames)); assertEquals(voice, it.format) }.close()
        assertTrue(errors.isEmpty())
        engine.start(voice)
        delay(100)
        engine.discard()
        assertEquals(1, library.all.value.size)
        assertEquals(1, fs.list(library.wav("x").parent!!).count { it.name.endsWith(".wav") })
    }

    @Test
    fun noMicrophoneSaysSo() = runBlocking {
        val library = Library(fs, tempDir())
        library.load { "x" }
        val errors = ArrayList<String>()
        val engine = RecorderEngine(scope, library, { error("none") }, { "t" }, errors::add)
        engine.start(voice)
        withTimeout(5000) { engine.status.first { it == RecStatus.Idle } }
        assertNull(engine.stop())
        assertEquals(listOf("recorder_err_mic"), errors)
        assertTrue(library.all.value.isEmpty())
    }

    @Test
    fun playsSeeksAndEnds() = runBlocking {
        val library = Library(fs, tempDir())
        library.load { "x" }
        val id = library.newId()
        write(library.wav(id), voice, 4000)
        library.add(Recording(id, "A", 0, 4000), library.levels(id))
        val out = FakeOutput()
        val errors = ArrayList<String>()
        val player = Player(scope, library, { out }, errors::add)
        player.open(id)
        player.play()
        withTimeout(5000) { player.positionMs.first { it > 500 } }
        player.seek(3500)
        withTimeout(5000) { player.playing.first { !it } }
        assertEquals(4000, player.positionMs.value)
        player.play(1000L..1500L)
        withTimeout(5000) { player.playing.first { !it } }
        assertTrue(player.positionMs.value in 1400..1600, "${player.positionMs.value}")
        player.release()
        assertNull(player.current.value)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun transcribesAndLeavesNoises() = runBlocking {
        val library = Library(fs, tempDir())
        library.load { "x" }
        val id = library.newId()
        write(library.wav(id), voice, 2000)
        library.add(Recording(id, "A", 0, 2000), library.levels(id))
        val errors = ArrayList<String>()
        val t = Transcriber(scope, library, tempDir(), { FakeSpeech() }, errors::add)
        t.transcribe(id, "fr", SpeechModel.Tiny)
        withTimeout(5000) { t.work.first { it == null } }
        val text = library.get(id)!!.transcript!!
        assertEquals(1, text.segments.size)
        assertEquals(2000, text.segments[0].end)
        assertTrue(errors.isEmpty())
        // A damaged download is refused and thrown away
        val models = tempDir()
        val bad = Transcriber(scope, library, models, { FakeSpeech(needsModel = true) }, errors::add) { _, _, data -> data(ByteArray(10), 10) }
        bad.downloadModel(SpeechModel.Tiny)
        withTimeout(5000) { bad.work.first { it == null } }
        assertEquals(listOf("recorder_err_download"), errors)
        assertTrue(fs.list(models).isEmpty())
        assertEquals(listOf("a b.", "c"), sentences(listOf(Segment(0, 100, "a"), Segment(150, 200, "b."), Segment(210, 300, "c"))).map { it.text })
    }

    /** The real whisper.cpp of the computers, only with -Pwhisper=<model> -Pspeech=<wav file in English>. */
    @Test
    fun realWhisper() = runBlocking {
        val model = System.getProperty("recorder.whisper") ?: return@runBlocking
        val speech = System.getProperty("recorder.speech") ?: return@runBlocking
        val engine = assertNotNull(com.sanobld.suite.recorder.speech.createSpeechEngine())
        val r = WavReader(fs, with(okio.Path.Companion) { speech.toPath() })
        val pcm = ShortArray(r.frames.toInt() * r.format.channels)
        r.read(0, pcm)
        r.close()
        engine.open(model, "en")
        val text = engine.transcribe(FloatArray(pcm.size) { pcm[it] / 32768f }).joinToString(" ") { it.text }
        engine.close()
        println("WHISPER: $text")
        assertTrue("country" in text.lowercase(), text)
    }
}
