package com.sanobld.suite.recorder.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.recorder.audio.LEVEL_MS
import com.sanobld.suite.recorder.audio.Levels
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.interval
import com.sanobld.suite.ui.theme.rememberLoop
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Colours of a waveform in the style in use. */
private class WaveColors(val on: Color, val rest: Color, val off: Color, val now: Color)

@Composable
private fun waveColors(): WaveColors {
    val s = MaterialTheme.colorScheme
    return if (LocalDesignStyle.current == DesignStyle.Nothing) {
        WaveColors(s.onSurface, s.onSurface.copy(alpha = 0.45f), dotOff(), s.tertiary)
    } else WaveColors(s.primary, s.onSurfaceVariant.copy(alpha = 0.35f), s.outlineVariant, s.tertiary)
}

/** A dot that is off, as on a real dot screen. */
@Composable
internal fun dotOff(): Color {
    val s = MaterialTheme.colorScheme
    return s.onSurface.copy(alpha = if (s.surface.luminance() < 0.5f) 0.13f else 0.10f)
}

/** Follows [target], which moves in small steps, without a jerk. */
@Composable
private fun rememberGlide(target: Float): State<Float> {
    val still = LocalReducedMotion.current
    val shown = remember { Animatable(target) }
    LaunchedEffect(target, still) {
        if (still || abs(target - shown.value) > 20) shown.snapTo(target) else shown.animateTo(target, tween(70, easing = LinearEasing))
    }
    return shown.asState()
}

/** Dots from edge to edge: [lit] says which colour a dot has, from its column and its distance to the middle row (0 to 1). */
private fun DrawScope.dotGrid(pitch: Float, off: Color, lit: (column: Int, columns: Int, away: Float) -> Color?) {
    val columns = (size.width / pitch).toInt().coerceAtLeast(1)
    val rows = (size.height / pitch).toInt().coerceAtLeast(1).let { if (it % 2 == 0) it - 1 else it }
    val left = (size.width - (columns - 1) * pitch) / 2
    val top = (size.height - (rows - 1) * pitch) / 2
    val half = rows / 2
    for (c in 0 until columns) for (r in 0 until rows) {
        val color = lit(c, columns, if (half == 0) 0f else abs(r - half) / half.toFloat()) ?: off
        if (color.alpha > 0f) drawCircle(color, pitch * 0.35f, Offset(left + c * pitch, top + r * pitch))
    }
}

/** The sound being recorded, coming in from the right. [elapsedMs] tells how far [levels] goes. */
@Composable
fun LiveWaveform(levels: Levels, elapsedMs: Long, active: Boolean, markers: List<Long>, modifier: Modifier = Modifier) {
    val colors = waveColors()
    val dots = LocalDesignStyle.current == DesignStyle.Nothing
    val head by rememberGlide(elapsedMs / LEVEL_MS.toFloat())
    val idle = elapsedMs == 0L
    val loop by rememberLoop(4200, enabled = idle && !dots)
    Canvas(modifier) {
        if (dots) {
            // Four levels a column: it moves one step at a time, like a dot screen
            val now = floor(head / 4).toInt()
            dotGrid(8.dp.toPx(), colors.off) { c, columns, away ->
                val at = now - ((columns * 3 / 4) - c)
                if (idle || at < 0 || at > now) return@dotGrid null
                val level = maxOf(levels[4 * at], levels[4 * at + 1], levels[4 * at + 2], levels[4 * at + 3])
                val marked = markers.any { it / LEVEL_MS / 4 == at.toLong() }
                when {
                    away > level && !(away == 0f) && !(marked && away == 1f) -> null
                    at == now && active || marked && away == 1f -> colors.now
                    else -> colors.on
                }
            }
        } else {
            val step = 7.dp.toPx()
            val thick = 4.dp.toPx()
            val headX = if (idle) size.width else size.width * 0.78f
            val now = head / 2
            val count = (size.width / step).toInt() + 2
            fun bar(x: Float, level: Float, color: Color) {
                val h = maxOf(thick, size.height * 0.92f * level)
                drawRoundRect(color, Offset(x - thick / 2, center.y - h / 2), Size(thick, h), CornerRadius(thick / 2))
            }
            if (idle) {
                for (i in 0 until count) {
                    val wave = sin(2 * PI * (i / 14.0 - loop)).toFloat()
                    bar(i * step, 0.05f + 0.05f * wave * wave, colors.off)
                }
                return@Canvas
            }
            for (i in 0..((size.width - headX) / step).toInt()) bar(headX + (i + 1) * step - (now - floor(now)) * step, 0f, colors.off)
            for (b in floor(now).toInt() downTo maxOf(0, floor(now).toInt() - count)) {
                val x = headX - (now - b) * step
                if (x < -thick) break
                // A new bar grows with a small bounce, an old one fades out on the left
                val grow = if (now - b < 3) M3Motion.SpatialFast.transform(((now - b) / 3).coerceIn(0f, 1f)) else 1f
                val fade = (x / (size.width * 0.18f)).coerceIn(0f, 1f)
                bar(x, maxOf(levels[2 * b], levels[2 * b + 1]) * grow, (if (active) colors.on else colors.rest).let { it.copy(alpha = it.alpha * fade) })
                if (markers.any { it / LEVEL_MS / 2 == b.toLong() }) drawCircle(colors.now.copy(alpha = fade), 4.dp.toPx(), Offset(x, 4.dp.toPx()))
            }
        }
    }
}

/**
 * A whole recording. Tap or drag to go to a place. With [selection], the part outside of it is dimmed, or the part inside
 * when [cutting].
 */
@Composable
fun ScrubWaveform(
    levels: Levels,
    durationMs: Long,
    positionMs: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    markers: List<Long> = emptyList(),
    selection: LongRange? = null,
    cutting: Boolean = false,
    gestures: Boolean = true,
) {
    val colors = waveColors()
    val dots = LocalDesignStyle.current == DesignStyle.Nothing
    val still = LocalReducedMotion.current
    val seek by rememberUpdatedState(onSeek)
    val duration = durationMs.coerceAtLeast(1)
    val appear = remember(levels) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(levels) { if (levels.size > 0) appear.animateTo(1f, tween(if (dots) 450 else 600, easing = LinearEasing)) }
    val label = tx("recorder_position")
    BoxWithConstraints(
        modifier
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(positionMs().toFloat(), 0f..duration.toFloat())
                setProgress { seek(it.toLong()); true }
            }
            .then(
                if (!gestures) Modifier else Modifier
                    .pointerInput(duration) { detectTapGestures { seek((it.x / size.width * duration).toLong()) } }
                    .pointerInput(duration) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            seek((change.position.x / size.width * duration).toLong())
                        }
                    },
            ),
    ) {
        val pitch = if (dots) 8.dp else 6.dp
        val count = (maxWidth / pitch).toInt().coerceAtLeast(1)
        val bars = remember(levels, count) { levels.bars(count) }
        Canvas(Modifier.fillMaxSize()) {
            val t = appear.value
            val at = positionMs().toFloat() / duration
            fun kept(place: Float): Boolean {
                val ms = place * duration
                return selection == null || (ms >= selection.first && ms <= selection.last) != cutting
            }
            if (dots) {
                val now = (at * (count - 1)).roundToInt()
                dotGrid(pitch.toPx(), colors.off) { c, columns, away ->
                    // The picture comes out from the middle, each dot in 120 ms
                    val far = abs(c - columns / 2f) / (columns / 2f)
                    val seen = interval(t, far * 0.73f, far * 0.73f + 0.27f)
                    val marked = away == 1f && markers.any { (it.toFloat() / duration * (columns - 1)).roundToInt() == c }
                    if (marked) return@dotGrid colors.now
                    if (away > (bars.getOrElse(c) { 0f }) && away > 0f) return@dotGrid if (c == now) colors.now.copy(alpha = 0.35f) else null
                    val color = if (c == now) colors.now else if (selection != null) (if (kept(c / (columns - 1f).coerceAtLeast(1f))) colors.on else colors.rest.copy(alpha = 0.22f))
                    else if (c < now) colors.on else colors.rest
                    color.copy(alpha = color.alpha * seen)
                }
            } else {
                val step = size.width / count
                val thick = 4.dp.toPx().coerceAtMost(step * 0.75f)
                for (i in 0 until count) {
                    val place = (i + 0.5f) / count
                    val grow = interval(t, place * 0.55f, place * 0.55f + 0.45f, M3Motion.SpatialDefault)
                    val h = maxOf(thick, (size.height - 12.dp.toPx()) * bars[i] * grow)
                    val color = if (selection != null) (if (kept(place)) colors.on else colors.rest) else if (place <= at) colors.on else colors.rest
                    drawRoundRect(color, Offset((i + 0.5f) * step - thick / 2, center.y - h / 2), Size(thick, h), CornerRadius(thick / 2))
                }
                markers.forEach { drawCircle(colors.now, 4.dp.toPx(), Offset(size.width * it / duration, 4.dp.toPx())) }
                val x = size.width * at
                drawRoundRect(colors.now, Offset(x - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height), CornerRadius(1.5.dp.toPx()))
            }
        }
    }
}
