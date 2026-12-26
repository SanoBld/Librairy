package com.sanobld.suite.maps.data

import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** What happens on a road of the French national network, as told by Bison Futé (Licence Ouverte). */
enum class EventKind { Accident, Works, Closure, Obstacle, Weather, Jam, Bump, Crossing }

/** Fixed things of the road, told by OpenStreetMap rather than by the news. */
val EventKind.fixed get() = this == EventKind.Bump || this == EventKind.Crossing

data class RoadEvent(
    val kind: EventKind, val points: List<LatLon>, val road: String, val text: String,
    /** Seconds it costs, when known. */
    val delay: Int = 0,
    /** From live traffic: its points follow the road, in the direction it holds for. */
    val live: Boolean = false,
)

/** An event met on a route, [at] metres from its start. */
data class RoadAhead(val event: RoadEvent, val at: Double, val point: LatLon, val until: Double = at)

private val Record = Regex("""situationRecord xsi:type="(?:\w+:)?(\w+)"""")
private val Latitude = Regex("""latitude>([-\d.]+)<""")
private val Longitude = Regex("""longitude>([-\d.]+)<""")
private val Start = Regex("""overallStartTime>([^<]+)<""")
private val End = Regex("""overallEndTime>([^<]+)<""")
private val Road = Regex("""roadNumber>([^<]+)<""")
private val Words = Regex("""value lang="fr">([^<]*)<(?:(?!commentType>).)*commentType>(\w+)<""", RegexOption.DOT_MATCHES_ALL)

/** "N0020" as it is written on the signs: "N20". */
private fun sign(road: String) = road.take(1) + road.drop(1).trimStart('0')

/** The events going on at [now] in a DATEX II publication. Read by hand: only a few fields of it matter. */
fun parseEvents(xml: String, now: Instant): List<RoadEvent> {
    val records = Record.findAll(xml).toList()
    return records.mapIndexedNotNull { i, record ->
        val part = xml.substring(record.range.last, records.getOrNull(i + 1)?.range?.first ?: xml.length)
        val kind = when (record.groupValues[1]) {
            "Accident" -> EventKind.Accident
            "AbnormalTraffic" -> EventKind.Jam
            "MaintenanceWorks", "ConstructionWorks" -> EventKind.Works
            "RoadOrCarriagewayOrLaneManagement" -> EventKind.Closure
            "VehicleObstruction", "GeneralObstruction", "AnimalPresenceObstruction", "InfrastructureDamageObstruction" -> EventKind.Obstacle
            "WeatherRelatedRoadConditions", "EnvironmentalObstruction", "PoorEnvironmentConditions" -> EventKind.Weather
            else -> return@mapIndexedNotNull null
        }
        fun time(r: Regex) = r.find(part)?.groupValues?.get(1)?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val start = time(Start)
        val end = time(End)
        if (start != null && start > now || end != null && end < now) return@mapIndexedNotNull null
        // Rules of traffic in force for months are part of the road, not news of it
        if (kind == EventKind.Closure && end == null && start != null && now - start > 90.days) return@mapIndexedNotNull null
        val lats = Latitude.findAll(part).map { it.groupValues[1].toDoubleOrNull() }.toList()
        val lons = Longitude.findAll(part).map { it.groupValues[1].toDoubleOrNull() }.toList()
        val points = lats.zip(lons).mapNotNull { (a, b) -> if (a != null && b != null) LatLon(a, b) else null }.distinct()
        if (points.isEmpty()) return@mapIndexedNotNull null
        val text = Words.findAll(part).firstOrNull { it.groupValues[2] == "description" }?.groupValues?.get(1).orEmpty()
        RoadEvent(kind, points, Road.find(part)?.groupValues?.get(1)?.let(::sign).orEmpty(), text.replace("&apos;", "'").replace("&amp;", "&"))
    }
}

/** The events within a few tens of metres of [route], in the order they are met; one of a kind every 500 m. */
fun eventsOn(route: Route, events: List<RoadEvent>): List<RoadAhead> {
    if (route.points.size < 2) return emptyList()
    val south = route.points.minOf { it.lat } - 0.01
    val north = route.points.maxOf { it.lat } + 0.01
    val west = route.points.minOf { it.lon } - 0.01
    val east = route.points.maxOf { it.lon } + 0.01
    fun place(p: LatLon, within: Double): Double? {
        if (p.lat < south || p.lat > north || p.lon < west || p.lon > east) return null
        for (i in 0 until route.points.lastIndex) {
            val (off, t) = project(p, route.points[i], route.points[i + 1])
            if (off < within) return route.along[i] + (route.along[i + 1] - route.along[i]) * t
        }
        return null
    }
    val found = events.mapNotNull { e ->
        if (e.live && e.points.size > 1) {
            // Its line must run along the route, the same way: a jam in the other direction is not ours
            val on = e.points.mapNotNull { p -> place(p, 30.0)?.let { p to it } }
            if (on.size < 2 || on.last().second <= on.first().second) return@mapNotNull null
            return@mapNotNull RoadAhead(e, on.first().second, on.first().first, on.last().second)
        }
        for (p in e.points) {
            if (p.lat < south || p.lat > north || p.lon < west || p.lon > east) continue
            for (i in 0 until route.points.lastIndex) {
                val (off, t) = project(p, route.points[i], route.points[i + 1])
                // A speed bump of the next street is not on this one
                if (off < if (e.kind.fixed) 14.0 else 60.0) return@mapNotNull RoadAhead(e, route.along[i] + (route.along[i + 1] - route.along[i]) * t, p)
            }
        }
        null
    }.sortedBy { it.at }
    val kept = mutableListOf<RoadAhead>()
    for (a in found) if (kept.none { it.event.kind == a.event.kind && a.at - it.at < if (a.event.kind.fixed) 80 else if (a.event.live) 100 else 500 }) kept += a
    return kept
}

/** The answer of Overpass: speed bumps and level crossings. */
fun parseCalming(json: String): List<RoadEvent> = runCatching {
    Json.parseToJsonElement(json).jsonObject["elements"]!!.jsonArray.mapNotNull { e ->
        val o = e.jsonObject
        val lat = o["lat"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val lon = o["lon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val rail = o["tags"]?.jsonObject?.get("railway")?.jsonPrimitive?.content == "level_crossing"
        RoadEvent(if (rail) EventKind.Crossing else EventKind.Bump, listOf(LatLon(lat, lon)), "", "")
    }
}.getOrDefault(emptyList())

/** The route told in fewer points, for a question about what lies along it: turns are kept, straights are not. */
fun sketch(points: List<LatLon>, metres: Double = 25_000.0, most: Int = 300): List<LatLon> {
    if (points.size < 3) return points
    val out = mutableListOf(points.first())
    var done = 0.0
    var way = bearing(points[0], points[1])
    for (i in 1 until points.lastIndex) {
        done += distance(points[i - 1], points[i])
        val next = bearing(points[i], points[i + 1])
        val turned = kotlin.math.abs((next - way + 540) % 360 - 180)
        if (turned > 7 || distance(out.last(), points[i]) > 250) {
            out += points[i]
            way = next
        }
        if (done > metres || out.size >= most) return out + points[i]
    }
    return out + points.last()
}
