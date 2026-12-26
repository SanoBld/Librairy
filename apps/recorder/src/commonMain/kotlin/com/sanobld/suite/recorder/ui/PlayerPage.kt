package com.sanobld.suite.recorder.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.launchSafely
import com.sanobld.suite.core.tx
import com.sanobld.suite.recorder.RecorderServices
import com.sanobld.suite.recorder.audio.RecStatus
import com.sanobld.suite.recorder.audio.SPEEDS
import com.sanobld.suite.recorder.data.Recording
import com.sanobld.suite.ui.components.M3BarAction
import com.sanobld.suite.ui.components.M3BubbleMenu
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3CircleButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3PillButton
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.components.M3TonalButton
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle

fun openPlayer(nav: NavController, id: String) = nav.push("detail:$id") { PlayerPage(it, id) }

/** One recording on a page of its own. */
@Composable
private fun PlayerPage(nav: NavController, id: String) {
    val all by RecorderServices.instance.library.all.collectAsState()
    // The page still shows it while it leaves the screen after a deletion
    val last = remember { arrayOfNulls<Recording>(1) }
    val r = all.firstOrNull { it.id == id }?.also { last[0] = it } ?: last[0] ?: return
    PageScaffold(tx("recorder_recording"), onBack = { nav.pop() }, actions = { PlayerActions(r) { nav.pop() } }, actionCount = 3) { pad ->
        PlayerBody(r, pad, showTitle = true)
    }
}

/** One recording next to the list, on a wide window. */
@Composable
fun PlayerPane(r: Recording, onGone: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(r.title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            PlayerActions(r, first = 0, onGone = onGone)
        }
        PlayerBody(r, PaddingValues(bottom = LocalBottomBarSpace.current))
    }
}

private enum class More { Rename, Cut, Delete }
private enum class ShareAs { Light, Full, Text }

/** Star, share, and the rest in a menu. [first] is the place of the first button in its group. */
@Composable
private fun PlayerActions(r: Recording, first: Int = 1, onGone: () -> Unit) {
    val services = remember { RecorderServices.instance }
    val nav = currentNav()
    val scope = rememberCoroutineScope()
    val sharer = rememberSharer()
    var sharing by remember { mutableStateOf(false) }
    var preparing by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val group = first + 3

    M3BarAction(
        if (r.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder, tx(if (r.favorite) "recorder_unfavorite" else "recorder_favorite"),
        { services.library.update(r.id) { it.copy(favorite = !it.favorite) } }, index = first, groupSize = group, selected = r.favorite,
    )
    Box {
        M3BarAction(Icons.Rounded.Share, tx("recorder_share"), { sharing = true }, index = first + 1, groupSize = group, busy = preparing)
        val kinds = ShareAs.entries.filter { it != ShareAs.Light || sharer.compressed }.filter { it != ShareAs.Text || r.transcript != null }
        M3BubbleMenu(
            sharing, { sharing = false }, kinds, null,
            onSelect = { kind ->
                preparing = true
                scope.launchSafely {
                    try {
                        val name = fileName(r.title)
                        if (kind == ShareAs.Text) sharer.text(r.transcript?.text.orEmpty(), name)
                        else sharer.audio(services.library.wav(r.id), name, compress = kind == ShareAs.Light)
                    } finally {
                        preparing = false
                    }
                }
            },
            label = { tx(when (it) { ShareAs.Light -> "recorder_share_m4a"; ShareAs.Full -> "recorder_share_wav"; ShareAs.Text -> "recorder_share_text" }) },
        )
    }
    Box {
        M3BarAction(Icons.Rounded.MoreVert, tx("recorder_more"), { more = true }, index = first + 2, groupSize = group)
        M3BubbleMenu(
            more, { more = false }, More.entries, null,
            onSelect = {
                when (it) {
                    More.Rename -> renaming = true
                    More.Cut -> nav.push("cut:${r.id}") { n -> CutPage(n, r.id) }
                    More.Delete -> {
                        if (services.player.current.value == r.id) services.player.close()
                        // With a way back, as from the list
                        bin(services, listOf(r))
                        onGone()
                    }
                }
            },
            label = { tx(when (it) { More.Rename -> "recorder_rename"; More.Cut -> "recorder_cut"; More.Delete -> "recorder_delete" }) },
            icon = { Icon(when (it) { More.Rename -> Icons.Rounded.Edit; More.Cut -> Icons.Rounded.ContentCut; More.Delete -> Icons.Rounded.Delete }, null) },
        )
    }
    if (renaming) TextDialog(Icons.Rounded.Edit, tx("recorder_rename"), r.title, { renaming = false }) { title ->
        services.library.update(r.id) { it.copy(title = title) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerBody(r: Recording, pad: PaddingValues, showTitle: Boolean = false) {
    val services = remember { RecorderServices.instance }
    val player = services.player
    val current by player.current.collectAsState()
    val playingAny by player.playing.collectAsState()
    val positionAny by player.positionMs.collectAsState()
    val speed by player.speed.collectAsState()
    val skipping by player.skipSilence.collectAsState()
    val mine = current == r.id
    val playing = mine && playingAny
    val position = if (mine) positionAny else 0L
    val focus = remember { FocusRequester() }
    var speeds by remember { mutableStateOf(false) }
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    LaunchedEffect(r.id) {
        player.open(r.id)
        focus.requestFocus()
    }

    fun toggle() {
        if (services.engine.status.value == RecStatus.Recording) M3Overlay.toast(tx("recorder_busy"))
        else {
            player.open(r.id)
            player.toggle()
        }
    }

    Box(
        Modifier.fillMaxSize()
            // On a computer: space plays, the arrows move
            .onKeyEvent { e ->
                val act: (() -> Unit)? = when (e.key) {
                    Key.Spacebar -> ::toggle
                    Key.DirectionLeft -> ({ player.skip(-10_000) })
                    Key.DirectionRight -> ({ player.skip(10_000) })
                    else -> null
                }
                if (act != null && e.type == KeyEventType.KeyDown) act()
                act != null
            }
            .focusRequester(focus).focusable()
            .padding(pad).verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // The bar above has little room beside its buttons: the whole name is here
            if (showTitle) Text(r.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text("${dateText(r.createdAt)} · ${clock(r.durationMs)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TimeText(position)
            if (nothing) Tape(
                { position }, { position.toFloat() / r.durationMs.coerceAtLeast(1) }, playing,
                Modifier.widthIn(max = 420.dp).fillMaxWidth().height(190.dp), onTurn = player::skip,
            )
            ScrubWaveform(rememberLevels(r), r.durationMs, { position }, player::seek, Modifier.fillMaxWidth().height(if (nothing) 88.dp else 128.dp), r.markers)
            M3PressRow(Modifier.widthIn(max = 460.dp).fillMaxWidth()) {
                Box(Modifier.ownWidth()) { M3CircleButton(Icons.Rounded.Replay10, onTap = { player.skip(-10_000) }, tooltip = tx("recorder_back10")) }
                Box(Modifier.weight(1f)) {
                    M3PillButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, onTap = ::toggle, active = playing, tooltip = tx(if (playing) "recorder_pause" else "recorder_play"))
                }
                Box(Modifier.ownWidth()) { M3CircleButton(Icons.Rounded.Forward10, onTap = { player.skip(10_000) }, tooltip = tx("recorder_forward10")) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    M3Chip(speedText(speed), speed != 1f, { speeds = true }, icon = Icons.Rounded.Speed)
                    M3BubbleMenu(speeds, { speeds = false }, SPEEDS, speed, { player.speed.value = it }, ::speedText)
                }
                M3Chip(tx("recorder_skip_silence"), skipping, { player.skipSilence.value = it }, icon = Icons.Rounded.FastForward)
                M3Chip(tx("recorder_mark"), false, {
                    services.library.update(r.id) { old -> if (old.markers.any { kotlin.math.abs(it - position) < 300 }) old else old.copy(markers = (old.markers + position).sorted()) }
                }, icon = Icons.Rounded.BookmarkAdd)
            }
            if (r.markers.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                r.markers.forEach { at ->
                    M3TonalButton({ player.seek(at) }, height = 40.dp, padding = PaddingValues(start = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(clock(at), style = MaterialTheme.typography.labelLarge)
                            IconButton({ services.library.update(r.id) { it.copy(markers = it.markers - at) } }, Modifier.size(40.dp)) {
                                Icon(Icons.Rounded.Close, tx("recorder_unmark", mapOf("time" to clock(at))), Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            TranscriptCard(r) { position }
        }
    }
}

private fun speedText(speed: Float): String = (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()) + "×"
