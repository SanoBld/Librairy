package com.sanobld.suite.maps.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/** The order chosen by hand: what was saved first, then what is new since, where it stands by default. */
internal fun arranged(saved: List<String>, all: List<String>): List<String> {
    val kept = saved.filter { it in all }.distinct()
    return kept + all.filter { it !in kept }
}

/**
 * Tiles in columns that are moved by holding one down and sliding it; the others make room.
 * Held and let go where it was, [onHold] is told. A plain press stays with the tile itself.
 */
@Composable
internal fun ReorderGrid(
    items: List<String>,
    columns: Int,
    cell: Dp,
    onOrder: (List<String>) -> Unit,
    onHold: (String) -> Unit,
    tile: @Composable (String, Modifier) -> Unit,
) {
    var shown by remember(items) { mutableStateOf(items) }
    var held by remember { mutableStateOf<String?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val haptic = LocalHapticFeedback.current
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    val order by rememberUpdatedState(onOrder)
    val hold by rememberUpdatedState(onHold)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = constraints.maxWidth / columns
        val high = with(LocalDensity.current) { cell.roundToPx() }
        val cellWidth = with(LocalDensity.current) { wide.toDp() }
        fun slot(index: Int) = IntOffset(index % columns * wide, index / columns * high)
        Box(Modifier.fillMaxWidth().height(cell * ((shown.size + columns - 1) / columns))) {
            for (id in items) key(id) {
                val target = slot(shown.indexOf(id).coerceAtLeast(0))
                val moving = held == id
                val settled by animateIntOffsetAsState(target, label = "slot")
                val lift by animateFloatAsState(if (moving) 1.14f else 1f, label = "lift")
                Box(
                    Modifier
                        .zIndex(if (moving) 1f else 0f)
                        .offset { if (moving) IntOffset(finger.x.roundToInt(), finger.y.roundToInt()) else settled }
                        .width(cellWidth).height(cell)
                        .graphicsLayer {
                            scaleX = lift
                            scaleY = lift
                        }
                        .pointerInput(id, wide, high) {
                            awaitEachGesture {
                                // Read before the tile: once the hold is taken, the press is no longer its own
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                var last: PointerInputChange = down
                                val left = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        last = change
                                        // Let go early, or a scroll took it
                                        // The press itself comes back here, already claimed by the tile under: not a scroll
                                        if (!change.pressed || (change.previousPressed && change.isConsumed)) break
                                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                                    }
                                    true
                                }
                                if (left == true) return@awaitEachGesture
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val from = slot(shown.indexOf(id))
                                finger = Offset(from.x.toFloat(), from.y.toFloat())
                                held = id
                                var travelled = Offset.Zero
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    // The tile moves under the finger: its own coordinates follow, so steps are summed
                                    val step = change.position - change.previousPosition
                                    change.consume()
                                    if (!change.pressed) break
                                    if (step == Offset.Zero) continue
                                    travelled += step
                                    finger += Offset(if (mirrored) -step.x else step.x, step.y)
                                    val column = ((finger.x + wide / 2) / wide).toInt().coerceIn(0, columns - 1)
                                    val row = ((finger.y + high / 2) / high).toInt().coerceAtLeast(0)
                                    val to = (row * columns + column).coerceIn(0, shown.lastIndex)
                                    val at = shown.indexOf(id)
                                    if (to != at) shown = shown.toMutableList().apply { add(to, removeAt(at)) }
                                }
                                held = null
                                if (shown != items) order(shown) else if (travelled.getDistance() <= viewConfiguration.touchSlop) hold(id)
                            }
                        },
                ) { tile(id, Modifier.fillMaxWidth()) }
            }
        }
    }
}
