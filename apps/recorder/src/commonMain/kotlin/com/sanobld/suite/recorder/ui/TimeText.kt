package com.sanobld.suite.recorder.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion

/**
 * A running time in big figures. Every figure has its own fixed place, so nothing shakes. When one changes it rolls up
 * (Material You), or its dots fade into the next ones without moving (Nothing).
 */
@Composable
fun TimeText(ms: Long, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displayLarge, tenths: Boolean = true) {
    val text = if (tenths) clockTenths(ms).let { if (ms < 600_000) "0$it" else it } else clock(ms)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // A time reads from left to right in every language
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = clock(ms) }, contentAlignment = Alignment.Center) {
            val room = constraints.maxWidth
            val (fit, cell, mark) = remember(style, text.length, room, density) {
                fun width(s: TextStyle, c: String) = measurer.measure(c, s, density = density).size.width
                val digits = text.count { it.isDigit() }
                val full = ('0'..'9').maxOf { width(style, it.toString()) } * digits + width(style, ":") * (text.length - digits)
                val s = if (full <= room) style else style.copy(fontSize = style.fontSize * (room.toFloat() / full * 0.98f), lineHeight = style.lineHeight)
                Triple(s, with(density) { ('0'..'9').maxOf { width(s, it.toString()) }.toDp() }, with(density) { width(s, ":").toDp() })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                text.forEachIndexed { i, c ->
                    // Counted from the end: the figures keep their place when the hours appear
                    val place = text.length - i
                    androidx.compose.runtime.key(place) {
                        Box(Modifier.width(if (c.isDigit()) cell else mark), contentAlignment = Alignment.Center) {
                            if (tenths && place == 1) Text(c.toString(), style = fit, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else if (!c.isDigit() && LocalDesignStyle.current == DesignStyle.Nothing) Separator(c, fit)
                            else Figure(c, fit)
                        }
                    }
                }
            }
        }
    }
}

/** The dot font draws its colon and point as crosses, hard to read in a time: plain dots instead. */
@Composable
private fun Separator(c: Char, style: TextStyle) {
    val color = MaterialTheme.colorScheme.onSurface
    val size = with(LocalDensity.current) { style.fontSize.toDp() }
    Canvas(Modifier.size(size * 0.12f, size * 0.7f)) {
        val r = this.size.width / 2
        for (y in if (c == ':') listOf(0.28f, 0.72f) else listOf(0.86f)) drawCircle(color, r, Offset(r, this.size.height * y))
    }
}

@Composable
private fun Figure(c: Char, style: TextStyle) {
    val still = LocalReducedMotion.current
    val dots = LocalDesignStyle.current == DesignStyle.Nothing
    if (still) {
        Text(c.toString(), style = style, maxLines = 1)
        return
    }
    AnimatedContent(
        targetState = c,
        transitionSpec = {
            if (dots) (fadeIn(tween(160, easing = M3Motion.Standard)) togetherWith fadeOut(tween(160, easing = M3Motion.Standard))).using(null)
            else (slideInVertically(M3Motion.spatialFast()) { it / 2 } + fadeIn(M3Motion.effectsFast()) togetherWith
                slideOutVertically(M3Motion.spatialFast()) { -it / 2 } + fadeOut(M3Motion.effectsFast())).using(SizeTransform(clip = false))
        },
        label = "figure",
    ) { Text(it.toString(), style = style, maxLines = 1) }
}
