package com.sanobld.suite.calculator.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import kotlin.math.hypot
import kotlin.math.max

/** Durations of the dot effects, from docs/design-nothing.md: 450 ms in all, 120 ms for each dot. */
private const val DOTS_MS = 450
private const val DOT_SHARE = 120f / DOTS_MS

/** Goes from 0 to 1 each time [key] changes, and stays at 1 the rest of the time and when motion is reduced. */
@Composable
fun rememberBurst(key: Any?, durationMs: Int = DOTS_MS): State<Float> {
    val reduced = LocalReducedMotion.current
    val anim = remember { Animatable(1f) }
    val seen = remember { arrayOf(key) }
    LaunchedEffect(key) {
        if (seen[0] == key) return@LaunchedEffect
        seen[0] = key
        if (reduced || key == null) return@LaunchedEffect anim.snapTo(1f)
        anim.snapTo(0f)
        anim.animateTo(1f, tween(durationMs, easing = LinearEasing))
    }
    return anim.asState()
}

/** How far a dot is in its own 120 ms, when the wave starts from the centre and reaches the edge last. */
private fun dotProgress(t: Float, distance: Float): Float =
    M3Motion.Standard.transform(((t - distance * (1f - DOT_SHARE)) / DOT_SHARE).coerceIn(0f, 1f))

/**
 * The content forms dot by dot, from its centre (Nothing style). It works on any font: what shows is the text
 * seen through a grid of holes that grow until they touch.
 */
fun Modifier.dotReveal(progress: State<Float>): Modifier = drawWithContent {
    val t = progress.value
    if (t >= 1f) return@drawWithContent drawContent()
    val step = 5.dp.toPx()
    val cx = size.width / 2f
    val cy = size.height / 2f
    val far = max(1f, hypot(cx, cy))
    val holes = Path()
    var y = step / 2f
    while (y < size.height + step) {
        var x = step / 2f
        while (x < size.width + step) {
            val p = dotProgress(t, hypot(x - cx, y - cy) / far)
            if (p >= 1f) holes.addRect(Rect(x - step / 2f, y - step / 2f, x + step / 2f, y + step / 2f))
            else if (p > 0f) holes.addOval(Rect(Offset(x, y), step * 0.7f * p))
            x += step
        }
        y += step
    }
    clipPath(holes) { this@drawWithContent.drawContent() }
}

/**
 * A wave behind the display when everything is cleared, or when "=" fails. Material You: a disc of colour that
 * grows from the corner nearest the keys and fades. Nothing: a ring of dots that crosses the screen.
 */
@Composable
fun Modifier.wave(progress: State<Float>, color: Color): Modifier {
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    return drawBehind {
        val t = progress.value
        if (t >= 1f) return@drawBehind
        val from = Offset(size.width, size.height)
        val far = hypot(size.width, size.height)
        if (!nothing) {
            val grown = M3Motion.EmphasizedDecelerate.transform(t)
            drawCircle(color.copy(alpha = color.alpha * (1f - M3Motion.EaseIn.transform(t))), far * grown, from)
            return@drawBehind
        }
        val step = 12.dp.toPx()
        val radius = 1.6.dp.toPx()
        val band = far * 0.28f
        val front = (far + band) * M3Motion.EaseOut.transform(t)
        var y = size.height - step / 2f
        while (y > 0f) {
            var x = size.width - step / 2f
            while (x > 0f) {
                val behind = front - hypot(x - from.x, y - from.y)
                if (behind in 0f..band) {
                    val k = 1f - kotlin.math.abs(behind / band * 2f - 1f)
                    drawCircle(color.copy(alpha = color.alpha * k), radius * (0.5f + 0.5f * k), Offset(x, y))
                }
                x -= step
            }
            y -= step
        }
    }
}
