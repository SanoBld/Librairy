package com.sanobld.suite.clock.ui

import com.sanobld.suite.ui.theme.m3Clickable
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.core.PlatformCaps
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.focusable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.model.Lap
import com.sanobld.suite.clock.model.Stopwatch
import com.sanobld.suite.clock.model.lapList
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.components.M3SegmentTile
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.theme.AppTooltip
import com.sanobld.suite.ui.theme.LocalNothingFonts

@Composable
fun StopwatchTab() {
    FollowTabRequests()
    val data by ClockEngine.data.collectAsState()
    val w = data.stopwatch
    val started = w.running || w.before > 0
    TabPage(
        tx("clock_tab_stopwatch"),
        actions = {
            if (w.laps.isNotEmpty()) AppTooltip(tx("clock_copy_laps")) {
                IconButton({ M3Overlay.copy(lapsText(w), tx("clock_copied")) }) { Icon(Icons.Rounded.ContentCopy, tx("clock_copy_laps")) }
            }
        },
    ) {
        // Computers: space starts and pauses, L takes a lap, R resets
        val focus = remember { FocusRequester() }
        val active = LocalPageActive.current
        LaunchedEffect(active) { if (active && PlatformCaps.name == "desktop") runCatching { focus.requestFocus() } }
        BoxWithConstraints(
            Modifier.fillMaxSize().focusRequester(focus).focusable().onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.Spacebar -> ClockEngine.toggleStopwatch()
                    Key.L -> ClockEngine.lap()
                    Key.R -> ClockEngine.resetStopwatch()
                    else -> return@onKeyEvent false
                }
                true
            },
        ) {
            val wide = maxWidth > maxHeight && maxWidth >= 640.dp
            val laps = remember(w.laps) { w.lapList() }
            // The dial gives up room to the laps
            val dial by animateDpAsState(if (wide) minOf(maxHeight - 130.dp, 360.dp) else minOf(maxWidth - 64.dp, if (laps.isEmpty()) 330.dp else 230.dp, maxHeight * if (laps.isEmpty()) 0.55f else 0.36f), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "dial")
            val controls: @Composable (Modifier) -> Unit = { m ->
                M3PressRow(m.widthIn(max = 420.dp).fillMaxWidth(), spacing = 10.dp) {
                    RoundAction(Icons.Rounded.RestartAlt, tx("clock_reset"), Modifier.weight(1f), enabled = started, size = 72) {
                        val old = w
                        ClockEngine.resetStopwatch()
                        if (old.laps.isNotEmpty()) M3Overlay.toast(tx("clock_stopwatch_reset"))
                    }
                    RoundAction(if (w.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tx(if (w.running) "clock_pause_it" else "clock_start"), Modifier.weight(1.5f), strong = true, size = 72) { ClockEngine.toggleStopwatch() }
                    RoundAction(Icons.Rounded.Flag, tx("clock_lap"), Modifier.weight(1f), enabled = w.running, size = 72) { ClockEngine.lap() }
                }
            }
            if (wide) Row(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
                    StopwatchDial(w, Modifier.size(dial.coerceAtLeast(120.dp)).m3Clickable({ ClockEngine.toggleStopwatch() }, shape = CircleShape))
                    controls(Modifier)
                }
                if (laps.isNotEmpty()) LapList(laps, Modifier.weight(1f))
            } else Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // With laps the dial takes its own height and the list takes the rest
                Box(if (laps.isEmpty()) Modifier.weight(1f) else Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { StopwatchDial(w, Modifier.size(dial.coerceAtLeast(120.dp)).m3Clickable({ ClockEngine.toggleStopwatch() }, shape = CircleShape)) }
                if (laps.isNotEmpty()) LapList(laps, Modifier.weight(1f))
                controls(Modifier.padding(top = 12.dp, bottom = LocalBottomBarSpace.current + 20.dp))
            }
        }
    }
}

@Composable
private fun StopwatchDial(w: Stopwatch, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    // About thirty pictures a second: the hundredths look alive, and the phone stays cool
    val now by rememberNow(33, w.running)
    val ms = w.elapsed(now)
    val (main, hundredths) = stopwatchText(ms)
    TimeRing((ms % 60_000) / 60_000f, w.running, modifier) {
        Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ClockDigits(main, MaterialTheme.typography.displayLarge, color = if (nothing) s.onSurface else s.primary, fit = true)
            val small = MaterialTheme.typography.headlineMedium
            ClockDigits(hundredths, if (nothing) small.copy(fontFamily = LocalNothingFonts.current.mono, letterSpacing = 0.sp) else small, color = s.onSurfaceVariant, animate = false)
        }
    }
}

@Composable
private fun LapList(laps: List<Lap>, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    LaunchedEffect(laps.size) { list.animateScrollToItem(0) }
    LazyColumn(modifier.fillMaxWidth(), list, contentPadding = PaddingValues(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        items(laps, key = { it.number }) { l ->
            M3SegmentTile(laps.size - l.number, laps.size, Modifier.widthIn(max = 520.dp).fillMaxWidth().animateItem()) {
                val value = if (nothing) MaterialTheme.typography.titleMedium.copy(fontFamily = LocalNothingFonts.current.mono) else MaterialTheme.typography.titleMedium
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(l.number.toString(), Modifier.widthIn(min = 28.dp), style = MaterialTheme.typography.labelLarge, color = s.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(lapText(l.length), style = value, color = if (l.best) s.primary else if (l.worst) s.error else s.onSurface)
                        if (l.best || l.worst) Text(tx(if (l.best) "clock_lap_best" else "clock_lap_worst"), style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant)
                    }
                    Text(lapText(l.total), style = value, color = s.onSurfaceVariant)
                }
            }
        }
    }
}

private fun lapText(ms: Long): String = stopwatchText(ms).let { (a, b) -> "$a${tx("clock_decimal")}$b" }

/** The laps as text, to paste in a sheet or a message. */
internal fun lapsText(w: Stopwatch): String =
    w.lapList().reversed().joinToString("\n") { "${it.number}\t${lapText(it.length)}\t${lapText(it.total)}" }
