package com.sanobld.suite.files

import androidx.compose.foundation.background
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.gestures.detectDragGestures
import android.media.AudioManager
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
actual fun MediaPlayer(path: String, audio: Boolean, chrome: Boolean, onTap: () -> Unit, modifier: Modifier, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, onClose: () -> Unit) {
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
    // The gestures of the video players of phones: tap for the buttons, double tap a side to jump, hold to go
    // twice as fast, slide sideways to move in the film, up or down for the light (left) and the sound (right)
    val jump by rememberUpdatedState(playback.seek)
    val now by rememberUpdatedState(position)
    val whole by rememberUpdatedState(length)
    val chosen by rememberUpdatedState(speed)
    var hint by remember(path) { mutableStateOf<Pair<ImageVector, String>?>(null) }
    val sound = remember { context.getSystemService(AudioManager::class.java) }
    val taps = Modifier.pointerInput(audio) {
        if (audio) return@pointerInput
        var fast = false
        detectTapGestures(
            onTap = { tapped() },
            onDoubleTap = { at -> jump(now + if (at.x < size.width / 2) -10_000 else 10_000) },
            onLongPress = {
                fast = true
                player.setPlaybackSpeed(2f)
                hint = Icons.Rounded.FastForward to "×2"
            },
            onPress = {
                tryAwaitRelease()
                if (fast) {
                    fast = false
                    player.setPlaybackSpeed(chosen)
                    hint = null
                }
            },
        )
    }
    val slides = Modifier.pointerInput(audio) {
        if (audio) return@pointerInput
        var start = Offset.Zero
        var moved = Offset.Zero
        var sideways: Boolean? = null
        var from = 0f
        var target = 0L
        fun left() = start.x < size.width / 2
        fun level(): Float = if (left()) {
            screen?.window?.attributes?.screenBrightness?.takeIf { it >= 0 } ?: 0.5f
        } else {
            sound.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        }
        detectDragGestures(
            onDragStart = { start = it; moved = Offset.Zero; sideways = null; from = level(); target = now },
            onDragEnd = {
                if (sideways == true) jump(target)
                hint = null
            },
            onDragCancel = { hint = null },
        ) { change, amount ->
            change.consume()
            moved += amount
            val across = sideways ?: (kotlin.math.abs(moved.x) > kotlin.math.abs(moved.y)).also { sideways = it }
            if (across) {
                // The whole width moves a minute and a half
                target = (now + (moved.x / size.width * 90_000).toLong()).coerceIn(0, whole.coerceAtLeast(0))
                val shift = (target - now) / 1000
                hint = (if (shift < 0) Icons.Rounded.FastRewind else Icons.Rounded.FastForward) to "${if (shift < 0) "" else "+"}$shift s"
            } else {
                val value = (from - moved.y / size.height * 1.4f).coerceIn(0f, 1f)
                if (left()) {
                    screen?.window?.let { window -> window.attributes = window.attributes.apply { screenBrightness = value.coerceAtLeast(0.01f) } }
                    hint = Icons.Rounded.LightMode to "${(value * 100).toInt()} %"
                } else {
                    sound.setStreamVolume(AudioManager.STREAM_MUSIC, (value * sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
                    hint = Icons.Rounded.VolumeUp to "${(value * 100).toInt()} %"
                }
            }
        }
    }
    // The light of the screen is the system's again once the video is left
    DisposableEffect(screen) {
        onDispose { screen?.window?.let { window -> window.attributes = window.attributes.apply { screenBrightness = -1f } } }
    }
    Box(modifier.then(taps).then(slides), contentAlignment = Alignment.Center) {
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
                    loved = path in explorer.decodePaths(favorites), onLove = { explorer.toggleFavorite(path) }, playback, onClose = onClose,
                )
            }
            else -> {
                AndroidView(
                    factory = { PlayerView(it).apply { useController = false; keepScreenOn = true; isClickable = false } },
                    modifier = Modifier.fillMaxSize(),
                    update = { it.player = player },
                    onRelease = { it.player = null },
                )
                VideoControls(chrome, playback, onHide = { tapped() }, onRotate = {
                    screen?.let {
                        it.requestedOrientation =
                            if (it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                })
            }
        }
        hint?.let { (icon, text) ->
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 120.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = Color.White)
                Text(text, color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
