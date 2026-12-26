package com.sanobld.suite.files.ui

import com.sanobld.suite.files.syncNow
import okio.Path.Companion.toPath
import okio.use
import okio.buffer
import okio.blackholeSink
import okio.HashingSink
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import com.sanobld.suite.ui.components.M3TonalButton
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3ButtonKind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.tx
import com.sanobld.suite.files.Explorer
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.NameProblem
import com.sanobld.suite.files.data.Resolve
import com.sanobld.suite.files.data.nameProblem
import com.sanobld.suite.ui.components.M3DialogButtons
import kotlinx.coroutines.withContext

/** Asks for a file name. [taken] says which names are used; the part before the extension starts selected. */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirm: String,
    taken: (String) -> Boolean,
    onDismiss: () -> Unit,
    onName: (String) -> Unit,
) {
    val dot = initial.lastIndexOf('.')
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, if (dot > 0) dot else initial.length))) }
    val name = value.text.trim()
    val problem = if (name == initial && initial.isNotEmpty()) null else nameProblem(name, taken)
    val focus = remember { FocusRequester() }
    fun done() {
        if (problem == null && name.isNotEmpty()) onName(name)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                isError = problem != null && name.isNotEmpty(),
                supportingText = {
                    when (problem) {
                        NameProblem.BadCharacter -> Text(tx("files_bad_name"))
                        NameProblem.Taken -> Text(tx("files_name_taken"))
                        else -> {}
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
            )
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        },
        confirmButton = { M3DialogButtons(tx("files_cancel"), onDismiss, confirm, ::done, confirmEnabled = problem == null && name.isNotEmpty()) },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, destructive: Boolean = true, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { M3DialogButtons(tx("files_cancel"), onDismiss, confirm, { onDismiss(); onConfirm() }, destructive = destructive) },
    )
}

/** Name, place, size and date of one or several items; the size of folders is counted while the card is open. */
@Composable
fun DetailsDialog(explorer: Explorer, entries: List<Entry>, onDismiss: () -> Unit) {
    val total by produceState<com.sanobld.suite.files.data.Totals?>(null, entries) {
        value = withContext(IoDispatcher) { explorer.engine.totals(entries.map { it.path }) }
    }
    val one = entries.singleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(one?.name ?: tx("files_items", mapOf("count" to "${entries.size}")), maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            SelectionContainer {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    fun size() = total?.let { "${explorer.size(it.bytes)} (${it.bytes} B)" } ?: "…"
                    Fact(tx("files_d_size"), size())
                    if (one == null || one.dir) Fact(tx("files_d_content"), total?.let { tx("files_d_counts", mapOf("files" to "${it.files}", "folders" to "${(it.folders - if (one?.dir == true) 1 else 0).coerceAtLeast(0)}")) } ?: "…")
                    if (one != null) {
                        Fact(tx("files_d_place"), explorer.displayPath(explorer.engine.parent(one.path).orEmpty()))
                        if (one.modified > 0) Fact(tx("files_d_modified"), dateText(one.modified))
                        if (one.link) Fact(tx("files_d_type"), tx("files_d_link"))
                        if (!one.dir) Checksum(explorer, one.path)
                    }
                }
            }
        },
        confirmButton = { M3LabelButton(tx("files_close"), onDismiss, kind = M3ButtonKind.Text, height = 40.dp) },
    )
}

@Composable
fun Fact(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * "Moved to the trash" with its way back. It takes its own room above the tab bar, so it never covers a tab or a
 * button, and leaves by itself.
 */
@Composable
fun UndoBar(explorer: Explorer, modifier: Modifier = Modifier) {
    val items = explorer.undo
    // Kept while the bar leaves, so its words do not change on the way out
    var last by remember { mutableStateOf(items.orEmpty()) }
    if (items != null) last = items
    AnimatedVisibility(items != null, modifier, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            shape = if (nothing) CircleShape else MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val message = if (last.size == 1) tx("files_trashed_one", mapOf("name" to last[0].name)) else tx("files_trashed", mapOf("count" to "${last.size}"))
                Text(message, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                M3LabelButton(tx("files_undo"), { explorer.undoLast() }, height = 40.dp)
            }
        }
    }
}

/** The card of a running task and the question of a name already taken. Every screen that starts work shows it. */
@Composable
fun WorkHost(explorer: Explorer) {
    val next = explorer.syncAfter
    LaunchedEffect(next, explorer.work == null) {
        if (next != null && explorer.work == null) {
            explorer.syncAfter = null
            explorer.syncNow(next)
        }
    }
    val conflict = explorer.conflict
    if (conflict != null) {
        var all by remember(conflict) { mutableStateOf(false) }
        fun answer(r: Resolve) {
            conflict.answer.complete(r to all)
        }
        AlertDialog(
            onDismissRequest = { explorer.cancel() },
            title = { Text(tx("files_conflict")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tx("files_conflict_s", mapOf("name" to conflict.existing.name)))
                    for ((label, choice) in listOf(tx("files_keep_both") to Resolve.KeepBoth, (if (conflict.existing.dir) tx("files_merge") else tx("files_replace")) to Resolve.Replace, tx("files_skip") to Resolve.Skip)) {
                        M3LabelButton(label, { answer(choice) }, kind = M3ButtonKind.Tonal, expand = true, height = 48.dp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(all, { all = it })
                        Text(tx("files_for_all"), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = { M3LabelButton(tx("files_stop"), { explorer.cancel() }, kind = M3ButtonKind.Text, height = 40.dp) },
        )
        return
    }
    val work = explorer.work ?: return
    // A quick task is over before a card would have time to be read
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(400)
        late = true
    }
    if (!late) return
    AlertDialog(
        onDismissRequest = {},
        title = { Text(work.title) },
        text = {
            Column(Modifier.widthIn(min = 260.dp).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(work.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (work.total > 0) {
                    val part = (work.done.toFloat() / work.total).coerceIn(0f, 1f)
                    if (nothing) SpaceBar(part, height = 8.dp) else LinearProgressIndicator({ part }, Modifier.fillMaxWidth())
                    Text("${explorer.size(work.done)} / ${explorer.size(work.total)}", style = MaterialTheme.typography.labelMedium)
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = { M3LabelButton(tx("files_stop"), { explorer.cancel() }, kind = M3ButtonKind.Text, height = 40.dp) },
    )
}

/** Packing or unpacking: the name, and whether what was there before goes to the trash afterwards. */
@Composable
fun ArchiveDialog(
    title: String,
    /** Null when there is no name to choose (several archives at once). */
    initial: String?,
    confirm: String,
    option: String,
    optionOn: Boolean,
    onDismiss: () -> Unit,
    onDone: (String?, Boolean) -> Unit,
) {
    var value by remember { mutableStateOf(initial.orEmpty()) }
    var on by remember { mutableStateOf(optionOn) }
    val name = value.trim()
    val problem = if (initial == null) null else nameProblem(name) { false }
    val valid = initial == null || (problem == null && name.isNotEmpty())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (initial != null) OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), singleLine = true, isError = !valid)
                Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { on = it }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(option, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(on, null)
                }
            }
        },
        confirmButton = { M3DialogButtons(tx("files_cancel"), onDismiss, confirm, { onDone(if (initial == null) null else name, on) }, confirmEnabled = valid) },
    )
}

/** The fingerprint of a file, to check that a download or a copy is the right one. Read only when asked. */
@Composable
private fun Checksum(explorer: Explorer, path: String) {
    var asked by remember { mutableStateOf(false) }
    if (!asked) {
        M3LabelButton(tx("files_checksum"), { asked = true }, kind = M3ButtonKind.Tonal, height = 40.dp)
        return
    }
    val sum by produceState("…", path) {
        value = withContext(IoDispatcher) {
            runCatching {
                val sink = HashingSink.sha256(blackholeSink())
                sink.buffer().use { out -> explorer.engine.fs.source(path.toPath()).use { out.writeAll(it) } }
                sink.hash.hex()
            }.getOrDefault("?")
        }
    }
    Fact("SHA-256", sum)
}
