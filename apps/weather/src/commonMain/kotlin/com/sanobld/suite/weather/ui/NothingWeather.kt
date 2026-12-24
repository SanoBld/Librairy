package com.sanobld.suite.weather.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3PressCard
import com.sanobld.suite.ui.components.mouseDragScroll
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.weather.data.Day
import com.sanobld.suite.weather.data.DotGlyphs
import com.sanobld.suite.weather.data.Forecast
import com.sanobld.suite.weather.data.Hour
import com.sanobld.suite.weather.data.Sky
import com.sanobld.suite.weather.data.Units
import com.sanobld.suite.weather.data.compass
import com.sanobld.suite.weather.data.skyName
import com.sanobld.suite.weather.data.sunProgress
import com.sanobld.suite.weather.data.uvLevel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// The screens of the Nothing design, drawn after the pictures of Nothing Weather: a grey page, tiles close
// to each other, a few big points for the weather and thin lines for the measures.

private val Down = Color(0xFF7F95D1)

@Composable
internal fun isNothing() = LocalDesignStyle.current == DesignStyle.Nothing

/** Nothing Weather is grey rather than black: only this app's pages change, the rest of the design stays. */
@Composable
internal fun WeatherSurface(content: @Composable () -> Unit) {
    if (!isNothing()) {
        content()
        return
    }
    val base = MaterialTheme.colorScheme
    val scheme = if (base.background.luminance() < 0.5f) {
        val page = Color(0xFF1B1B1B)
        val card = Color(0xFF292929)
        base.copy(
            background = page, surface = page, surfaceContainer = card, surfaceContainerLow = card, surfaceContainerHigh = card,
            surfaceContainerHighest = Color(0xFF353535), outlineVariant = Color(0xFF3C3C3C),
        )
    } else base
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Box(Modifier.fillMaxSize().background(scheme.background)) { content() }
    }
}

// ── Points ──

/** Draws a glyph as big as it fits, in the middle. [grow] 0 to 1 makes it appear from the middle. */
internal fun DrawScope.dots(glyph: List<String>, ink: Color, grow: Float = 1f, finger: Offset? = null, press: Float = 0f) {
    val cols = glyph[0].length
    val rows = glyph.size
    val pitch = min(size.width / cols, size.height / rows)
    val left = (size.width - cols * pitch) / 2 + pitch / 2
    val top = (size.height - rows * pitch) / 2 + pitch / 2
    val reach = hypot(cols / 2f, rows / 2f)
    for (y in 0 until rows) for (x in 0 until cols) {
        if (glyph[y][x] != '#') continue
        val far = hypot(x - (cols - 1) / 2f, y - (rows - 1) / 2f) / reach
        // 450 ms in all, 120 ms for each point, later as it is farther
        val mine = ((grow * 450f - far * 330f) / 120f).coerceIn(0f, 1f)
        if (mine <= 0f) continue
        val at = Offset(left + x * pitch, top + y * pitch)
        val near = if (finger != null && press > 0f) (1f - (at - finger).getDistance() / (pitch * 3)).coerceAtLeast(0f) * press else 0f
        drawCircle(ink, pitch * 0.49f * mine * (1f - 0.45f * near), at)
    }
}

/** The big drawing of the weather of now. It falls, blinks and drifts, and gives way under the finger. */
@Composable
internal fun DotScene(sky: Sky, day: Boolean, loop: State<Float>, onTouch: () -> Unit, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val reduced = LocalReducedMotion.current
    val grow = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(sky, day, reduced) {
        if (reduced) grow.snapTo(1f) else {
            grow.snapTo(0f)
            grow.animateTo(1f, tween(450))
        }
    }
    val scope = rememberCoroutineScope()
    val press = remember { Animatable(0f) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val touch = if (reduced) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            finger = down.position
            onTouch()
            scope.launch { press.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 500f)) }
            do {
                val e = awaitPointerEvent()
                e.changes.firstOrNull()?.let { finger = it.position }
            } while (e.changes.any { it.pressed })
            scope.launch { press.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 120f)) }
        }
    }
    Canvas(modifier.then(touch)) {
        val t = loop.value
        // 40 s of loop: a step every 250 ms for what falls, every second for what blinks
        val frame = if (sky.fall != com.sanobld.suite.weather.data.Fall.None || sky.thunder) (t * 160).toInt() else (t * 40).toInt()
        val drift = if (sky.clouds >= 0.25f) sin(t * 2 * PI.toFloat() * 8) * 4.dp.toPx() else 0f
        val side = min(size.width, size.height)
        val inset = (size.width - side * 1.25f).coerceAtLeast(0f) / 2
        drawContext.transform.translate(drift, 0f)
        drawContext.transform.inset(inset, 0f, inset, 0f)
        dots(DotGlyphs.of(sky, day, frame), ink, grow.value, finger.copy(x = finger.x - inset - drift), press.value)
        drawContext.transform.inset(-inset, 0f, -inset, 0f)
        drawContext.transform.translate(-drift, 0f)
    }
}

// ── Now ──

/** The temperature in points on one side, the words on the other, and the drawing with room around it. */
@Composable
internal fun NothingHero(temp: String, unit: String, code: Int, day: Boolean, wind: Double, today: Day?, hour: Hour, units: Units, note: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
            // The number first in the tree: it is what is read first
            Text("$temp$unit", style = type.displayLarge.copy(fontSize = 56.sp, lineHeight = 62.sp), color = scheme.onSurface, maxLines = 1, softWrap = false)
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 6.dp), horizontalAlignment = Alignment.End) {
                Text(skyName(code, day), style = type.bodyLarge, color = scheme.onSurface, textAlign = TextAlign.End)
                if (today != null) {
                    val low = units.temp(minOf(today.min, hour.temp))
                    val high = units.temp(maxOf(today.max, hour.temp))
                    val spoken = tx("weather_high_low", mapOf("max" to high, "min" to low))
                    Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(16.dp), tint = Down)
                        Text(low, style = type.bodyLarge, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(16.dp), tint = scheme.tertiary)
                        Text(high, style = type.bodyLarge, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        SkyScene(code, day, wind, Modifier.fillMaxWidth().height(232.dp).padding(vertical = 40.dp))
        if (note.isNotEmpty()) Text(note, Modifier.fillMaxWidth().padding(bottom = 8.dp), style = type.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// ── Hours ──

private val Slot = 56.dp

/** Temperatures over small drawings, then a thin curve with a line down to each hour. */
@Composable
internal fun NothingHours(hours: List<Hour>, units: Units, now: Hour, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val list = remember(hours, now) { listOf(now.copy(time = hours[0].time, rainChance = hours[0].rainChance)) + hours.drop(1) }
    BlockCard(tx("weather_b_hourly"), null, flat = true, onClick = onOpen) {
        val scroll = rememberScrollState()
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.fillMaxWidth().mouseDragScroll(scroll).horizontalScroll(scroll).padding(horizontal = 8.dp)) {
                Canvas(Modifier.padding(top = 76.dp).size(Slot * list.size, 72.dp)) {
                    val lo = list.minOf { it.temp }
                    val room = maxOf(list.maxOf { it.temp } - lo, 4.0)
                    val step = Slot.toPx()
                    val points = list.mapIndexed { i, h -> Offset(step * (i + 0.5f), 4.dp.toPx() + (1f - ((h.temp - lo) / room).toFloat()) * 32.dp.toPx()) }
                    for (p in points) drawLine(scheme.onSurface.copy(alpha = 0.13f), Offset(p.x, p.y + 8.dp.toPx()), Offset(p.x, size.height), 1.dp.toPx())
                    val path = Path().apply {
                        moveTo(0f, points[0].y)
                        var last = Offset(0f, points[0].y)
                        for (p in points + Offset(size.width, points.last().y)) {
                            val mid = (last.x + p.x) / 2
                            cubicTo(mid, last.y, mid, p.y, p.x, p.y)
                            last = p
                        }
                    }
                    drawPath(path, scheme.onSurface.copy(alpha = 0.55f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
                Row {
                    list.forEachIndexed { i, h ->
                        val head = if (i == 0) tx("weather_now") else units.hour(h.time)
                        val rain = h.rainChance?.takeIf { it >= 10 }?.let { "$it %" }.orEmpty()
                        val spoken = "$head, ${skyName(h.code, h.day)}, ${units.temp(h.temp)}, ${tx("weather_h_rain")} ${h.rainChance ?: 0} %"
                        Column(Modifier.width(Slot).clearAndSetSemantics { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(units.temp(h.temp), style = type.bodyLarge, maxLines = 1, softWrap = false)
                            Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) { WeatherIcon(h.code, h.day, size = 22.dp, described = false) }
                            Text(rain, Modifier.height(18.dp), style = type.bodySmall, color = scheme.onSurface, maxLines = 1, softWrap = false)
                            Spacer(Modifier.height(78.dp))
                            Text(head, style = type.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

// ── Tiles ──

/** A square: the name, one line of value, and a line drawing of it. */
@Composable
private fun LineTile(title: String, line: String, onClick: (() -> Unit)? = null, art: DrawScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    M3PressCard(Modifier.fillMaxWidth().aspectRatio(1f), radius = 16.dp, padding = 0.dp, onClick = onClick) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Text(line, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2)
            Canvas(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) { art() }
        }
    }
}

/** A round tile with a number in points. */
@Composable
private fun RoundTile(spoken: String, color: Color, ink: Color, top: String, value: String, bottom: String, art: DrawScope.() -> Unit = {}) {
    val type = MaterialTheme.typography
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(color).clearAndSetSemantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) { art() }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
            if (top.isNotEmpty()) Text(top.uppercase(), style = type.labelMedium, color = ink, textAlign = TextAlign.Center, maxLines = 2)
            Text(value, style = type.displaySmall, color = ink, maxLines = 1, softWrap = false)
            if (bottom.isNotEmpty()) Text(bottom, style = type.labelMedium, color = ink, maxLines = 1)
        }
    }
}

@Composable
internal fun NothingTile(id: String, d: BlockData, onOpen: (() -> Unit)? = null): Boolean {
    val scheme = MaterialTheme.colorScheme
    val h = d.hour
    val u = d.units
    val ink = scheme.onSurface
    val faint = ink.copy(alpha = 0.2f)
    val red = scheme.tertiary
    when (id) {
        "feels" -> {
            val t = u.temp(h.feels ?: h.temp)
            // The one tile that is the other way round
            RoundTile("${tx("weather_b_feels")} $t", scheme.inverseSurface, scheme.inverseOnSurface, tx("weather_b_feels"), t, "")
        }
        "pressure" -> {
            val hpa = h.pressure ?: 0.0
            val later = d.forecast.hourAt(d.now + 3 * Forecast.HOUR_MS)?.pressure
            val trend = later?.let { tx(if (it - hpa > 1) "weather_rising" else if (it - hpa < -1) "weather_falling" else "weather_steady") }.orEmpty()
            val value = u.pressureValue(hpa)
            val at = ((hpa - 970) / 80).toFloat().coerceIn(0f, 1f)
            RoundTile("${tx("weather_b_pressure")} $value ${u.pressureUnit}, $trend", scheme.surfaceContainer, ink, "", value, u.pressureUnit) {
                val r = size.minDimension * 0.38f
                for (i in 0..4) drawCircle(faint, 2.dp.toPx(), center + polar(r, 180f + i * 45f))
                drawCircle(ink, 9.dp.toPx(), center + polar(r, 180f + at * 180f))
            }
        }
        "uv" -> {
            val uv = h.uv ?: 0.0
            val part = (uv / 11).toFloat().coerceIn(0f, 1f)
            LineTile(tx("weather_b_uv"), "${uv.roundToInt()} · ${tx("weather_uv_${uvLevel(uv)}")}") {
                val r = min(size.width * 0.34f, size.height * 0.46f)
                // A dome seen from the side: the lit ring stands higher as the sun burns more
                val base = center.y + r * 0.75f
                for (i in 0..5) {
                    val v = i / 5f
                    val half = r * cos(v * 1.35f)
                    ring(Offset(center.x, base - r * 1.5f * v), half, half * 0.34f, faint, 1.dp.toPx())
                }
                drawArc(faint, 180f, 180f, false, Offset(center.x - r, base - r * 1.7f), Size(r * 2, r * 2), style = Stroke(1.dp.toPx()))
                val half = r * cos(part * 1.2f)
                ring(Offset(center.x, base - r * 1.4f * part), half, half * 0.45f, ink, 1.6.dp.toPx())
            }
        }
        "air" -> airIndex(d)?.let { (index, level) ->
            LineTile(tx("weather_b_air"), "$index · ${tx("weather_air_$level")}", onOpen) {
                val cols = 12
                val rows = 7
                val pitch = size.width / cols
                val lit = ((level + 1) * cols + 3) / 6
                val top = (size.height - rows * pitch) / 2
                for (x in 0 until cols) for (y in 0 until rows) {
                    drawCircle(if (x < lit) ink else faint, 2.dp.toPx(), Offset(pitch * (x + 0.5f), top + pitch * (y + 0.5f) + if (x % 2 == 0) pitch / 2 else 0f))
                }
            }
        }
        "visibility" -> {
            val m = h.visibility ?: 0.0
            val word = tx(if (m < 1000) "weather_vis_fog" else if (m < 4000) "weather_vis_poor" else if (m < 10_000) "weather_vis_fair" else "weather_vis_good")
            val far = (m / 20_000).toFloat().coerceIn(0f, 1f)
            LineTile(tx("weather_b_visibility"), "${u.distanceValue(m)} ${u.distanceUnit} · $word") {
                val from = Offset(size.width * 0.04f, center.y)
                val long = size.width * 0.92f
                for (s in listOf(-15f, 15f)) drawLine(ink, from, from + polar(long, s), 1.2.dp.toPx())
                for (i in 1..4) {
                    val r = long * (0.2f + 0.19f * i)
                    val reached = far >= i / 4f - 0.01f
                    drawArc(if (reached) ink else faint, -15f, 30f, false, from - Offset(r, r), Size(r * 2, r * 2), style = Stroke(1.2.dp.toPx()))
                }
                val r = long * (0.15f + 0.8f * far)
                drawArc(red, -15f, 30f, false, from - Offset(r, r), Size(r * 2, r * 2), style = Stroke(2.dp.toPx()))
            }
        }
        "wind" -> {
            val v = h.wind ?: 0.0
            val from = h.windFrom
            val point = from?.let { compass(it) }.orEmpty()
            LineTile(tx("weather_b_wind"), "${u.windValue(v)} ${u.windUnit}" + if (point.isEmpty()) "" else " · $point") {
                val r = min(size.width, size.height) * 0.42f
                drawCircle(ink, r, style = Stroke(1.2.dp.toPx()))
                if (from != null) drawLine(red, center, center + polar(r, from.toFloat() - 90f), 1.6.dp.toPx(), StrokeCap.Round)
                drawCircle(red, 2.5.dp.toPx())
            }
        }
        "humidity" -> {
            val v = (h.humidity ?: 0.0)
            val dew = h.dewPoint?.let { " · " + tx("weather_dew", mapOf("t" to u.temp(it))) }.orEmpty()
            LineTile(tx("weather_b_humidity"), "${v.roundToInt()} %$dew") {
                val half = min(size.width * 0.25f, size.height * 0.38f)
                val tall = min(size.height * 0.8f, half * 2.2f)
                val top = center.y - tall / 2
                val bottom = center.y + tall / 2
                val flat = half * 0.3f
                val w = 1.2.dp.toPx()
                ring(Offset(center.x, top), half, flat, ink, w)
                for (s in listOf(-half, half)) drawLine(ink, Offset(center.x + s, top), Offset(center.x + s, bottom), w)
                drawArc(ink, 0f, 180f, false, Offset(center.x - half, bottom - flat), Size(half * 2, flat * 2), style = Stroke(w))
                val level = bottom - tall * (v / 100).toFloat().coerceIn(0f, 1f)
                ring(Offset(center.x, level), half, flat, ink.copy(alpha = 0.55f), w)
            }
        }
        "rain" -> {
            val next = d.forecast.nextHours(d.now, 24)
            LineTile(tx("weather_b_rain"), "${u.rainValue(d.forecast.today(d.now)?.rain ?: 0.0)} ${u.rainUnit} · ${tx("weather_rain_today")}") {
                val top = maxOf(next.maxOfOrNull { it.rain } ?: 0.0, 2.0)
                val step = size.width / next.size.coerceAtLeast(1)
                next.forEachIndexed { i, hour ->
                    val x = step * (i + 0.5f)
                    val y = size.height - 2.dp.toPx() - ((hour.rain / top).toFloat() * (size.height - 8.dp.toPx()))
                    drawLine(faint, Offset(x, size.height - 2.dp.toPx()), Offset(x, size.height - 8.dp.toPx()), 1.dp.toPx())
                    if (hour.rain > 0) drawLine(ink, Offset(x, size.height - 2.dp.toPx()), Offset(x, y), 2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        "sun" -> {
            val day = d.forecast.today(d.now)
            val rise = day?.sunrise ?: return false
            val set = day.sunset ?: return false
            val at = sunProgress(d.forecast.local(d.now), rise, set)
            val minutes = ((set.hour * 60 + set.minute) - (rise.hour * 60 + rise.minute) + if (set.date > rise.date) 24 * 60 else 0).coerceIn(0, 24 * 60)
            val length = tx("weather_daylight", mapOf("h" to (minutes / 60).toString(), "m" to (minutes % 60).toString().padStart(2, '0')))
            M3PressCard(Modifier.fillMaxWidth().aspectRatio(1f), radius = 16.dp, padding = 0.dp) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Text(tx("weather_b_sun"), style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    Text(length, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2)
                    Canvas(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
                        val rtl = layoutDirection == LayoutDirection.Rtl
                        // One wave: night, day above the horizon, night again
                        fun point(x: Float): Offset {
                            val y = center.y - size.height * 0.38f * cos((x - 0.5f) * 2 * PI.toFloat())
                            return Offset(size.width * (if (rtl) 1 - x else x), y)
                        }
                        val wave = Path().apply { for (i in 0..40) point(i / 40f).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                        drawPath(wave, ink, style = Stroke(1.2.dp.toPx()))
                        var x = 0f
                        while (x < size.width) {
                            drawLine(faint, Offset(x, center.y), Offset(x + 3.dp.toPx(), center.y), 1.dp.toPx())
                            x += 6.dp.toPx()
                        }
                        drawCircle(red, 6.dp.toPx(), point((0.25f + at * 0.5f).coerceIn(0f, 1f)))
                    }
                    Row {
                        Text(u.time(rise), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        Text(u.time(set), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
        else -> return false
    }
    return true
}

private fun polar(r: Float, degrees: Float): Offset = (degrees * PI.toFloat() / 180f).let { Offset(r * cos(it), r * sin(it)) }

private fun DrawScope.ring(at: Offset, half: Float, flat: Float, color: Color, width: Float) =
    drawOval(color, Offset(at.x - half, at.y - flat), Size(half * 2, flat * 2), style = Stroke(width))

/** Where the data comes from, at the foot of the page. */
@Composable
internal fun NothingSource() {
    Text(
        "WEATHER DATA BY OPEN-METEO.COM", Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
    )
}
