package com.sanobld.suite.maps.data

import com.sanobld.suite.data.SettingsStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A way the person takes instead of the one proposed: from where, to where, by which points, how many times. */
@Serializable
data class Habit(val from: LatLon, val to: LatLon, val via: List<LatLon>, val times: Int = 1)

private fun near(a: LatLon, b: LatLon, metres: Double) = distance(a, b) < metres

/** Metres from [p] to the line [points], near enough for points a few tens of metres apart. */
private fun away(p: LatLon, points: List<LatLon>): Double {
    var best = Double.MAX_VALUE
    for (i in 0 until points.lastIndex) {
        val a = points[i]
        val b = points[i + 1]
        val k = kotlin.math.cos(a.lat * kotlin.math.PI / 180)
        val dx = (b.lon - a.lon) * k
        val dy = b.lat - a.lat
        val len = dx * dx + dy * dy
        val t = if (len == 0.0) 0.0 else (((p.lon - a.lon) * k * dx + (p.lat - a.lat) * dy) / len).coerceIn(0.0, 1.0)
        best = minOf(best, distance(p, between(a, b, t)))
    }
    return best
}

/** The points of the driven [trace] that lie off the [proposed] route, thinned to three at most. */
fun detour(trace: List<LatLon>, proposed: List<LatLon>): List<LatLon> {
    val off = trace.filter { away(it, proposed) > 80 }
    if (off.size < 3) return emptyList()
    val many = minOf(3, off.size / 3)
    return List(many) { off[(off.size * (it + 1)) / (many + 1)] }
}

fun habitFor(habits: List<Habit>, from: LatLon, to: LatLon) = habits.firstOrNull { near(it.from, from, 300.0) && near(it.to, to, 200.0) }

/**
 * What is remembered after a drive from the start of [trace] to [to]. The same way again counts once more,
 * another one replaces it, and going back to the proposed route wears it out.
 */
fun learn(habits: List<Habit>, trace: List<LatLon>, to: LatLon, proposed: List<LatLon>): List<Habit> {
    val from = trace.firstOrNull() ?: return habits
    val old = habitFor(habits, from, to)
    val rest = habits - listOfNotNull(old).toSet()
    // Followed the usual way again, even though it was the one proposed this time
    if (old != null && old.via.all { away(it, trace) < 120 }) return listOf(old.copy(times = old.times + 1)) + rest
    val via = detour(trace, proposed)
    if (via.isEmpty()) return if (old == null || old.times <= 1) rest else listOf(old.copy(times = old.times - 1)) + rest
    return (listOf(Habit(from, to, via)) + rest).take(30)
}

fun SettingsStore.habits(): List<Habit> = get(MapsPrefs.habits).mapNotNull { runCatching { Json.decodeFromString(Habit.serializer(), it) }.getOrNull() }

fun SettingsStore.keep(habits: List<Habit>) = put(MapsPrefs.habits, habits.map { Json.encodeToString(Habit.serializer(), it) })
