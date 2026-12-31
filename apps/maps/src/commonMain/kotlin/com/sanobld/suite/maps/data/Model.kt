package com.sanobld.suite.maps.data

import kotlinx.serialization.Serializable

/** A place the person can see, keep or drive to. */
@Serializable
data class Poi(
    val name: String,
    val detail: String,
    val point: LatLon,
    /** Key of its [PlaceKind], empty when unknown. */
    val kind: String = "",
    /** A figure to see at once: the price of the fuel. */
    val note: String = "",
    /** The sign and the colour chosen for a kept place, keys of PlaceMarks; empty for the usual star. */
    val mark: String = "",
    val color: String = "",
)

/** How one travels. [valhalla] is the name of the routing service, [co2] the grams of CO2 for one km (estimate). */
enum class Travel(val key: String, val valhalla: String, val co2: Int) {
    Car("car", "auto", 190),
    Bike("bike", "bicycle", 0),
    Walk("walk", "pedestrian", 0),
    Transit("transit", "multimodal", 30);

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
    /** Point of the route where a roundabout is left, -1 when not told. */
    val until: Int = -1,
    /** The lanes before the turn, from the left; empty when not told. */
    val lanes: List<Lane> = emptyList(),
    /** Number of the motorway exit, as on the signs. */
    val exitNumber: String = "",
    /** Where the signs say it leads. */
    val toward: String = "",
) {
    /** The side of the road to be on for the turn: "left", "right", "middle", or null when any will do. */
    val side: String?
        get() {
            val good = lanes.indices.filter { lanes[it].active != 0 }
            if (good.isEmpty() || good.size == lanes.size) return null
            return when {
                good.first() == 0 && good.last() < lanes.lastIndex -> "left"
                good.last() == lanes.lastIndex && good.first() > 0 -> "right"
                good.first() > 0 && good.last() < lanes.lastIndex -> "middle"
                else -> null
            }
        }
}

/** One lane: the ways it goes and, among them, the one to take (Valhalla's bits, 0 when not this lane). */
data class Lane(val directions: Int, val active: Int = 0)

/** The arrow of a lane: the way to take, or straight on if the lane also goes straight. */
fun laneArrow(bits: Int): Turn = when {
    bits and 2 != 0 -> Turn.Straight
    bits and 64 != 0 -> Turn.Right
    bits and 8 != 0 -> Turn.Left
    bits and (32 or 1024) != 0 -> Turn.SlightRight
    bits and (16 or 512) != 0 -> Turn.SlightLeft
    bits and 128 != 0 -> Turn.SharpRight
    bits and 4 != 0 -> Turn.SharpLeft
    bits and 256 != 0 -> Turn.UturnLeft
    else -> Turn.Straight
}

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
    /** The parts of a trip by public transport. */
    val legs: List<Leg> = emptyList(),
    /** Zones de danger, in order. */
    val zones: List<Zone> = emptyList(),
    /** Works, accidents... on the way. */
    val events: List<RoadAhead> = emptyList(),
    /** The way the person usually takes, learnt from their drives. */
    val usual: Boolean = false,
) {
    /** The time it takes with what slows the road now. */
    val expected: Double get() = seconds + events.sumOf { it.event.delay }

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
    /** By bike: the quieter roads. */
    val calm: Boolean = false,
    /** By bike: fewer hills. */
    val flat: Boolean = false,
    /** On foot: no stairs. */
    val noStairs: Boolean = false,
    /** Places passed through without stopping: what bends a route to the usual way. */
    val through: List<LatLon> = emptyList(),
    /** Places to go round: a jam, a closed road. */
    val around: List<LatLon> = emptyList(),
)

/** One part of a trip by public transport: a walk, or a vehicle from a stop to another. */
data class Leg(
    /** "WALK", "BUS", "TRAM", "SUBWAY", "RAIL"... */
    val mode: String,
    /** Name of the line, empty on foot. */
    val line: String,
    val headsign: String,
    /** Colour of the line as 0xRRGGBB, null when none is given. */
    val color: Int?,
    val from: String,
    val to: String,
    /** Instants of departure and arrival, ISO 8601. */
    val start: String,
    val end: String,
    val stops: Int,
    val points: List<LatLon>,
    /** Disruptions told by the network: strike, works... */
    val alerts: List<String> = emptyList(),
) {
    val walk get() = mode == "WALK"
}

/** What is known of a place beyond its name. */
data class Details(
    val hours: String = "",
    val phone: String = "",
    val website: String = "",
    val cuisine: String = "",
    /** "yes", "limited", "no" or empty when unknown. */
    val wheelchair: String = "",
    /** "fr:Title" of the article about this place. */
    val wikipedia: String = "",
)

/** A stretch of a route where to take care, in metres from its start. */
data class Zone(val from: Double, val to: Double)

/** A picture taken in the street, from Panoramax. */
class StreetPhoto(val bytes: ByteArray, val date: String, val author: String, val page: String)

/** The points of the part of a route covered by [zone]. */
fun Route.slice(zone: Zone): List<LatLon> {
    fun at(metres: Double): LatLon {
        val i = along.indexOfLast { it <= metres }.coerceIn(0, points.size - 2)
        val length = along[i + 1] - along[i]
        return between(points[i], points[i + 1], if (length > 0) ((metres - along[i]) / length).coerceIn(0.0, 1.0) else 0.0)
    }
    return listOf(at(zone.from)) + points.filterIndexed { i, _ -> along[i] > zone.from && along[i] < zone.to } + at(zone.to)
}
