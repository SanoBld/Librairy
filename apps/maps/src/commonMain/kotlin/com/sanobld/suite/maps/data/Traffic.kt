package com.sanobld.suite.maps.data

import com.sanobld.suite.core.asArray
import com.sanobld.suite.core.double
import com.sanobld.suite.core.get
import com.sanobld.suite.core.int
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.path
import com.sanobld.suite.core.text
import kotlinx.serialization.json.JsonElement

/**
 * Live traffic of TomTom (incidentDetails, version 5). Asked only when the person gave their own free key:
 * the app holds none.
 */
fun parseTomTom(json: String): List<RoadEvent> = parseJson(json)["incidents"].asArray().orEmpty().mapNotNull { incident ->
    val about = incident["properties"]
    val kind = when (about["iconCategory"].int()) {
        1 -> EventKind.Accident
        2, 4, 5, 10, 11 -> EventKind.Weather
        3, 14 -> EventKind.Obstacle
        6 -> EventKind.Jam
        7, 9 -> EventKind.Works
        8 -> EventKind.Closure
        else -> return@mapNotNull null
    }
    val shape = incident.path("geometry", "coordinates").asArray().orEmpty()
    // A line is a list of [lon, lat]; a single point is one of them
    val points = if (shape.firstOrNull().asArray() == null) listOfNotNull(point(shape.getOrNull(0), shape.getOrNull(1)))
    else shape.mapNotNull { point(it.asArray()?.getOrNull(0), it.asArray()?.getOrNull(1)) }
    if (points.isEmpty()) return@mapNotNull null
    RoadEvent(
        kind, points,
        about["roadNumbers"].asArray()?.firstOrNull().text(),
        about["events"].asArray()?.firstOrNull()?.get("description").text(),
        delay = about["delay"].int().coerceAtLeast(0), live = true,
    )
}

private fun point(lon: JsonElement?, lat: JsonElement?): LatLon? = if (lon == null || lat == null) null else LatLon(lat.double(), lon.double())

/** The rectangle asked about, "west,south,east,north": around the road ahead, within what one question may hold. */
fun trafficBox(points: List<LatLon>): String? {
    val from = points.firstOrNull() ?: return null
    val south = maxOf(points.minOf { it.lat } - 0.01, from.lat - 0.45)
    val north = minOf(points.maxOf { it.lat } + 0.01, from.lat + 0.45)
    val west = maxOf(points.minOf { it.lon } - 0.01, from.lon - 0.6)
    val east = minOf(points.maxOf { it.lon } + 0.01, from.lon + 0.6)
    return "$west,$south,$east,$north"
}
