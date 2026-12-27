package com.sanobld.suite.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** The share of the width to drag, without a flick. */
private const val FAR = 0.35f

/** A flick also needs this much travel: under it, a brush while scrolling would delete the row. */
private val FLICK = 48.dp

/** What a swipe does. A [leaves] row slides off the screen and closes up, the others come back. */
class SwipeAction(val icon: ImageVector, val color: Color, val content: Color, val leaves: Boolean = false, val run: () -> Unit)

/**
 * A row that can be dragged sideways, the same in every app. [toEnd] is done by dragging towards the end of the line, [toStart] towards
 * its beginning. Nothing happens under a third of the width, unless flicked: the colour comes and the icon grows when
 * letting go is enough. [shape] is that of the card, [gap] the space the card leaves under itself.
 */
@Composable
fun SwipeRow(
    toEnd: SwipeAction?,
    toStart: SwipeAction?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    gap: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val still = LocalReducedMotion.current
    // Written at once by the finger: a value set from a coroutine could arrive after letting go and undo the swipe
    var offset by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    // 1 is the whole row, 0 once it is gone and the rows below have moved up
    var height by remember { mutableFloatStateOf(1f) }
    var width by remember { mutableIntStateOf(1) }
    var armed by remember { mutableStateOf(false) }
    val fling = with(LocalDensity.current) { 500.dp.toPx() }
    val flickTravel = with(LocalDensity.current) { FLICK.toPx() }
    val end by rememberUpdatedState(toEnd)
    val start by rememberUpdatedState(toStart)
    val drag = rememberDraggableState { delta ->
        settling?.cancel()
        val next = (offset + delta).coerceIn(if (start == null) 0f else -width.toFloat(), if (end == null) 0f else width.toFloat())
        offset = next
        val now = abs(next) > width * FAR
        if (now != armed) {
            armed = now
            haptic(M3Haptic.Selection)
        }
    }
    suspend fun slide(to: Float) = animate(offset, to, animationSpec = tween(if (still) 0 else 220, easing = M3Motion.Standard)) { v, _ -> offset = v }
    Box(
        modifier
            .layout { measurable, constraints ->
                val row = measurable.measure(constraints)
                layout(row.width, (row.height * height).roundToInt()) { row.place(0, 0) }
            }
            .graphicsLayer {
                alpha = height
                clip = height < 1f
            }
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .draggable(
                drag, Orientation.Horizontal, reverseDirection = rtl, enabled = (toEnd != null || toStart != null) && height == 1f,
                onDragStopped = { velocity ->
                    val speed = if (rtl) -velocity else velocity
                    val x = offset
                    val swipe = if (x > 0) end else start
                    // A quick flick is enough too
                    val far = abs(x) > width * FAR || (abs(speed) > fling && speed * x > 0 && abs(x) > flickTravel)
                    // A row that leaves keeps its colour until it is gone
                    armed = far && swipe?.leaves == true
                    settling = scope.launch {
                        if (swipe == null || !far) slide(0f)
                        else if (swipe.leaves) {
                            slide(if (x > 0) width.toFloat() else -width.toFloat())
                            animate(1f, 0f, animationSpec = tween(if (still) 0 else 260, easing = M3Motion.Standard)) { v, _ -> height = v }
                            // The list takes the row away
                            swipe.run()
                        } else {
                            slide(0f)
                            swipe.run()
                        }
                    }
                },
            ),
    ) {
        val x = offset
        val swipe = if (x > 0) toEnd else if (x < 0) toStart else null
        if (swipe != null) Box(
            Modifier.matchParentSize().padding(bottom = gap).clip(shape)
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
        Box(Modifier.offset { IntOffset(offset.roundToInt(), 0) }) { content() }
    }
}
