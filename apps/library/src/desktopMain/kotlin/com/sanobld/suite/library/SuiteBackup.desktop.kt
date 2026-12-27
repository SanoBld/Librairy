package com.sanobld.suite.library

import androidx.compose.runtime.Composable
import com.sanobld.suite.core.appDataDirectory
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BadBackup
import com.sanobld.suite.data.rememberBackupOpener
import com.sanobld.suite.data.rememberBackupSaver
import okio.Path.Companion.toPath

/** What the last save or restore did: the page may be drawn again before it is read. */
private var result: SuiteBackupResult? = null

/** On a computer the folders of the apps are side by side: they are read and written without opening them. */
@Composable
actual fun rememberSuiteBackup(done: (result: SuiteBackupResult?, problem: String?) -> Unit): SuiteBackupActions? {
    val root = appDataDirectory().toPath()
    fun answer(error: Throwable?) =
        if (error == null) done(result, null) else done(null, tx(if (error is BadBackup) "bk_bad_file" else "bk_failed"))

    val save = rememberBackupSaver({ result = SuiteFolders(root.parent!!, root).save(it) }, ::answer)
    val open = rememberBackupOpener({ result = SuiteFolders(root.parent!!, root).restore(it) }, ::answer)
    return SuiteBackupActions(tx("bk_all_note_desktop")) { restore -> if (restore) open() else save(com.sanobld.suite.data.backupFileName("librairy")) }
}
