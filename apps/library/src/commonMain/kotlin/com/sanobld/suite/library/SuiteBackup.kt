package com.sanobld.suite.library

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
import com.sanobld.suite.core.L
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3DialogButtons
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingsNote
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection

/** What was done, and what was not: names ready to be shown. */
class SuiteBackupResult(val restore: Boolean, val done: List<String>, val left: List<String>, val reopen: Boolean = false)

/**
 * Saving and restoring every app at once, in the way each system allows. [start] takes true to restore.
 * Null on iPhone, where an app cannot read the others.
 */
class SuiteBackupActions(val note: String, val start: (restore: Boolean) -> Unit)

/** [done] gets the result, or the text of what went wrong. */
@Composable
expect fun rememberSuiteBackup(done: (result: SuiteBackupResult?, problem: String?) -> Unit): SuiteBackupActions?

internal fun appName(id: String): String =
    StringTable.getOrNull("tx_name_$id") ?: if (id == "library") "Librairy" else Catalog.firstOrNull { it.id == id }?.fileName ?: id

/** Kept outside the page, so the answer is still there after a trip through the other apps. */
private var outcome by mutableStateOf<Pair<SuiteBackupResult?, String?>?>(null)

@Composable
fun SuiteBackupPage(nav: NavController) {
    var confirm by remember { mutableStateOf(false) }
    val actions = rememberSuiteBackup { result, problem -> outcome = result to problem }

    SettingsPageFrame(nav, tx("bk_all_title")) {
        if (actions == null) {
            SettingsNote(Icons.Rounded.Shield, tx("bk_all_note_ios"), tone = 1)
            return@SettingsPageFrame
        }
        SettingsSection("Librairy") {
            row { SettingActionRow(Icons.Rounded.SaveAlt, tx("bk_all_save"), subtitle = tx("bk_all_save_s"), onClick = { actions.start(false) }) }
            row { SettingActionRow(Icons.Rounded.Restore, tx("bk_all_restore"), subtitle = tx("bk_all_restore_s"), onClick = { confirm = true }) }
        }
        SettingsNote(Icons.Rounded.Shield, actions.note + " " + tx("bk_note"))
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tx("bk_all_restore")) },
            text = { Text(tx("bk_restore_confirm")) },
            confirmButton = {
                M3DialogButtons(L.commonCancel, { confirm = false }, tx("bk_choose_file"), { confirm = false; actions?.start?.invoke(true) })
            },
        )
    }
    outcome?.let { (result, problem) ->
        AlertDialog(
            onDismissRequest = { outcome = null },
            title = { Text(tx("bk_all_title")) },
            text = { Text(problem ?: result?.let(::summary) ?: "") },
            confirmButton = { TextButton(onClick = { outcome = null }) { Text("OK") } },
        )
    }
}

internal fun summary(result: SuiteBackupResult): String = buildList {
    if (result.done.isEmpty() && result.left.isEmpty()) add(tx("bk_nothing"))
    if (result.done.isNotEmpty()) add(tx(if (result.restore) "bk_done_restored" else "bk_done_saved", mapOf("list" to result.done.joinToString())))
    if (result.left.isNotEmpty()) add(tx("bk_skipped", mapOf("list" to result.left.joinToString())))
    if (result.reopen) add(tx("bk_all_reopen"))
}.joinToString("\n\n")
