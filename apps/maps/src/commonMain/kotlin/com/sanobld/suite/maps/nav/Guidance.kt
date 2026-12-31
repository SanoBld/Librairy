package com.sanobld.suite.maps.nav

import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.Step
import com.sanobld.suite.maps.data.between
import com.sanobld.suite.maps.data.project

/** One answer of the position sensor. [heading] in degrees, [speed] in m/s, [accuracy] in metres. */
data class Fix(val point: LatLon, val heading: Double? = null, val speed: Double = 0.0, val accuracy: Float = 0f)

/** Where the person is along a route. */
data class Progress(
    /** Segment of the route: between points [index] and [index]+1. */
    val index: Int,
    /** Metres done from the start. */
    val done: Double,
    /** Metres between the position and the route. */
    val off: Double,
    /** The position moved onto the route. */
    val on: LatLon,
    val next: Step?,
    val after: Step?,
    val toNext: Double,
    val remaining: Double,
    val secondsLeft: Double,
    val street: String,
)

/**
 * Finds [point] on the route. It looks first just ahead of [from], so that a road passed twice is not taken for
 * the other time, and on the whole route only when nothing near is found.
 */
fun progress(route: Route, point: LatLon, from: Int = 0): Progress {
    val last = route.points.lastIndex - 1
    var best = Double.MAX_VALUE
    var index = from.coerceIn(0, last)
    var t = 0.0
    fun look(range: IntRange) {
        for (i in range) {
            val (d, at) = project(point, route.points[i], route.points[i + 1])
            if (d < best) {
                best = d
                index = i
                t = at
            }
        }
    }
    val start = (from - 3).coerceAtLeast(0)
    var end = start
    while (end < last && route.along[end] - route.along[from.coerceIn(0, last)] < 800) end++
    look(start..end)
    // Lost around here: looked for along the whole route, taken only if clearly closer, so that a road that
    // passes near again later (a loop, a way back) does not draw the guidance to it
    if (best > 60) {
        val near = Triple(best, index, t)
        look(0..last)
        if (near.first - best < 30) {
            best = near.first
            index = near.second
            t = near.third
        }
    }
    val done = route.along[index] + (route.along[index + 1] - route.along[index]) * t
    // The next instruction is the first one still ahead; the departure is where one already is
    val ahead = route.steps.indexOfFirst { route.along[it.at.coerceIn(0, route.points.lastIndex)] > done + 1 && it.at > 0 }
    val next = route.steps.getOrNull(ahead) ?: route.steps.lastOrNull()
    val toNext = next?.let { route.along[it.at.coerceIn(0, route.points.lastIndex)] - done }?.coerceAtLeast(0.0) ?: 0.0
    val remaining = (route.length - done).coerceAtLeast(0.0)
    return Progress(
        index, done, best, between(route.points[index], route.points[index + 1], t), next, route.steps.getOrNull(ahead + 1).takeIf { ahead >= 0 },
        toNext, remaining,
        (if (route.length > 0) route.seconds * remaining / route.length else 0.0) + route.events.filter { it.until > done }.sumOf { it.event.delay },
        route.steps.lastOrNull { it.at <= index }?.street.orEmpty(),
    )
}
