package com.sanobld.suite.files

import com.sanobld.suite.ui.theme.toShape
import com.sanobld.suite.ui.theme.rememberLoop
import com.sanobld.suite.ui.theme.m3Clickable
import com.sanobld.suite.ui.theme.MaterialShapes
import com.sanobld.suite.ui.components.M3PillButton
import com.sanobld.suite.ui.components.M3CircleButton
import com.sanobld.suite.ui.components.M3ActionRow
import com.sanobld.suite.files.ui.GluedBar
import com.sanobld.suite.files.ui.Glued
import com.sanobld.suite.data.collectAsState
import androidx.media3.common.MimeTypes
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import android.content.res.Configuration
import android.content.pm.ActivityInfo
import android.app.Activity
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.tx
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.ui.components.M3TonalButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

actual val canPlay: Boolean = true
actual val playerHasSkip: Boolean = true

/** Subtitles beside the video, with the same name. */
private fun subtitles(path: String): List<MediaItem.SubtitleConfiguration> {
    val file = File(path)
    return listOf("srt" to MimeTypes.APPLICATION_SUBRIP, "vtt" to MimeTypes.TEXT_VTT, "ass" to MimeTypes.TEXT_SSA).mapNotNull { (ext, type) ->
        File(file.parentFile, file.nameWithoutExtension + "." + ext).takeIf { it.isFile }?.let {
            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(it)).setMimeType(type).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        }
    }
}

/** The play button of the picture viewer of LastStats: round at rest, a slowly turning cookie while it plays. */
@Composable
private fun CookiePlay(playing: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val spin = rememberLoop(9000, enabled = playing)
    val cookie = MaterialShapes.Cookie9.toShape()
    val bg by animateColorAsState(if (playing) scheme.primary else scheme.secondaryContainer, label = "play")
    val grow by animateFloatAsState(if (playing) 1.07f else 1f, label = "grow")
    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(76.dp)
                .graphicsLayer { rotationZ = spin.value * 360f; scaleX = grow; scaleY = grow }
                .clip(if (playing) cookie else CircleShape)
                .background(bg)
                .m3Clickable(onClick),
        )
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tx(if (playing) "files_pause" else "files_play"),
            Modifier.size(34.dp), tint = if (playing) scheme.onPrimary else scheme.onSecondaryContainer,
        )
    }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val two = { n: Long -> n.toString().padStart(2, '0') }
    return if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}:${two(s % 60)}" else "${s / 60}:${two(s % 60)}"
}

@Composable
actual fun MediaPlayer(path: String, audio: Boolean, chrome: Boolean, onTap: () -> Unit, modifier: Modifier, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?) {
    val context = LocalContext.current
    var failed by remember(path) { mutableStateOf(false) }
    val player = remember(path) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(if (audio) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            // Stops when the headphones are pulled out
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setMediaItem(MediaItem.Builder().setUri(Uri.fromFile(File(path))).setSubtitleConfigurations(subtitles(path)).build())
                prepare()
                playWhenReady = true
            }
    }
    var playing by remember(path) { mutableStateOf(true) }
    var position by remember(path) { mutableStateOf(0L) }
    var length by remember(path) { mutableStateOf(0L) }
    var dragging by remember(path) { mutableStateOf<Float?>(null) }
    var speed by remember(path) { mutableStateOf(1f) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }
        }
        player.addListener(listener)
        onDispose { player.release() }
    }
    // Leaving the app pauses: nothing keeps playing without a notification to stop it
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, player) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(player) {
        while (true) {
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            position = player.currentPosition
            length = player.duration.coerceAtLeast(0)
            delay(200)
        }
    }

    val screen = LocalContext.current as? Activity
    DisposableEffect(screen) { onDispose { if (!audio) screen?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
    val tapped by rememberUpdatedState(onTap)
    Box(modifier.pointerInput(Unit) { detectTapGestures(onTap = { tapped() }) }, contentAlignment = Alignment.Center) {
        if (failed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(32.dp)) {
                Text(tx("files_cannot_show"), color = Color.White, style = MaterialTheme.typography.titleMedium)
                M3TonalButton(onClick = { openWith(path) }) { Text(tx("files_open_with")) }
            }
            return@Box
        }
        if (audio) {
            val cover by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, path) { value = withContext(IoDispatcher) { loadPicture(path, Kind.Audio, 720) } }
            Box(Modifier.size(260.dp).clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                val art = cover
                if (art == null) Icon(Icons.Rounded.MusicNote, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                else Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        } else {
            AndroidView(
                factory = { PlayerView(it).apply { useController = false; keepScreenOn = true; isClickable = false } },
                modifier = Modifier.fillMaxSize(),
                update = { it.player = player },
                onRelease = { it.player = null },
            )
        }
        // Music keeps its buttons: there is nothing to see behind them
        AnimatedVisibility(chrome || audio, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Slider(
                    value = dragging ?: if (length > 0) (position.toFloat() / length).coerceIn(0f, 1f) else 0f,
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { player.seekTo((it * length).toLong()) }
                        dragging = null
                    },
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(clock(dragging?.let { (it * length).toLong() } ?: position), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Text(clock(length), color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                val toggle = {
                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                    player.playWhenReady = !playing
                    playing = !playing
                }
                val previous = tx("files_previous")
                val next = tx("files_next")
                val before = listOfNotNull(
                    if (onPrevious != null || onNext != null) Glued(Icons.Rounded.SkipPrevious, previous, onPrevious != null) { onPrevious?.invoke() } else null,
                    Glued(Icons.Rounded.Replay10, tx("files_back_10")) { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) },
                )
                val after = listOfNotNull(
                    Glued(Icons.Rounded.Forward10, tx("files_forward_10")) { player.seekTo(player.currentPosition + 10_000) },
                    if (onPrevious != null || onNext != null) Glued(Icons.Rounded.SkipNext, next, onNext != null) { onNext?.invoke() } else null,
                )
                val rate = Glued(null, tx("files_speed"), text = "×" + speed.toString().removeSuffix(".0")) {
                    speed = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; 2f -> 0.5f; else -> 1f }
                    player.setPlaybackSpeed(speed)
                }
                if (audio) {
                    // As the track page of LastStats: the heart that turns into a cookie, and the wide pill
                    val explorer = Files.explorer
                    val favorites by explorer.settings.collectAsState(FilesPrefs.favorites)
                    val loved = path in explorer.decodePaths(favorites)
                    GluedBar(before + rate + after, Modifier.align(Alignment.CenterHorizontally))
                    M3ActionRow(
                        Modifier.padding(top = 8.dp),
                        circle = {
                            M3CircleButton(
                                if (loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                onTap = { explorer.toggleFavorite(path) }, active = loved,
                                tooltip = tx(if (loved) "files_unfavorite" else "files_favorite"),
                            )
                        },
                        pill = {
                            M3PillButton(
                                icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                active = playing,
                                progress = if (length > 0) (position.toFloat() / length).coerceIn(0f, 1f) else 0f,
                                label = tx(if (playing) "files_pause" else "files_play"),
                                onTap = toggle,
                            )
                        },
                    )
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        GluedBar(before)
                        CookiePlay(playing, toggle)
                        GluedBar(after)
                    }
                    val activity = LocalContext.current as? Activity
                    GluedBar(
                        listOf(
                            rate,
                            Glued(Icons.Rounded.ScreenRotation, tx("files_turn_screen")) {
                                activity?.requestedOrientation =
                                    if (activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                    else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            },
                        ),
                        Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
    }
}
