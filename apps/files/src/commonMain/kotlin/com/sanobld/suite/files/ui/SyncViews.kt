package com.sanobld.suite.files.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.files.Explorer
import com.sanobld.suite.files.data.CloudKind
import com.sanobld.suite.files.data.SyncPair
import com.sanobld.suite.files.startSync
import com.sanobld.suite.files.stopSync
import com.sanobld.suite.files.syncNow
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.navigation.NavController

/** The lines of the folder menu that concern the online copy. The top of a storage is too much to copy. */
@Composable
internal fun syncActions(explorer: Explorer, pair: SyncPair?, allowed: Boolean, choose: () -> Unit): List<MenuAction> {
    if (pair != null) {
        val words = listOf(tx("files_sync_now"), tx("files_sync_stop"))
        return listOf(
            MenuAction(words[0], Icons.Rounded.Sync) { explorer.syncNow(pair) },
            MenuAction(words[1], Icons.Rounded.CloudOff) { explorer.stopSync(pair) },
        )
    }
    val keep = tx("files_sync_keep")
    return if (allowed) listOf(MenuAction(keep, Icons.Rounded.CloudSync) { choose() }) else emptyList()
}

/** Says where the folder is also kept, and brings it up to date on a touch. */
@Composable
internal fun SyncLine(pair: SyncPair, onSync: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Cloud, null, Modifier.size(18.dp), tint = scheme.primary)
        Text(tx("files_sync_with", mapOf("name" to pair.kind.title)), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        ActionIcon(Icons.Rounded.Sync, tx("files_sync_now"), onClick = onSync)
    }
}

/** Chooses the service. One that has no account yet opens its sign-in first. */
@Composable
internal fun SyncDialog(explorer: Explorer, nav: NavController, folder: String, name: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tx("files_sync_keep")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx("files_sync_keep_s"))
                for (kind in CloudKind.entries) {
                    val connected = explorer.cloud(kind).connected
                    M3LabelButton(
                        if (connected) kind.title else kind.title + "  ·  " + tx("files_cl_add"),
                        { onDismiss(); if (connected) explorer.startSync(kind, folder, name) else openCloud(nav, kind) },
                        kind = M3ButtonKind.Tonal, expand = true, height = 48.dp,
                    )
                }
            }
        },
        confirmButton = { M3LabelButton(tx("files_close"), onDismiss, kind = M3ButtonKind.Text, height = 40.dp) },
    )
}
