package com.sanobld.suite.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Overlay

/**
 * One row per version, newest first: its date, its page (what changed) and its download.
 * [installed] is the version on the device, null when the app is not there.
 */
@Composable
fun VersionList(releases: List<Release>, installed: String?, progress: Float?, problem: String?, onGet: (Release) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (UpdatePlatform.systemKind() == PackageKind.Apk && installed != null) {
            Text(tx("upd_downgrade"), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        if (problem != null) Text(tx(problem), color = scheme.error)
        releases.forEach { release ->
            val current = installed != null && Releases.compare(release.version, installed) == 0
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = if (current) scheme.primaryContainer else scheme.surfaceContainerHigh),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(release.version, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val details = listOf(release.date, if (release.beta) tx("upd_beta_tag") else "", if (current) tx("upd_here") else "")
                        Text(details.filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { M3Overlay.openUrl(release.pageUrl) }) { Icon(Icons.AutoMirrored.Rounded.OpenInNew, tx("upd_notes")) }
                    if (!current) OutlinedButton(onClick = { onGet(release) }, enabled = progress == null) { Text(tx("upd_get")) }
                }
            }
        }
    }
}
