package com.sanobld.suite.weather.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.weather.data.Forecast
import com.sanobld.suite.weather.data.compass
import com.sanobld.suite.weather.data.daysToFullMoon
import com.sanobld.suite.weather.data.europeanAirLevel
import com.sanobld.suite.weather.data.moonLight
import com.sanobld.suite.weather.data.moonName
import com.sanobld.suite.weather.data.moonPhase
import com.sanobld.suite.weather.data.sunProgress
import com.sanobld.suite.weather.data.usAirLevel
import com.sanobld.suite.weather.data.uvLevel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal val SmallBlocks = setOf("feels", "air", "wind", "humidity", "uv", "rain", "pressure", "visibility", "sun", "moon")

/** A service can leave out a value: no empty card then. */
internal fun hasBlock(id: String, d: BlockData): Boolean = when (id) {
    "feels" -> d.hour.feels != null
    "air" -> airIndex(d) != null
    "wind" -> d.hour.wind != null
    "humidity" -> d.hour.humidity != null
    "uv" -> d.hour.uv != null
    "pressure" -> d.hour.pressure != null
    "visibility" -> d.hour.visibility != null
    "sun" -> d.forecast.today(d.now)?.let { it.sunrise != null && it.sunset != null } == true
    else -> true
}

/** Index and level from 0 to 5: the American scale in the United States, the European one elsewhere. */
internal fun airIndex(d: BlockData): Pair<Int, Int>? {
    val a = d.forecast.saved.air?.current ?: return null
    return if (d.place.countryCode == "US") a.us?.let { it.roundToInt() to usAirLevel(it) } else a.european?.let { it.roundToInt() to europeanAirLevel(it) }
}

@Composable
internal fun SmallBlock(id: String, d: BlockData) {
    val nav = currentNav()
    val h = d.hour
    val u = d.units
    if (isNothing() && NothingTile(id, d, onOpen = if (id == "air") ({ nav.push("detail:air") { AirPage(it, d) } }) else null)) return
    when (id) {
        "feels" -> Tile(tx("weather_b_feels"), Icons.Rounded.Thermostat, u.temp(h.feels ?: h.temp), "", "") {}
        "air" -> airIndex(d)?.let { (index, level) ->
            Tile(tx("weather_b_air"), Icons.Rounded.Masks, index.toString(), "", tx("weather_air_$level"), onClick = { nav.push("detail:air") { AirPage(it, d) } }) { Meter((level + 0.5f) / 6) }
        }
        "wind" -> Tile(
            tx("weather_b_wind"), Icons.Rounded.Air, u.windValue(h.wind ?: 0.0), u.windUnit,
            listOfNotNull(h.windFrom?.let { tx("weather_wind_from", mapOf("d" to compass(it))) }, h.gusts?.let { tx("weather_gusts", mapOf("v" to u.windValue(it))) }).joinToString("\n"),
        ) { h.windFrom?.let { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CompassDial(it) } } }
        "humidity" -> Tile(
            tx("weather_b_humidity"), Icons.Rounded.Opacity, (h.humidity ?: 0.0).roundToInt().toString(), "%",
            h.dewPoint?.let { tx("weather_dew", mapOf("t" to u.temp(it))) }.orEmpty(),
        ) { Meter(((h.humidity ?: 0.0) / 100).toFloat()) }
        "uv" -> {
            val uv = h.uv ?: 0.0
            val max = d.forecast.today(d.now)?.uv
            Tile(
                tx("weather_b_uv"), Icons.Rounded.LightMode, uv.roundToInt().toString(), "",
                tx("weather_uv_${uvLevel(uv)}") + (max?.let { "\n" + tx("weather_uv_max", mapOf("v" to it.roundToInt().toString())) } ?: ""),
            ) { Meter((uv / 11).toFloat()) }
        }
        "rain" -> {
            val next = d.forecast.nextHours(d.now, 24).sumOf { it.rain }
            Tile(
                tx("weather_b_rain"), Icons.Rounded.Umbrella, u.rainValue(d.forecast.today(d.now)?.rain ?: 0.0), u.rainUnit,
                tx("weather_rain_today") + "\n" + tx("weather_rain_24h", mapOf("v" to "${u.rainValue(next)} ${u.rainUnit}")),
            ) {}
        }
        "pressure" -> {
            val hpa = h.pressure ?: 0.0
            // Compared with three hours later: that is what tells the weather to come
            val later = d.forecast.hourAt(d.now + 3 * Forecast.HOUR_MS)?.pressure
            val trend = later?.let { if (it - hpa > 1) "weather_rising" else if (it - hpa < -1) "weather_falling" else "weather_steady" }
            Tile(tx("weather_b_pressure"), Icons.Rounded.Compress, u.pressureValue(hpa), u.pressureUnit, trend?.let { tx(it) }.orEmpty()) { Meter(((hpa - 970) / 80).toFloat(), fill = false) }
        }
        "visibility" -> {
            val m = h.visibility ?: 0.0
            val word = if (m < 1000) "weather_vis_fog" else if (m < 4000) "weather_vis_poor" else if (m < 10_000) "weather_vis_fair" else "weather_vis_good"
            Tile(tx("weather_b_visibility"), Icons.Rounded.Visibility, u.distanceValue(m), u.distanceUnit, tx(word)) { Meter((m / 20_000).toFloat()) }
        }
        "sun" -> {
            val day = d.forecast.today(d.now)
            val rise = day?.sunrise
            val set = day?.sunset
            if (rise != null && set != null) {
                val at = sunProgress(d.forecast.local(d.now), rise, set)
                val up = at in 0f..1f
                val next = if (up || at > 1f) set else rise
                Tile(tx("weather_b_sun"), Icons.Rounded.WbTwilight, u.time(next), "", if (next === set) tx("weather_sunrise_at", mapOf("t" to u.time(rise))) else tx("weather_sunset_at", mapOf("t" to u.time(set))), lead = tx(if (next === set) "weather_sunset" else "weather_sunrise")) { SunArc(at) }
            }
        }
        "moon" -> {
            val phase = moonPhase(d.now)
            Tile(
                tx("weather_b_moon"), Icons.Rounded.Bedtime, (moonLight(phase) * 100).roundToInt().toString(), "%",
                moonName(phase) + "\n" + tx("weather_full_moon_in", mapOf("n" to daysToFullMoon(phase).toString())),
            ) { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MoonDisc(phase, d.place.lat < 0) } }
        }
    }
}

@Composable
private fun Tile(
    title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, unit: String, note: String,
    lead: String? = null, onClick: (() -> Unit)? = null, art: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    BlockCard(title, icon, Modifier.fillMaxHeight(), onClick = onClick) {
        Column(Modifier.fillMaxWidth()) {
            if (lead != null) Text(lead, style = type.bodySmall, color = scheme.onSurfaceVariant)
            // A long unit goes to the next line, in the languages that write it in full or with enlarged text
            Text(
                buildAnnotatedString {
                    append(value)
                    if (unit.isNotEmpty()) withStyle((if (nothing) type.labelMedium else type.titleMedium).toSpanStyle().copy(color = scheme.onSurfaceVariant)) { append(" $unit") }
                },
                style = if (nothing) type.headlineLarge else type.headlineMedium, maxLines = 2,
            )
            if (note.isNotEmpty()) Text(note, style = type.bodySmall, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            art()
        }
    }
}

/** Grows from zero the first time, then follows the value. */
@Composable
private fun grown(v: Float): Float {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { on = true }
    val still = LocalReducedMotion.current
    val a by animateFloatAsState(if (on || still) v.coerceIn(0f, 1f) else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "meter")
    return a.coerceIn(0f, 1f)
}

/** A bar that fills, or [fill] false a mark on a scale. Nothing: segments. */
@Composable
internal fun Meter(value: Float, fill: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val v = grown(value)
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val rtl = layoutDirection == LayoutDirection.Rtl
        if (nothing) {
            val n = 14
            val gap = 3.dp.toPx()
            val w = (size.width - gap * (n - 1)) / n
            val head = (v * n).toInt().coerceIn(0, n - 1)
            for (i in 0 until n) {
                val on = if (fill) v * n > i else i == head
                val x = (if (rtl) n - 1 - i else i) * (w + gap)
                drawRoundRect(if (on) scheme.onSurface else scheme.onSurface.copy(alpha = 0.13f), Offset(x, 0f), Size(w, size.height), CornerRadius(2.dp.toPx()))
            }
        } else {
            val h = 8.dp.toPx()
            val y = size.height / 2
            fun x(p: Float) = h / 2 + (size.width - h) * (if (rtl) 1 - p else p)
            drawLine(scheme.surfaceContainerHighest, Offset(x(0f), y), Offset(x(1f), y), h, StrokeCap.Round)
            if (fill && v > 0f) drawLine(scheme.primary, Offset(x(0f), y), Offset(x(v), y), h, StrokeCap.Round)
            if (!fill) drawCircle(scheme.primary, 6.dp.toPx(), Offset(x(v).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), y))
        }
    }
}

@Composable
private fun CompassDial(from: Double) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(64.dp)) {
            val r = size.minDimension / 2 - 3.dp.toPx()
            for (i in 0 until 24) {
                val a = (i * PI / 12).toFloat()
                val p = center + Offset(sin(a), -cos(a)) * r
                val main = i % 6 == 0
                drawCircle(if (main) scheme.onSurface else scheme.onSurface.copy(alpha = if (nothing) 0.25f else 0.2f), (if (main) 2.4f else 1.4f).dp.toPx(), p)
            }
        }
        WindArrow(from, 30)
    }
}

/** Path of the sun over the day, with where it is. */
@Composable
private fun SunArc(at: Float) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val p = grown(at.coerceIn(0f, 1f))
    Canvas(Modifier.fillMaxWidth().height(44.dp)) {
        val floor = size.height - 6.dp.toPx()
        val r = 6.dp.toPx()
        fun point(v: Float): Offset {
            val x = r + (size.width - 2 * r) * v
            return Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - x else x, floor - sin(PI * v).toFloat() * (floor - r))
        }
        val up = at in 0f..1f
        val n = 24
        if (nothing) {
            for (i in 0..n) drawCircle(scheme.onSurface.copy(alpha = if (up && i / n.toFloat() <= p) 1f else 0.2f), 1.8.dp.toPx(), point(i / n.toFloat()))
        } else {
            for (i in 0 until n) {
                val on = up && (i + 1) / n.toFloat() <= p
                drawLine(if (on) scheme.primary else scheme.surfaceContainerHighest, point(i / n.toFloat()), point((i + 1) / n.toFloat()), 4.dp.toPx(), StrokeCap.Round)
            }
        }
        drawLine(scheme.outlineVariant, Offset(0f, floor + 3.dp.toPx()), Offset(size.width, floor + 3.dp.toPx()), 1.dp.toPx())
        if (up) drawCircle(scheme.tertiary, r, point(p))
    }
}

/** The moon as it is tonight. It is lit from the other side in the southern half of the world. */
@Composable
private fun MoonDisc(phase: Double, south: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val lit = if (nothing) scheme.onSurface else scheme.tertiary
    val dark: Color = if (nothing) scheme.onSurface.copy(alpha = 0.13f) else scheme.surfaceContainerHighest
    Canvas(Modifier.size(56.dp)) {
        rotate(if (south) 180f else 0f) {
            val r = size.minDimension / 2
            // Edge of the light at the height y: an ellipse that goes from one side to the other
            val k = cos(2 * PI * phase).toFloat()
            val growing = phase < 0.5
            fun isLit(x: Float, half: Float) = if (growing) x > half * k else x < -half * k
            if (nothing) {
                val n = 11
                val pitch = size.width / n
                for (i in 0 until n) for (j in 0 until n) {
                    val x = (i + 0.5f) * pitch - r
                    val y = (j + 0.5f) * pitch - r
                    val half = kotlin.math.sqrt((r * r - y * y).coerceAtLeast(0f))
                    if (abs(x) > half) continue
                    drawCircle(if (isLit(x, half)) lit else dark, pitch * 0.36f, center + Offset(x, y))
                }
            } else {
                drawCircle(dark)
                val steps = 40
                val path = Path()
                for (i in 0..steps) {
                    val a = PI * i / steps
                    val y = -r * cos(a).toFloat()
                    val half = r * sin(a).toFloat()
                    val x = if (growing) half else -half
                    if (i == 0) path.moveTo(center.x + x, center.y + y) else path.lineTo(center.x + x, center.y + y)
                }
                for (i in steps downTo 0) {
                    val a = PI * i / steps
                    val half = r * sin(a).toFloat()
                    path.lineTo(center.x + (if (growing) half * k else -half * k), center.y - r * cos(a).toFloat())
                }
                path.close()
                drawPath(path, lit)
            }
        }
    }
}
