package com.sanobld.suite.recorder.ui

import androidx.compose.runtime.Composable
import com.sanobld.suite.core.IoDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberMicPermission(): (onAnswer: (granted: Boolean) -> Unit) -> Unit = { it(true) }

/** Computers save the file: Java has no way to share it with another app. */
private object DesktopSharer : Sharer {
    override val compressed = false

    override suspend fun audio(wav: Path, name: String, compress: Boolean) {
        val target = ask("$name.wav") ?: return
        withContext(IoDispatcher) { wav.toFile().copyTo(target, overwrite = true) }
    }

    override suspend fun text(text: String, name: String) {
        val target = ask("$name.txt") ?: return
        withContext(IoDispatcher) { target.writeText(text) }
    }

    private suspend fun ask(name: String): File? = withContext(Dispatchers.Main) {
        val dialog = FileDialog(null as Frame?, "", FileDialog.SAVE)
        dialog.file = name
        dialog.isVisible = true
        val folder = dialog.directory
        dialog.file?.let { chosen ->
            val extension = name.substringAfterLast('.')
            File(folder, if (chosen.endsWith(".$extension", ignoreCase = true)) chosen else "$chosen.$extension")
        }
    }
}

@Composable
actual fun rememberSharer(): Sharer = DesktopSharer
