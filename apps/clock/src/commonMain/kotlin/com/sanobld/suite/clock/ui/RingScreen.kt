package com.sanobld.suite.clock.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.clock.ClockTime
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.EventKind
import com.sanobld.suite.clock.model.Ringing
import com.sanobld.suite.clock.model.WAKE_ALARM_ID
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3MorphSurface
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.LocalStyleMotion
import com.sanobld.suite.ui.theme.M3Motion
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

/** Above every page while something rings. It keeps its last content while it leaves. */
@Composable
fun RingOverlay() {
    val list by ClockEngine.ringing.collectAsState()
    val last = remember { arrayOfNulls<Ringing>(1) }
    list.firstOrNull()?.let { last[0] = it }
    val still = LocalReducedMotion.current
    val plain = LocalStyleMotion.current.plain
    AnimatedVisibility(
        list.isNotEmpty(),
        enter = if (still) fadeIn(tween(100)) else if (plain) fadeIn(tween(300)) else fadeIn(tween(200)) + scaleIn(M3Motion.spatialDefault(), 0.86f),
        exit = if (still) fadeOut(tween(100)) else if (plain) fadeOut(tween(180)) else fadeOut(tween(240)) + scaleOut(tween(300), 0.94f),
    ) { last[0]?.let { RingScreen(it, list.size) } }
    // Back never silences an alarm by accident
    PlatformBackHandler(list.isNotEmpty()) { }
}

@Composable
private fun RingScreen(r: Ringing, count: Int) {
    val s = MaterialTheme.colorScheme
    val dots = nothing
    val timer = r.kind == EventKind.Timer
    val snooze by SuiteContainer.instance.settings.collectAsState(ClockPrefs.snooze)
    val now by rememberNow(if (timer) 250 else 1000)
    val ink = if (dots) s.onBackground else s.onPrimaryContainer
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Surface(
        Modifier.fillMaxSize().blockPointer().focusRequester(focus).focusable().onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (e.key) {
                Key.Escape, Key.Enter, Key.NumPadEnter -> ClockEngine.stop(r)
                Key.Spacebar -> ClockEngine.snooze(r)
                else -> return@onKeyEvent false
            }
            true
        },
        color = if (dots) s.background else s.primaryContainer, contentColor = ink,
    ) {
        BoxWithConstraints(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
            RingBackdrop(if (dots) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(24.dp))
            val short = maxHeight < 520.dp
            val face: @Composable () -> Unit = {
                Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    Icon(if (timer) Icons.Rounded.HourglassEmpty else Icons.Rounded.Alarm, null, Modifier.size(32.dp), tint = if (dots) s.tertiary else ink)
                    val big = MaterialTheme.typography.displayLarge.let { it.copy(fontSize = 88.sp, lineHeight = 96.sp) }
                    if (timer) ClockDigits(countdownText(r.at - now), big, color = ink, animate = false, fit = true)
                    else Instant.fromEpochMilliseconds(now).toLocalDateTime(ClockTime.zone()).let { TimeLabel(it.hour, it.minute, big, color = ink) }
                    Text(r.label.ifEmpty { tx(if (timer) "clock_timer_over" else if (r.id == WAKE_ALARM_ID) "clock_wake" else "clock_alarm") }, style = MaterialTheme.typography.headlineSmall, color = ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (count > 1) Text(tx("clock_ring_more", mapOf("n" to (count - 1).toString())), style = MaterialTheme.typography.bodyMedium, color = ink)
                }
            }
            val answers: @Composable () -> Unit = {
                Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    val later = if (timer) tx("clock_add_minute") else tx("clock_snooze_for", mapOf("time" to durationText(snooze * 60_000L)))
                    Answer(later, if (dots) s.surfaceContainerHigh else s.surface, if (dots) s.onSurface else s.onSurface) { ClockEngine.snooze(r) }
                    Answer(tx("clock_stop"), if (dots) s.tertiary else s.primary, if (dots) s.onTertiary else s.onPrimary) { ClockEngine.stop(r) }
                }
            }
            if (short) Row(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { face() }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { answers() }
            } else {
                face()
                Box(Modifier.align(Alignment.BottomCenter).padding(24.dp)) { answers() }
            }
        }
    }
}

/** Big enough to be hit half asleep. */
@Composable
private fun Answer(text: String, color: Color, ink: Color, onClick: () -> Unit) {
    M3MorphSurface(
        M3Corners.all(42.dp), M3Corners.all(if (nothing) 42.dp else 22.dp), color, Modifier.fillMaxWidth(),
        height = 84.dp, haptic = M3Haptic.Heavy, padding = PaddingValues(horizontal = 24.dp), onClick = onClick,
    ) { Text(text, style = MaterialTheme.typography.titleLarge, color = ink, textAlign = TextAlign.Center, maxLines = 2) }
}

/** Taps between the buttons do not reach the pages below. */
private fun Modifier.blockPointer() = pointerInput(Unit) { detectTapGestures { } }
