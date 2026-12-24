package com.sanobld.suite.maps.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How open a sheet is: its head alone, up to half the screen, or nearly all of it. */
enum class Detent { Low, Half, Full }

/**
 * The panel at the bottom of the screen, pulled up and down by its head. [head] always shows; [content] scrolls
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
    /** Another value fades the new content in. */
    shown: Any = Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var pulled by remember { mutableFloatStateOf(0f) }
    val now by rememberUpdatedState(detent)
    val step = with(LocalDensity.current) { 32.dp.toPx() }
    val drag = rememberDraggableState { pulled += it }
    val appear = remember { Animatable(1f) }
    LaunchedEffect(shown) {
        appear.snapTo(0f)
        appear.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 500f))
    }
    val fadeIn = Modifier.graphicsLayer {
        alpha = appear.value.coerceIn(0f, 1f)
        translationY = (1f - appear.value) * 24.dp.toPx()
    }
    // The surface goes down to the edge of the screen; what can be touched stays above the buttons of the phone,
    // and above the keyboard
    val bars = if (wide) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    Surface(
        modifier,
        shape = if (wide) RoundedCornerShape(24.dp) else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = scheme.surfaceContainerLow.copy(alpha = 0.98f),
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.fillMaxWidth().animateContentSize().then(bars)) {
            Column(
                Modifier.fillMaxWidth().draggable(
                    drag, Orientation.Vertical,
                    onDragStarted = { pulled = 0f },
                    onDragStopped = { velocity ->
                        val way = if (pulled < -step || velocity < -800) 1 else if (pulled > step || velocity > 800) -1 else 0
                        if (way != 0) onDetent(Detent.entries[(now.ordinal + way).coerceIn(0, Detent.entries.lastIndex)])
                    },
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!wide) Box(Modifier.padding(top = 8.dp, bottom = 4.dp).size(36.dp, 5.dp).clip(CircleShape).background(scheme.outlineVariant))
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (wide) 12.dp else 4.dp, bottom = 10.dp).then(fadeIn), content = head)
            }
            val height = when {
                detent == Detent.Low && !wide -> Modifier.height(peek)
                detent == Detent.Full && !wide -> Modifier.height(screen * 0.74f)
                else -> Modifier.heightIn(max = if (wide) screen - 180.dp else screen * 0.44f)
            }
            // A new panel starts at its top
            val scroll = remember(shown) { ScrollState(0) }
            Column(height.fillMaxWidth().then(fadeIn).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, bottom = 12.dp), content = content)
            if (footer != null) Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp).then(fadeIn)) { footer() }
        }
    }
}
