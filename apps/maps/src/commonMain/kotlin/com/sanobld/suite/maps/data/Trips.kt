package com.sanobld.suite.maps.data

import com.sanobld.suite.core.AppJson
import com.sanobld.suite.data.SettingsStore
import kotlinx.serialization.Serializable

/** A trip kept for later: a holiday road, with its day and hour. */
@Serializable
data class TripPlan(
    val id: Long,
    val name: String,
    /** "2027-07-14" */
    val date: String,
    /** "08:30" */
    val time: String,
    val to: Poi,
    val from: Poi? = null,
    val via: List<Poi> = emptyList(),
    val travel: String = "car",
    val remind: Boolean = false,
)

/** The soonest first. */
fun readPlans(lines: List<String>): List<TripPlan> =
    lines.mapNotNull { runCatching { AppJson.decodeFromString(TripPlan.serializer(), it) }.getOrNull() }.sortedBy { it.date + it.time }

fun SettingsStore.savePlans(plans: List<TripPlan>) = put(MapsPrefs.plans, plans.map { AppJson.encodeToString(TripPlan.serializer(), it) })

/** A place along a long road where stopping makes sense. */
data class StopPoint(val metres: Double, val point: LatLon, val kind: PlaceKind)

private const val BREAK_SECONDS = 2 * 3600.0

fun usualRange(electric: Boolean) = if (electric) 300 else 600

/**
 * Where to fill up, before the tank or the battery runs low, and where to rest every two hours. A break that
 * falls near a fill is the same stop.
 */
fun stopPoints(route: Route, rangeKm: Int, electric: Boolean): List<StopPoint> {
    val found = mutableListOf<Pair<Double, PlaceKind>>()
    // Three quarters of the range: never looking for a pump on the last drops
    val leg = rangeKm.coerceIn(50, 2000) * 750.0
    var at = leg
    while (at < route.length - 15_000) {
        found += at to if (electric) PlaceKind.Charging else PlaceKind.Fuel
        at += leg
    }
    if (route.seconds > 0) {
        val every = route.length * BREAK_SECONDS / route.seconds
        var rest = every
        while (rest < route.length - every / 4) {
            if (found.none { kotlin.math.abs(it.first - rest) < every / 3 }) found += rest to PlaceKind.Rest
            rest += every
        }
    }
    return found.sortedBy { it.first }.take(8).map { StopPoint(it.first, route.pointAt(it.first), it.second) }
}

/** The stops in the order the road meets them, [stop] among them. */
fun orderedAlong(route: Route, via: List<Poi>, stop: Poi): List<Poi> =
    (via + stop).sortedBy { route.along[nearestIndex(route, it.point)] }

private fun nearestIndex(route: Route, p: LatLon): Int = route.points.indices.minBy { distance(p, route.points[it]) }

private fun Route.pointAt(metres: Double): LatLon {
    val i = along.indexOfFirst { it >= metres }.coerceAtLeast(1)
    return between(points[i - 1], points[i], ((metres - along[i - 1]) / (along[i] - along[i - 1]).coerceAtLeast(0.01)).coerceIn(0.0, 1.0))
}
