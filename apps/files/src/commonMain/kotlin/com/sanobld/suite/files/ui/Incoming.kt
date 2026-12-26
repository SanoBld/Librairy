package com.sanobld.suite.files.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.files.Explorer
import com.sanobld.suite.files.ReceiveRequests
import com.sanobld.suite.files.Request
import com.sanobld.suite.files.answerPick
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.navigation.LocalNavController

/** What other apps ask: a file to show, a folder to open, files to choose. */
@Composable
fun IncomingRequests(explorer: Explorer) {
    val nav = LocalNavController.current
    ReceiveRequests { request ->
        when (request) {
            is Request.Browse -> {
                explorer.open(request.path)
                nav.selectTab(0)
                nav.popToRoot()
            }
            is Request.Pick -> {
                explorer.selection = emptySet()
                explorer.pick = request
                nav.selectTab(0)
                nav.popToRoot()
            }
            is Request.Show -> {
                val entry = explorer.engine.entry(request.path) ?: return@ReceiveRequests
                nav.popToRoot()
                openShown(explorer, nav, entry, From(external = true, copy = request.copy))
            }
        }
    }
}

/** Says why the files are listed, and gives them back. */
@Composable
fun PickBanner(explorer: Explorer, asked: Request.Pick) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionIcon(Icons.Rounded.Close, tx("files_cancel")) {
                explorer.pick = null
                answerPick(emptyList())
            }
            Text(tx("files_choose"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (asked.multiple) {
                val files = explorer.selection.filter { explorer.engine.entry(it)?.dir == false }
                M3LabelButton(tx("files_choose_count", mapOf("count" to "${files.size}")), {
                    explorer.pick = null
                    explorer.selection = emptySet()
                    answerPick(files)
                }, enabled = files.isNotEmpty(), height = 40.dp)
            }
        }
    }
}
