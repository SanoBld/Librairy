package com.sanobld.suite.clock.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import com.sanobld.suite.core.systemDotFont
import com.sanobld.suite.data.NothingFontStore
import com.sanobld.suite.ui.theme.LocalNoAnimations
import com.sanobld.suite.ui.theme.LocalReducedMotion
import kotlin.math.hypot

// The digits of the Nothing design, drawn dot by dot on a 5 x 7 grid, so that each dot can move on its own.

private val GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to "01110 10001 10001 10001 10001 10001 01110",
    '1' to "00100 01100 00100 00100 00100 00100 01110",
    '2' to "01110 10001 00001 00010 00100 01000 11111",
    '3' to "11110 00001 00001 01110 00001 00001 11110",
    '4' to "00010 00110 01010 10010 11111 00010 00010",
    '5' to "11111 10000 11110 00001 00001 10001 01110",
    '6' to "00110 01000 10000 11110 10001 10001 01110",
    '7' to "11111 00001 00010 00100 01000 01000 01000",
    '8' to "01110 10001 10001 01110 10001 10001 01110",
    '9' to "01110 10001 10001 01111 00001 00010 01100",
).mapValues { it.value.split(' ') }

private fun lit(ch: Char, x: Int, y: Int) = GLYPHS[ch]?.get(y)?.get(x) == '1'

/** True when the person, or a Nothing phone, gave a dot font: it is then used as it is. */
@Composable
fun ownDotFont(): Boolean {
    val imported by NothingFontStore.family.collectAsState()
    val system = remember { systemDotFont() }
    return imported != null || system != null
}

/**
 * One digit. When it changes, the dots switch row after row from the top; when it first shows, they light up
 * from the middle outwards. It takes the room of the same digit in [style], baseline included.
 */
@Composable
fun DotDigit(ch: Char, style: TextStyle, color: Color) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val box = remember(style, density) { measurer.measure("0", style) }
    val still = LocalReducedMotion.current || LocalNoAnimations.current
    var from by remember { mutableStateOf<Char?>(null) }
    var to by remember { mutableStateOf(ch) }
    val progress = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(ch) {
        if (ch != to) {
            from = to
            to = ch
            progress.snapTo(0f)
        }
        if (still) progress.snapTo(1f) else progress.animateTo(1f, tween(if (from == null) 450 else 260, easing = LinearEasing))
    }
    val width = with(density) { box.size.width.toDp() }
    val height = with(density) { box.size.height.toDp() }
    Canvas(
        Modifier.layout { measurable, constraints ->
            val p = measurable.measure(constraints)
            layout(p.width, p.height, mapOf(FirstBaseline to box.firstBaseline.toInt())) { p.place(0, 0) }
        }.size(width, height),
    ) {
        // Same grid and same dots as the dot font (tools/dotfont.py), so both look alike
        val step = minOf(style.fontSize.toPx() * 0.72f / 7f, size.width / 5.4f)
        val left = (size.width - step * 5) / 2 + step / 2
        val top = box.firstBaseline - step * 7 + step / 2
        val t = progress.value
        for (x in 0 until 5) for (y in 0 until 7) {
            val before = from
            val was = before != null && lit(before, x, y)
            val will = lit(to, x, y)
            if (!was && !will) continue
            val delay = if (before == null) hypot(x - 2f, y - 3f) / 3.7f * 0.7f else y / 6f * 0.6f
            val k = ((t - delay) / (if (before == null) 0.3f else 0.4f)).coerceIn(0f, 1f)
            val alpha = (if (was) 1f else 0f) + ((if (will) 1f else 0f) - (if (was) 1f else 0f)) * k
            if (alpha <= 0f) continue
            // A dot that lights up grows into place
            val grow = if (will && !was) 0.6f + 0.4f * k else 1f
            drawCircle(color.copy(alpha = color.alpha * alpha), step * 0.40f * grow, Offset(left + x * step, top + y * step))
        }
    }
}
