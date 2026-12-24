package com.sanobld.suite.maps.data

import kotlinx.serialization.Serializable

/** A place the person can see, keep or drive to. */
@Serializable
data class Poi(val name: String, val detail: String, val point: LatLon)

/** How one travels. [valhalla] is the name of the routing service, [co2] the grams of CO2 for one km (estimate). */
enum class Travel(val key: String, val valhalla: String, val co2: Int) {
    Car("car", "auto", 190),
    Bike("bike", "bicycle", 0),
    Walk("walk", "pedestrian", 0);

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Car
    }
}

enum class Turn { Depart, Straight, SlightRight, Right, SharpRight, UturnRight, UturnLeft, SharpLeft, Left, SlightLeft, KeepRight, KeepLeft, ExitRight, ExitLeft, Merge, Roundabout, Ferry, Arrive }

/** One instruction of a route. [at] is the point of the route where it is done. */
data class Step(
    val turn: Turn,
    val text: String,
    val street: String,
    val at: Int,
    val spoken: String = text,
    /** Exit of a roundabout, 0 when there is none. */
    val exit: Int = 0,
)

/** Speed limit from the point [from] to the point [to] of the route, km/h. */
data class SpeedSpan(val from: Int, val to: Int, val kmh: Int)

data class Route(
    val points: List<LatLon>,
    val steps: List<Step>,
    val metres: Double,
    val seconds: Double,
    val tolls: Boolean = false,
    val highways: Boolean = false,
    val ferry: Boolean = false,
    val speeds: List<SpeedSpan> = emptyList(),
) {
    /** Metres from the start to each point. */
    val along: DoubleArray = DoubleArray(points.size).also {
        for (i in 1 until points.size) it[i] = it[i - 1] + distance(points[i - 1], points[i])
    }
    val length: Double get() = along.lastOrNull() ?: 0.0

    fun speedAt(index: Int): Int? = speeds.firstOrNull { index >= it.from && index < it.to }?.kmh
}

data class RouteRequest(
    val points: List<LatLon>,
    val travel: Travel,
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false,
    val avoidFerries: Boolean = false,
    val language: String = "fr",
    /** Direction the car is facing, so that a new route does not ask to turn back at once. */
    val heading: Double? = null,
)
