package com.sanobld.suite.maps.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.rememberScrollState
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
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var pulled by remember { mutableFloatStateOf(0f) }
    val now by rememberUpdatedState(detent)
    val step = with(LocalDensity.current) { 32.dp.toPx() }
    val drag = rememberDraggableState { pulled += it }
    Surface(
        modifier,
        shape = if (wide) RoundedCornerShape(24.dp) else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = scheme.surfaceContainerLow.copy(alpha = 0.98f),
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.fillMaxWidth().animateContentSize()) {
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
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (wide) 12.dp else 4.dp, bottom = 10.dp), content = head)
            }
            val height = when {
                detent == Detent.Low && !wide -> Modifier.height(peek)
                detent == Detent.Full && !wide -> Modifier.height(screen * 0.74f)
                else -> Modifier.heightIn(max = if (wide) screen - 180.dp else screen * 0.44f)
            }
            Column(height.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 12.dp), content = content)
        }
    }
}
