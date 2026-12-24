package com.sanobld.suite.recorder.speech

import com.sanobld.suite.recorder.AndroidSpeech
import com.sanobld.suite.recorder.httpDownload

actual fun createSpeechEngine(): SpeechEngine? = AndroidSpeech.create()

actual fun download(url: String, from: Long, onData: (ByteArray, Int) -> Unit) = httpDownload(url, from, onData)
