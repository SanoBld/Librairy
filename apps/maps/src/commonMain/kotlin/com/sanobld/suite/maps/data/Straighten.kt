package com.sanobld.suite.maps.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

/**
 * A walking route follows every kerb and crossing, which reads as a jitter on the map. The jogs under
 * [tolerance] metres are flattened; the number of points stays, so that the steps still fall where they did.
 */
fun straightened(points: List<LatLon>, tolerance: Double = 4.0): List<LatLon> {
    if (points.size < 3) return points
    val east = 111_320.0 * cos(points.first().lat * PI / 180)
    val x = DoubleArray(points.size) { points[it].lon * east }
    val y = DoubleArray(points.size) { points[it].lat * 111_200.0 }
    val kept = BooleanArray(points.size).also { it[0] = true; it[points.lastIndex] = true }
    // Douglas and Peucker, without recursion: the farthest point of a stretch is kept when it stands out
    val stretches = ArrayDeque<Pair<Int, Int>>().apply { add(0 to points.lastIndex) }
    while (stretches.isNotEmpty()) {
        val (a, b) = stretches.removeLast()
        var worst = tolerance
        var at = -1
        for (i in a + 1 until b) {
            val dx = x[b] - x[a]
            val dy = y[b] - y[a]
            val long = dx * dx + dy * dy
            val t = if (long == 0.0) 0.0 else (((x[i] - x[a]) * dx + (y[i] - y[a]) * dy) / long).coerceIn(0.0, 1.0)
            val off = hypot(x[i] - x[a] - dx * t, y[i] - y[a] - dy * t)
            if (off > worst) {
                worst = off
                at = i
            }
        }
        if (at >= 0) {
            kept[at] = true
            stretches.add(a to at)
            stretches.add(at to b)
        }
    }
    // The points in between are laid on the straight line, as far along it as they were along the way
    val out = points.toMutableList()
    var a = 0
    for (b in 1..points.lastIndex) {
        if (!kept[b]) continue
        var total = 0.0
        for (i in a until b) total += hypot(x[i + 1] - x[i], y[i + 1] - y[i])
        var done = 0.0
        for (i in a + 1 until b) {
            done += hypot(x[i] - x[i - 1], y[i] - y[i - 1])
            val t = if (total == 0.0) 0.0 else done / total
            out[i] = LatLon(points[a].lat + (points[b].lat - points[a].lat) * t, points[a].lon + (points[b].lon - points[a].lon) * t)
        }
        a = b
    }
    return out
}
