package com.sanobld.suite.recorder.audio

import com.sanobld.suite.recorder.DesktopInput
import com.sanobld.suite.recorder.DesktopOutput

actual fun createPcmInput(): PcmInput = DesktopInput()

actual fun createPcmOutput(): PcmOutput = DesktopOutput()
