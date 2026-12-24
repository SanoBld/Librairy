package com.sanobld.suite.weather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.weather.data.DotGlyphs
import com.sanobld.suite.weather.data.Fall
import com.sanobld.suite.weather.data.Sky
import com.sanobld.suite.weather.data.skyName
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Drawn on a 24 x 24 grid
internal val CloudPath: Path = PathParser().parsePathString("M7,19A4.6,4.6 0 0 1 6.3,9.85A6,6 0 0 1 17.7,8.7A5.2,5.2 0 0 1 17.2,19Z").toPath()
internal val MoonPath: Path = PathParser().parsePathString("M20.5,14.2A8.8,8.8 0 1 1 9.8,3.5A7.2,7.2 0 0 0 20.5,14.2Z").toPath()
internal val BoltPath: Path = PathParser().parsePathString("M13.2,12.5L9.3,18.2L12,18.2L10.8,22.6L15.2,16.6L12.4,16.6L14.4,12.5Z").toPath()

/** Colours of the small drawings. In the Nothing design everything is one thin line. */
private class IconInk(val sun: Color, val cloud: Color, val fall: Color, val line: Boolean)

/** The weather of [code] as a small drawing: full shapes in the colours of the theme, or thin lines in the Nothing design. */
@Composable
fun WeatherIcon(code: Int, day: Boolean, modifier: Modifier = Modifier, size: Dp = 32.dp, described: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val line = LocalDesignStyle.current == DesignStyle.Nothing
    val ink = if (line) IconInk(scheme.onSurface, scheme.onSurface, scheme.onSurface, true)
    else IconInk(scheme.tertiary, scheme.secondary, scheme.primary, false)
    val name = if (described) skyName(code, day) else ""
    val m = modifier.size(size).then(if (described) Modifier.semantics { contentDescription = name } else Modifier)
    Canvas(m) {
        if (line) dots(DotGlyphs.of(Sky.of(code), day), ink.cloud) else scale(this.size.minDimension / 24f, Offset.Zero) { sky(Sky.of(code), day, ink) }
    }
}

private fun DrawScope.shape(path: Path, color: Color, line: Boolean) {
    if (line) drawPath(path, color, style = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)) else drawPath(path, color)
}

private fun DrawScope.sky(s: Sky, day: Boolean, ink: IconInk) {
    val cloudy = s.clouds >= 0.25f
    val wet = s.fall != Fall.None || s.thunder || s.fog
    if (!cloudy) {
        if (day) sun(12f, 12f, 4.6f, ink) else shape(MoonPath, ink.sun, ink.line)
        return
    }
    // Room under the cloud for what falls
    val up = if (wet) -4f else 0f
    if (s.open) {
        val light: DrawScope.() -> Unit = {
            if (day) sun(16.4f, 8.2f + up / 2, 3.4f, ink)
            else translate(9f, -0.5f + up / 2) { scale(0.6f, Offset.Zero) { shape(MoonPath, ink.sun, ink.line) } }
        }
        // Lines never cross: the cloud hides what is behind it
        if (ink.line) {
            val mask = Path().apply { addPath(CloudPath, Offset(-1.5f, 1.5f + up)) }
            clipPath(mask, ClipOp.Difference) { light() }
        } else {
            light()
        }
        translate(-1.5f, 1.5f + up) { shape(CloudPath, ink.cloud, ink.line) }
    } else {
        translate(0f, up) { shape(CloudPath, ink.cloud, ink.line) }
    }
    val w = if (ink.line) 1.5f else 2f
    when {
        s.fog -> for (i in 0..1) drawLine(ink.fall, Offset(5f + i * 2, 18.4f + i * 3), Offset(19f - i * 2, 18.4f + i * 3), w, StrokeCap.Round)
        s.thunder -> shape(BoltPath, ink.sun, ink.line)
        s.fall == Fall.Snow -> for (i in 0..2) drawCircle(ink.fall, if (ink.line) 0.9f else 1.3f, Offset(8f + i * 4, if (i == 1) 21.4f else 18.8f))
        s.fall != Fall.None -> for (i in 0..2) {
            if (s.fall == Fall.Sleet && i == 1) drawCircle(ink.fall, 1.2f, Offset(12f, 20.4f))
            else if (i < 2 || s.amount > 0.3f) drawLine(ink.fall, Offset(8.8f + i * 4, 17.8f), Offset(7.6f + i * 4, if (s.amount > 0.5f) 22f else 20.6f), w, StrokeCap.Round)
        }
    }
}

private fun DrawScope.sun(x: Float, y: Float, r: Float, ink: IconInk) {
    if (ink.line) drawCircle(ink.sun, r, Offset(x, y), style = Stroke(1.5f)) else drawCircle(ink.sun, r, Offset(x, y))
    for (i in 0 until 8) {
        val a = (i * PI / 4).toFloat()
        val d = Offset(cos(a), sin(a))
        drawLine(ink.sun, Offset(x, y) + d * (r + 2.2f), Offset(x, y) + d * (r + 4f), if (ink.line) 1.5f else 2f, StrokeCap.Round)
    }
}
