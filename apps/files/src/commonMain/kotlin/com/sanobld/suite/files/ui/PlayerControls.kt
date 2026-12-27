package com.sanobld.suite.files.ui

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.components.M3TonalButton

/** What a player shows and what its buttons do. The same for videos and music. */
class Playback(
    val playing: Boolean,
    val position: Long,
    val length: Long,
    val speed: Float,
    val toggle: () -> Unit,
    val seek: (Long) -> Unit,
    val changeSpeed: () -> Unit,
    /** Null when the folder has no other file of the kind. */
    val previous: (() -> Unit)?,
    val next: (() -> Unit)?,
    val hasNeighbours: Boolean,
)

/** 1.25 to "×1.25", 2.0 to "×2". */
fun speedText(speed: Float): String = "×" + speed.toString().removeSuffix(".0")

/** The speeds, in the order the button goes through them. */
fun nextSpeed(speed: Float): Float = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; 2f -> 0.5f; else -> 1f }

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val two = { n: Long -> n.toString().padStart(2, '0') }
    return if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}:${two(s % 60)}" else "${s / 60}:${two(s % 60)}"
}

/** The one and only progress bar of a player: it shows where the file is and moves it. */
@Composable
private fun SeekBar(playback: Playback, color: Color, onDrag: (Boolean) -> Unit = {}) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val length = playback.length
    val at = dragged ?: if (length > 0) (playback.position.toFloat() / length).coerceIn(0f, 1f) else 0f
    Column {
        Slider(
            value = at,
            onValueChange = { dragged = it; onDrag(true) },
            onValueChangeFinished = {
                dragged?.let { playback.seek((it * length).toLong()) }
                dragged = null
                onDrag(false)
            },
            modifier = Modifier.semantics { contentDescription = tx("files_position") },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(clock(dragged?.let { (it * length).toLong() } ?: playback.position), Modifier.weight(1f), color = color, style = MaterialTheme.typography.labelLarge)
            Text(clock(length), color = color, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Dp, color: Color, tint: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    M3TonalButton(
        onClick = if (enabled) onClick else null,
        modifier = modifier.semantics { contentDescription = label },
        width = size, height = size, radius = M3Corners.all(size / 2), pressedRadius = M3Corners.all(size / 4),
        padding = androidx.compose.foundation.layout.PaddingValues(0.dp), color = color,
    ) {
        Icon(icon, null, Modifier.align(Alignment.Center).size(size / 2), tint = tint.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

/**
 * A video: play and the two jumps in the middle of the picture, where the thumbs are; the bar and the settings at
 * the bottom. Everything leaves together with the header, by itself after a moment without a touch while the
 * video plays ([onHide]).
 */
@Composable
fun VideoControls(visible: Boolean, playback: Playback, onRotate: (() -> Unit)?, modifier: Modifier = Modifier, onHide: () -> Unit = {}) {
    var dragging by remember { mutableStateOf(false) }
    var touches by remember { mutableStateOf(0) }
    val hide by rememberUpdatedState(onHide)
    // Every button starts the wait again, and a finger on the bar holds it
    LaunchedEffect(visible, playback.playing, dragging, touches) {
        if (visible && playback.playing && !dragging) {
            kotlinx.coroutines.delay(3500)
            hide()
        }
    }
    fun touched(action: () -> Unit): () -> Unit = { touches++; action() }
    val scheme = MaterialTheme.colorScheme
    val veil = Color.Black.copy(alpha = 0.55f)
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(150)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize()) {
            // Time runs from left to right in every language
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(Icons.Rounded.Replay10, tx("files_back_10"), 56.dp, veil, Color.White) { touched { playback.seek(playback.position - 10_000) }() }
                    RoundButton(
                        if (playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tx(if (playback.playing) "files_pause" else "files_play"),
                        80.dp, scheme.primary, scheme.onPrimary, onClick = touched(playback.toggle),
                    )
                    RoundButton(Icons.Rounded.Forward10, tx("files_forward_10"), 56.dp, veil, Color.White) { touched { playback.seek(playback.position + 10_000) }() }
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(veil).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SeekBar(playback, Color.White) { dragging = it }
                    GluedBar(
                        listOfNotNull(
                            if (playback.hasNeighbours) Glued(Icons.Rounded.SkipPrevious, tx("files_previous"), playback.previous != null) { playback.previous?.invoke() } else null,
                            Glued(null, tx("files_speed"), text = speedText(playback.speed), run = touched(playback.changeSpeed)),
                            onRotate?.let { Glued(Icons.Rounded.ScreenRotation, tx("files_turn_screen"), run = it) },
                            if (playback.hasNeighbours) Glued(Icons.Rounded.SkipNext, tx("files_next"), playback.next != null) { playback.next?.invoke() } else null,
                        ),
                        Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
    }
}

/**
 * Music: the cover, the name with its heart, one bar, then previous, play and next. The buttons stay: there is
 * nothing behind them to watch.
 */
@Composable
fun MusicControls(
    cover: ImageBitmap?, name: String, place: String, loved: Boolean, onLove: () -> Unit, playback: Playback,
    modifier: Modifier = Modifier, onClose: () -> Unit = {},
) {
    val far = with(LocalDensity.current) { 72.dp.toPx() }
    val scheme = MaterialTheme.colorScheme
    val art: @Composable (Modifier) -> Unit = { place ->
        // As in music apps: the cover is flicked aside for the next song, or down to leave
        Box(
            place
                .swipe(vertical = false) { if (it < -far) playback.next?.invoke() else if (it > far) playback.previous?.invoke() }
                .swipe(vertical = true) { if (it > far) onClose() },
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight, 360.dp)
                Box(Modifier.size(side).clip(MaterialTheme.shapes.extraLarge).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                    if (cover == null) Icon(Icons.Rounded.MusicNote, null, Modifier.size(side / 3), tint = scheme.onPrimaryContainer)
                    else Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
    }
    val buttons: @Composable ColumnScope.() -> Unit = {
        Row(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(place, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RoundButton(
                if (loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, tx(if (loved) "files_unfavorite" else "files_favorite"),
                48.dp, Color.Transparent, if (loved) scheme.primary else Color.White, onClick = onLove,
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.widthIn(max = 480.dp)) { SeekBar(playback, Color.White) }
            // The pressed button widens and its neighbours give way, as in LastStats
            M3PressRow(Modifier, fill = false, spacing = 12.dp, expandedRatio = 0.2f) {
                RoundButton(Icons.Rounded.SkipPrevious, tx("files_previous"), 64.dp, scheme.secondaryContainer, scheme.onSecondaryContainer, Modifier.ownWidth(), playback.previous != null) { playback.previous?.invoke() }
                M3TonalButton(
                    onClick = playback.toggle,
                    modifier = Modifier.ownWidth().semantics { contentDescription = tx(if (playback.playing) "files_pause" else "files_play") },
                    width = 128.dp, height = 64.dp, radius = M3Corners.all(if (playback.playing) 20.dp else 32.dp), pressedRadius = M3Corners.all(14.dp),
                    padding = androidx.compose.foundation.layout.PaddingValues(0.dp), color = scheme.primary,
                ) {
                    Icon(if (playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.align(Alignment.Center).size(36.dp), tint = scheme.onPrimary)
                }
                RoundButton(Icons.Rounded.SkipNext, tx("files_next"), 64.dp, scheme.secondaryContainer, scheme.onSecondaryContainer, Modifier.ownWidth(), playback.next != null) { playback.next?.invoke() }
            }
        }
        M3TonalButton(
            onClick = playback.changeSpeed, height = 36.dp, color = Color.White.copy(alpha = 0.12f),
            modifier = Modifier.semantics { contentDescription = tx("files_speed") },
        ) { Text(speedText(playback.speed), Modifier.align(Alignment.Center), color = Color.White, style = MaterialTheme.typography.labelLarge) }
    }
    BoxWithConstraints(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).statusBarsPadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 72.dp, bottom = 16.dp)) {
        val spacing = Arrangement.spacedBy(16.dp)
        // On its side the cover goes beside the buttons, else it would have no room left
        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            art(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally, content = buttons)
        } else Column(Modifier.fillMaxSize(), verticalArrangement = spacing, horizontalAlignment = Alignment.CenterHorizontally) {
            art(Modifier.weight(1f).fillMaxWidth())
            buttons()
        }
    }
}
