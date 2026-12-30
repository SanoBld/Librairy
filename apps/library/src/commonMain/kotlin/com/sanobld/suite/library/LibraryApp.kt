package com.sanobld.suite.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteSettingsPage
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.library.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** The main app of the suite: installs the other apps and keeps them up to date. */
@OptIn(ExperimentalResourceApi::class)
val LibraryApp = SuiteApp(
    id = "library",
    name = { "Librairy" },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("apps", Icons.Outlined.Apps, Icons.Rounded.Apps, { tx("lib_tab") }) { LibraryPage() },
        SuiteTab("discover", Icons.Outlined.Explore, Icons.Rounded.Explore, { tx("lib_discover") }) { DiscoverPage() },
        SuiteTab("storage", Icons.Outlined.Storage, Icons.Rounded.Storage, { tx("lib_storage") }) { StoragePage() },
    ),
    settingsPages = listOf(
        SuiteSettingsPage("suite_backup", Icons.Rounded.SettingsBackupRestore, { tx("bk_all_title") }, { tx("bk_all_s") }) { SuiteBackupPage(it) },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
)
