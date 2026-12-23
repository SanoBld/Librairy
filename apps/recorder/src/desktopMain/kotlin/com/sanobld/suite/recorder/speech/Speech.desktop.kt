package com.sanobld.suite.recorder.speech

import com.sanobld.suite.recorder.DesktopSpeech
import com.sanobld.suite.recorder.httpDownload

actual fun createSpeechEngine(): SpeechEngine? = DesktopSpeech.create()

actual fun download(url: String, from: Long, onData: (ByteArray, Int) -> Unit) = httpDownload(url, from, onData)
