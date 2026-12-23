package com.sanobld.suite.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberFilePicker(onPicked: (name: String, bytes: ByteArray) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onPicked)
    return {
        // After the click is over: the dialog blocks until it is closed
        EventQueue.invokeLater {
            val dialog = FileDialog(null as Frame?, "", FileDialog.LOAD)
            dialog.isVisible = true
            val name = dialog.file
            val folder = dialog.directory
            if (name != null && folder != null) {
                runCatching { File(folder, name).readBytes() }.getOrNull()?.let { latest(name, it) }
            }
        }
    }
}
