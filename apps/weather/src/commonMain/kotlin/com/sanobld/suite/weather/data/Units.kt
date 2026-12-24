package com.sanobld.suite.weather.data

import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.fixed
import com.sanobld.suite.core.tx
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.math.pow
import kotlin.math.roundToInt

/** Units the person chose. Everything is kept in °C, km/h, mm, hPa and metres. */
data class Units(
    val temp: String = "c",
    val wind: String = "kmh",
    val rain: String = "mm",
    val pressure: String = "hpa",
    val distance: String = "km",
    val hour12: Boolean = false,
) {
    fun degrees(c: Double): Int = (if (temp == "f") c * 9 / 5 + 32 else c).let { if (it.isNaN()) 0 else it.roundToInt() }

    /** "21°". */
    fun temp(c: Double): String = "${minus(degrees(c))}°"

    fun windValue(kmh: Double): String = when (wind) {
        "ms" -> (kmh / 3.6).roundToInt().toString()
        "mph" -> (kmh / 1.609344).roundToInt().toString()
        "kn" -> (kmh / 1.852).roundToInt().toString()
        "bft" -> beaufort(kmh).toString()
        else -> kmh.roundToInt().toString()
    }

    val windUnit: String get() = tx("weather_u_$wind")

    fun rainValue(mm: Double): String = if (rain == "in") number(mm / 25.4, 2) else if (mm >= 10) number(mm, 0) else number(mm, 1)

    val rainUnit: String get() = tx("weather_u_$rain")

    fun pressureValue(hpa: Double): String = when (pressure) {
        "inhg" -> number(hpa / 33.8639, 2)
        "mmhg" -> number(hpa / 1.333224, 0)
        else -> number(hpa, 0)
    }

    val pressureUnit: String get() = tx("weather_u_$pressure")

    fun distanceValue(m: Double): String {
        val d = m / (if (distance == "mi") 1609.344 else 1000.0)
        return number(d, if (d < 10) 1 else 0)
    }

    val distanceUnit: String get() = tx("weather_u_$distance")

    /** "14:05" or "2:05 PM". */
    fun time(t: LocalDateTime): String = clock(t.hour, t.minute)

    fun clock(hour: Int, minute: Int): String {
        val mm = minute.toString().padStart(2, '0')
        if (!hour12) return "${hour.toString().padStart(2, '0')}:$mm"
        return "${(hour + 11) % 12 + 1}:$mm ${if (hour < 12) "AM" else "PM"}"
    }

    /** Head of an hour column: "14" with "h" where people write it, or "2 PM". */
    fun hour(t: LocalDateTime): String =
        if (hour12) "${(t.hour + 11) % 12 + 1} ${if (t.hour < 12) "AM" else "PM"}" else tx("weather_hour_short", mapOf("h" to t.hour.toString().padStart(2, '0')))

    companion object {
        fun beaufort(kmh: Double): Int = (kmh / 3.01).pow(2.0 / 3.0).roundToInt().coerceIn(0, 12)

        private val commaLanguages = setOf("fr", "de", "es", "it", "pt", "ru")

        fun number(v: Double, decimals: Int): String {
            val s = fixed(v, decimals).replace("-", "−")
            return if (LocaleManager.code.value in commaLanguages) s.replace('.', ',') else s
        }

        private fun minus(v: Int): String = if (v < 0) "−${-v}" else v.toString()
    }
}

/** "Friday", in the language of the app. */
fun weekday(date: LocalDate): String = StringTable.array("weather_weekdays").getOrElse(date.dayOfWeek.ordinal) { "" }

fun weekdayShort(date: LocalDate): String = StringTable.array("weekdays_short").getOrElse(date.dayOfWeek.ordinal) { "" }

/** "Friday 25 December", with the order of the language. */
@Suppress("DEPRECATION")
fun longDate(date: LocalDate): String = tx(
    "weather_date_long",
    mapOf("w" to weekday(date), "d" to date.dayOfMonth.toString(), "m" to StringTable.array("weather_months").getOrElse(date.monthNumber - 1) { "" }),
)

/** Eight winds: "N", "NE"... [degrees] is where the wind comes from. */
fun compass(degrees: Double): String = StringTable.array("weather_compass").getOrElse(((degrees / 45).roundToInt() % 8 + 8) % 8) { "" }
