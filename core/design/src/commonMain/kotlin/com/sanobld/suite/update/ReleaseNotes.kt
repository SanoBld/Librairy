package com.sanobld.suite.update

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.MarkdownLite
import com.sanobld.suite.ui.components.MarkdownParser

private const val PREVIEW = 600

/** What is new in a version, formatted as on GitHub. A long text starts short. */
@Composable
fun ReleaseNotes(notes: String) {
    var all by remember(notes) { mutableStateOf(false) }
    val short = remember(notes) { MarkdownParser.preview(notes, PREVIEW) }
    val long = short != notes.trim().replace("\r\n", "\n")
    Column {
        MarkdownLite(if (all) notes.trim() else short, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.primary)
        if (long) TextButton(onClick = { all = !all }) { Text(tx(if (all) "upd_less" else "upd_more")) }
    }
}
