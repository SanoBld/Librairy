package com.sanobld.suite.maps.data

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

@Serializable
data class LatLon(val lat: Double, val lon: Double)

private const val EARTH = 6_371_000.0
private fun rad(d: Double) = d * PI / 180
private fun deg(r: Double) = r * 180 / PI

/** Distance in metres. */
fun distance(a: LatLon, b: LatLon): Double {
    val x = sin(rad(b.lat - a.lat) / 2)
    val y = sin(rad(b.lon - a.lon) / 2)
    return 2 * EARTH * asin(sqrt((x * x + cos(rad(a.lat)) * cos(rad(b.lat)) * y * y).coerceIn(0.0, 1.0)))
}

/** Direction from [a] to [b], degrees clockwise from the north. */
fun bearing(a: LatLon, b: LatLon): Double {
    val dLon = rad(b.lon - a.lon)
    val y = sin(dLon) * cos(rad(b.lat))
    val x = cos(rad(a.lat)) * sin(rad(b.lat)) - sin(rad(a.lat)) * cos(rad(b.lat)) * cos(dLon)
    return (deg(atan2(y, x)) + 360) % 360
}

/** Web Mercator, the whole world in 0..1 on both axes. */
fun worldX(lon: Double) = (lon + 180) / 360

fun worldY(lat: Double): Double {
    val l = rad(lat.coerceIn(-85.0511, 85.0511))
    return (1 - ln(tan(l) + 1 / cos(l)) / PI) / 2
}

fun lonAt(x: Double) = x * 360 - 180

fun latAt(y: Double): Double {
    val n = PI * (1 - 2 * y)
    return deg(atan((exp(n) - exp(-n)) / 2))
}

/** Nearest point of the segment [a]-[b] to [p]: how far (metres) and where along the segment (0..1). */
fun project(p: LatLon, a: LatLon, b: LatLon): Pair<Double, Double> {
    // Flat around p: exact enough on the length of a road segment
    val k = cos(rad(p.lat)) * EARTH * PI / 180
    val m = EARTH * PI / 180
    val ax = (a.lon - p.lon) * k
    val ay = (a.lat - p.lat) * m
    val dx = (b.lon - a.lon) * k
    val dy = (b.lat - a.lat) * m
    val len = dx * dx + dy * dy
    val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
    return hypot(ax + t * dx, ay + t * dy) to t
}

fun between(a: LatLon, b: LatLon, t: Double) = LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)

/** Google's encoded polyline. IGN uses 5 decimals, Valhalla 6. */
fun decodePolyline(text: String, decimals: Int): List<LatLon> {
    var factor = 1.0
    repeat(decimals) { factor *= 10 }
    val out = ArrayList<LatLon>(text.length / 4)
    var i = 0
    var lat = 0L
    var lon = 0L
    fun next(): Long {
        var shift = 0
        var value = 0L
        while (i < text.length) {
            val c = text[i++].code - 63
            value = value or ((c and 0x1f).toLong() shl shift)
            shift += 5
            if (c < 0x20) break
        }
        return if (value and 1L != 0L) (value shr 1).inv() else value shr 1
    }
    while (i < text.length) {
        lat += next()
        lon += next()
        out.add(LatLon(lat / factor, lon / factor))
    }
    return out
}
