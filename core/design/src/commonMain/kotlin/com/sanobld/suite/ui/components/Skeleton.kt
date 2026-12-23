package com.sanobld.suite.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.theme.ImageShape
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Makes everything inside it pulse softly. No pulse when motion is reduced. */
@Composable
fun SkeletonPulse(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    if (reduced) {
        Box(modifier) { content() }
        return
    }
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(
        initialValue = 1f,
        targetValue = 0.5f,
        animationSpec = infiniteRepeatable(tween(1100, easing = M3Motion.EaseInOut), RepeatMode.Reverse),
        label = "alpha",
    )
    Box(modifier.graphicsLayer { alpha = a }) { content() }
}

/** One grey rounded box. [width] null fills the width. */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    width: Dp? = null,
    height: Dp = 14.dp,
    radius: Dp = 10.dp,
) {
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .height(height)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), RoundedCornerShape(radius)),
    )
}

/** A big pulsing card with the loader on top. Good for a chart or a picture while it loads. */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, height: Dp = 160.dp, radius: Dp = 16.dp) {
    Box(modifier, contentAlignment = Alignment.Center) {
        SkeletonPulse { SkeletonBox(height = height, radius = radius) }
        M3Loader(size = 44.dp, shrink = true)
    }
}

// ── Loading indicator: Material 3 Expressive (shapes that morph while they turn) ──

/**
 * The loader of the whole app: the Material 3 Expressive loading indicator.
 * [color] null draws the shape in a round container; a colour draws only the shape (for buttons).
 * [progress] drives it from outside (pull to refresh).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun M3LoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    color: Color? = null,
    progress: (() -> Float)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val description = tx("a11y_loading")
    val m = modifier.size(size).semantics { contentDescription = description }
    when {
        color == null && progress == null -> androidx.compose.material3.ContainedLoadingIndicator(
            modifier = m, containerColor = scheme.primaryContainer, indicatorColor = scheme.onPrimaryContainer,
        )
        color == null -> androidx.compose.material3.ContainedLoadingIndicator(
            progress = progress!!, modifier = m,
            containerColor = scheme.primaryContainer, indicatorColor = scheme.onPrimaryContainer,
        )
        progress == null -> androidx.compose.material3.LoadingIndicator(modifier = m, color = color)
        else -> androidx.compose.material3.LoadingIndicator(progress = progress, modifier = m, color = color)
    }
}

/** Small loader that takes the size of the box around it (32 dp when there is none). */
@Composable
fun M3Spinner(modifier: Modifier = Modifier, color: Color? = null) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val tight = minWidth == maxWidth && minHeight == maxHeight
        val size = if (tight) min(maxWidth.value, maxHeight.value).dp else 32.dp
        M3LoadingIndicator(size = size, color = color)
    }
}

/** Soft box with a small loader. For pictures that are still loading. */
@Composable
fun M3ImagePlaceholder(modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val w = if (maxWidth.value.isFinite() && maxWidth.value < 10000f) maxWidth.value else 48f
        val h = if (maxHeight.value.isFinite() && maxHeight.value < 10000f) maxHeight.value else 48f
        val size = (min(w, h) * 0.5f).coerceIn(16f, 56f).dp
        M3LoadingIndicator(size = size)
    }
}

/**
 * One loader for the whole app: same shape, same size and the same fade and scale entrance on every page.
 * [shrink] true takes only the space of its content (inside a card or dialog).
 */
@Composable
fun M3Loader(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    label: (@Composable () -> Unit)? = null,
    color: Color? = null,
    shrink: Boolean = false,
) {
    val v = remember { Animatable(0f) }
    LaunchedEffect(Unit) { v.animateTo(1f, tween(260, easing = M3Motion.EmphasizedDecelerate)) }
    val inner: @Composable () -> Unit = {
        Column(
            Modifier.graphicsLayer {
                alpha = v.value.coerceIn(0f, 1f)
                val sc = 0.8f + 0.2f * v.value
                scaleX = sc
                scaleY = sc
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            M3LoadingIndicator(size = size, color = color)
            if (label != null) {
                Spacer(Modifier.height(16.dp))
                label()
            }
        }
    }
    if (shrink) {
        Box(modifier) { inner() }
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { inner() }
    }
}

/** One progress bar for the whole app: rounded pill, 6 or 8 dp, value changes are animated. */
@Composable
fun M3LinearProgress(
    modifier: Modifier = Modifier,
    value: Float? = null,
    minHeight: Dp = 6.dp,
    color: Color? = null,
    backgroundColor: Color? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val h = if (minHeight >= 8.dp) 8.dp else 6.dp
    val fg = color ?: scheme.primary
    val bg = backgroundColor ?: scheme.primary.copy(alpha = 0.15f)
    if (value == null) {
        androidx.compose.material3.LinearProgressIndicator(
            modifier = modifier.fillMaxWidth().height(h).clip(CircleShape),
            color = fg,
            trackColor = bg,
            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    } else {
        val v by animateFloatAsState(
            value.coerceIn(0f, 1f), tween(400, easing = M3Motion.EmphasizedDecelerate), label = "progress",
        )
        androidx.compose.material3.LinearProgressIndicator(
            progress = { v },
            modifier = modifier.fillMaxWidth().height(h).clip(CircleShape),
            color = fg,
            trackColor = bg,
            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }
}

/** Pull to refresh: Material 3 PullToRefreshBox with the expressive loading indicator, as in Metrolist. */
@Composable
fun M3Refresh(
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Computers: a trackpad's or wheel's overscroll at the top showed the loader all the time.
    // Pull to refresh stays on phones and tablets.
    val key = remember { com.sanobld.suite.core.platformKey() }
    if (!key.startsWith("android") && !key.startsWith("ios")) {
        Box(modifier) { content() }
        return
    }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val state = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val haptic = com.sanobld.suite.core.rememberHaptics()
    // A tick when the pull passes the point where letting go refreshes (and back), like the system lists
    val armed by remember { androidx.compose.runtime.derivedStateOf { state.distanceFraction >= 1f } }
    androidx.compose.runtime.LaunchedEffect(armed) {
        if (armed && !refreshing) haptic(com.sanobld.suite.core.M3Haptic.Selection)
    }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (!refreshing) {
                haptic(com.sanobld.suite.core.M3Haptic.Medium)
                refreshing = true
                scope.launch {
                    try {
                        onRefresh()
                    } finally {
                        refreshing = false
                    }
                }
            }
        },
        state = state,
        modifier = modifier,
        indicator = {
            RefreshIndicator(
                state = state,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
            )
        },
    ) {
        content()
    }
}
