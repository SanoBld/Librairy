package com.sanobld.suite.clock.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.sanobld.suite.ui.theme.LocalNoAnimations
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.MaterialShapes
import com.sanobld.suite.ui.theme.appendCubics
import com.sanobld.suite.ui.theme.rememberLoop
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * An analog clock in the design in use. [hour], [minute] and [second] are read while drawing.
 * [second] below zero hides the second hand.
 */
@Composable
fun AnalogClock(at: Long, zone: TimeZone, seconds: Boolean, modifier: Modifier = Modifier) {
    val t = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
    val minutes = t.hour % 12 * 60 + t.minute
    val hourAngle by turningTo(minutes / 720f * 360f)
    val minuteAngle by turningTo(t.minute * 6f)
    val secondAngle by turningTo(t.second * 6f)
    val label = timeText(t.hour, t.minute)
    val m = modifier.aspectRatio(1f).clearAndSetSemantics { contentDescription = label }
    if (nothing) DotDial(m, { hourAngle }, { minuteAngle }, if (seconds) t.second else -1)
    else CookieDial(m, { hourAngle }, { minuteAngle }, if (seconds) ({ secondAngle }) else null)
}

/** An angle that always turns forward by the short way: 354 to 0 goes on to 360. */
@Composable
private fun turningTo(degrees: Float): State<Float> {
    val turn = remember { floatArrayOf(degrees) }
    var step = (degrees - turn[0]) % 360f
    if (step > 180f) step -= 360f
    if (step < -180f) step += 360f
    turn[0] += step
    return animateFloatAsState(turn[0], if (LocalNoAnimations.current) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(), label = "hand")
}

private fun DrawScope.point(degrees: Float, radius: Float): Offset {
    val a = (degrees - 90f) * PI.toFloat() / 180f
    return Offset(center.x + radius * cos(a), center.y + radius * sin(a))
}

/** Material You: a cookie, thick round hands, and the second as a ball on the edge. */
@Composable
private fun CookieDial(modifier: Modifier, hour: () -> Float, minute: () -> Float, second: (() -> Float)?) {
    val s = MaterialTheme.colorScheme
    val cookie = remember { MaterialShapes.Cookie12 }
    Canvas(modifier) {
        val path = Path()
        appendCubics(path, cookie.cubics, size)
        drawPath(path, s.surfaceContainerHigh)
        val r = size.minDimension / 2
        for (i in 0 until 12) drawCircle(s.onSurfaceVariant.copy(alpha = if (i % 3 == 0) 0.7f else 0.25f), r * 0.018f, point(i * 30f, r * 0.8f))
        drawLine(s.primary, center, point(hour(), r * 0.42f), r * 0.15f, StrokeCap.Round)
        drawLine(s.secondary, center, point(minute(), r * 0.64f), r * 0.075f, StrokeCap.Round)
        drawCircle(s.surfaceContainerHigh, r * 0.025f, center)
        if (second != null) drawCircle(s.tertiary, r * 0.055f, point(second(), r * 0.8f))
    }
}

/** Nothing: sixty dots, the seconds passed lit up, the current one red. Thin plain hands. */
@Composable
private fun DotDial(modifier: Modifier, hour: () -> Float, minute: () -> Float, second: Int) {
    val s = MaterialTheme.colorScheme
    Canvas(modifier) {
        val r = size.minDimension / 2
        for (i in 0 until 60) {
            val big = i % 5 == 0
            val color = when {
                i == second -> s.tertiary
                second in 0 until 60 && i < second -> s.onSurface
                else -> s.onSurface.copy(alpha = if (big && second < 0) 0.75f else 0.2f)
            }
            drawCircle(color, r * (if (i == second) 0.034f else if (big) 0.026f else 0.016f), point(i * 6f, r * 0.94f))
        }
        drawLine(s.onSurface, center, point(hour(), r * 0.46f), r * 0.05f, StrokeCap.Round)
        drawLine(s.onSurface, center, point(minute(), r * 0.74f), r * 0.028f, StrokeCap.Round)
        drawCircle(s.onSurface, r * 0.055f, center)
        drawCircle(s.background, r * 0.022f, center)
    }
}

/**
 * What is left of a timer, or the turn of a stopwatch: a wave that calms down (Material You), or sixty dots that
 * go out one by one, the last one lit in red (Nothing). [progress] from 0 to 1.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TimeRing(progress: Float, running: Boolean, modifier: Modifier = Modifier, alert: Boolean = false, content: @Composable () -> Unit) {
    val s = MaterialTheme.colorScheme
    val still = LocalReducedMotion.current
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        if (nothing) {
            val lit by animateFloatAsState(progress.coerceIn(0f, 1f) * 60f, if (still) snap() else tween(160), label = "dots")
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                val last = kotlin.math.ceil(lit).toInt() - 1
                for (i in 0 until 60) {
                    // Each dot fades alone while the light passes over it
                    val on = (lit - i).coerceIn(0f, 1f)
                    val color = if (i == last || alert) s.tertiary else lerp(s.onSurface.copy(alpha = 0.16f), s.onSurface, on)
                    drawCircle(color, r * (0.019f + 0.012f * (if (i <= last) 1f else 0f)), point(i * 6f, r * 0.95f))
                }
            }
        } else {
            val shown by animateFloatAsState(progress.coerceIn(0f, 1f), if (still) snap() else tween(300, easing = LinearEasing), label = "ring")
            val wave by animateFloatAsState(if (running && !still) 1f else 0f, M3Motion.spatialSlow(), label = "wave")
            val stroke = with(LocalDensity.current) { Stroke(10.dp.toPx(), cap = StrokeCap.Round) }
            CircularWavyProgressIndicator(
                progress = { shown },
                modifier = Modifier.fillMaxSize().clearAndSetSemantics { },
                color = if (alert) s.error else s.primary,
                trackColor = s.surfaceContainerHighest,
                stroke = stroke,
                trackStroke = stroke,
                amplitude = { p -> wave.coerceIn(0f, 1f) * WavyProgressIndicatorDefaults.indicatorAmplitude(p) },
                wavelength = 44.dp,
                waveSpeed = if (running && !still && LocalPageActive.current) 22.dp else 0.dp,
            )
        }
        content()
    }
}

/**
 * Rings around the time while something rings. Material You: two shapes that breathe and turn into each other.
 * Nothing: a wave that runs through a field of dots.
 */
@Composable
fun RingBackdrop(modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    val loop by rememberLoop(if (nothing) 1800 else 6000)
    if (nothing) {
        Canvas(modifier) {
            val step = 14.dp.toPx()
            val reach = hypot(size.width, size.height) / 2
            val columns = (size.width / step).toInt()
            val rows = (size.height / step).toInt()
            for (x in 0..columns) for (y in 0..rows) {
                val p = Offset((x + 0.5f) * step + (size.width - (columns + 1) * step) / 2, (y + 0.5f) * step + (size.height - (rows + 1) * step) / 2)
                val d = hypot(p.x - center.x, p.y - center.y) / reach
                val gap = abs(d - loop * 1.25f)
                val light = (1f - gap / 0.16f).coerceIn(0f, 1f)
                drawCircle(s.onBackground.copy(alpha = 0.07f + 0.55f * light * (1f - d * 0.6f).coerceAtLeast(0f)), step * (0.11f + 0.13f * light), p)
            }
        }
    } else {
        val morph = remember { androidx.graphics.shapes.Morph(MaterialShapes.Cookie9, MaterialShapes.SoftBurst) }
        Canvas(modifier) {
            val beat = 0.5f - 0.5f * cos(loop * 6 * 2 * PI.toFloat())
            val side = size.minDimension * (0.86f + 0.1f * beat)
            fun shape(part: Float, turn: Float, color: Color) {
                val path = Path()
                val w = side * part
                appendCubics(path, morph.asCubics(beat), Size(w, w), turn, Offset(center.x - w / 2, center.y - w / 2))
                drawPath(path, color)
            }
            shape(1f, loop * 360f, s.primary.copy(alpha = 0.16f))
            shape(0.8f, -loop * 360f, s.primary.copy(alpha = 0.22f))
        }
    }
}
