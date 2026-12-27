package com.sanobld.suite.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.sanobld.suite.AndroidPlatform
import okio.BufferedSink
import okio.BufferedSource
import okio.buffer
import okio.sink
import okio.source
import okio.use
import java.io.IOException

@Composable
actual fun rememberBackupSaver(write: suspend (BufferedSink) -> Unit, done: (Throwable?) -> Unit): (suggestedName: String) -> Unit {
    val latestWrite by rememberUpdatedState(write)
    val latestDone by rememberUpdatedState(done)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runBackup(latestDone) {
            val out = AndroidPlatform.app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("cannot write")
            out.sink().buffer().use { latestWrite(it) }
        }
    }
    return { launcher.launch(it) }
}

@Composable
actual fun rememberBackupOpener(read: suspend (BufferedSource) -> Unit, done: (Throwable?) -> Unit): () -> Unit {
    val latestRead by rememberUpdatedState(read)
    val latestDone by rememberUpdatedState(done)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runBackup(latestDone) {
            val input = AndroidPlatform.app.contentResolver.openInputStream(uri) ?: throw IOException("cannot read")
            input.source().buffer().use { latestRead(it) }
        }
    }
    return { launcher.launch(arrayOf("*/*")) }
}

actual fun closeApp() {
    AndroidPlatform.activity?.finishAffinity()
    android.os.Process.killProcess(android.os.Process.myPid())
}
