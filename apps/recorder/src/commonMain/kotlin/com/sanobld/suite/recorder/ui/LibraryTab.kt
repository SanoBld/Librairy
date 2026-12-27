package com.sanobld.suite.recorder.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.launchSafely
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.recorder.RecorderPrefs
import com.sanobld.suite.recorder.Sort
import com.sanobld.suite.ui.components.M3BubbleMenu
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.theme.showApp
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.recorder.RecorderServices
import com.sanobld.suite.recorder.audio.Levels
import com.sanobld.suite.recorder.audio.RecStatus
import com.sanobld.suite.recorder.data.Found
import com.sanobld.suite.recorder.data.Recording
import com.sanobld.suite.recorder.data.search
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3SearchField
import com.sanobld.suite.ui.components.M3SegmentTile
import com.sanobld.suite.ui.components.SwipeAction
import com.sanobld.suite.ui.components.SwipeRow
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.withContext

private enum class Filter { All, Favorites, Bin }

@Composable
fun LibraryTab() {
    val services = remember { RecorderServices.instance }
    val nav = currentNav()
    val all by services.library.all.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(Filter.All) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var emptying by remember { mutableStateOf(false) }
    val settings = SuiteContainer.instance.settings
    val sortKey by settings.collectAsState(RecorderPrefs.sort)
    val sort = Sort.of(sortKey)
    val found = remember(all, query, filter, sort) {
        all.filter { if (filter == Filter.Bin) it.deletedAt != null else it.deletedAt == null && (filter == Filter.All || it.favorite) }.search(query).sorted(sort)
    }
    // Recordings picked together, after a long press
    var picked by remember { mutableStateOf(emptySet<String>()) }
    val chosenOnes = found.map { it.recording }.filter { it.id in picked }
    val picking = chosenOnes.isNotEmpty()
    fun pick(id: String) { picked = if (id in picked) picked - id else picked + id }
    PlatformBackHandler(picking) { picked = emptySet() }

    TabPage(tx("recorder_tab_library")) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 720.dp
            val list: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier) {
                    if (picking) {
                        PickBar(
                            chosenOnes, onClose = { picked = emptySet() }, onAll = { picked = found.map { it.recording.id }.toSet() },
                            onDelete = {
                                bin(services, chosenOnes)
                                picked = emptySet()
                            },
                        )
                    } else if (all.isNotEmpty()) {
                        M3SearchField(tx("recorder_search"), { query = it }, initial = query)
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Filter.entries.forEach { f ->
                                M3Chip(
                                    tx(when (f) { Filter.All -> "recorder_all"; Filter.Favorites -> "recorder_favorites"; Filter.Bin -> "recorder_bin" }),
                                    filter == f, { filter = f; chosen = null },
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            SortButton(sort) { settings.put(RecorderPrefs.sort, it.key) }
                        }
                    }
                    if (found.isEmpty()) {
                        when {
                            query.isNotBlank() -> EmptyState(Icons.Rounded.SearchOff, tx("recorder_no_match"), tx("recorder_no_match_s"))
                            filter == Filter.Bin -> EmptyState(Icons.Rounded.Delete, tx("recorder_bin_empty"), tx("recorder_bin_s"))
                            filter == Filter.Favorites -> EmptyState(Icons.Rounded.StarBorder, tx("recorder_no_favorite"), tx("recorder_no_favorite_s"))
                            else -> EmptyState(Icons.Rounded.Mic, tx("recorder_empty"), tx("recorder_empty_s"))
                        }
                    } else {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalBottomBarSpace.current + 16.dp),
                        ) {
                            if (filter == Filter.Bin) item("bin") {
                                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(tx("recorder_bin_s"), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(12.dp))
                                    M3Chip(tx("recorder_bin_clear"), false, { emptying = true }, icon = Icons.Rounded.DeleteForever)
                                }
                            }
                            itemsIndexed(found, key = { _, f -> f.recording.id }) { i, f ->
                                val move = if (LocalReducedMotion.current) Modifier
                                    else Modifier.animateItem(M3Motion.effectsDefault(), M3Motion.spatialDefault(), M3Motion.effectsDefault())
                                val r = f.recording
                                val colors = MaterialTheme.colorScheme
                                val toEnd: SwipeAction? = when {
                                    picking -> null
                                    filter == Filter.Bin -> SwipeAction(Icons.Rounded.RestoreFromTrash, colors.primaryContainer, colors.onPrimaryContainer, leaves = true) {
                                        services.library.restore(r.id)
                                    }
                                    else -> SwipeAction(if (r.favorite) Icons.Rounded.StarBorder else Icons.Rounded.Star, colors.primaryContainer, colors.onPrimaryContainer) {
                                        services.library.update(r.id) { it.copy(favorite = !it.favorite) }
                                    }
                                }
                                // Deleting for good still asks first, with the button of the row
                                val toStart = if (picking || filter == Filter.Bin) null
                                    else SwipeAction(Icons.Rounded.Delete, colors.errorContainer, colors.onErrorContainer, leaves = true) { bin(services, listOf(r)) }
                                SwipeRow(toEnd, toStart, move, gap = 4.dp) {
                                    M3SegmentTile(i, found.size, selected = r.id in picked || (wide && !picking && chosen == r.id)) {
                                        if (filter == Filter.Bin) BinRow(r, services)
                                        else RecordingRow(f, services, picking, r.id in picked, onPick = { pick(r.id) }) {
                                            if (wide) chosen = r.id else openPlayer(nav, r.id)
                                            f.atMs?.let { at ->
                                                services.player.open(r.id)
                                                services.player.seek(at)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (wide && filter != Filter.Bin && found.isNotEmpty()) {
                Row(Modifier.fillMaxSize()) {
                    list(Modifier.width(360.dp).fillMaxHeight())
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val r = found.firstOrNull { it.recording.id == chosen }?.recording
                        if (r == null) EmptyState(Icons.Rounded.LibraryMusic, tx("recorder_pick"), tx("recorder_pick_s"))
                        else androidx.compose.runtime.key(r.id) { PlayerPane(r) { chosen = null } }
                    }
                }
            } else list(Modifier.fillMaxSize())
        }
    }
    if (emptying) ConfirmDialog(
        Icons.Rounded.DeleteForever, tx("recorder_bin_clear"), tx("recorder_forever_text"), tx("recorder_delete"),
        onDismiss = { emptying = false }, onConfirm = services.library::emptyBin,
    )
}

@Composable
private fun RecordingRow(
    found: Found, services: RecorderServices, picking: Boolean, picked: Boolean, onPick: () -> Unit, onOpen: () -> Unit,
) {
    val r = found.recording
    val s = MaterialTheme.colorScheme
    val player = services.player
    val current by player.current.collectAsState()
    val playing by player.playing.collectAsState()
    val mine = current == r.id
    val haptic = rememberHaptics()
    Column(
        Modifier.fillMaxWidth().m3Clickable(
            { haptic(M3Haptic.Light); if (picking) onPick() else onOpen() },
            onLongClick = { haptic(M3Haptic.Medium); onPick() }, captureOrigin = !picking,
        ),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (picking) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                    tint = if (picked) s.primary else s.onSurfaceVariant,
                )
            } else FilledTonalIconButton(
                onClick = {
                    if (services.engine.status.value == RecStatus.Recording) M3Overlay.toast(tx("recorder_busy"))
                    else {
                        haptic(M3Haptic.Light)
                        player.open(r.id)
                        player.toggle()
                    }
                },
                modifier = Modifier.size(48.dp),
                colors = if (mine && playing) IconButtonDefaults.filledTonalIconButtonColors(s.primary, s.onPrimary) else IconButtonDefaults.filledTonalIconButtonColors(),
            ) {
                if (mine && playing) Icon(Icons.Rounded.Pause, tx("recorder_pause")) else Icon(Icons.Rounded.PlayArrow, tx("recorder_play"))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(r.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${clock(r.durationMs)} · ${dateText(r.createdAt)}",
                    style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (found.excerpt != null) {
                    Text(found.excerpt, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!picking) IconButton(onClick = {
                haptic(M3Haptic.Selection)
                services.library.update(r.id) { it.copy(favorite = !it.favorite) }
            }) {
                if (r.favorite) Icon(Icons.Rounded.Star, tx("recorder_unfavorite"), tint = s.primary)
                else Icon(Icons.Rounded.StarBorder, tx("recorder_favorite"), tint = s.onSurfaceVariant)
            }
        }
        // The one that plays opens on its waveform
        AnimatedVisibility(mine && playing) {
            val position by player.positionMs.collectAsState()
            ScrubWaveform(
                rememberLevels(r), r.durationMs, { position }, player::seek,
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).height(56.dp), r.markers,
            )
        }
    }
}

@Composable
private fun BinRow(r: Recording, services: RecorderServices) {
    var deleting by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${clock(r.durationMs)} · ${dateText(r.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton({ services.library.restore(r.id) }) { Icon(Icons.Rounded.RestoreFromTrash, tx("recorder_restore")) }
        IconButton({ deleting = true }) { Icon(Icons.Rounded.DeleteForever, tx("recorder_delete")) }
    }
    if (deleting) ConfirmDialog(
        Icons.Rounded.DeleteForever, tx("recorder_forever_title"), tx("recorder_forever_text"), tx("recorder_delete"),
        onDismiss = { deleting = false }, onConfirm = { services.library.deleteForever(r.id) },
    )
}

/** The chosen order. */
private fun List<Found>.sorted(sort: Sort): List<Found> = when (sort) {
    Sort.Newest -> sortedByDescending { it.recording.createdAt }
    Sort.Oldest -> sortedBy { it.recording.createdAt }
    Sort.Longest -> sortedByDescending { it.recording.durationMs }
    Sort.Name -> sortedBy { it.recording.title.lowercase() }
}

/** To the bin, with a way back for a few seconds. */
internal fun bin(services: RecorderServices, recordings: List<Recording>) {
    val text = if (recordings.size == 1) tx("recorder_deleted") else tx("recorder_deleted_many", mapOf("count" to recordings.size.toString()))
    val undo = tx("recorder_undo")
    val playing = recordings.any { it.id == services.player.current.value }
    recordings.forEach { services.library.moveToBin(it.id) }
    SuiteContainer.instanceOrNull?.appScope?.launch {
        if (playing) services.player.release()
        if (M3Overlay.snackbar.showApp(text, undo) == SnackbarResult.ActionPerformed) recordings.forEach { services.library.restore(it.id) }
    }
}

@Composable
private fun SortButton(sort: Sort, onSort: (Sort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Rounded.Sort, tx("recorder_sort")) }
        M3BubbleMenu(open, { open = false }, Sort.entries, sort, onSelect = onSort, label = { tx("recorder_sort_${it.key}") })
    }
}

/** What can be done with the picked recordings. */
@Composable
private fun PickBar(picked: List<Recording>, onClose: () -> Unit, onAll: () -> Unit, onDelete: () -> Unit) {
    val services = remember { RecorderServices.instance }
    val sharer = rememberSharer()
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf<Recording?>(null) }
    val one = picked.singleOrNull()
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClose) { Icon(Icons.Rounded.Close, tx("recorder_cancel")) }
        Text(picked.size.toString(), Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge)
        if (one != null) {
            IconButton({ renaming = one }) { Icon(Icons.Rounded.Edit, tx("recorder_rename")) }
            IconButton({
                scope.launchSafely { sharer.audio(services.library.wav(one.id), fileName(one.title), compress = sharer.compressed) }
            }) { Icon(Icons.Rounded.Share, tx("recorder_share")) }
        }
        IconButton({
            val add = picked.any { !it.favorite }
            picked.forEach { r -> services.library.update(r.id) { it.copy(favorite = add) } }
        }) { Icon(Icons.Rounded.Star, tx("recorder_favorite")) }
        IconButton(onAll) { Icon(Icons.Rounded.SelectAll, tx("recorder_select_all")) }
        IconButton(onDelete) { Icon(Icons.Rounded.Delete, tx("recorder_delete")) }
    }
    renaming?.let { r ->
        TextDialog(Icons.Rounded.Edit, tx("recorder_rename"), r.title, { renaming = null }) { title ->
            services.library.update(r.id) { it.copy(title = title) }
        }
    }
}

/** The levels of a recording, read in the background. They change when it is cut. */
@Composable
internal fun rememberLevels(r: Recording): Levels {
    val none = remember { Levels() }
    val levels by produceState(none, r.id, r.durationMs) { value = withContext(IoDispatcher) { RecorderServices.instance.library.levels(r.id) } }
    return levels
}
