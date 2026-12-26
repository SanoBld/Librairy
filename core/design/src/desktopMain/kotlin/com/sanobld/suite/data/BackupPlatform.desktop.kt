package com.sanobld.suite.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import okio.BufferedSink
import okio.BufferedSource
import okio.buffer
import okio.sink
import okio.source
import okio.use
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.system.exitProcess

private fun choose(mode: Int, name: String?): File? {
    val dialog = FileDialog(null as Frame?, "", mode)
    if (name != null) dialog.file = name
    dialog.isVisible = true
    return dialog.file?.let { File(dialog.directory, it) }
}

@Composable
actual fun rememberBackupSaver(write: suspend (BufferedSink) -> Unit, done: (Throwable?) -> Unit): (suggestedName: String) -> Unit {
    val latestWrite by rememberUpdatedState(write)
    val latestDone by rememberUpdatedState(done)
    return { name ->
        // After the click is over: the dialog blocks until it is closed
        EventQueue.invokeLater {
            val target = choose(FileDialog.SAVE, name) ?: return@invokeLater
            runBackup(latestDone) {
                // Written beside, then moved: an older backup of the same name survives a failure
                val part = File(target.path + ".part")
                try {
                    part.sink().buffer().use { latestWrite(it) }
                    Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                } finally {
                    part.delete()
                }
            }
        }
    }
}

@Composable
actual fun rememberBackupOpener(read: suspend (BufferedSource) -> Unit, done: (Throwable?) -> Unit): () -> Unit {
    val latestRead by rememberUpdatedState(read)
    val latestDone by rememberUpdatedState(done)
    return {
        EventQueue.invokeLater {
            val file = choose(FileDialog.LOAD, null) ?: return@invokeLater
            runBackup(latestDone) { file.source().buffer().use { latestRead(it) } }
        }
    }
}

actual fun closeApp() {
    exitProcess(0)
}
