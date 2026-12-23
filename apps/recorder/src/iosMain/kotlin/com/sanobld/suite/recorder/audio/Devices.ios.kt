@file:OptIn(ExperimentalForeignApi::class)

package com.sanobld.suite.recorder.audio

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetoothA2DP
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.setActive
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.darwin.NSObjectProtocol
import platform.posix.usleep
import kotlin.concurrent.AtomicLong

actual fun createPcmInput(): PcmInput = IosInput()

actual fun createPcmOutput(): PcmOutput = IosOutput()

private class IosInput : PcmInput {
    private val engine = AVAudioEngine()
    private val pieces = Channel<ShortArray>(Channel.UNLIMITED)
    private var rest = ShortArray(0)

    override fun open(wanted: PcmFormat): PcmFormat {
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayAndRecord, AVAudioSessionCategoryOptionDefaultToSpeaker or AVAudioSessionCategoryOptionAllowBluetoothA2DP, null)
        check(session.setActive(true, null)) { "Microphone busy" }
        val node = engine.inputNode
        // The microphone keeps its own format: the recorder converts it
        val format = node.outputFormatForBus(0u)
        check(format.sampleRate > 0 && format.channelCount > 0u) { "No microphone" }
        node.installTapOnBus(0u, 2048u, format) { buffer, _ ->
            val data = buffer?.floatChannelData?.get(0)
            if (buffer != null && data != null) {
                pieces.trySend(ShortArray(buffer.frameLength.toInt()) { (data[it] * 32767f).toPcm() })
            }
        }
        engine.prepare()
        check(engine.startAndReturnError(null)) { "Microphone busy" }
        return PcmFormat(format.sampleRate.toInt(), 1)
    }

    override fun read(buffer: ShortArray): Int {
        if (rest.isEmpty()) {
            // A call takes the microphone away: the engine stops and nothing comes any more
            rest = runBlocking { withTimeoutOrNull(1000) { pieces.receive() } } ?: return if (engine.running) 0 else -1
        }
        val n = minOf(rest.size, buffer.size)
        rest.copyInto(buffer, 0, 0, n)
        rest = rest.copyOfRange(n, rest.size)
        return n
    }

    override fun close() {
        engine.inputNode.removeTapOnBus(0u)
        engine.stop()
        pieces.close()
    }
}

private class IosOutput : PcmOutput {
    private val engine = AVAudioEngine()
    private val node = AVAudioPlayerNode()
    private val pending = AtomicLong(0)
    private lateinit var format: PcmFormat
    private lateinit var system: AVAudioFormat
    private var interruption: NSObjectProtocol? = null
    private var turn = 0

    override fun open(format: PcmFormat, onInterrupted: () -> Unit) {
        this.format = format
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayback, null)
        session.setActive(true, null)
        system = AVAudioFormat(standardFormatWithSampleRate = format.sampleRate.toDouble(), channels = format.channels.toUInt())
        engine.attachNode(node)
        engine.connect(node, engine.mainMixerNode, system)
        engine.prepare()
        check(engine.startAndReturnError(null)) { "Speakers busy" }
        node.play()
        interruption = NSNotificationCenter.defaultCenter.addObserverForName(AVAudioSessionInterruptionNotification, null, NSOperationQueue.mainQueue) { onInterrupted() }
    }

    override fun write(samples: ShortArray) {
        while (pending.value > format.sampleRate / 5) {
            check(engine.running) { "Speakers lost" }
            usleep(5_000u)
        }
        val frames = samples.size / format.channels
        val buffer = AVAudioPCMBuffer(pCMFormat = system, frameCapacity = frames.toUInt())
        buffer.frameLength = frames.toUInt()
        for (c in 0 until format.channels) {
            val lane = checkNotNull(buffer.floatChannelData?.get(c))
            for (i in 0 until frames) lane[i] = samples[i * format.channels + c] / 32768f
        }
        val mine = turn
        pending.addAndGet(frames.toLong())
        node.scheduleBuffer(buffer) { if (mine == turn) pending.addAndGet(-frames.toLong()) }
    }

    override fun pendingFrames(): Long = pending.value.coerceAtLeast(0)

    override fun flush() {
        // The buffers thrown away also call back: they belong to the turn before
        turn++
        node.stop()
        pending.value = 0
        node.play()
    }

    override fun close() {
        interruption?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        turn++
        node.stop()
        engine.stop()
    }
}
