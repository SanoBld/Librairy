package com.sanobld.suite.weather.data

import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.ListPref
import com.sanobld.suite.data.StringPref

/** Settings of this app. The common ones are in the base. */
object WeatherPrefs {
    val places = StringPref("weather_places", "[]")
    val selected = StringPref("weather_selected")

    val temp = StringPref("weather_unit_temp", "c")       // c | f
    val wind = StringPref("weather_unit_wind", "kmh")     // kmh | ms | mph | kn | bft
    val rain = StringPref("weather_unit_rain", "mm")      // mm | in
    val pressure = StringPref("weather_unit_pressure", "hpa") // hpa | inhg | mmhg
    val distance = StringPref("weather_unit_distance", "km")  // km | mi

    /** Blocks of the forecast, in order. A block that is not listed is hidden. */
    val blocks = ListPref("weather_blocks", DefaultBlocks)
    /** The sky moves behind the temperature. */
    val animatedSky = BoolPref("weather_animated_sky", true)
    /** Light taps with the rain and the thunder when the sky is touched. */
    val skyHaptics = BoolPref("weather_sky_haptics", true)

    val notifyAlerts = BoolPref("weather_notify_alerts", false)
    val notifyRain = BoolPref("weather_notify_rain", false)
    /** Warnings and rains already announced, so each one is told once. */
    /** Today's weather, once each morning. */
    val notifyMorning = BoolPref("weather_notify_morning", false)
    val notified = ListPref("weather_notified")
}

val DefaultBlocks = listOf("hourly", "daily", "radar", "feels", "uv", "air", "visibility", "wind", "humidity", "pressure", "sun", "rain", "moon", "pollen")
