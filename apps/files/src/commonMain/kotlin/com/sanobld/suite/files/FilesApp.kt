package com.sanobld.suite.files

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Tune
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteSettingsPage
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BackupSpec
import com.sanobld.suite.files.resources.Res
import com.sanobld.suite.files.ui.AnalyzeTab
import com.sanobld.suite.files.ui.BrowseTab
import com.sanobld.suite.files.ui.FilesSettingsPage
import com.sanobld.suite.files.ui.TrashTab

/** What this app gives to the common base (see SuiteApp). */
val FilesApp = SuiteApp(
    id = "files",
    name = { tx("files_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("browse", Icons.Outlined.Folder, Icons.Rounded.Folder, { tx("files_tab_browse") }) { BrowseTab() },
        SuiteTab("space", Icons.Outlined.DonutLarge, Icons.Rounded.DonutLarge, { tx("files_tab_space") }) { AnalyzeTab() },
        SuiteTab("trash", Icons.Outlined.Delete, Icons.Rounded.Delete, { tx("files_tab_trash") }) { TrashTab() },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
    // Online sign-ins are not saved, so the synced folders would be dead elsewhere: they stay on their device
    backup = BackupSpec(exclude = setOf("files_sync")),
    settingsPages = listOf(
        SuiteSettingsPage("files", Icons.Rounded.Tune, { tx("files_settings") }, { tx("files_settings_s") }) { FilesSettingsPage(it) },
    ),
)
