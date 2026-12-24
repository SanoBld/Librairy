package com.sanobld.suite.recorder.audio

/** 16 bit samples, channels side by side. */
data class PcmFormat(val sampleRate: Int, val channels: Int) {
    val frameBytes: Int get() = channels * 2
    fun framesOf(ms: Long): Long = ms * sampleRate / 1000
    fun msOf(frames: Long): Long = frames * 1000 / sampleRate
}

/** A microphone. Every call comes from one background thread. */
interface PcmInput {
    /** Opens the microphone and returns the format it really gives, which can differ from [wanted]. Throws when there is none. */
    fun open(wanted: PcmFormat): PcmFormat

    /** Waits for sound and returns how many samples were put in [buffer]. Below 0: the microphone is gone. */
    fun read(buffer: ShortArray): Int
    fun close()
}

/** The speakers. Every call comes from one background thread. */
interface PcmOutput {
    /** [onInterrupted] is called when the system takes the sound away (a call, unplugged headphones). */
    fun open(format: PcmFormat, onInterrupted: () -> Unit)

    /** Waits until there is room for [samples]. */
    fun write(samples: ShortArray)

    /** Frames written and not heard yet. */
    fun pendingFrames(): Long

    /** Stops at once and forgets what was not heard. */
    fun flush()
    fun close()
}

expect fun createPcmInput(): PcmInput

expect fun createPcmOutput(): PcmOutput
