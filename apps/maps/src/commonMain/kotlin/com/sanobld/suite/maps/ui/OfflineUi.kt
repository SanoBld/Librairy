package com.sanobld.suite.maps.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import androidx.compose.runtime.collectAsState
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.OfflineArea
import com.sanobld.suite.maps.data.OfflinePref
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingsNote
import com.sanobld.suite.ui.settings.SettingsPageFrame

private fun size(bytes: Long) = "${(bytes / 100_000) / 10.0} " + tx("maps_megabytes")

/** Starts a download, and says how it ended. */
internal fun fetchArea(area: OfflineArea) = Maps.navigator.offline.fetch(area) { problem ->
    M3Overlay.toast(tx(problem ?: "maps_offline_done"))
    Maps.navigator.tiles.forget()
}

/** The download under way: how far it is, and the way to stop it. */
@Composable
internal fun DownloadProgress() {
    val download by Maps.navigator.offline.download.collectAsState()
    Column(Modifier.animateContentSize()) {
        val d = download ?: return@Column
        val done by animateFloatAsState(d.done / d.total.coerceAtLeast(1).toFloat())
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(d.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                LinearWavyProgressIndicator(progress = { done }, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            RoundButton(Icons.Rounded.Close, tx("maps_cancel"), onClick = Maps.navigator.offline::cancel)
        }
    }
}

/** The settings page of the downloaded areas. */
@Composable
fun OfflinePage(nav: NavController) {
    val navigator = Maps.navigator
    val lines by navigator.settings.collectAsState(OfflinePref)
    val areas = lines.mapNotNull(OfflineArea::read)
    SettingsPageFrame(nav, tx("maps_offline_maps")) {
        SettingsNote(Icons.Rounded.Info, tx("maps_offline_how"), tone = 1)
        DownloadProgress()
        if (areas.isEmpty()) Note(tx("maps_offline_none"))
        else Group {
            for (area in areas) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Mark(Icons.Rounded.Download, MaterialTheme.colorScheme.primary, 36)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(area.name, maxLines = 2)
                    Text(
                        size(area.bytes) + if (area.old()) " · " + tx("maps_offline_old") else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (area.old()) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RoundButton(Icons.Rounded.Refresh, tx("maps_offline_update")) { fetchArea(area) }
                RoundButton(Icons.Rounded.Delete, tx("maps_offline_delete")) {
                    navigator.offline.delete(area)
                    navigator.tiles.forget()
                }
            }
        }
    }
}
