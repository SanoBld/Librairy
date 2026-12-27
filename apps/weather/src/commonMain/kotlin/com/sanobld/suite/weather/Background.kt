package com.sanobld.suite.weather

import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.weather.data.Forecast
import com.sanobld.suite.weather.data.Place
import com.sanobld.suite.weather.data.Sky
import com.sanobld.suite.weather.data.Units
import com.sanobld.suite.weather.data.WeatherPrefs
import com.sanobld.suite.weather.data.skyName
import com.sanobld.suite.weather.map.placeName
import com.sanobld.suite.weather.ui.alertName
import com.sanobld.suite.weather.ui.alertLevel
import com.sanobld.suite.weather.ui.span

// What the widget and the notifications say. The system side of it is in the Android app.

/** One line of weather for the home screen. */
class Glance(val place: String, val temp: String, val sky: String, val range: String, val kind: Sky, val day: Boolean)

fun glance(place: Place, forecast: Forecast, now: Long, units: Units): Glance? {
    val hour = forecast.now(now) ?: return null
    val range = forecast.today(now)?.let { tx("weather_high_low", mapOf("max" to units.temp(maxOf(it.max, hour.temp)), "min" to units.temp(minOf(it.min, hour.temp)))) }
    return Glance(placeName(place), units.temp(hour.temp), skyName(hour.code, hour.day), range.orEmpty(), Sky.of(hour.code), hour.day)
}

class Notice(val key: String, val rain: Boolean, val title: String, val text: String, val morning: Boolean = false)

/** The hours of the place during which the day is announced. The system may wake us up late: hence a whole morning. */
private val MORNING = 6..11

/** The same rain moves by a few minutes at each update: after one notification about rain, silence for a while. */
private const val RAIN_QUIET_MS = 3 * Forecast.HOUR_MS
private const val KEPT = 40

/**
 * What is new enough to be told, and the list to remember so that it is told once.
 * [told] holds the ids of the warnings, and "rain@time" for the last rain.
 */
fun newNotices(place: Place, forecast: Forecast, now: Long, units: Units, told: List<String>, alerts: Boolean, rain: Boolean, morning: Boolean = false): Pair<List<Notice>, List<String>> {
    val out = ArrayList<Notice>()
    val keep = told.toMutableList()
    if (alerts) for (a in forecast.alerts(now)) {
        val key = "${place.id}:${a.id}:${a.level}"
        if (key in keep) continue
        keep += key
        out += Notice(key, false, "${alertName(a)} · ${placeName(place)}", "${alertLevel(a.level)} · ${span(forecast, a, now, units)}")
    }
    if (rain) {
        val soon = forecast.rainSoon(now)
        val first = soon.firstOrNull { it.second >= 0.1 }?.first
        // Only the rain to come: when it already rains, there is nothing to warn about
        val last = keep.lastOrNull { it.startsWith("rain@") }?.removePrefix("rain@")?.toLongOrNull()
        if (first != null && first > 5 && (last == null || now - last !in 0 until RAIN_QUIET_MS)) {
            keep.removeAll { it.startsWith("rain@") }
            keep += "rain@$now"
            out += Notice("rain", true, placeName(place), tx("weather_rain_in", mapOf("n" to first.toString())))
        }
    }
    if (morning) {
        val local = Instant.fromEpochMilliseconds(now).toLocalDateTime(forecast.zone)
        val key = "morning@${local.date}"
        val today = forecast.today(now)
        if (today != null && local.hour in MORNING && key !in keep) {
            keep.removeAll { it.startsWith("morning@") }
            keep += key
            val range = tx("weather_high_low", mapOf("max" to units.temp(today.max), "min" to units.temp(today.min)))
            val wet = today.rainChance?.let { tx("weather_morning_rain", mapOf("n" to it.toString())) }
            out += Notice("morning", false, "${skyName(today.code, true)} · ${placeName(place)}", listOfNotNull(range, wet).joinToString(" · "), morning = true)
        }
    }
    return out to keep.takeLast(KEPT)
}

fun nothingDesign(): Boolean = SuiteContainer.instance.settings.get(Prefs.designStyle) == DesignStyle.Nothing.key

/** Is there a reason to update while the app is closed? Widgets are counted by the caller. */
fun wantsNotices(): Boolean = SuiteContainer.instance.settings.let { it.get(WeatherPrefs.notifyAlerts) || it.get(WeatherPrefs.notifyRain) || it.get(WeatherPrefs.notifyMorning) }
