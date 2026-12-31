package com.sanobld.suite.maps

import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.settings.is24Hours
import com.sanobld.suite.maps.data.Step
import com.sanobld.suite.maps.data.Turn
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

private const val MILE = 1609.344

/** A distance as one reads it on a sign: rounded more as it grows. [units] is "km" or "mi". */
fun distanceParts(metres: Double, units: String): Pair<Double, String> {
    fun round(v: Double, step: Int) = ((v / step).roundToInt() * step).toDouble()
    return if (units == "mi") {
        val feet = metres * 3.28084
        when {
            feet < 1000 -> round(feet, if (feet < 100) 10 else 50) to "ft"
            metres < 10 * MILE -> (metres / MILE * 10).roundToInt() / 10.0 to "mi"
            else -> (metres / MILE).roundToInt().toDouble() to "mi"
        }
    } else when {
        metres < 1000 -> round(metres, if (metres < 100) 10 else 50).let { if (it >= 1000) 1.0 to "km" else it to "m" }
        metres < 10_000 -> (metres / 100).roundToInt() / 10.0 to "km"
        else -> (metres / 1000).roundToInt().toDouble() to "km"
    }
}

fun distanceText(metres: Double, units: String): String {
    val (v, unit) = distanceParts(metres, units)
    val number = if (v == v.toInt().toDouble()) v.toInt().toString() else v.toString().replace(".", tx("maps_decimal"))
    return "$number $unit"
}

fun durationText(seconds: Double): String {
    val minutes = (seconds / 60).roundToInt().coerceAtLeast(1)
    return if (minutes < 60) tx("maps_min", mapOf("m" to "$minutes"))
    else tx("maps_h_min", mapOf("h" to "${minutes / 60}", "m" to (minutes % 60).toString().padStart(2, '0')))
}

/** "14:05", or "2:05 PM" for those who read the hours that way. */
fun hourText(hour: Int, minute: Int, h24: Boolean): String {
    val m = minute.toString().padStart(2, '0')
    return if (h24) "${hour.toString().padStart(2, '0')}:$m" else "${(hour + 11) % 12 + 1}:$m ${if (hour < 12) "AM" else "PM"}"
}

/** Time of arrival. */
fun arrivalText(secondsLeft: Double, now: kotlin.time.Instant = Clock.System.now(), h24: Boolean = is24Hours()): String {
    val t = (now + secondsLeft.toLong().seconds).toLocalDateTime(TimeZone.currentSystemDefault())
    return hourText(t.hour, t.minute, h24)
}

/** A speed in the unit of the person. */
fun speedIn(kmh: Double, units: String): Int = (if (units == "mi") kmh / 1.609344 else kmh).roundToInt()

fun speedUnit(units: String) = if (units == "mi") "mph" else "km/h"

/** Grams of CO2 for a trip, as "1,9 kg CO₂". */
fun co2Text(grams: Double): String {
    val kg = grams / 1000
    val number = if (kg < 10) ((kg * 10).roundToInt() / 10.0).toString().replace(".", tx("maps_decimal")) else kg.roundToInt().toString()
    return tx("maps_co2", mapOf("n" to number))
}

/**
 * What the voice says for [step]: short, so that it is over before the turn. Far ahead, "In 300 metres, turn
 * right"; on the spot, only what to do: the whole sentence was said on the way. [brief] leaves the street out.
 */
fun spokenInstruction(step: Step?, metres: Double?, units: String = "km", brief: Boolean = false): String {
    if (step == null) return ""
    val verb = tx("maps_turn_${step.turn.name}")
    // A roundabout needs the number of its way out, which only the full sentence gives
    val short = if (step.turn == Turn.Roundabout && step.text.isNotEmpty()) step.text else verb
    if (metres == null) return when {
        step.turn == Turn.Arrive -> step.spoken.takeIf { it.length in 1..70 } ?: verb
        step.turn == Turn.Roundabout && step.exit > 0 -> tx("maps_say_exit", mapOf("n" to "${step.exit}"))
        else -> short
    }
    val (v, unit) = distanceParts(metres, units)
    val number = if (v == v.toInt().toDouble()) v.toInt().toString() else v.toString().replace(".", tx("maps_decimal"))
    // Said in full words, which every voice reads well
    val spoken = tx("maps_say_$unit", mapOf("n" to number))
    // The street is named only when its name is short and the turn is close
    val street = step.street.takeIf { !brief && it.length in 1..28 && metres < 350 && step.turn != Turn.Roundabout && step.turn != Turn.Arrive }
    return tx("maps_in", mapOf("d" to spoken, "t" to if (street != null) "$short, $street" else short))
}
