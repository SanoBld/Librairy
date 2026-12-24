package com.sanobld.suite.recorder.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.m3Clickable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Between the middle of the big button and the middle of the ones beside it. */
private val SIDE_DISTANCE = 110.dp

/**
 * A button that is only there while recording. It comes out from behind the big one: [side] is -1 for the one
 * before it and 1 for the one after it. The big one does not move.
 */
@Composable
internal fun SideButton(shown: Boolean, side: Int, content: @Composable () -> Unit) {
    val still = LocalReducedMotion.current
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val t by animateFloatAsState(
        if (shown) 1f else 0f,
        when {
            still -> tween(120)
            // Nothing does not bounce
            nothing -> tween(320, easing = M3Motion.Standard)
            else -> spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "side",
    )
    // In a mirrored screen the button "before" is on the right
    val mirror = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Box(Modifier.width(76.dp), contentAlignment = Alignment.Center) {
        if (shown || t > 0.01f) Box(
            Modifier.graphicsLayer {
                alpha = (t * 1.6f).coerceIn(0f, 1f)
                if (!still) {
                    translationX = -side * mirror * SIDE_DISTANCE.toPx() * (1f - t)
                    val k = 0.35f + 0.65f * t
                    scaleX = k
                    scaleY = k
                    if (!nothing) rotationZ = side * mirror * 90f * (1f - t)
                }
            },
        ) { content() }
    }
}

/**
 * Pause and resume. The two bars bend into the triangle and back: a drawing in Material You, dots that move to
 * their new places in Nothing. The disc becomes a wide pill while paused.
 */
@Composable
internal fun PauseButton(paused: Boolean, label: String, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val still = LocalReducedMotion.current
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val haptic = rememberHaptics()
    val t by animateFloatAsState(
        if (paused) 1f else 0f,
        if (still) tween(0) else if (nothing) tween(260, easing = M3Motion.Standard) else spring(0.55f, Spring.StiffnessMediumLow),
        label = "pause",
    )
    val back = if (paused) s.primary else s.secondaryContainer
    val ink = if (paused) s.onPrimary else s.onSecondaryContainer
    Box(
        Modifier.semantics { contentDescription = label }
            .m3Clickable({ haptic(M3Haptic.Light); onClick() }, role = Role.Button)
            .size(64.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(64.dp)) {
            val k = t.coerceIn(0f, 1f)
            // The disc squeezes and widens while it changes
            val squeeze = if (nothing || still) 0f else sin(k * PI.toFloat()) * 0.12f
            val w = size.width * (1f + squeeze)
            val h = size.height * (1f - squeeze)
            val round = if (nothing) h / 2 else h / 2 - (h / 2 - 20.dp.toPx()) * k
            drawRoundRect(
                back, Offset((size.width - w) / 2, (size.height - h) / 2), androidx.compose.ui.geometry.Size(w, h),
                androidx.compose.ui.geometry.CornerRadius(round),
            )
            if (nothing) dotGlyph(t, ink) else bendGlyph(t, ink)
        }
    }
}

/** Corners of the two halves, on a 24 unit square: the pause bars, then the halves of the triangle. */
private val BARS = listOf(
    listOf(6f to 5f, 10f to 5f, 10f to 19f, 6f to 19f),
    listOf(14f to 5f, 18f to 5f, 18f to 19f, 14f to 19f),
)
private val TRIANGLE = listOf(
    listOf(8f to 5f, 13.5f to 8.5f, 13.5f to 15.5f, 8f to 19f),
    listOf(13.5f to 8.5f, 19f to 12f, 19f to 12f, 13.5f to 15.5f),
)

private fun DrawScope.bendGlyph(t: Float, color: Color) {
    val unit = 28.dp.toPx() / 24f
    val left = center.x - 12f * unit
    val top = center.y - 12f * unit
    for (half in 0..1) {
        val path = Path()
        for (i in 0..3) {
            val (x0, y0) = BARS[half][i]
            val (x1, y1) = TRIANGLE[half][i]
            val x = left + (x0 + (x1 - x0) * t) * unit
            val y = top + (y0 + (y1 - y0) * t) * unit
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color)
        drawPath(path, color, style = Stroke(1.5f * unit, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** Ten dots, in two columns of five for pause and as a triangle for resume. */
private val PAUSE_DOTS = (0..4).map { -2 to it - 2 } + (0..4).map { 2 to it - 2 }
private val PLAY_DOTS = listOf(-1 to -2, -1 to -1, -1 to 0, -1 to 1, -1 to 2, 0 to -1, 0 to 1, 0 to 0, 1 to 0, 1 to 0)

private fun DrawScope.dotGlyph(t: Float, color: Color) {
    val step = 4.6.dp.toPx()
    PAUSE_DOTS.forEachIndexed { i, (x0, y0) ->
        val (x1, y1) = PLAY_DOTS[i]
        drawCircle(color, 1.9.dp.toPx(), center + Offset((x0 + (x1 - x0) * t) * step, (y0 + (y1 - y0) * t) * step))
    }
}

/** One wave that leaves the big button when a recording starts: a ring in Material You, a ring of dots in Nothing. */
@Composable
internal fun StartBurst(recording: Boolean, modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    val still = LocalReducedMotion.current
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val wave = remember { Animatable(1f) }
    // Not when the screen is opened on a recording already running
    var was by remember { mutableStateOf(recording) }
    LaunchedEffect(recording) {
        val starts = recording && !was
        was = recording
        if (starts && !still) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(700, easing = M3Motion.Standard))
        }
    }
    Canvas(modifier) {
        val t = wave.value
        if (t >= 1f) return@Canvas
        val radius = size.minDimension / 2 * (1f + 1.6f * t)
        if (nothing) {
            for (i in 0 until 36) {
                val a = 2 * PI.toFloat() * i / 36
                drawCircle(s.tertiary.copy(alpha = 1f - t), 2.5.dp.toPx(), center + Offset(cos(a) * radius, sin(a) * radius))
            }
        } else {
            drawCircle(s.primary.copy(alpha = 0.55f * (1f - t)), radius, center, style = Stroke(10.dp.toPx() * (1f - t) + 1f))
        }
    }
}
