package com.sanobld.suite.data

import androidx.compose.runtime.Composable
import okio.BufferedSink
import okio.BufferedSource

/**
 * Asks where to save a file, then lets [write] fill it. [done] gets null on success, else the error; nothing is
 * called when the person closes the chooser.
 */
@Composable
expect fun rememberBackupSaver(write: suspend (BufferedSink) -> Unit, done: (Throwable?) -> Unit): (suggestedName: String) -> Unit

/** Asks for a file and lets [read] take what it needs from it. Same [done] as the saver. */
@Composable
expect fun rememberBackupOpener(read: suspend (BufferedSource) -> Unit, done: (Throwable?) -> Unit): () -> Unit

/** Ends the process, so that everything is read again from the disk at the next start. */
expect fun closeApp()
