package com.sanobld.suite.recorder.ui

import androidx.compose.material.icons.rounded.Edit
import com.sanobld.suite.recorder.data.Recording
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.launchSafely
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.recorder.Quality
import com.sanobld.suite.recorder.RecorderPrefs
import com.sanobld.suite.recorder.RecorderServices
import com.sanobld.suite.recorder.audio.LEVEL_MS
import com.sanobld.suite.recorder.audio.RecStatus
import com.sanobld.suite.ui.components.M3CircleButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.theme.M3Switcher
import com.sanobld.suite.ui.components.M3TonalButton
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.MaterialShapes
import com.sanobld.suite.ui.theme.m3Clickable
import com.sanobld.suite.ui.theme.rememberLoop
import com.sanobld.suite.ui.theme.toShape

/** Index of the list in the tabs of the app. */
internal const val LIBRARY_TAB = 1

@Composable
fun RecordTab() {
    val services = remember { RecorderServices.instance }
    val engine = services.engine
    val status by engine.status.collectAsState()
    val elapsed by engine.elapsedMs.collectAsState()
    val markers by engine.markers.collectAsState()
    val quality by SuiteContainer.instance.settings.collectAsState(RecorderPrefs.quality)
    val askMic = rememberMicPermission()
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val nav = currentNav()
    var discarding by remember { mutableStateOf(false) }
    val busy = status != RecStatus.Idle
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing

    // Seconds left before the recording starts, 0 when nothing is waited for
    var waiting by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableStateOf<Job?>(null) }
    fun start() {
        services.player.pause()
        engine.start(Quality.of(SuiteContainer.instance.settings.get(RecorderPrefs.quality)).format)
    }
    DisposableEffect(Unit) { onDispose { countdown?.cancel() } }

    var naming by remember { mutableStateOf<Recording?>(null) }
    naming?.let { r ->
        fun done() {
            naming = null
            nav.selectTab(LIBRARY_TAB)
        }
        TextDialog(Icons.Rounded.Edit, tx("recorder_rename"), r.title, ::done) { title ->
            RecorderServices.instance.library.update(r.id) { it.copy(title = title) }
        }
    }

    // Read when pressed: a button can keep the function of an earlier drawing of the screen
    fun press() {
        haptic(M3Haptic.Medium)
        if (engine.status.value != RecStatus.Idle) scope.launchSafely {
            val done = engine.stop() ?: return@launchSafely
            if (SuiteContainer.instance.settings.get(RecorderPrefs.askName)) naming = done else nav.selectTab(LIBRARY_TAB)
        }
        else if (countdown?.isActive == true) {
            countdown?.cancel()
            waiting = 0
        } else askMic { granted ->
            val seconds = SuiteContainer.instance.settings.get(RecorderPrefs.countdown).toIntOrNull() ?: 0
            if (!granted) M3Overlay.toast(tx("recorder_err_permission"))
            else if (seconds <= 0) start()
            else countdown = scope.launch {
                for (left in seconds downTo 1) {
                    waiting = left
                    haptic(M3Haptic.Light)
                    delay(1000)
                }
                waiting = 0
                start()
            }
        }
    }

    // While nothing is recorded the last time and its waveform are gone
    val time = if (busy) elapsed else 0L
    val state: @Composable () -> Unit = {
        val text = when (status) {
            RecStatus.Idle -> if (waiting > 0) tx("recorder_starting", mapOf("seconds" to waiting.toString())) else tx("recorder_ready")
            RecStatus.Recording -> tx("recorder_recording")
            RecStatus.Paused -> tx("recorder_paused")
        }
        Text(
            if (nothing) text.uppercase() else text,
            style = if (nothing) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val wave: @Composable (Modifier) -> Unit = { LiveWaveform(engine.levels, time, status == RecStatus.Recording, markers, it.fillMaxWidth()) }
    val controls: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            SideButton(busy, -1) {
                val paused = status == RecStatus.Paused
                M3CircleButton(
                    if (paused) Icons.Rounded.Mic else Icons.Rounded.Pause, active = paused,
                    onTap = { if (engine.status.value == RecStatus.Paused) engine.resume() else engine.pause() },
                    tooltip = tx(if (paused) "recorder_resume" else "recorder_pause"),
                )
            }
            // Above the side buttons, which come out from behind it
            Box(Modifier.zIndex(1f), contentAlignment = Alignment.Center) {
                StartBurst(status == RecStatus.Recording, Modifier.size(104.dp))
                RecordButton(status, waiting, { engine.levels[(elapsed / LEVEL_MS).toInt() - 1] }, ::press)
            }
            SideButton(busy, 1) { M3CircleButton(Icons.Rounded.BookmarkAdd, onTap = engine::mark, tooltip = tx("recorder_mark")) }
        }
    }
    val below: @Composable () -> Unit = {
        Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            if (busy) M3TonalButton({ discarding = true }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Delete, null, Modifier.size(20.dp))
                    Text(tx("recorder_discard"), style = MaterialTheme.typography.labelLarge)
                }
            } else Text(qualityText(Quality.of(quality)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    TabPage(tx("recorder_app")) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = LocalBottomBarSpace.current)) {
            val tall = maxHeight >= 560.dp
            if (maxHeight < 440.dp && maxWidth > maxHeight) {
                // A phone on its side: the sound on one half, the buttons on the other
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state()
                        TimeText(time)
                        wave(Modifier.weight(1f, fill = false).height(120.dp))
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        controls()
                        below()
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().padding(vertical = if (tall) 16.dp else 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.weight(0.4f))
                    state()
                    TimeText(time, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    if (nothing && tall) {
                        Tape({ elapsed.takeIf { busy } ?: 0 }, { tapeShare(time) }, status == RecStatus.Recording, Modifier.widthIn(max = 460.dp).fillMaxWidth().weight(3f, fill = false).height(230.dp).padding(horizontal = 24.dp))
                    }
                    wave(Modifier.weight(2.2f).padding(vertical = 16.dp).then(if (nothing) Modifier.padding(horizontal = 16.dp) else Modifier))
                    controls()
                    Spacer(Modifier.height(if (tall) 16.dp else 4.dp))
                    below()
                    Spacer(Modifier.weight(0.3f))
                }
            }
        }
    }
    if (discarding) ConfirmDialog(
        Icons.Rounded.Delete, tx("recorder_discard_title"), tx("recorder_discard_text"), tx("recorder_discard"),
        onDismiss = { discarding = false }, onConfirm = { scope.launchSafely { engine.discard() } },
    )
}

/** The end of a recording is not known: the right reel is half full after half an hour, and never quite full. */
private fun tapeShare(ms: Long): Float = ms / (ms + 1_800_000f)

/**
 * The big button. Material You: a disc that becomes a soft square, on a cookie that turns and grows with the voice.
 * Nothing: a red disc in a ring that becomes a small square.
 */
@Composable
private fun RecordButton(status: RecStatus, waiting: Int, level: () -> Float, onClick: () -> Unit, size: Dp = 104.dp) {
    val s = MaterialTheme.colorScheme
    val busy = status != RecStatus.Idle
    val still = LocalReducedMotion.current
    val label = tx(if (busy) "recorder_stop" else if (waiting > 0) "recorder_cancel" else "recorder_start")
    val touch = Modifier.semantics { contentDescription = label }.m3Clickable(onClick, shape = CircleShape, role = Role.Button)
    if (LocalDesignStyle.current == DesignStyle.Nothing) {
        val inner by animateDpAsState(if (busy) 38.dp else 80.dp, tween(if (still) 0 else 180, easing = M3Motion.Standard), label = "inner")
        val corner by animateDpAsState(if (busy) 8.dp else 40.dp, tween(if (still) 0 else 180, easing = M3Motion.Standard), label = "corner")
        Box(Modifier.size(size).then(touch).border(2.dp, s.outline, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(inner).background(s.tertiary, RoundedCornerShape(corner)), contentAlignment = Alignment.Center) {
                if (waiting > 0) Text(waiting.toString(), style = MaterialTheme.typography.displaySmall, color = s.onTertiary)
            }
        }
        return
    }
    val active = status == RecStatus.Recording
    val turn by rememberLoop(12_000, enabled = active)
    val halo by animateFloatAsState(if (active) 1.12f + 0.38f * level() else 0.9f, M3Motion.spatialDefault(), label = "halo")
    val corner by animateDpAsState(if (busy) 32.dp else size / 2, if (still) tween(0) else M3Motion.spatialDefault(), label = "corner")
    val color by animateColorAsState(if (busy) s.error else s.primary, M3Motion.effectsDefault(), label = "color")
    val cookie = remember { MaterialShapes.Cookie9.toShape() }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size).graphicsLayer {
                val k = if (still) 0.9f else halo
                scaleX = k
                scaleY = k
                rotationZ = 360f * turn
            }.background(s.primaryContainer, cookie),
        )
        Box(Modifier.size(size - 8.dp).then(touch).background(color, RoundedCornerShape(corner.coerceAtLeast(0.dp))), contentAlignment = Alignment.Center) {
            M3Switcher(if (busy) -1 else waiting, durationMs = 250) {
                if (it > 0) Text(it.toString(), style = MaterialTheme.typography.displaySmall, color = s.onPrimary)
                else Icon(if (it < 0) Icons.Rounded.Stop else Icons.Rounded.Mic, null, Modifier.size(44.dp), tint = if (it < 0) s.onError else s.onPrimary)
            }
        }
    }
}

/** "44.1 kHz · mono". */
@Composable
internal fun qualityText(q: Quality): String {
    val khz = q.format.sampleRate / 100
    return "${khz / 10}${if (khz % 10 == 0) "" else ".${khz % 10}"} kHz · " + tx(if (q.format.channels == 2) "recorder_stereo" else "recorder_mono")
}
