package com.sanobld.suite.maps.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** How open a sheet is: its head alone, up to half the screen, or nearly all of it. */
enum class Detent { Low, Half, Full }

/**
 * The panel at the bottom of the screen. It follows the finger, from its head or from its content once that is
 * scrolled to the top, and settles on a spring at the nearest [Detent]. [head] always shows; [content] scrolls
 * below it. On wide screens it is a column at the side and stays open.
 */
@Composable
fun MapSheet(
    detent: Detent,
    onDetent: (Detent) -> Unit,
    screen: Dp,
    wide: Boolean,
    modifier: Modifier = Modifier,
    /** Height of the content when the sheet is low. */
    peek: Dp = 0.dp,
    head: @Composable ColumnScope.() -> Unit,
    /** The main buttons of the panel, always in sight under the content. */
    footer: (@Composable () -> Unit)? = null,
    /** Whether it can be drawn up and down; a column at the side can, when the room is wanted for the road. */
    foldable: Boolean = !wide,
    /** Another value fades the new content in. */
    shown: Any = Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    // How tall the content would be if nothing held it back
    var natural by remember { mutableIntStateOf(0) }
    var headHeight by remember { mutableIntStateOf(0) }
    var footHeight by remember { mutableIntStateOf(0) }
    // Never under the clock and the battery, however tall the keyboard
    val local = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(local)
    val under = maxOf(WindowInsets.ime.getBottom(local), WindowInsets.navigationBars.getBottom(local))
    val room = (screen.value * density - top - under - headHeight - footHeight - 28 * density).coerceAtLeast(0f)
    fun heightOf(d: Detent): Float = minOf(
        room,
        when {
            !foldable -> natural.toFloat()
            d == Detent.Low -> peek.value * density
            d == Detent.Full -> screen.value * 0.74f * density
            else -> minOf(natural.toFloat(), screen.value * 0.44f * density)
        },
    )
    val height = remember { Animatable(0f) }
    var held by remember { mutableIntStateOf(0) }
    val target = heightOf(detent)
    LaunchedEffect(target, held) {
        if (held == 0) height.animateTo(target, spring(dampingRatio = 0.82f, stiffness = 380f))
    }
    val sheet = remember { Pull(height) }
    sheet.low = heightOf(Detent.Low)
    sheet.full = heightOf(Detent.Full)
    sheet.heights = Detent.entries.map(::heightOf)
    sheet.detent = detent
    val report by rememberUpdatedState(onDetent)

    /** The finger let go at [velocity], upwards when negative: to the detent it was heading to. */
    fun settle(velocity: Float) {
        val aimed = height.value - velocity * 0.18f
        var next = Detent.entries.minBy { abs(sheet.heights[it.ordinal] - aimed) }
        // A flick always moves by one at least
        if (next == sheet.detent && abs(velocity) > 900) next = Detent.entries[(next.ordinal + if (velocity < 0) 1 else -1).coerceIn(0, Detent.entries.lastIndex)]
        report(next)
        scope.launch {
            height.animateTo(sheet.heights[next.ordinal], spring(dampingRatio = 0.82f, stiffness = 380f), initialVelocity = -velocity)
        }
        held = 0
    }
    val drag = rememberDraggableState { sheet.by(-it, scope) }
    val appear = remember { Animatable(1f) }
    LaunchedEffect(shown) {
        appear.snapTo(0f)
        appear.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 450f))
    }
    val fadeIn = Modifier.graphicsLayer {
        alpha = (0.2f + 0.8f * appear.value).coerceIn(0f, 1f)
        translationY = (1f - appear.value) * 28.dp.toPx()
    }
    // The surface goes down to the edge of the screen; what can be touched stays above the buttons of the phone,
    // and above the keyboard
    val bars = if (wide) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    // A new panel starts at its top
    val scroll = remember(shown) { ScrollState(0) }
    // Pulling the content up opens the sheet before it scrolls; pulling it down from the top closes it
    val nested = remember(foldable) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!foldable || source != NestedScrollSource.UserInput || available.y >= 0 || height.value >= sheet.full) return Offset.Zero
                held = 1
                sheet.by(-available.y, scope)
                return Offset(0f, available.y)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!foldable || source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
                held = 1
                sheet.by(-available.y, scope)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (held == 0) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }
    Surface(
        modifier,
        shape = if (wide) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = scheme.surfaceContainerLow,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.fillMaxWidth().then(bars)) {
            Column(
                Modifier.fillMaxWidth().onSizeChanged { headHeight = it.height }.draggable(
                    drag, Orientation.Vertical, enabled = foldable,
                    onDragStarted = { held = 1 },
                    onDragStopped = { settle(it) },
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (foldable) Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(36.dp, 5.dp).clip(CircleShape).background(scheme.outlineVariant))
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (foldable) 4.dp else 12.dp, bottom = 10.dp).then(fadeIn), content = head)
            }
            // The height is read while laying out: moving the sheet composes nothing again
            Box(
                Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
                    val h = height.value.roundToInt().coerceAtLeast(0)
                    val placed = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                    layout(placed.width, h) { placed.place(0, 0) }
                }.nestedScroll(nested),
            ) {
                Column(Modifier.fillMaxWidth().then(fadeIn).verticalScroll(scroll)) {
                    Column(Modifier.fillMaxWidth().onSizeChanged { natural = it.height }.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), content = content)
                }
            }
            if (footer == null) footHeight = 0
            else Box(Modifier.fillMaxWidth().onSizeChanged { footHeight = it.height }.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp).then(fadeIn)) { footer() }
        }
    }
}

/** The height of a sheet while the finger holds it. */
private class Pull(private val height: Animatable<Float, AnimationVector1D>) {
    var low = 0f
    var full = 0f
    var heights = listOf(0f, 0f, 0f)
    var detent = Detent.Low
    private var wanted = 0f
    private var pending = false

    fun by(delta: Float, scope: kotlinx.coroutines.CoroutineScope) {
        // Several moves may come before the first is applied: added up
        wanted = ((if (pending) wanted else height.value) + delta).coerceIn(low, maxOf(low, full))
        pending = true
        scope.launch {
            height.snapTo(wanted)
            pending = false
        }
    }
}
