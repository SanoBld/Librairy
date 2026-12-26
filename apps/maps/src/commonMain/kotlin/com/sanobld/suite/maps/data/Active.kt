package com.sanobld.suite.maps.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

/** The relief of a route on foot or by bike: metres gone up and down, and the heights along it. */
data class Climb(val up: Int, val down: Int, val heights: List<Double>)

/** Small bumps of the measure are not counted: a change counts once it passes 3 metres. */
fun climbOf(heights: List<Double>): Climb {
    var up = 0.0
    var down = 0.0
    var from = heights.firstOrNull() ?: 0.0
    for (h in heights) {
        val d = h - from
        if (d > 3) up += d else if (d < -3) down -= d else continue
        from = h
    }
    return Climb(up.roundToInt(), down.roundToInt(), heights)
}

/**
 * A rough idea of the energy spent by a person of 70 kg: the time at the effort of walking or of an easy ride
 * (compendium of physical activities: 3.5 and 6.8 MET), and the work of the climb.
 */
fun kcal(travel: Travel, seconds: Double, up: Int): Int {
    val met = if (travel == Travel.Bike) 6.8 else 3.5
    val flat = met * 70 * seconds / 3600
    val hill = 70 * 9.81 * up / 0.25 / 4184
    return ((flat + hill) / 10).roundToInt() * 10
}

/** The answer of the height service of Valhalla. */
fun parseHeights(json: String): List<Double> = runCatching {
    Json.parseToJsonElement(json).jsonObject["range_height"]!!.jsonArray.mapNotNull { it.jsonArray[1].jsonPrimitive.doubleOrNull }
}.getOrDefault(emptyList())

/** The network of bikes of CityBikes whose town is the nearest, within 30 km. */
fun parseBikeNetwork(json: String, around: LatLon): String? = runCatching {
    Json.parseToJsonElement(json).jsonObject["networks"]!!.jsonArray.mapNotNull { n ->
        val o = n.jsonObject
        val at = o["location"]?.jsonObject ?: return@mapNotNull null
        val lat = at["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val lon = at["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        o["id"]!!.jsonPrimitive.content to distance(around, LatLon(lat, lon))
    }.filter { it.second < 30_000 }.minByOrNull { it.second }?.first
}.getOrNull()

/** The stations of a network, the nearest first, with the bikes and free docks of this minute. */
fun parseStations(json: String, around: LatLon): List<Poi> = runCatching {
    Json.parseToJsonElement(json).jsonObject["network"]!!.jsonObject["stations"]!!.jsonArray.mapNotNull { s ->
        val o = s.jsonObject
        val lat = o["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val lon = o["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val bikes = o["free_bikes"]?.jsonPrimitive?.intOrNull
        val docks = o["empty_slots"]?.jsonPrimitive?.intOrNull
        Poi(
            o["name"]?.jsonPrimitive?.content.orEmpty(), docks?.let { "$it P" }.orEmpty(), LatLon(lat, lon),
            PlaceKind.BikeShare.key, bikes?.let { "$it 🚲" }.orEmpty(),
        )
    }.sortedBy { distance(around, it.point) }.take(20)
}.getOrDefault(emptyList())

/** The picture of the page that bears the name of the place, among those of the pages around it. */
fun parseThumbnail(json: String, name: String): String? = runCatching {
    val wanted = words(name).filter { it.length > 2 }.toSet()
    if (wanted.isEmpty()) return null
    Json.parseToJsonElement(json).jsonObject["query"]!!.jsonObject["pages"]!!.jsonObject.values.mapNotNull { p ->
        val o = p.jsonObject
        val title = words(o["title"]!!.jsonPrimitive.content).filter { it.length > 2 }.toSet()
        val picture = o["thumbnail"]?.jsonObject?.get("source")?.jsonPrimitive?.content ?: return@mapNotNull null
        // Most of the words of the shorter one must be in the other: a street is not its monument
        val shared = wanted.intersect(title).size.toDouble() / maxOf(wanted.size, title.size)
        if (shared < 0.6) null else shared to picture
    }.maxByOrNull { it.first }?.second
}.getOrNull()
