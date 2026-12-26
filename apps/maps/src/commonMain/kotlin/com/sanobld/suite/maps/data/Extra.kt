package com.sanobld.suite.maps.data

import com.sanobld.suite.core.asArray
import com.sanobld.suite.core.double
import com.sanobld.suite.core.get
import com.sanobld.suite.core.int
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.path
import com.sanobld.suite.core.text

/** The sky at a place and time, from MET Norway. */
data class Weather(val celsius: Int, val sky: Sky, val windKmh: Int, val rainMm: Double, val time: String)

enum class Sky { Clear, PartCloudy, Cloudy, Fog, Rain, Sleet, Snow, Thunder }

/** The hours ahead, soonest first. */
fun parseWeather(json: String): List<Weather> = parseJson(json).path("properties", "timeseries").asArray().orEmpty().take(48).mapNotNull { t ->
    val now = t.path("data", "instant", "details")
    val next = t.path("data", "next_1_hours").let { if (it.path("summary", "symbol_code").text().isEmpty()) t.path("data", "next_6_hours") else it }
    val code = next.path("summary", "symbol_code").text()
    if (code.isEmpty()) return@mapNotNull null
    val sky = when {
        "thunder" in code -> Sky.Thunder
        "snow" in code -> Sky.Snow
        "sleet" in code -> Sky.Sleet
        "rain" in code -> Sky.Rain
        code.startsWith("fog") -> Sky.Fog
        code.startsWith("clearsky") -> Sky.Clear
        code.startsWith("fair") || code.startsWith("partlycloudy") -> Sky.PartCloudy
        else -> Sky.Cloudy
    }
    Weather(
        kotlin.math.floor(now.path("air_temperature").double() + 0.5).toInt(), sky,
        (now.path("wind_speed").double() * 3.6 + 0.5).toInt(), next.path("details", "precipitation_amount").double(), t.path("time").text(),
    )
}

/** The same from Open-Meteo, for when the first does not answer. Hours before [now] are left out. */
fun parseOpenMeteo(json: String, now: String): List<Weather> {
    val hourly = parseJson(json)["hourly"]
    val times = hourly["time"].asArray().orEmpty()
    return times.indices.mapNotNull { i ->
        val time = times[i].text() + ":00Z"
        if (time.take(13) < now.take(13)) return@mapNotNull null
        fun value(key: String) = hourly[key].asArray()?.getOrNull(i)
        val sky = when (value("weather_code").int()) {
            0 -> Sky.Clear
            1, 2 -> Sky.PartCloudy
            45, 48 -> Sky.Fog
            in 51..65, in 80..82 -> Sky.Rain
            66, 67 -> Sky.Sleet
            in 71..77, 85, 86 -> Sky.Snow
            in 95..99 -> Sky.Thunder
            else -> Sky.Cloudy
        }
        Weather(
            kotlin.math.floor(value("temperature_2m").double() + 0.5).toInt(), sky,
            (value("wind_speed_10m").double() + 0.5).toInt(), value("precipitation").double(), time,
        )
    }.take(48)
}

/** An opinion left on Mangrove, an open service of reviews (CC BY 4.0). [rating] is out of 5. */
data class Review(val rating: Double, val text: String, val author: String, val seconds: Long)

private fun plain(s: String) = s.lowercase().map { c ->
    when (c) { 'é', 'è', 'ê', 'ë' -> 'e'; 'à', 'â', 'ä' -> 'a'; 'î', 'ï' -> 'i'; 'ô', 'ö' -> 'o'; 'ù', 'û', 'ü' -> 'u'; 'ç' -> 'c'; else -> c }
}.filter { it.isLetterOrDigit() }.joinToString("")

/** "%C3%A9" back to "é". */
internal fun unescape(s: String): String {
    val bytes = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        val hex = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) {
            bytes += hex.toByte()
            i += 3
        } else {
            val end = if (s[i].isHighSurrogate() && i + 1 < s.length) i + 2 else i + 1
            s.substring(i, end).encodeToByteArray().forEach { bytes += it }
            i = end
        }
    }
    return bytes.toByteArray().decodeToString()
}

/** The reviews of the place named [name], out of all those of its square of map, newest first. */
fun parseReviews(json: String, name: String): List<Review> {
    val wanted = plain(name)
    if (wanted.length < 3) return emptyList()
    return parseJson(json).path("reviews").asArray().orEmpty().mapNotNull { r ->
        val p = r["payload"]
        val subject = p["sub"].text()
        val of = plain(unescape(subject.substringAfter("q=", "").substringBefore('&')))
        if (of.length < 3 || !(of.contains(wanted) || wanted.contains(of))) return@mapNotNull null
        val rating = p["rating"].int(-1)
        val text = p["opinion"].text()
        if (rating < 0 && text.isEmpty()) return@mapNotNull null
        Review(if (rating < 0) -1.0 else rating / 20.0, text, p.path("metadata", "nickname").text(), p["iat"].double().toLong())
    }.sortedByDescending { it.seconds }
}

/** The start of an article of Wikipedia. */
data class Article(val title: String, val text: String, val page: String, val image: String)

fun parseArticle(json: String): Article? {
    val root = parseJson(json)
    val text = root.path("extract").text()
    if (text.isEmpty()) return null
    val image = root.path("thumbnail", "source").text()
    return Article(root.path("title").text(), text, root.path("content_urls", "mobile", "page").text(), image.takeIf { it.startsWith("https://") }.orEmpty())
}
