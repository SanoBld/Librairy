package com.sanobld.suite.recorder.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a swipe does. A [leaves] row goes off the screen with it, the others come back. */
internal class Swipe(val icon: ImageVector, val color: Color, val content: Color, val leaves: Boolean = false, val run: () -> Unit)

/**
 * A row that can be dragged sideways. [toEnd] is done by dragging towards the end of the line, [toStart] towards
 * its beginning. Nothing happens under a third of the width: the icon grows when letting go is enough.
 */
@Composable
internal fun SwipeRow(toEnd: Swipe?, toStart: Swipe?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    var armed by remember { mutableStateOf(false) }
    val fling = with(LocalDensity.current) { 900.dp.toPx() }
    val end by rememberUpdatedState(toEnd)
    val start by rememberUpdatedState(toStart)
    val drag = rememberDraggableState { delta ->
        // Added at once, so that two events before the next frame both count
        val next = (offset.value + delta).coerceIn(if (start == null) 0f else -width.toFloat(), if (end == null) 0f else width.toFloat())
        scope.launch { offset.snapTo(next) }
        val now = abs(next) > width / 3f
        if (now != armed) {
            armed = now
            haptic(M3Haptic.Selection)
        }
    }
    Box(
        modifier.onSizeChanged { width = it.width.coerceAtLeast(1) }.draggable(
            drag, Orientation.Horizontal, reverseDirection = rtl, enabled = toEnd != null || toStart != null,
            onDragStopped = { velocity ->
                val speed = if (rtl) -velocity else velocity
                val x = offset.value
                val swipe = if (x > 0) end else start
                val far = abs(x) > width / 3f || (abs(speed) > fling && speed * x > 0)
                armed = false
                if (swipe != null && far) {
                    if (swipe.leaves) offset.animateTo(if (x > 0) width.toFloat() else -width.toFloat())
                    swipe.run()
                    // The list takes a leaving row away; if it stays, it comes back
                    offset.animateTo(0f)
                } else offset.animateTo(0f)
            },
        ),
    ) {
        val x = offset.value
        val swipe = if (x > 0) toEnd else if (x < 0) toStart else null
        if (swipe != null) Box(
            Modifier.matchParentSize().padding(bottom = 4.dp).clip(RoundedCornerShape(20.dp))
                .background(if (armed) swipe.color else MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = if (x > 0) Alignment.CenterStart else Alignment.CenterEnd,
        ) {
            Icon(
                swipe.icon, null,
                Modifier.padding(horizontal = 24.dp).graphicsLayer {
                    val k = if (armed) 1.25f else 0.9f
                    scaleX = k
                    scaleY = k
                },
                tint = if (armed) swipe.content else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}
