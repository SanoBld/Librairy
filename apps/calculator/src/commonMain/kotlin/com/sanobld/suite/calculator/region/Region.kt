package com.sanobld.suite.calculator.region

import com.sanobld.suite.calculator.math.NumberStyle

/** What the system says about the place of the device, from its own regional data (CLDR). */
data class DeviceRegion(
    /** ISO 3166 code, "" when unknown. */
    val country: String,
    val decimal: Char,
    val group: Char,
    val currency: String?,
    /** A short date such as "dd/MM/y". */
    val datePattern: String,
)

internal expect fun deviceRegion(): DeviceRegion

/** Where digits are grouped as 12,34,567 (CLDR). */
private val INDIAN_GROUPING = setOf("IN", "LK")

fun DeviceRegion.numberStyle(): NumberStyle = when {
    // Only the western digits are written here: another separator goes with other digits
    decimal == ',' && group == '.' -> NumberStyle.Dot
    decimal == ',' -> NumberStyle.Space
    decimal == '.' && group in "'\u2019" -> NumberStyle.Apostrophe
    decimal == '.' && (group == ' ' || group == NumberStyle.SPACE || group == '\u202F') -> NumberStyle(NumberStyle.SPACE, '.')
    country in INDIAN_GROUPING -> NumberStyle.Indian
    else -> NumberStyle.Comma
}

/** The units a person is used to. */
enum class UnitSystem { Metric, Us, Uk }

/** CLDR measurementData: the United States and Liberia; the United Kingdom and Myanmar; metric elsewhere. */
fun systemOf(country: String): UnitSystem = when (country) {
    "US", "LR" -> UnitSystem.Us
    "GB", "MM" -> UnitSystem.Uk
    else -> UnitSystem.Metric
}

/** A few places measure the temperature in Fahrenheit whatever their other units (CLDR). */
private val FAHRENHEIT = setOf("US", "BS", "BZ", "KY", "PR", "PW")

/** [choice] is the setting: "metric", "us", "uk", or "auto" for the country. */
fun unitSystem(choice: String, country: String): UnitSystem = when (choice) {
    "metric" -> UnitSystem.Metric
    "us" -> UnitSystem.Us
    "uk" -> UnitSystem.Uk
    else -> systemOf(country)
}

fun usesFahrenheit(choice: String, country: String): Boolean =
    if (choice == "auto") country in FAHRENHEIT else choice == "us"

/** The two units a category opens with, or null when they are the same everywhere. */
fun defaultUnits(category: String, choice: String, country: String): Pair<String, String>? {
    if (category == "temperature") return if (usesFahrenheit(choice, country)) "f" to "c" else "c" to "f"
    val system = unitSystem(choice, country)
    fun by(metric: Pair<String, String>, us: Pair<String, String>, uk: Pair<String, String> = us) = when (system) {
        UnitSystem.Metric -> metric
        UnitSystem.Us -> us
        UnitSystem.Uk -> uk
    }
    return when (category) {
        "length" -> by("km" to "mi", "mi" to "km")
        "mass" -> by("kg" to "lb", "lb" to "kg", "st" to "kg")
        "area" -> by("m2" to "ft2", "ft2" to "m2", "m2" to "ft2")
        "volume" -> by("l" to "galus", "galus" to "l", "galuk" to "l")
        "speed" -> by("kmh" to "mph", "mph" to "kmh")
        "fuel" -> by("l100" to "mpgus", "mpgus" to "l100", "mpguk" to "l100")
        "pressure" -> by("bar" to "psi", "psi" to "bar")
        "power" -> by("kw" to "ps", "hp" to "kw")
        else -> null
    }
}

/** A short date in the order of [pattern], with a full year and two digits for the rest. */
fun writeShortDate(pattern: String, year: Int, month: Int, day: Int): String {
    val out = StringBuilder()
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        var end = i
        while (end < pattern.length && pattern[end] == c) end++
        when (c) {
            'y' -> out.append(year)
            'M', 'L' -> out.append(month.toString().padStart(2, '0'))
            'd' -> out.append(day.toString().padStart(2, '0'))
            '\'', 'G', '\u200F', '\u200E' -> Unit
            else -> out.append(pattern, i, end)
        }
        i = end
    }
    return out.toString().trim()
}
