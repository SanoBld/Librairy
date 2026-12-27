package com.sanobld.suite.clock.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.data.collectAsState
import androidx.compose.material.icons.rounded.History
import com.sanobld.suite.clock.model.TimerItem
import com.sanobld.suite.core.L
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3MorphSurface
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.components.M3ShapeMorph
import com.sanobld.suite.ui.components.M3TonalButton
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.M3Switcher
import com.sanobld.suite.ui.theme.m3Clickable

@Composable
fun TimersTab() {
    FollowTabRequests()
    val data by ClockEngine.data.collectAsState()
    var adding by rememberSaveable { mutableStateOf(false) }
    val setup = adding || data.timers.isEmpty()
    TabPage(tx("clock_tab_timers")) {
        Box(Modifier.fillMaxSize()) {
            M3Switcher(setup, Modifier.fillMaxSize()) { s ->
                if (s) TimerSetup(canCancel = data.timers.isNotEmpty(), onCancel = { adding = false }) {
                    ClockEngine.addTimer(it)
                    adding = false
                } else LazyVerticalGrid(
                    GridCells.Adaptive(320.dp),
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, LocalBottomBarSpace.current + 116.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "access", span = { GridItemSpan(maxLineSpan) }) { AccessCard() }
                    items(data.timers, key = { it.id }) { t ->
                        Box(Modifier.animateItem()) {
                            Dismissible(RoundedCornerShape(if (t.running && !nothing) 40.dp else 24.dp), { removeTimer(t) }) { TimerCard(t) }
                        }
                    }
                }
            }
            if (!setup) ClockFab(Icons.Rounded.Add, tx("clock_add_timer")) { adding = true }
        }
    }
}

/** "010500" typed on the keys is 1 h 05 min 00 s. */
internal fun typedLength(typed: String): Long {
    val d = typed.padStart(6, '0')
    return (d.substring(0, 2).toLong() * 3600 + d.substring(2, 4).toLong() * 60 + d.substring(4, 6).toLong()) * 1000
}

private val PRESETS = listOf(1, 3, 5, 10, 15, 30, 45, 60).map { it * 60_000L }

private const val RECENT = 3

/** The recent lengths, as saved. */
internal fun recentLengths(saved: String): List<Long> = saved.split(',').mapNotNull { it.toLongOrNull() }.filter { it > 0 }.take(RECENT)

/** [saved] with [length] in front. A length that already has its own button is not kept twice. */
internal fun withRecent(saved: String, length: Long): String =
    if (length in PRESETS) saved else (listOf(length) + recentLengths(saved).filter { it != length }).take(RECENT).joinToString(",")

@Composable
private fun TimerSetup(canCancel: Boolean, onCancel: () -> Unit, onStart: (Long) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    fun type(s: String) {
        val next = (typed + s).trimStart('0')
        if (next.length <= 6) typed = next
    }
    val ready = typedLength(typed) > 0
    val settings = SuiteContainer.instance.settings
    val recent by settings.collectAsState(ClockPrefs.recentTimers)
    val start = {
        if (ready) {
            val length = typedLength(typed)
            settings.put(ClockPrefs.recentTimers, withRecent(recent, length))
            onStart(length)
        }
    }
    val focus = remember { FocusRequester() }
    val active = LocalPageActive.current
    // Computers: the keyboard types into the timer as soon as the tab is open
    LaunchedEffect(active) { if (active && PlatformCaps.name == "desktop") runCatching { focus.requestFocus() } }
    PlatformBackHandler(canCancel && active) { onCancel() }
    BoxWithConstraints(
        Modifier.fillMaxSize().focusRequester(focus).focusable().onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            val digit = DIGIT_KEYS[e.key]
            when {
                digit != null -> type(digit.toString())
                e.key == Key.Backspace -> typed = typed.dropLast(1)
                (e.key == Key.Enter || e.key == Key.NumPadEnter) && ready -> start()
                else -> return@onKeyEvent false
            }
            true
        },
        contentAlignment = Alignment.Center,
    ) {
        val wide = maxWidth > maxHeight && maxWidth >= 640.dp
        // Keys as big as the place allows, never under the size of a finger
        val room = if (wide) maxHeight - 40.dp else maxHeight - 290.dp - LocalBottomBarSpace.current
        val key = minOf((room - 30.dp) / 4, (minOf(maxWidth, 460.dp) - 80.dp) / 3).coerceIn(52.dp, 96.dp)
        val display: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TypedDisplay(typed)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    for (length in recentLengths(recent)) M3Chip(lengthText(length), false, { onStart(length) }, icon = Icons.Rounded.History)
                    for (length in PRESETS) M3Chip(durationText(length), false, { onStart(length) })
                }
            }
        }
        val pad: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in listOf("123", "456", "789", "x0<")) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in row) when (c) {
                        'x' -> PadKey("00", key) { type("00") }
                        '<' -> PadKey(null, key, onLong = { typed = "" }) { typed = typed.dropLast(1) }
                        else -> PadKey(c.toString(), key) { type(c.toString()) }
                    }
                }
            }
        }
        val go: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canCancel) RoundAction(Icons.Rounded.Close, L.commonCancel, Modifier.width(72.dp), onClick = onCancel)
                RoundAction(Icons.Rounded.PlayArrow, tx("clock_start"), Modifier.width(120.dp), strong = true, enabled = ready, size = 72) { start() }
            }
        }
        if (wide) Row(Modifier.fillMaxSize().padding(16.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(28.dp), Alignment.CenterHorizontally) { display(); go() }
            Box(Modifier.verticalScroll(rememberScrollState())) { pad() }
        } else Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBottomBarSpace.current + 12.dp),
            Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) { display(); pad(); go() }
    }
}

private val DIGIT_KEYS = mapOf(
    Key.Zero to 0, Key.One to 1, Key.Two to 2, Key.Three to 3, Key.Four to 4, Key.Five to 5, Key.Six to 6, Key.Seven to 7, Key.Eight to 8, Key.Nine to 9,
    Key.NumPad0 to 0, Key.NumPad1 to 1, Key.NumPad2 to 2, Key.NumPad3 to 3, Key.NumPad4 to 4, Key.NumPad5 to 5, Key.NumPad6 to 6, Key.NumPad7 to 7, Key.NumPad8 to 8, Key.NumPad9 to 9,
)

/** 00h 05m 00s: what is typed in full colour, the rest pale. */
@Composable
private fun TypedDisplay(typed: String) {
    val s = MaterialTheme.colorScheme
    val d = typed.padStart(6, '0')
    val units = listOf(tx("clock_letter_h"), tx("clock_letter_m"), tx("clock_letter_s"))
    val spoken = d.chunked(2).zip(units).joinToString(" ") { (n, u) -> n + u }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) }) {
            d.chunked(2).forEachIndexed { i, pair ->
                val on = typed.length > (2 - i) * 2
                val color = if (on) (if (nothing) s.onSurface else s.primary) else s.onSurfaceVariant.copy(alpha = 0.5f)
                ClockDigits(pair, MaterialTheme.typography.displayLarge, Modifier.alignByBaseline(), color)
                Text(units[i], Modifier.alignByBaseline().padding(start = 2.dp, end = if (i < 2) 12.dp else 0.dp), style = MaterialTheme.typography.titleMedium, color = color)
            }
        }
    }
}

@Composable
private fun PadKey(label: String?, size: Dp, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val round = size / 2
    M3MorphSurface(
        rest = M3Corners.all(round),
        pressed = M3Corners.all(if (nothing) round else size * 0.26f),
        color = if (label == null && !nothing) s.tertiaryContainer else s.surfaceContainerHigh,
        height = size,
        haptic = M3Haptic.Light,
        onLongClick = onLong,
        onClick = onClick,
        modifier = Modifier.width(size),
    ) {
        if (label == null) Icon(Icons.AutoMirrored.Rounded.Backspace, tx("clock_erase"), tint = if (nothing) s.onSurface else s.onTertiaryContainer)
        else Text(label, style = MaterialTheme.typography.headlineMedium, color = s.onSurface)
    }
}

@Composable
private fun TimerCard(t: TimerItem) {
    val s = MaterialTheme.colorScheme
    val now by rememberNow(if (t.total <= 60_000) 100 else 250, t.running)
    val left = t.left(now)
    var naming by rememberSaveable { mutableStateOf(false) }
    val color by animateColorAsState(if (t.done && !nothing) s.errorContainer else s.surfaceContainer, M3Motion.effectsDefault(), label = "timer")
    val ink = if (t.done && !nothing) s.onErrorContainer else s.onSurface
    M3ShapeMorph(M3Corners.all(if (t.running && !nothing) 40.dp else 24.dp), color, Modifier.fillMaxWidth(), PaddingValues(16.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t.label.ifEmpty { tx("clock_timer_of", mapOf("time" to lengthText(t.initial))) },
                    Modifier.weight(1f).m3Clickable({ naming = true }).padding(8.dp), style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                IconButton({ removeTimer(t) }) { Icon(Icons.Rounded.Close, tx("clock_delete"), tint = ink) }
            }
            TimeRing(if (t.done) 1f else left / t.total.coerceAtLeast(1).toFloat(), t.running && !t.done, Modifier.widthIn(max = 230.dp).fillMaxWidth(), alert = t.done) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ClockDigits(countdownText(left), MaterialTheme.typography.displayMedium, Modifier.widthIn(max = 176.dp), ink, animate = !t.done, fit = true)
                    if (t.running && !t.done) Text(timeText(t.endAt!!), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
                }
            }
            M3PressRow(Modifier.fillMaxWidth(), spacing = 8.dp) {
                if (t.done) {
                    RoundAction(Icons.Rounded.Stop, tx("clock_stop"), Modifier.weight(2f), strong = true) { ClockEngine.resetTimer(t.id) }
                } else {
                    RoundAction(Icons.Rounded.RestartAlt, tx("clock_reset"), Modifier.weight(1f), enabled = t.running || t.remaining != t.initial) { ClockEngine.resetTimer(t.id) }
                    RoundAction(if (t.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tx(if (t.running) "clock_pause_it" else "clock_start"), Modifier.weight(1.6f), strong = true) { ClockEngine.toggleTimer(t.id) }
                }
                M3TonalButton({ ClockEngine.addMinute(t.id) }, Modifier.weight(1f).semantics { contentDescription = tx("clock_add_minute") }, s.secondaryContainer, M3Corners.all(28.dp), M3Corners.all(16.dp), height = 56.dp, padding = PaddingValues(4.dp)) {
                    Text("\u200E+1:00", style = MaterialTheme.typography.labelLarge, color = s.onSecondaryContainer, maxLines = 1)
                }
            }
        }
    }
    if (naming) NameDialog(tx("clock_name"), t.label, { naming = false }) { naming = false; ClockEngine.renameTimer(t.id, it) }
}

/** Deletes with a way back, as for alarms and cities: a swipe or the cross must not lose a running timer. */
private fun removeTimer(t: TimerItem) {
    val at = ClockEngine.data.value.timers.indexOfFirst { it.id == t.id }
    ClockEngine.deleteTimer(t.id)
    undo(tx("clock_timer_deleted")) { ClockEngine.restoreTimer(t, at) }
}

/** "5 min", "1 h 5 min", "1:30" when there are seconds. */
internal fun lengthText(ms: Long): String = if (ms % 60_000 == 0L) durationText(ms) else countdownText(ms)
