package com.sanobld.suite.recorder.ui

import androidx.compose.runtime.Composable
import okio.Path

/** Asks for the microphone when needed, then calls the function with the answer. */
@Composable
expect fun rememberMicPermission(): (onAnswer: (granted: Boolean) -> Unit) -> Unit

/** Hands a recording to the other apps, or saves it where the person wants (computers). */
interface Sharer {
    /** True when the system can make a light M4A file. */
    val compressed: Boolean

    /** [name] has no extension. Throws when the file cannot be made. */
    suspend fun audio(wav: Path, name: String, compress: Boolean)
    suspend fun text(text: String, name: String)
}

@Composable
expect fun rememberSharer(): Sharer

/** A title that every system accepts as a file name. */
internal fun fileName(title: String): String =
    title.map { if (it in "\\/:*?\"<>|" || it < ' ') '_' else it }.joinToString("").trim(' ', '.').take(80).ifEmpty { "audio" }
