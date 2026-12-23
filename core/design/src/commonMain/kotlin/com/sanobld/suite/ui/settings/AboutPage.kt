package com.sanobld.suite.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.AppConstants
import com.sanobld.suite.core.L
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController

/** Version, licence, and everyone the app owes something to. */
@Composable
fun AboutPage(nav: NavController) {
    val app = SuiteContainer.instance.app
    SettingsPageFrame(nav, L.settingsAbout) {
        SettingsSection(app.name()) {
            row { SettingTile(title = tx("about_version"), icon = Icons.Rounded.Info, subtitle = app.version) }
            row { LinkRow(tx("about_source"), "github.com/SanoBld/Librairy", AppConstants.REPO_URL, Icons.Rounded.Code) }
            row { LinkRow(tx("about_licence"), tx("about_licence_s"), AppConstants.LICENCE_URL, Icons.Rounded.Gavel) }
        }
        if (app.credits.isNotEmpty()) {
            SettingsSection(tx("about_data")) {
                for ((name, url) in app.credits) row { LinkRow(name, url.substringAfter("://"), url) }
            }
        }
        SettingsSection(tx("about_credits"), footer = tx("about_independent")) {
            for ((name, what, url) in Credits) row { LinkRow(name, what, url) }
        }
    }
}

/** Name, licence, address. The full list is in NOTICE.md. */
private val Credits = listOf(
    Triple("LastStats", "GPL-3.0", "https://github.com/SanoBld/LastStats"),
    Triple("Metrolist", "GPL-3.0", "https://github.com/MetrolistGroup/Metrolist"),
    Triple("Tomato", "GPL-3.0", "https://github.com/nsh07/tomato"),
    Triple("Compose Multiplatform, Material 3", "Apache-2.0", "https://github.com/JetBrains/compose-multiplatform"),
    Triple("MaterialKolor", "MIT", "https://github.com/jordond/MaterialKolor"),
    Triple("Google Sans Flex", "SIL OFL 1.1", "https://fonts.google.com/specimen/Google+Sans+Flex"),
    Triple("Doto", "SIL OFL 1.1", "https://github.com/oliverlalan/Doto"),
    Triple("Geist, Geist Mono", "SIL OFL 1.1", "https://github.com/vercel/geist-font"),
)

@Composable
private fun LinkRow(title: String, subtitle: String, url: String, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.Link) {
    SettingActionRow(
        icon = icon, title = title, subtitle = subtitle,
        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = { M3Overlay.openUrl(url) },
    )
}
