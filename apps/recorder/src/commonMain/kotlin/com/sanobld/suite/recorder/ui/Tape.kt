package com.sanobld.suite.recorder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** One turn of a reel, in ms of sound. */
private const val TURN_MS = 4000f

/**
 * Two tape reels made of dots (Nothing style). They turn with the time and the tape goes from the left one to the right one.
 * With [onTurn], a finger turns them to move in the recording.
 *
 * @param full how much of the tape is on the right reel, 0 to 1.
 */
@Composable
fun Tape(timeMs: () -> Long, full: () -> Float, running: Boolean, modifier: Modifier = Modifier, onTurn: ((Long) -> Unit)? = null) {
    val s = MaterialTheme.colorScheme
    val off = dotOff()
    val turn by rememberUpdatedState(onTurn)
    Canvas(
        modifier.then(
            if (onTurn == null) Modifier else Modifier.pointerInput(Unit) {
                var at = Offset.Zero
                detectDragGestures(onDragStart = { at = it }) { change, _ ->
                    change.consume()
                    val hub = Offset(if (at.x < size.width / 2) size.width * LEFT else size.width * RIGHT, size.height * MIDDLE)
                    val before = atan2(at.y - hub.y, at.x - hub.x)
                    at = change.position
                    var angle = atan2(at.y - hub.y, at.x - hub.x) - before
                    if (angle > PI) angle -= (2 * PI).toFloat()
                    if (angle < -PI) angle += (2 * PI).toFloat()
                    turn?.invoke((angle / (2 * PI) * TURN_MS).toLong())
                }
            },
        ),
    ) {
        val angle = (timeMs() / TURN_MS * 2 * PI).toFloat()
        val share = full().coerceIn(0f, 1f)
        val big = minOf(size.height * 0.40f, size.width * 0.21f)
        val left = Offset(size.width * LEFT, size.height * MIDDLE)
        val right = Offset(size.width * RIGHT, size.height * MIDDLE)
        reel(left, big, 1 - share, angle, s.onSurface, off)
        reel(right, big, share, angle, s.onSurface, off)
        // The tape passes under the head, in the middle
        val pitch = 8.dp.toPx()
        val y = size.height - pitch
        val from = left.x - big
        val count = ((right.x + big - from) / pitch).roundToInt()
        for (i in 0..count) {
            val x = from + i * (right.x + big - from) / count
            drawCircle(s.onSurface.copy(alpha = 0.45f), pitch * 0.2f, Offset(x, y))
        }
        for (r in 0..1) for (c in -1..1) drawCircle(if (running) s.tertiary else s.onSurface, pitch * 0.35f, Offset(center.x + c * pitch, y - (r + 1) * pitch))
    }
}

private const val LEFT = 0.25f
private const val RIGHT = 0.75f
private const val MIDDLE = 0.44f

/** Rings of dots. The rings with tape on them are lit, the three arms of the hub turn. */
private fun DrawScope.reel(hub: Offset, radius: Float, tape: Float, angle: Float, on: Color, off: Color) {
    val rings = 5
    val dot = radius / 24
    // The same length of tape makes a thinner layer on a full reel
    val inner = 0.36f
    val edge = sqrt(inner * inner + tape * (0.86f * 0.86f - inner * inner))
    for (r in 0 until rings) {
        val k = if (r == rings - 1) 1f else inner + r * (0.86f - inner) / (rings - 2)
        val n = (k * 44).roundToInt()
        val lit = r == rings - 1 || k <= edge + 0.02f
        for (i in 0 until n) {
            val a = angle + 2 * PI * i / n
            // A gap in the rim shows the turn
            val rim = r == rings - 1
            if (rim && i % (n / 3).coerceAtLeast(1) == 0) continue
            drawCircle(if (lit) on.copy(alpha = if (rim) 1f else 0.6f) else off, dot, hub + Offset((radius * k * cos(a)).toFloat(), (radius * k * sin(a)).toFloat()))
        }
    }
    for (arm in 0 until 3) for (i in 1..2) {
        val a = angle + 2 * PI * arm / 3
        drawCircle(on, dot * 1.3f, hub + Offset((radius * i * 0.11f * cos(a)).toFloat(), (radius * i * 0.11f * sin(a)).toFloat()))
    }
}
