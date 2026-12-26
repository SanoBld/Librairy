package com.sanobld.suite.maps.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.distance

/** The stretches of a trip with stops are told apart by shades of one colour: plain, lighter, deeper. */
fun legShade(color: Color, leg: Int): Color = when (leg % 3) {
    1 -> lerp(color, Color.White, 0.42f)
    2 -> lerp(color, Color.Black, 0.38f)
    else -> color
}

/** Metres from the start where each stretch ends: at each stop, then at the arrival. */
fun legEnds(route: Route, stops: List<LatLon>): List<Double> {
    var from = 0
    val ends = stops.map { stop ->
        var best = from
        var near = Double.MAX_VALUE
        for (i in from..route.points.lastIndex) {
            val d = distance(route.points[i], stop)
            if (d < near) {
                near = d
                best = i
            }
        }
        from = best
        route.along[best]
    }
    return ends + route.length
}
