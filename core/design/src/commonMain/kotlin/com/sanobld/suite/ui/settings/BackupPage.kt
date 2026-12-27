package com.sanobld.suite.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.L
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BadBackup
import com.sanobld.suite.data.OwnBackup
import com.sanobld.suite.data.backupFileName
import com.sanobld.suite.data.closeApp
import com.sanobld.suite.data.rememberBackupOpener
import com.sanobld.suite.data.rememberBackupSaver
import com.sanobld.suite.ui.components.M3DialogButtons
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController

/** Kept outside the page: the question to close the app must come back if the person left meanwhile. */
private var restored by mutableStateOf(false)

/** Saves the data of this app in a file, and brings it back. */
@Composable
fun BackupPage(nav: NavController) {
    val app = SuiteContainer.instance.app
    var confirm by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(true) }

    val save = rememberBackupSaver({ OwnBackup.write(it) }) { error ->
        M3Overlay.toast(tx(if (error == null) "bk_saved" else "bk_failed"))
    }
    val open = rememberBackupOpener({ found = OwnBackup.restore(it) }) { error ->
        when {
            error is BadBackup -> M3Overlay.toast(tx("bk_bad_file"))
            error != null -> M3Overlay.toast(tx("bk_failed"))
            !found -> M3Overlay.toast(tx("bk_not_here", mapOf("app" to app.name())))
            else -> restored = true
        }
    }

    SettingsPageFrame(nav, tx("bk_title")) {
        SettingsSection(app.name()) {
            row { SettingActionRow(Icons.Rounded.SaveAlt, tx("bk_save"), subtitle = tx("bk_save_s"), onClick = { save(backupFileName(app.name())) }) }
            row {
                SettingActionRow(Icons.Rounded.Restore, tx("bk_restore"), subtitle = tx("bk_restore_s"), onClick = {
                    if (app.backup.busy()) M3Overlay.toast(tx("bk_busy")) else confirm = true
                })
            }
        }
        SettingsNote(Icons.Rounded.Shield, tx("bk_note"))
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tx("bk_restore")) },
            text = { Text(tx("bk_restore_confirm")) },
            confirmButton = {
                M3DialogButtons(L.commonCancel, { confirm = false }, tx("bk_choose_file"), { confirm = false; open() })
            },
        )
    }
    // Cannot be dismissed: what the app holds in memory is older than what was restored
    if (restored) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(tx("bk_restored")) },
            text = { Text(tx(if (PlatformCaps.name == "ios") "bk_reopen_ios" else "bk_reopen")) },
            confirmButton = { TextButton(onClick = ::closeApp) { Text(tx("bk_close_app")) } },
        )
    }
}
