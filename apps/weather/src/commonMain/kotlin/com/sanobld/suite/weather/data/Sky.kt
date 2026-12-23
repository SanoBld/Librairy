package com.sanobld.suite.weather.data

import com.sanobld.suite.core.tx
import kotlinx.datetime.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos

/** What falls from the sky, and how it is drawn. */
enum class Fall { None, Rain, Snow, Sleet }

/**
 * A WMO weather code, ready to be drawn and named. Amounts go from 0 to 1.
 * [name] is the end of its text key ("weather_sky_rain").
 */
data class Sky(val name: String, val clouds: Float, val fall: Fall = Fall.None, val amount: Float = 0f, val fog: Boolean = false, val thunder: Boolean = false) {
    /** The sun or the moon shows. */
    val open: Boolean get() = clouds < 0.8f && !fog

    companion object {
        fun of(code: Int): Sky = when (code) {
            0 -> Sky("clear", 0f)
            1 -> Sky("mostly_clear", 0.25f)
            2 -> Sky("partly_cloudy", 0.55f)
            3 -> Sky("overcast", 1f)
            45, 48 -> Sky("fog", 0.8f, fog = true)
            51, 53, 55 -> Sky("drizzle", 0.85f, Fall.Rain, 0.25f)
            56, 57, 66, 67 -> Sky("freezing_rain", 1f, Fall.Sleet, 0.5f)
            61 -> Sky("rain_light", 0.85f, Fall.Rain, 0.35f)
            63 -> Sky("rain", 1f, Fall.Rain, 0.6f)
            65 -> Sky("rain_heavy", 1f, Fall.Rain, 1f)
            71 -> Sky("snow_light", 0.85f, Fall.Snow, 0.35f)
            73, 77 -> Sky("snow", 1f, Fall.Snow, 0.6f)
            75 -> Sky("snow_heavy", 1f, Fall.Snow, 1f)
            80, 81 -> Sky("showers", 0.7f, Fall.Rain, 0.5f)
            82 -> Sky("showers_heavy", 1f, Fall.Rain, 1f)
            85, 86 -> Sky("snow_showers", 0.7f, Fall.Snow, 0.6f)
            95, 97 -> Sky("thunder", 1f, Fall.Rain, 0.7f, thunder = true)
            96, 99 -> Sky("hail", 1f, Fall.Sleet, 0.9f, thunder = true)
            else -> Sky("overcast", 1f)
        }
    }
}

/** "Partly cloudy". By night a clear sky is not "sunny". */
fun skyName(code: Int, day: Boolean): String {
    val name = Sky.of(code).name
    return if (day && name == "clear") tx("weather_sky_sunny") else tx("weather_sky_$name")
}

/** Levels from 0 (best) to 5, for the quality of the air. */
fun europeanAirLevel(aqi: Double): Int = when {
    aqi <= 20 -> 0
    aqi <= 40 -> 1
    aqi <= 60 -> 2
    aqi <= 80 -> 3
    aqi <= 100 -> 4
    else -> 5
}

fun usAirLevel(aqi: Double): Int = when {
    aqi <= 50 -> 0
    aqi <= 100 -> 1
    aqi <= 150 -> 2
    aqi <= 200 -> 3
    aqi <= 300 -> 4
    else -> 5
}

/** 0 low, 1 moderate, 2 high, 3 very high, 4 extreme (scale of the World Health Organization). */
fun uvLevel(uv: Double): Int = when {
    uv < 2.5 -> 0
    uv < 5.5 -> 1
    uv < 7.5 -> 2
    uv < 10.5 -> 3
    else -> 4
}

/** 0 none, 1 low, 2 moderate, 3 high. A simple reading of the grains in the air, not a medical one. */
fun pollenLevel(grains: Double): Int = when {
    grains < 1 -> 0
    grains < 10 -> 1
    grains < 50 -> 2
    else -> 3
}

/** Days between two new moons. */
private const val MOON_DAYS = 29.530588853

/** Age of the moon from 0 (new) to 1 (new again), 0.5 is full. Right to about half a day. */
fun moonPhase(ms: Long): Double {
    // A new moon: 6 January 2000, 18:14 UTC
    val days = (ms - 947_182_440_000L) / 86_400_000.0
    return ((days / MOON_DAYS) % 1.0 + 1.0) % 1.0
}

/** Lit part of the disc, 0 to 1. */
fun moonLight(phase: Double): Double = (1 - cos(2 * PI * phase)) / 2

fun moonName(phase: Double): String = tx(
    "weather_moon_" + when (((phase * 8 + 0.5) % 8).toInt()) {
        0 -> "new"
        1 -> "wax_crescent"
        2 -> "first"
        3 -> "wax_gibbous"
        4 -> "full"
        5 -> "wan_gibbous"
        6 -> "last"
        else -> "wan_crescent"
    },
)

/** Days until the next full moon. */
fun daysToFullMoon(phase: Double): Int = kotlin.math.ceil(((0.5 - phase + 1) % 1.0) * MOON_DAYS).toInt()

/** Where the sun is between its rise (0) and its set (1). Outside of it by night. */
fun sunProgress(now: LocalDateTime, rise: LocalDateTime, set: LocalDateTime): Float {
    fun m(t: LocalDateTime) = t.hour * 60 + t.minute + (t.date.toEpochDays() - rise.date.toEpochDays()).toInt() * 1440
    return (m(now) - m(rise)).toFloat() / (m(set) - m(rise)).coerceAtLeast(1)
}
