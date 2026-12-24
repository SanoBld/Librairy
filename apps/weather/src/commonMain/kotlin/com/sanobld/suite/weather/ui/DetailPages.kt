package com.sanobld.suite.weather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.core.tx
import com.sanobld.suite.weather.data.Hour
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Loader
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3SegmentTile
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingsNote
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.data.Day
import com.sanobld.suite.weather.data.Forecast
import com.sanobld.suite.weather.data.Place
import com.sanobld.suite.weather.data.Units
import com.sanobld.suite.weather.data.WeatherAlert
import com.sanobld.suite.weather.data.longDate
import com.sanobld.suite.weather.data.skyName
import com.sanobld.suite.weather.rememberUnits
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

@Composable
private fun DetailPage(title: String, nav: NavController, content: @Composable ColumnScope.() -> Unit) {
    WeatherSurface {
    PageScaffold(title, onBack = { nav.pop() }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(16.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
            )
        }
    }
    }
}

/** Two columns of a small table: a name and its value. */
@Composable
private fun Facts(rows: List<Pair<String, String>>) {
    Column {
        rows.forEachIndexed { i, (name, value) ->
            M3SegmentTile(i, rows.size) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun DayPage(nav: NavController, forecast: Forecast, day: Day, units: Units) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val hours = remember(forecast, day) { forecast.hours.filter { it.time.date == day.date } }
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    DetailPage(longDate(day.date), nav) {
        val words: @Composable (androidx.compose.ui.graphics.Color) -> Unit = { ink ->
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(units.temp(day.max), style = type.displayLarge.copy(fontSize = 72.sp, lineHeight = 76.sp), color = ink, maxLines = 1, softWrap = false)
                Text(units.temp(day.min), Modifier.padding(bottom = 8.dp), style = type.displaySmall, color = ink.copy(alpha = 0.65f), maxLines = 1, softWrap = false)
            }
            Text(skyName(day.code, true), style = type.headlineSmall, color = ink)
        }
        if (nothing) Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(scheme.surfaceContainer)) {
            SkyScene(day.code, true, day.wind ?: 0.0, Modifier.fillMaxWidth().height(160.dp).padding(8.dp))
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) { words(scheme.onSurface) }
        } else Box(Modifier.fillMaxWidth().heightIn(min = 240.dp).clip(MaterialTheme.shapes.extraLarge).background(scheme.primaryContainer)) {
            SkyScene(day.code, true, day.wind ?: 0.0, Modifier.matchParentSize())
            Column(Modifier.align(Alignment.BottomStart).padding(24.dp)) { words(scheme.onPrimaryContainer) }
        }
        if (hours.isNotEmpty()) BlockCard(tx("weather_b_hourly"), Icons.Rounded.Schedule, flat = true) { HourStrip(hours, units) }
        Facts(
            listOfNotNull(
                tx("weather_b_rain") to "${units.rainValue(day.rain)} ${units.rainUnit}",
                day.rainChance?.let { tx("weather_h_rain") to "$it %" },
                day.wind?.let { tx("weather_wind_max") to "${units.windValue(it)} ${units.windUnit}" },
                day.uv?.let { tx("weather_b_uv") to it.roundToInt().toString() },
                day.sunrise?.let { tx("weather_sunrise") to units.time(it) },
                day.sunset?.let { tx("weather_sunset") to units.time(it) },
            ),
        )
    }
}

/** The hours with the choice of what to draw, in the Nothing design. */
@Composable
internal fun HoursPage(nav: NavController, hours: List<Hour>, units: Units) {
    DetailPage(tx("weather_b_hourly"), nav) {
        BlockCard(tx("weather_b_hourly"), Icons.Rounded.Schedule, flat = true) { HourStrip(hours, units) }
    }
}

@Composable
internal fun AlertPage(nav: NavController, place: Place, forecast: Forecast, first: WeatherAlert) {
    var alert by remember { mutableStateOf(first) }
    var busy by remember { mutableStateOf(first.text.isEmpty() && first.detail.isNotEmpty()) }
    val units = rememberUnits()
    val now = minuteNow()
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    LaunchedEffect(Unit) {
        if (busy) try {
            alert = Weather.repository.openAlert(place.id, first)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The short version stays on screen, with the link to the service
        }
        busy = false
    }
    DetailPage(alertName(alert), nav) {
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(alertColor(alert.level)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val ink = if (alert.level == 3) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
            Icon(alertIcon(alert.kind), null, tint = ink)
            Text(alertLevel(alert.level), style = type.headlineSmall, color = ink)
            Text(span(forecast, alert, now, units), style = type.bodyLarge, color = ink)
            Text(alert.area, style = type.bodyMedium, color = ink)
        }
        if (busy) M3Loader(Modifier.fillMaxWidth().height(96.dp))
        // The words of the service, as it wrote them
        if (!busy) Text(alert.title, style = type.titleMedium)
        if (alert.text.isNotEmpty()) Text(alert.text, style = type.bodyLarge)
        if (alert.advice.isNotEmpty()) {
            Text(tx("weather_advice"), style = type.titleSmall, color = scheme.primary, fontWeight = FontWeight.Medium)
            Text(alert.advice, style = type.bodyLarge)
        }
        M3LabelButton(alert.source, { M3Overlay.openUrl(alert.web) }, kind = M3ButtonKind.Tonal, icon = Icons.AutoMirrored.Rounded.OpenInNew)
        val sent = forecast.local(alert.issued * 1000)
        SettingsNote(
            Icons.Rounded.Info,
            tx("weather_alert_sent", mapOf("t" to "${longDate(sent.date)}, ${units.time(sent)}")) + "\n" +
                tx(if (place.countryCode == "US") "weather_alert_note_us" else "weather_alert_note"),
            tone = 1,
        )
    }
}

@Composable
internal fun AirPage(nav: NavController, d: BlockData) {
    val air = d.forecast.saved.air?.current ?: return
    val type = MaterialTheme.typography
    DetailPage(tx("weather_b_air"), nav) {
        airIndex(d)?.let { (index, level) ->
            BlockCard(tx(if (d.place.countryCode == "US") "weather_air_us" else "weather_air_eu"), Icons.Rounded.Masks) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(index.toString(), style = type.displayLarge)
                    Text(tx("weather_air_$level"), style = type.headlineSmall)
                    Text(tx("weather_air_advice_$level"), style = type.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Meter((level + 0.5f) / 6)
                }
            }
        }
        fun amount(v: Double?) = v?.let { "${Units.number(it, if (it < 10) 1 else 0)} µg/m³" }
        Facts(
            listOfNotNull(
                amount(air.pm25)?.let { tx("weather_pm25") to it }, amount(air.pm10)?.let { tx("weather_pm10") to it }, amount(air.ozone)?.let { tx("weather_ozone") to it },
                amount(air.no2)?.let { tx("weather_no2") to it }, amount(air.so2)?.let { tx("weather_so2") to it },
            ),
        )
        SettingsNote(Icons.Rounded.Info, tx("weather_air_source"), tone = 1)
    }
}
