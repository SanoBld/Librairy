package com.sanobld.suite.weather.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Flood
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3FilterGroup
import com.sanobld.suite.ui.components.M3PressCard
import com.sanobld.suite.ui.components.mouseDragScroll
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNoAnimations
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.m3Clickable
import com.sanobld.suite.weather.data.AlertKind
import com.sanobld.suite.weather.data.Day
import com.sanobld.suite.weather.data.Forecast
import com.sanobld.suite.weather.data.Hour
import com.sanobld.suite.weather.data.Place
import com.sanobld.suite.weather.data.Units
import com.sanobld.suite.weather.data.WeatherAlert
import com.sanobld.suite.weather.data.compass
import com.sanobld.suite.weather.data.longDate
import com.sanobld.suite.weather.data.pollenLevel
import com.sanobld.suite.weather.data.skyName
import com.sanobld.suite.weather.data.weekday
import com.sanobld.suite.weather.map.MapView
import com.sanobld.suite.weather.map.RadarMap
import com.sanobld.suite.weather.map.RadarTiles
import com.sanobld.suite.weather.map.rememberRadarFrames

internal val WideBlocks = setOf("hourly", "daily", "radar", "pollen")

/** Card of one block: an icon, a small title, then its content. */
@Composable
internal fun BlockCard(
    title: String, icon: ImageVector?, modifier: Modifier = Modifier, flat: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    M3PressCard(modifier, radius = if (nothing) 16.dp else 28.dp, padding = 0.dp, onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!nothing && icon != null) Icon(icon, null, Modifier.size(18.dp), tint = scheme.primary)
                Text(
                    title, Modifier.weight(1f),
                    style = if (nothing) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    color = if (nothing) scheme.onSurface else scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (nothing && onClick != null) Icon(Icons.Rounded.ArrowOutward, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Box(if (flat) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { content() }
        }
    }
}

@Composable
internal fun WideBlock(id: String, d: BlockData) {
    when (id) {
        "hourly" -> {
            val hours = remember(d.forecast, d.now) { d.forecast.nextHours(d.now, 48) }
            val nav = currentNav()
            if (!isNothing()) BlockCard(tx("weather_b_hourly"), Icons.Rounded.Schedule, flat = true) { HourStrip(hours, d.units, d.hour) }
            // The page behind keeps the choice between temperature, rain and wind
            else if (hours.isNotEmpty()) NothingHours(hours, d.units, d.hour) { nav.push("detail:hours") { HoursPage(it, hours, d.units) } }
        }
        "daily" -> DailyBlock(d)
        "radar" -> RadarBlock(d.place)
        "pollen" -> PollenBlock(d)
    }
}

// ── Hours ──

private val ColumnWidth = 60.dp
private val CurveHeight = 72.dp

/** Hours side by side with a curve: temperature, chance of rain or wind. [now] takes the first place when given. */
@Composable
internal fun HourStrip(hours: List<Hour>, units: Units, now: Hour? = null) {
    if (hours.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    var mode by rememberSaveable { mutableStateOf("temp") }
    val list = remember(hours, now) { if (now == null) hours else listOf(now.copy(time = hours[0].time, rainChance = hours[0].rainChance)) + hours.drop(1) }
    val values = remember(list, mode) {
        when (mode) {
            "rain" -> list.map { (it.rainChance ?: 0) / 100f }
            "wind" -> list.map { (it.wind ?: 0.0).toFloat() }.let { v -> val top = maxOf(v.max(), 20f); v.map { it / top } }
            else -> list.map { it.temp.toFloat() }.let { v -> val lo = v.min(); val room = maxOf(v.max() - lo, 4f); v.map { 0.12f + 0.88f * (it - lo) / room } }
        }
    }
    // From one curve to the next: every point slides to its new height, from where it is
    val step = remember { Animatable(1f) }
    val from = remember { mutableStateOf(values) }
    val target = remember { mutableStateOf(values) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val none = LocalNoAnimations.current
    LaunchedEffect(values) {
        if (target.value == values) return@LaunchedEffect
        val p = step.value
        val old = from.value
        val aim = target.value
        from.value = List(values.size) { i -> val a = old.getOrElse(i) { 0f }; a + ((aim.getOrElse(i) { 0f }) - a) * p }
        target.value = values
        step.snapTo(0f)
        if (none) step.snapTo(1f) else step.animateTo(1f, spec)
    }
    Column {
        M3FilterGroup(
            listOf("temp", "rain", "wind"), mode, { mode = it }, { tx("weather_h_$it") },
            Modifier.padding(bottom = 12.dp),
        )
        val scroll = rememberScrollState()
        // Time goes from left to right in every language here, so the curve and its hours stay together
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.fillMaxWidth().mouseDragScroll(scroll).horizontalScroll(scroll).padding(horizontal = 8.dp)) {
                Canvas(Modifier.padding(top = 88.dp).size(ColumnWidth * list.size, CurveHeight)) {
                    val a = from.value
                    val b = target.value
                    val p = step.value
                    val now = List(list.size) { i -> val s = a.getOrElse(i) { 0f }; (s + (b.getOrElse(i) { 0f } - s) * p) }
                    if (nothing) dotColumns(now, ColumnWidth.toPx(), scheme.onSurface, scheme.tertiary)
                    else softCurve(now, ColumnWidth.toPx(), scheme.primary, scheme.surfaceContainer, scheme.tertiary)
                }
                Row {
                    list.forEachIndexed { i, h -> HourColumn(h, i == 0 && now != null, i > 0 && h.time.hour == 0, mode, units) }
                }
            }
        }
    }
}

@Composable
private fun HourColumn(h: Hour, now: Boolean, newDay: Boolean, mode: String, units: Units) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val head = if (now) tx("weather_now") else if (newDay) com.sanobld.suite.weather.data.weekdayShort(h.time.date) else units.hour(h.time)
    val value = when (mode) {
        "rain" -> "${h.rainChance ?: 0} %"
        "wind" -> units.windValue(h.wind ?: 0.0)
        else -> units.temp(h.temp)
    }
    val rain = tx("weather_h_rain")
    val spoken = "$head, ${skyName(h.code, h.day)}, ${units.temp(h.temp)}, $rain ${h.rainChance ?: 0} %, ${units.windValue(h.wind ?: 0.0)} ${units.windUnit}"
    Column(
        Modifier.width(ColumnWidth).clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(head, style = type.labelMedium, color = if (now || newDay) scheme.onSurface else scheme.onSurfaceVariant, fontWeight = if (now || newDay) FontWeight.Bold else null, maxLines = 1, softWrap = false)
        Box(Modifier.height(64.dp), contentAlignment = Alignment.Center) {
            if (mode == "wind" && h.windFrom != null) WindArrow(h.windFrom, 26) else WeatherIcon(h.code, h.day, size = 32.dp, described = false)
        }
        // Room of the curve, drawn under all the columns at once
        Spacer(Modifier.height(CurveHeight + 12.dp))
        Text(value, style = type.titleSmall, maxLines = 1, softWrap = false)
        Text(
            when (mode) {
                "rain" -> if (h.rain >= 0.1) "${units.rainValue(h.rain)} ${units.rainUnit}" else ""
                "wind" -> units.windUnit
                else -> h.rainChance?.takeIf { it >= 10 }?.let { "$it %" }.orEmpty()
            },
            style = type.labelSmall, color = if (LocalDesignStyle.current == DesignStyle.Nothing) scheme.onSurfaceVariant else scheme.primary, maxLines = 1, softWrap = false,
        )
    }
}

/** Points where the wind goes to. */
@Composable
internal fun WindArrow(from: Double, size: Int, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val line = LocalDesignStyle.current == DesignStyle.Nothing
    Canvas(modifier.size(size.dp).rotate((from + 180).toFloat())) {
        val w = this.size.width
        val p = Path().apply {
            moveTo(w * 0.5f, w * 0.08f)
            lineTo(w * 0.82f, w * 0.88f)
            lineTo(w * 0.5f, w * 0.7f)
            lineTo(w * 0.18f, w * 0.88f)
            close()
        }
        if (line) drawPath(p, color, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round)) else drawPath(p, color)
    }
}

/** Material You: one soft line with its shade. */
private fun DrawScope.softCurve(v: List<Float>, step: Float, color: Color, back: Color, mark: Color) {
    val pad = 8.dp.toPx()
    fun at(i: Int) = Offset(step * (i + 0.5f), pad + (1 - v[i]) * (size.height - 2 * pad))
    val line = Path().apply {
        moveTo(at(0).x, at(0).y)
        for (i in 1 until v.size) {
            val a = at(i - 1)
            val b = at(i)
            val mid = (a.x + b.x) / 2
            cubicTo(mid, a.y, mid, b.y, b.x, b.y)
        }
    }
    val area = Path().apply {
        addPath(line)
        lineTo(at(v.lastIndex).x, size.height)
        lineTo(at(0).x, size.height)
        close()
    }
    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f))))
    drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(back, 8.dp.toPx(), at(0))
    drawCircle(mark, 5.dp.toPx(), at(0))
}

/** Nothing: columns of points, the first one in red. */
private fun DrawScope.dotColumns(v: List<Float>, step: Float, ink: Color, now: Color) {
    val n = 9
    val pitch = size.height / n
    v.forEachIndexed { i, x ->
        val lit = x.coerceIn(0f, 1f) * n
        for (k in 0 until n) {
            // The top point grows in, so the change of a value is seen point by point
            val on = (lit - k).coerceIn(0f, 1f)
            val c = Offset(step * (i + 0.5f), size.height - pitch * (k + 0.5f))
            drawCircle(ink.copy(alpha = 0.13f), pitch * 0.25f, c)
            if (on > 0f) drawCircle(if (i == 0) now else ink, pitch * 0.35f * on, c)
        }
    }
}

// ── Days ──

@Composable
private fun DailyBlock(d: BlockData) {
    val nav = currentNav()
    val days = remember(d.forecast, d.now) { d.forecast.nextDays(d.now) }
    if (days.isEmpty()) return
    var all by rememberSaveable { mutableStateOf(false) }
    val shown = if (all) days else days.take(10)
    val low = shown.minOf { it.min }
    val high = shown.maxOf { it.max }
    BlockCard(tx("weather_b_daily"), Icons.Rounded.CalendarMonth, flat = true) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            shown.forEachIndexed { i, day ->
                DayRow(day, i == 0, if (i == 0) d.hour.temp else null, low, high, d.units) {
                    nav.push("detail:day:${day.date}") { DayPage(it, d.forecast, day, d.units) }
                }
            }
            if (days.size > 10) {
                Text(
                    tx(if (all) "weather_less_days" else "weather_more_days"),
                    Modifier.fillMaxWidth().m3Clickable(onClick = { all = !all }).padding(14.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun DayRow(day: Day, today: Boolean, temp: Double?, low: Double, high: Double, units: Units, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).m3Clickable(onClick = onClick, captureOrigin = true).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (today) tx("weather_today") else weekday(day.date), Modifier.weight(1f), style = type.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text((day.rainChance ?: 0).let { if (it >= 10) "$it %" else "" }, Modifier.padding(horizontal = 6.dp), style = type.labelMedium, color = if (LocalDesignStyle.current == DesignStyle.Nothing) scheme.onSurfaceVariant else scheme.primary, maxLines = 1)
        WeatherIcon(day.code, true, size = 28.dp)
        Text(units.temp(day.min), Modifier.width(44.dp), style = type.bodyLarge, color = scheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
        TempBar(day.min, day.max, temp, low, high, Modifier.padding(horizontal = 10.dp).weight(1f))
        Text(units.temp(day.max), Modifier.width(38.dp), style = type.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

/** From the coldest to the warmest of the day, on the scale of the whole list. */
@Composable
private fun TempBar(min: Double, max: Double, now: Double?, low: Double, high: Double, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val room = (high - low).coerceAtLeast(1.0)
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val a = ((min - low) / room).toFloat() * size.width
        val b = ((max - low) / room).toFloat() * size.width
        val n = now?.let { ((it.coerceIn(low, high) - low) / room).toFloat() * size.width }
        val rtl = layoutDirection == LayoutDirection.Rtl
        fun x(v: Float) = if (rtl) size.width - v else v
        if (nothing) {
            val y = size.height / 2
            drawLine(scheme.onSurface.copy(alpha = 0.2f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
            drawLine(scheme.onSurface, Offset(x(a), y), Offset(x(b), y), 2.dp.toPx(), StrokeCap.Round)
            if (n != null) drawLine(scheme.tertiary, Offset(x(n), 0f), Offset(x(n), size.height), 2.dp.toPx())
        } else {
            val h = 8.dp.toPx()
            val top = (size.height - h) / 2
            drawRoundRect(scheme.surfaceContainerHighest, Offset(0f, top), Size(size.width, h), CornerRadius(h))
            val w = (b - a).coerceAtLeast(h)
            val left = if (rtl) size.width - a - w else a.coerceAtMost(size.width - w)
            val colors = listOf(scheme.secondary, scheme.primary).let { if (rtl) it.reversed() else it }
            drawRoundRect(Brush.horizontalGradient(colors, left, left + w), Offset(left, top), Size(w, h), CornerRadius(h))
            if (n != null) {
                val c = Offset(x(n.coerceIn(h / 2, size.width - h / 2)), size.height / 2)
                drawCircle(scheme.surfaceContainer, 5.dp.toPx(), c)
                drawCircle(scheme.tertiary, 3.5.dp.toPx(), c)
            }
        }
    }
}

// ── Rain of the next hours ──

@Composable
internal fun RainSoonCard(rain: List<Pair<Int, Double>>, units: Units) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val first = rain.first { it.second >= 0.1 }.first
    val stop = rain.lastOrNull { it.second >= 0.1 }?.first?.plus(15) ?: 0
    val title = when {
        first > 5 -> tx("weather_rain_in", mapOf("n" to first.toString()))
        stop < 105 -> tx("weather_rain_until", mapOf("n" to stop.toString()))
        else -> tx("weather_rain_goes_on")
    }
    M3PressCard(color = if (nothing) scheme.surfaceContainer else scheme.secondaryContainer, radius = if (nothing) 16.dp else 28.dp) {
        val ink = if (nothing) scheme.onSurface else scheme.onSecondaryContainer
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Umbrella, null, tint = ink)
                Text(title, style = MaterialTheme.typography.titleMedium, color = ink)
            }
            val top = maxOf(rain.maxOf { it.second }, 1.0)
            Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(48.dp)) {
                val step = size.width / rain.size
                rain.forEachIndexed { i, (_, mm) ->
                    val slot = if (layoutDirection == LayoutDirection.Rtl) rain.size - 1 - i else i
                    val part = (mm / top).toFloat()
                    if (nothing) {
                        val pitch = 8.dp.toPx()
                        val n = (size.height / pitch).toInt()
                        for (k in 0 until n) drawCircle(ink.copy(alpha = if (part * n > k && mm > 0) 1f else 0.13f), 2.5.dp.toPx(), Offset(step * (slot + 0.5f), size.height - pitch * (k + 0.5f)))
                    } else {
                        val h = maxOf(size.height * part, 4.dp.toPx())
                        val w = (step * 0.7f).coerceAtMost(28.dp.toPx())
                        drawRoundRect(ink.copy(alpha = if (mm > 0) 0.85f else 0.25f), Offset(step * (slot + 0.5f) - w / 2, size.height - h), Size(w, h), CornerRadius(8.dp.toPx()))
                    }
                }
            }
            Row(Modifier.padding(top = 6.dp)) {
                Text(tx("weather_now"), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = ink)
                Text(tx("weather_in_two_hours"), style = MaterialTheme.typography.labelMedium, color = ink)
            }
        }
    }
}

// ── Warnings ──

internal fun alertIcon(kind: AlertKind): ImageVector = when (kind) {
    AlertKind.Wind -> Icons.Rounded.Air
    AlertKind.Snow, AlertKind.Cold -> Icons.Rounded.AcUnit
    AlertKind.Thunder -> Icons.Rounded.Thunderstorm
    AlertKind.Heat -> Icons.Rounded.Thermostat
    AlertKind.Coast -> Icons.Rounded.Water
    AlertKind.Fire -> Icons.Rounded.LocalFireDepartment
    AlertKind.Avalanche -> Icons.Rounded.Landscape
    AlertKind.Rain -> Icons.Rounded.WaterDrop
    AlertKind.Flood -> Icons.Rounded.Flood
    AlertKind.Fog, AlertKind.Other -> Icons.Rounded.WarningAmber
}

internal fun alertName(a: WeatherAlert): String = tx("weather_al_${a.kind.name.lowercase()}")

internal fun alertLevel(level: Int): String = tx("weather_level_$level")

/**
 * The colours of the levels are the ones people know from their weather service: they carry the meaning, so they
 * do not follow the theme. The level is also written.
 */
internal fun alertColor(level: Int): Color = when (level) {
    3 -> Color(0xFFD32F2F)
    2 -> Color(0xFFF57C00)
    else -> Color(0xFFFBC02D)
}

internal fun span(forecast: Forecast, a: WeatherAlert, now: Long, units: Units): String {
    fun at(s: Long) = forecast.local(s * 1000).let { t -> "${if (t.date == forecast.local(now).date) tx("weather_today") else weekday(t.date)} ${units.time(t)}" }
    return if (a.start * 1000 <= now) tx("weather_until", mapOf("t" to at(a.end))) else tx("weather_from_to", mapOf("a" to at(a.start), "b" to at(a.end)))
}

@Composable
internal fun AlertCard(place: Place, forecast: Forecast, a: WeatherAlert) {
    val nav = currentNav()
    val scheme = MaterialTheme.colorScheme
    val units = com.sanobld.suite.weather.rememberUnits()
    val now = minuteNow()
    M3PressCard(color = scheme.surfaceContainerHigh, radius = if (LocalDesignStyle.current == DesignStyle.Nothing) 16.dp else 24.dp, onClick = { nav.push("detail:alert:${a.id}") { AlertPage(it, place, forecast, a) } }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(44.dp).background(alertColor(a.level), RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                Icon(alertIcon(a.kind), null, tint = if (a.level == 3) Color.White else Color.Black)
            }
            Column(Modifier.weight(1f)) {
                Text(alertName(a), style = MaterialTheme.typography.titleMedium)
                Text("${alertLevel(a.level)} · ${span(forecast, a, now, units)}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
        }
    }
}

// ── Rain map ──

@Composable
private fun RadarBlock(place: Place) {
    val nav = currentNav()
    val (frames, _) = rememberRadarFrames()
    val view = remember(place.id, place.lat, place.lon) { MapView(place.lat, place.lon, 5.4) }
    val tiles = remember { RadarTiles() }
    val about = tx("weather_map_a11y")
    BlockCard(tx("weather_b_radar"), Icons.Rounded.Radar, onClick = { nav.selectTab(TAB_MAP) }) {
        RadarMap(
            view, tiles, frames?.lastOrNull(), place.lat to place.lon,
            Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(18.dp)).semantics { contentDescription = about }, interactive = false,
        )
    }
}

// ── Pollens ──

@Composable
private fun PollenBlock(d: BlockData) {
    val list = remember(d.forecast, d.now) { d.forecast.pollens(d.now) }
    if (list.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    BlockCard(tx("weather_b_pollen"), Icons.Rounded.Grass) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (p in list) {
                val level = pollenLevel(p.grains)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tx("weather_p_${p.key}"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(tx("weather_pollen_$level"), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    LevelDots(level, 3)
                }
            }
        }
    }
}

@Composable
internal fun LevelDots(level: Int, of: Int) {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 1..of) Spacer(Modifier.size(9.dp).background(if (i <= level) scheme.primary else scheme.outlineVariant, RoundedCornerShape(50)))
    }
}
