package com.sanobld.suite.recorder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.launchSafely
import com.sanobld.suite.core.tx
import com.sanobld.suite.recorder.RecorderServices
import com.sanobld.suite.recorder.audio.Keeps
import com.sanobld.suite.ui.components.M3DialogButtons
import com.sanobld.suite.ui.components.M3LinearProgress
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3PillButton
import com.sanobld.suite.ui.components.M3TabSwitch
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.NavController
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Shortest sound that can stay or go, in ms. */
private const val LEAST_MS = 200L

/** Keeps a part of a recording, or takes one out. */
@Composable
fun CutPage(nav: NavController, id: String) {
    val services = remember { RecorderServices.instance }
    val player = services.player
    val r = remember(id) { services.library.get(id) } ?: return
    val scope = rememberCoroutineScope()
    var start by remember { mutableLongStateOf(0L) }
    var end by remember { mutableLongStateOf(r.durationMs) }
    var removing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    val playing by player.playing.collectAsState()
    val position by player.positionMs.collectAsState()
    val whole = start == 0L && end == r.durationMs
    val keeps = if (removing) Keeps.without(start..end, r.durationMs) else Keeps.only(start..end)
    val copyTitle = tx("recorder_copy_title", mapOf("title" to r.title))

    fun save(copy: Boolean) {
        progress = 0f
        // Read when pressed, for the same reason as above
        val kept = if (removing) Keeps.without(start..end, r.durationMs) else Keeps.only(start..end)
        scope.launchSafely {
            try {
                player.release()
                withContext(IoDispatcher) { services.library.cut(id, kept, copyTitle.takeIf { copy }) { progress = it } }
                M3Overlay.toast(tx("recorder_saved"))
                nav.pop()
            } finally {
                progress = null
            }
        }
    }

    PageScaffold(tx("recorder_cut"), onBack = { if (progress == null) nav.pop() }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                M3TabSwitch(
                    listOf(tx("recorder_keep"), tx("recorder_remove")), if (removing) 1 else 0,
                    {
                        removing = it == 1
                        // Taking everything out makes no sense: start from a part in the middle
                        if (removing && whole) {
                            start = r.durationMs / 3
                            end = r.durationMs * 2 / 3
                        }
                    },
                    // No icons: with them, only the chosen side would keep its words
                    padding = androidx.compose.foundation.layout.PaddingValues(),
                )
                TimeText(keeps.durationMs)
                Text(tx("recorder_cut_result"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.fillMaxWidth().height(160.dp)) {
                    ScrubWaveform(
                        rememberLevels(r), r.durationMs, { if (playing) position else start }, {},
                        Modifier.fillMaxSize().padding(horizontal = 12.dp), r.markers, start..end, removing, gestures = false,
                    )
                    Handles(start, end, r.durationMs, { start = it; player.pause() }, { end = it; player.pause() }, Modifier.fillMaxSize())
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stepper(tx("recorder_from"), start, 0L..(end - LEAST_MS).coerceAtLeast(0)) { start = it }
                    Stepper(tx("recorder_to"), end, minOf(start + LEAST_MS, r.durationMs)..r.durationMs) { end = it }
                }
                M3PillButton(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, Modifier.widthIn(max = 460.dp),
                    onTap = {
                        if (playing) player.pause() else {
                            player.open(id)
                            player.play(start..end)
                        }
                    },
                    active = playing, label = tx("recorder_hear"), tooltip = tx("recorder_hear"),
                )
                val p = progress
                if (p != null) M3LinearProgress(value = p)
                else M3DialogButtons(
                    tx("recorder_save_copy"), { save(copy = true) }, tx("recorder_replace"), { save(copy = false) },
                    Modifier.widthIn(max = 460.dp), confirmEnabled = !whole && keeps.durationMs >= LEAST_MS, dismissEnabled = !whole && keeps.durationMs >= LEAST_MS,
                )
                Text(tx("recorder_replace_s"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The two ends of the part. The nearest one follows the finger. */
@Composable
private fun Handles(start: Long, end: Long, duration: Long, onStart: (Long) -> Unit, onEnd: (Long) -> Unit, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.tertiary
    val a by androidx.compose.runtime.rememberUpdatedState(start)
    val z by androidx.compose.runtime.rememberUpdatedState(end)
    val setStart by androidx.compose.runtime.rememberUpdatedState(onStart)
    val setEnd by androidx.compose.runtime.rememberUpdatedState(onEnd)
    Canvas(
        modifier.pointerInput(duration) {
            val edge = 12.dp.toPx()
            fun at(x: Float) = ((x - edge) / (size.width - 2 * edge) * duration).toLong().coerceIn(0, duration)
            awaitEachGesture {
                val down = awaitFirstDown()
                val first = at(down.position.x).let { if (abs(it - a) == abs(it - z)) it < a else abs(it - a) < abs(it - z) }
                fun move(x: Float) = if (first) setStart(at(x).coerceAtMost((z - LEAST_MS).coerceAtLeast(0))) else setEnd(at(x).coerceAtLeast(minOf(a + LEAST_MS, duration)))
                down.consume()
                move(down.position.x)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.consume()
                    move(change.position.x)
                }
            }
        },
    ) {
        val edge = 12.dp.toPx()
        for (ms in listOf(start, end)) {
            val x = edge + (size.width - 2 * edge) * ms / duration.coerceAtLeast(1)
            drawRoundRect(color, Offset(x - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height), CornerRadius(1.5.dp.toPx()))
            drawRoundRect(color, Offset(x - 6.dp.toPx(), center.y - 18.dp.toPx()), Size(12.dp.toPx(), 36.dp.toPx()), CornerRadius(6.dp.toPx()))
        }
    }
}

/** Moves one end by a tenth of a second: a finger is not that precise. */
@Composable
private fun Stepper(label: String, value: Long, range: LongRange, onChange: (Long) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onChange((value - 100).coerceIn(range)) }) { Icon(Icons.Rounded.Remove, tx("recorder_earlier", mapOf("which" to label))) }
            Text(clockTenths(value), style = MaterialTheme.typography.titleMedium)
            IconButton({ onChange((value + 100).coerceIn(range)) }) { Icon(Icons.Rounded.Add, tx("recorder_later", mapOf("which" to label))) }
        }
    }
}
