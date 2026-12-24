package com.sanobld.suite.files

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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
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

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val two = { n: Long -> n.toString().padStart(2, '0') }
    return if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}:${two(s % 60)}" else "${s / 60}:${two(s % 60)}"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
actual fun MediaPlayer(path: String, audio: Boolean, chrome: Boolean, onTap: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var failed by remember(path) { mutableStateOf(false) }
    val player = remember(path) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(if (audio) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            // Stops when the headphones are pulled out
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    M3TonalButton(onClick = {
                        speed = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; 2f -> 0.5f; else -> 1f }
                        player.setPlaybackSpeed(speed)
                    }) { Text("×" + speed.toString().removeSuffix(".0")) }
                    FilledTonalIconButton({ player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Replay10, tx("files_back_10"))
                    }
                    FilledIconButton(
                        {
                            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                            player.playWhenReady = !playing
                            playing = !playing
                        },
                        shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(72.dp),
                    ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tx(if (playing) "files_pause" else "files_play"), Modifier.size(36.dp)) }
                    FilledTonalIconButton({ player.seekTo(player.currentPosition + 10_000) }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Forward10, tx("files_forward_10"))
                    }
                }
            }
        }
    }
}
