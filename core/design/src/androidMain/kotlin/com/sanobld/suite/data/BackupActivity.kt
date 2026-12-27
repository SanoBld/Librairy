package com.sanobld.suite.data

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.L
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3DialogButtons
import com.sanobld.suite.ui.theme.SuiteTheme
import okio.buffer
import okio.sink
import okio.source
import okio.use
import java.io.IOException

/** How the Librairy app asks another app of the suite for its data, or hands it back. */
object BackupLink {
    const val SAVE = "com.sanobld.suite.action.BACKUP"
    const val RESTORE = "com.sanobld.suite.action.RESTORE"
    const val LIBRARY_PACKAGE = "com.sanobld.suite.library"

    /** The app is recording, or doing something a restore would lose. */
    const val RESULT_BUSY = Activity.RESULT_FIRST_USER

    /** The file provider of the Librairy app: the only place data is written to, or read from. */
    fun authority(packageName: String) = "$packageName.suiteupdates"
}

/**
 * Gives the data of this app to the Librairy app, only after the person says yes here.
 *
 * The apps of the suite are signed with a key that is public, so a signature cannot tell them apart: nothing is
 * given without this question, and it cannot be answered through a window drawn over it.
 */
class BackupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val caller = callingPackage
        val file = intent.clipData?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.uri
        val restore = intent.action == BackupLink.RESTORE
        if (caller != BackupLink.LIBRARY_PACKAGE || file == null || file.scheme != "content" ||
            file.authority != BackupLink.authority(caller) || intent.action !in listOf(BackupLink.SAVE, BackupLink.RESTORE)
        ) {
            finish()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setHideOverlayWindows(true)
        window.decorView.filterTouchesWhenObscured = true

        val app = SuiteContainer.instance.app
        val asker = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(caller, 0)).toString() }.getOrDefault(caller)

        fun answer(result: Int) {
            setResult(result)
            finish()
        }

        fun run() {
            runBackup({ error ->
                answer(if (error == null) Activity.RESULT_OK else Activity.RESULT_CANCELED)
                // Everything must be read again from the disk. The alarms planned just before stay planned.
                if (restore && error == null) Handler(Looper.getMainLooper()).postDelayed(::closeApp, 1500)
            }) {
                if (restore) {
                    val input = contentResolver.openInputStream(file) ?: throw IOException("cannot read")
                    if (!input.source().buffer().use { OwnBackup.restore(it) }) throw BadBackup("app not in the backup")
                } else {
                    val out = contentResolver.openOutputStream(file, "wt") ?: throw IOException("cannot write")
                    out.sink().buffer().use { OwnBackup.write(it) }
                }
            }
        }

        setContent {
            SuiteTheme {
                var working by remember { mutableStateOf(false) }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize()) }
                AlertDialog(
                    modifier = Modifier.padding(24.dp),
                    onDismissRequest = { if (!working) answer(Activity.RESULT_CANCELED) },
                    title = { Text(app.name()) },
                    text = {
                        Text(tx(if (restore) "bk_ask_restore" else "bk_ask_save", mapOf("who" to "$asker ($caller)", "app" to app.name())))
                    },
                    confirmButton = {
                        M3DialogButtons(
                            L.commonCancel, { answer(Activity.RESULT_CANCELED) },
                            tx("bk_allow"), {
                                if (restore && app.backup.busy()) {
                                    answer(BackupLink.RESULT_BUSY)
                                } else {
                                    working = true
                                    run()
                                }
                            },
                            confirmEnabled = !working, dismissEnabled = !working, busy = working,
                        )
                    },
                )
            }
        }
    }
}
