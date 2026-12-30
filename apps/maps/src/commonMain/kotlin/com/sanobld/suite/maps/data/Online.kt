package com.sanobld.suite.maps.data

import com.sanobld.suite.core.asArray
import com.sanobld.suite.core.bool
import com.sanobld.suite.core.double
import com.sanobld.suite.core.get
import com.sanobld.suite.core.int
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.path
import com.sanobld.suite.core.text

/** The fuels sold in France, with the name of their field in the open data. */
enum class Fuel(val key: String, val label: String) {
    Gazole("gazole", "Gazole"), E10("e10", "SP95-E10"), Sp98("sp98", "SP98"), Sp95("sp95", "SP95"), E85("e85", "E85"), Lpg("gplc", "GPLc");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Gazole
    }
}

/** "1,940 €" from 1.94. */
private fun price(value: Double): String {
    val milli = (value * 1000 + 0.5).toInt()
    return "${milli / 1000},${(milli % 1000).toString().padStart(3, '0')} €"
}

/** The stations of the official fuel prices (data.economie.gouv.fr), the chosen fuel first. */
fun parseFuel(json: String, fuel: Fuel): List<Poi> = parseJson(json).path("results").asArray().orEmpty().mapNotNull { s ->
    val lat = s.path("geom", "lat").double()
    val lon = s.path("geom", "lon").double()
    if (lat == 0.0 && lon == 0.0) return@mapNotNull null
    fun of(f: Fuel) = s["${f.key}_prix"].double().takeIf { it > 0 }
    val prices = Fuel.entries.filter { it != fuel }.mapNotNull { f -> of(f)?.let { "${f.label} ${price(it)}" } }
    Poi(
        s["adresse"].text().lowercase().split(' ').joinToString(" ") { w -> if (w.length > 3) w.replaceFirstChar { it.uppercase() } else w }.replaceFirstChar { it.uppercase() },
        (listOf(s["ville"].text()) + prices).filter { it.isNotEmpty() }.joinToString(" · "),
        LatLon(lat, lon),
        PlaceKind.Fuel.key,
        of(fuel)?.let(::price).orEmpty(),
    )
}

/**
 * The chargers of the national list (IRVE, data.gouv.fr): one line per plug, gathered here by station, with its
 * fastest power and its number of plugs.
 */
fun parseChargers(json: String): List<Poi> = parseJson(json).path("data").asArray().orEmpty().mapNotNull { r ->
    val lat = r["consolidated_latitude"].double()
    val lon = r["consolidated_longitude"].double()
    if (lat == 0.0 && lon == 0.0) return@mapNotNull null
    val name = r["nom_enseigne"].text().ifEmpty { r["nom_station"].text() }
    val kw = r["puissance_nominale"].double().let { if (it > 1000) it / 1000 else it }.toInt()
    Poi(name, r["nom_station"].text(), LatLon(lat, lon), PlaceKind.Charging.key) to (kw to r["nbre_pdc"].int(1))
}.groupBy { it.first.detail to it.first.point }.values.map { plugs ->
    val kw = plugs.maxOf { it.second.first }
    val count = plugs.maxOf { it.second.second }
    plugs.first().first.copy(note = listOfNotNull("$kw kW".takeIf { kw > 0 }, "×$count".takeIf { count > 1 }).joinToString(" "))
}

/** The power written by [parseChargers], 0 when unknown. */
fun power(charger: Poi): Int = charger.note.substringBefore(" kW", "").toIntOrNull() ?: 0

/** The answer of Transitous (MOTIS): each itinerary is a route made of legs. */
fun parseTransit(json: String): List<Route> = parseJson(json).path("itineraries").asArray().orEmpty().mapNotNull { trip ->
    val points = ArrayList<LatLon>()
    val steps = mutableListOf<Step>()
    var metres = 0.0
    val legs = trip["legs"].asArray().orEmpty().map { l ->
        val shape = decodePolyline(l.path("legGeometry", "points").text(), l.path("legGeometry", "precision").int(6))
        val color = l["routeColor"].text().takeIf { it.length == 6 }?.toIntOrNull(16)
        Leg(
            l["mode"].text(), l["routeShortName"].text(), l["headsign"].text(), color,
            l.path("from", "name").text().takeIf { it != "START" }.orEmpty(),
            l.path("to", "name").text().takeIf { it != "END" }.orEmpty(),
            l["startTime"].text(), l["endTime"].text(),
            l["intermediateStops"].asArray()?.size ?: 0, shape,
            l["alerts"].asArray().orEmpty().map { it["headerText"].text() }.filter { it.isNotEmpty() }.distinct(),
        ).also { leg ->
            val at = if (points.isEmpty()) 0 else points.size - 1
            points.addAll(shape)
            metres += leg.points.zipWithNext { a, b -> distance(a, b) }.sum()
            steps += Step(Turn.Straight, leg.line.ifEmpty { leg.to }, leg.to, at)
        }
    }
    if (points.size < 2) return@mapNotNull null
    Route(points, steps, metres, trip["duration"].double(), legs = legs)
}

/** Opening hours, phone and website, from the answer of Nominatim (OpenStreetMap). */
fun parseDetails(json: String): Details {
    val tags = parseJson(json).asArray()?.firstOrNull()?.get("extratags")
    fun tag(vararg keys: String) = keys.firstNotNullOfOrNull { tags?.get(it).text().ifEmpty { null } }.orEmpty()
    return Details(
        tag("opening_hours"), tag("phone", "contact:phone"), tag("website", "contact:website", "url"),
        tag("cuisine").replace(';', ',').replace('_', ' '), tag("wheelchair"), tag("wikipedia"),
    )
}

/** The pictures of an answer of Panoramax: address of each small image, date, author and page. */
fun parsePhotos(json: String): List<List<String>> = parseJson(json).path("features").asArray().orEmpty().mapNotNull { f ->
    val image = f.path("assets", "thumb", "href").text().ifEmpty { f.path("assets", "sd", "href").text() }
    if (!image.startsWith("https://")) return@mapNotNull null
    val author = f["providers"].asArray()?.firstOrNull()?.get("name").text()
    val id = f["id"].text()
    listOf(image, f.path("properties", "datetime").text().take(10), author, "https://api.panoramax.xyz/?focus=pic&pic=$id")
}

/** The first picture of an answer of Panoramax. */
fun parsePhoto(json: String): List<String>? = parsePhotos(json).firstOrNull()
