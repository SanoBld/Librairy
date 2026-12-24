package com.sanobld.suite.files

import com.sanobld.suite.files.ui.nextSpeed
import com.sanobld.suite.files.ui.VideoControls
import com.sanobld.suite.files.ui.Playback
import com.sanobld.suite.files.ui.MusicControls
import androidx.compose.ui.graphics.ImageBitmap
import com.sanobld.suite.data.collectAsState
import androidx.media3.common.MimeTypes
import android.content.res.Configuration
import android.content.pm.ActivityInfo
import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
    // A video watched without touching loses its buttons by itself
    LaunchedEffect(chrome, playing, position / 4000) {
        if (!audio && chrome && playing) {
            delay(3500)
            tapped()
        }
    }
    val playback = Playback(
        playing, position, length, speed,
        toggle = {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.playWhenReady = !playing
            playing = !playing
        },
        seek = {
            position = it.coerceIn(0, length.coerceAtLeast(0))
            player.seekTo(position)
        },
        changeSpeed = {
            speed = nextSpeed(speed)
            player.setPlaybackSpeed(speed)
        },
        previous = onPrevious, next = onNext, hasNeighbours = onPrevious != null || onNext != null,
    )
    // A tap shows or hides the buttons; a double tap on a side of a video jumps 10 seconds that way
    val jump by rememberUpdatedState(playback.seek)
    val now by rememberUpdatedState(position)
    val gestures = Modifier.pointerInput(audio) {
        detectTapGestures(
            onTap = { tapped() },
            onDoubleTap = if (audio) null else { at -> jump(now + if (at.x < size.width / 2) -10_000 else 10_000) },
        )
    }
    Box(modifier.then(gestures), contentAlignment = Alignment.Center) {
        when {
            failed -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(32.dp)) {
                Text(tx("files_cannot_show"), color = Color.White, style = MaterialTheme.typography.titleMedium)
                M3TonalButton(onClick = { openWith(path) }) { Text(tx("files_open_with")) }
            }
            audio -> {
                val cover by produceState<ImageBitmap?>(null, path) { value = withContext(IoDispatcher) { loadPicture(path, Kind.Audio, 720) } }
                val explorer = Files.explorer
                val favorites by explorer.settings.collectAsState(FilesPrefs.favorites)
                val file = File(path)
                MusicControls(
                    cover, file.nameWithoutExtension, file.parentFile?.name.orEmpty(),
                    loved = path in explorer.decodePaths(favorites), onLove = { explorer.toggleFavorite(path) }, playback,
                )
            }
            else -> {
                AndroidView(
                    factory = { PlayerView(it).apply { useController = false; keepScreenOn = true; isClickable = false } },
                    modifier = Modifier.fillMaxSize(),
                    update = { it.player = player },
                    onRelease = { it.player = null },
                )
                VideoControls(chrome, playback, onRotate = {
                    screen?.let {
                        it.requestedOrientation =
                            if (it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                })
            }
        }
    }
}
