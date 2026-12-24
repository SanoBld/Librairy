package com.sanobld.suite.recorder.audio

import com.sanobld.suite.recorder.AndroidInput
import com.sanobld.suite.recorder.AndroidOutput

actual fun createPcmInput(): PcmInput = AndroidInput()

actual fun createPcmOutput(): PcmOutput = AndroidOutput()
