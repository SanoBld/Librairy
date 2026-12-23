package com.sanobld.suite.weather.data

import com.sanobld.suite.core.asArray
import com.sanobld.suite.core.double
import com.sanobld.suite.core.get
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.path
import com.sanobld.suite.core.text
import kotlin.time.Instant

/** Country code to the name of its MeteoAlarm feed. Checked one by one on 23 December 2026. */
val MeteoAlarmFeeds: Map<String, String> = mapOf(
    "AD" to "andorra", "AT" to "austria", "BA" to "bosnia-herzegovina", "BE" to "belgium", "BG" to "bulgaria",
    "CH" to "switzerland", "CY" to "cyprus", "CZ" to "czechia", "DE" to "germany", "DK" to "denmark", "EE" to "estonia",
    "ES" to "spain", "FI" to "finland", "FR" to "france", "GB" to "united-kingdom", "GR" to "greece", "HR" to "croatia",
    "HU" to "hungary", "IE" to "ireland", "IL" to "israel", "IS" to "iceland", "IT" to "italy", "LT" to "lithuania",
    "LU" to "luxembourg", "LV" to "latvia", "MD" to "moldova", "ME" to "montenegro", "MK" to "republic-of-north-macedonia",
    "MT" to "malta", "NL" to "netherlands", "NO" to "norway", "PL" to "poland", "PT" to "portugal", "RO" to "romania",
    "RS" to "serbia", "SE" to "sweden", "SI" to "slovenia", "SK" to "slovakia", "UA" to "ukraine",
)

fun hasAlertService(countryCode: String): Boolean = countryCode == "US" || countryCode in MeteoAlarmFeeds

/** Language the service names its areas in, to ask the town with the same words. */
fun areaLanguage(countryCode: String): String = when (countryCode) {
    "FR", "BE", "LU" -> "fr"
    "DE", "AT", "CH" -> "de"
    "ES", "AD" -> "es"
    "IT" -> "it"
    "PT" -> "pt"
    else -> "en"
}

// ── MeteoAlarm: one feed for each country, one entry for each area ──

private fun tag(xml: String, name: String): String {
    val open = xml.indexOf("<$name>")
    if (open < 0) return ""
    val from = open + name.length + 2
    val to = xml.indexOf("</$name>", from)
    return if (to < 0) "" else unescape(xml.substring(from, to)).trim()
}

private fun tags(xml: String, name: String): List<String> =
    xml.split("<$name>").drop(1).map { unescape(it.substringBefore("</$name>")).trim() }

private val charCode = Regex("&#(x?)([0-9a-fA-F]+);")

private fun unescape(s: String): String {
    if ('&' !in s) return s
    return charCode.replace(s) { m -> (m.groupValues[2].toIntOrNull(if (m.groupValues[1].isEmpty()) 10 else 16) ?: 32).toChar().toString() }
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
}

private fun seconds(iso: String): Long? = runCatching { Instant.parse(iso).epochSeconds }.getOrNull()

/** Warnings of the feed that touch [place] and are not over at [now] (seconds). */
fun parseMeteoAlarm(xml: String, place: Place, now: Long): List<WeatherAlert> {
    val out = mutableListOf<WeatherAlert>()
    for (part in xml.splitToSequence("<entry>").drop(1)) {
        val entry = part.substringBefore("</entry>")
        if (tag(entry, "cap:status").let { it.isNotEmpty() && it != "Actual" } || tag(entry, "cap:message_type") == "Cancel") continue
        val level = when (tag(entry, "cap:severity")) {
            "Moderate" -> 1
            "Severe" -> 2
            "Extreme" -> 3
            else -> continue // Green: nothing to report
        }
        val end = seconds(tag(entry, "cap:expires")) ?: continue
        if (end <= now) continue
        val area = tag(entry, "cap:areaDesc")
        val shapes = tags(entry, "cap:polygon")
        val here = if (shapes.isNotEmpty()) shapes.any { inPolygon(it, place.lat, place.lon) } else sameArea(area, place)
        if (!here) continue
        val event = tag(entry, "cap:event")
        val start = seconds(tag(entry, "cap:onset")) ?: seconds(tag(entry, "cap:effective")) ?: now
        out += WeatherAlert(
            id = tag(entry, "cap:identifier") + "/" + area, kind = alertKind(event), level = level, title = event, area = area,
            start = start, end = end, issued = seconds(tag(entry, "cap:sent")) ?: start, source = "MeteoAlarm", web = "https://meteoalarm.org",
            detail = Regex("type=\"application/cap\\+xml\" href=\"([^\"]+)\"").find(entry)?.groupValues?.get(1)?.let(::unescape).orEmpty(),
        )
    }
    // The same danger is often announced day by day or twice: keep one line for each kind, level and start
    return out.distinctBy { Triple(it.kind, it.level, it.start) }
}

/** Full text of a warning, in [language] when the service wrote it, else in the language of the country. */
fun readCapDetail(xml: String, alert: WeatherAlert, language: String, native: String): WeatherAlert {
    val infos = xml.split("<info>").drop(1).map { it.substringBefore("</info>") }
    fun of(code: String) = infos.firstOrNull { tag(it, "language").startsWith(code, ignoreCase = true) }
    val info = of(language) ?: of("en").takeIf { language != native } ?: of(native) ?: infos.firstOrNull() ?: return alert
    return alert.copy(
        title = tag(info, "headline").ifEmpty { tag(info, "event") }.ifEmpty { alert.title },
        text = tag(info, "description"), advice = tag(info, "instruction"),
        source = tag(info, "senderName").ifEmpty { alert.source },
        web = tag(info, "web").takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: alert.web,
    )
}

/** "lat,lon lat,lon ...": is the point inside? */
fun inPolygon(text: String, lat: Double, lon: Double): Boolean {
    val pts = text.split(' ', '\n').mapNotNull { p ->
        val c = p.split(',')
        val y = c.getOrNull(0)?.toDoubleOrNull()
        val x = c.getOrNull(1)?.toDoubleOrNull()
        if (x == null || y == null) null else x to y
    }
    var inside = false
    var j = pts.size - 1
    for (i in pts.indices) {
        val (xi, yi) = pts[i]
        val (xj, yj) = pts[j]
        if ((yi > lat) != (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

private val smallWords = setOf(
    "de", "la", "le", "les", "du", "des", "d", "l", "e", "y", "et", "und", "and", "di", "del", "della", "of", "the",
    "kreis", "landkreis", "stadt", "kreisfreie", "stadtkreis", "regierungsbezirk", "provincia", "province", "departement",
    "comune", "comunidad", "kanton", "canton", "county", "district", "regione", "region", "distrito",
)

private const val ACCENTS = "àáâãäåçèéêëìíîïñòóôõöùúûüýÿšžčćđřěůťďľĺŕąęłńśźżőű"
private const val PLAIN = "aaaaaaceeeeiiiinooooouuuuyyszccdreutdllraelnszzou"

/** The words that count in the name of an area: no accents, no "department of". */
internal fun areaWords(name: String): Set<String> = name.lowercase()
    .map { c -> ACCENTS.indexOf(c).let { if (it >= 0) PLAIN[it] else c } }.joinToString("")
    .split(Regex("[^\\p{L}0-9]+")).filter { it.isNotEmpty() && it !in smallWords }.toSet()

/**
 * Whether the [area] of a warning is one of the areas [place] is in. Only equal names count ("Savoie" is not
 * "Haute-Savoie"). Spain cuts its provinces in parts ("Meseta de Soria"): there, the name of the province is enough.
 */
internal fun sameArea(area: String, place: Place): Boolean {
    val names = (place.areas + place.name + place.region).map(::areaWords).filter { it.isNotEmpty() }
    val parts = listOf(area) + area.split(" - ", " und ", " / ")
    if (parts.any { p -> areaWords(p).let { w -> w.isNotEmpty() && names.any { it == w } } }) return true
    if (place.countryCode != "ES") return false
    val words = areaWords(area)
    return names.any { words.containsAll(it) }
}

internal fun alertKind(event: String): AlertKind {
    val e = event.lowercase()
    fun has(vararg w: String) = w.any { it in e }
    return when {
        has("avalanche") -> AlertKind.Avalanche
        has("coast", "surf", "rip current", "marine", "tsunami", "high-water", "small craft") -> AlertKind.Coast
        has("flood") -> AlertKind.Flood
        has("snow", "ice", "blizzard", "winter", "freezing rain", "frost") -> AlertKind.Snow
        has("thunder", "tornado", "lightning", "hail") -> AlertKind.Thunder
        has("fire", "red flag") -> AlertKind.Fire
        has("high-temperature", "high temperature", "heat") -> AlertKind.Heat
        has("low-temperature", "low temperature", "cold", "freeze", "chill") -> AlertKind.Cold
        has("fog", "smoke", "dust") -> AlertKind.Fog
        has("wind", "gale", "storm", "hurricane", "tropical") -> AlertKind.Wind
        has("rain") -> AlertKind.Rain
        else -> AlertKind.Other
    }
}

// ── United States: National Weather Service ──

fun parseNws(json: String, now: Long): List<WeatherAlert> =
    parseJson(json)["features"].asArray().orEmpty().mapNotNull { f ->
        val p = f["properties"]
        val level = when (p["severity"].text()) {
            "Minor", "Moderate" -> 1
            "Severe" -> 2
            "Extreme" -> 3
            else -> return@mapNotNull null
        }
        val end = seconds(p["ends"].text()) ?: seconds(p["expires"].text()) ?: return@mapNotNull null
        if (end <= now || p["status"].text() != "Actual" || p["messageType"].text() == "Cancel") return@mapNotNull null
        val start = seconds(p["onset"].text()) ?: seconds(p["effective"].text()) ?: now
        WeatherAlert(
            id = p["id"].text(), kind = alertKind(p["event"].text()), level = level, title = p["event"].text(), area = p["areaDesc"].text(),
            start = start, end = end, issued = seconds(p["sent"].text()) ?: start, source = p["senderName"].text().ifEmpty { "National Weather Service" },
            web = "https://www.weather.gov", text = p["description"].text(), advice = p["instruction"].text(),
        )
    }

// ── Towns ──

fun parsePlaces(json: String): List<Place> = parseJson(json)["results"].asArray().orEmpty().map(::readPlace)

private fun readPlace(r: kotlinx.serialization.json.JsonElement): Place {
    val name = r["name"].text()
    val areas = (1..4).map { r["admin$it"].text() }.filter { it.isNotEmpty() }
    return Place(
        id = r["id"].text(), name = name, region = areas.firstOrNull { it != name }.orEmpty(),
        country = r["country"].text(), countryCode = r["country_code"].text(),
        lat = r["latitude"].double(), lon = r["longitude"].double(), timezone = r["timezone"].text(), areas = areas,
    )
}

/** Names around a town asked by its number. */
fun parseAreas(json: String): List<String> = parseJson(json).let { r -> (1..4).map { r["admin$it"].text() } + r["name"].text() }.filter { it.isNotEmpty() }

/** One picture of the rain: when (seconds) and where its tiles are. */
data class RadarFrame(val time: Long, val base: String)

fun parseRadar(json: String): List<RadarFrame> {
    val root = parseJson(json)
    val host = root["host"].text()
    if (!host.startsWith("https://")) return emptyList()
    return root.path("radar", "past").asArray().orEmpty().map { RadarFrame(it["time"].double().toLong(), host + it["path"].text()) }
}
