package com.sanobld.suite.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.AppConstants
import com.sanobld.suite.core.platformKey
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection
import kotlinx.coroutines.launch

/** The installed version, the new one if there is one, and how the person wants to hear about it. */
@Composable
fun UpdatesPage(nav: NavController) {
    val container = SuiteContainer.instance
    val settings = container.settings
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    val auto by settings.collectAsState(Prefs.updateAuto)
    val notify by settings.collectAsState(Prefs.updateNotify)
    val beta by settings.collectAsState(Prefs.updateBeta)
    val scheme = MaterialTheme.colorScheme
    SettingsPageFrame(nav, tx("upd_title")) {
        val release = state.release
        Card(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = if (release != null) scheme.primaryContainer else scheme.surfaceContainerHigh),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${container.app.name()} ${container.app.version}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val status = when {
                    state.problem != null -> tx(state.problem!!)
                    state.checking -> tx("upd_checking")
                    release != null -> tx("upd_available", mapOf("v" to release.version))
                    state.nothingPublished -> tx("upd_nothing")
                    state.checked -> tx("upd_current")
                    else -> tx("upd_not_checked")
                }
                Text(status, style = MaterialTheme.typography.bodyLarge, color = if (state.problem != null) scheme.error else scheme.onSurface)
                if (release != null && release.notes.isNotBlank()) {
                    Text(release.notes.trim(), style = MaterialTheme.typography.bodySmall, maxLines = 12, overflow = TextOverflow.Ellipsis)
                }
                val progress = state.progress
                if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { if (release != null) Updater.install() else scope.launch { Updater.check() } },
                    enabled = !state.checking && progress == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Icon(if (release != null) Icons.Rounded.SystemUpdate else Icons.Rounded.Refresh, null)
                    Text(
                        tx(
                            when {
                                release == null -> "upd_check"
                                UpdatePlatform.selfKind() == PackageKind.None ->
                                    if (release.asset(UpdatePlatform.fileName()?.let(UpdatePlatform::portableName)) != null) "upd_file" else "upd_page"
                                else -> "upd_install"
                            },
                        ),
                        Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        SettingsSection(tx("upd_options"), footer = tx("upd_privacy")) {
            row {
                SettingSwitchRow(Icons.Rounded.Refresh, tx("upd_auto"), auto, { settings.put(Prefs.updateAuto, it) }, subtitle = tx("upd_auto_s"))
            }
            if (UpdatePlatform.canNotify) {
                row {
                    SettingSwitchRow(
                        Icons.Rounded.NotificationsNone, tx("upd_notify"), notify && auto,
                        if (!auto) null else ({ on ->
                            settings.put(Prefs.updateNotify, on)
                            if (on) UpdatePlatform.requestNotificationPermission()
                        }),
                        subtitle = tx("upd_notify_s"),
                    )
                }
            }
            row {
                SettingSwitchRow(
                    Icons.Rounded.Science, tx("upd_beta"), beta,
                    {
                        settings.put(Prefs.updateBeta, it)
                        Updater.reset()
                        scope.launch { Updater.check() }
                    },
                    subtitle = tx("upd_beta_s"),
                )
            }
            row {
                SettingActionRow(
                    Icons.Rounded.History, tx("upd_history"),
                    onClick = { nav.push("settings_versions") { VersionsPage(it) } },
                )
            }
            row {
                SettingActionRow(
                    Icons.AutoMirrored.Rounded.OpenInNew, tx("upd_releases"),
                    onClick = { M3Overlay.openUrl("${AppConstants.REPO_URL}/releases") },
                )
            }
        }
    }
}

/** Every version of this app that can still be downloaded. */
@Composable
internal fun VersionsPage(nav: NavController) {
    val container = SuiteContainer.instance
    val state by Updater.state.collectAsState()
    LaunchedEffect(Unit) { if (state.history.isEmpty()) Updater.check() }
    SettingsPageFrame(nav, tx("upd_history")) {
        val versions = Releases.history(state.history, UpdatePlatform.fileName().orEmpty(), platformKey(), UpdatePlatform.selfKind())
        when {
            versions.isNotEmpty() -> VersionList(versions, container.app.version, state.progress, state.problem) { Updater.install(it) }
            state.checking -> Text(tx("upd_checking"))
            state.problem != null -> Text(tx(state.problem!!))
            else -> Text(tx("upd_nothing"))
        }
    }
}
