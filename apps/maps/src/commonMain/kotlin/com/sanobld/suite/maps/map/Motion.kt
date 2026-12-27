package com.sanobld.suite.maps.map

import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.bearing
import com.sanobld.suite.maps.data.between
import com.sanobld.suite.maps.data.distance
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** One position to start from: on [route] at [done] metres when guided, free otherwise. */
data class Sample(
    val point: LatLon,
    val heading: Double?,
    /** Metres per second. */
    val speed: Double,
    val route: Route? = null,
    val done: Double = 0.0,
)

data class Pose(val point: LatLon, val heading: Double?)

/**
 * Where the arrow is drawn between two positions. A receiver tells where one was, once a second: going there
 * slowly would show the arrow a second behind the road. So it is carried forward at the speed known, along the
 * route when guided, and brought back gently on each new position. Without positions for a while at speed, in a
 * tunnel, it goes on along the route, as the large map apps do.
 */
class Motion {
    private var sample: Sample? = null
    private var age = 0.0
    private var last = 0L
    private var done = 0.0
    private var point: LatLon? = null
    private var heading: Double? = null

    /** Nothing left to move until the next position. */
    var still = true
        private set

    fun take(next: Sample) {
        val before = sample
        sample = next
        age = 0.0
        still = false
        // Another route, or a jump: shown where it is at once
        if (next.route != null) {
            if (before?.route?.points !== next.route.points || kotlin.math.abs(next.done - done) > 150) done = next.done
        } else {
            val shown = point
            if (shown == null || before?.route != null || distance(shown, next.point) > 300) point = next.point
        }
        if (point == null) point = next.point
        if (heading == null) heading = next.heading
    }

    /** The pose at the frame of [nanos]. */
    fun at(nanos: Long): Pose? {
        val s = sample ?: return null
        val dt = if (last == 0L || still) 0.016 else ((nanos - last) / 1e9).coerceIn(0.0, 0.1)
        last = nanos
        age += dt
        // How much of the gap to what is expected is closed during this frame
        val ease = 1 - exp(-4.0 * dt)
        val coasting = if (s.route != null && s.speed > TUNNEL_SPEED) TUNNEL_SECONDS else LEAD_SECONDS
        val ahead = minOf(age, coasting)
        val moving = if (age < coasting) s.speed else 0.0
        val route = s.route
        val shown: LatLon
        val way: Double?
        if (route != null && route.points.size > 1) {
            val expected = (s.done + s.speed * ahead).coerceIn(0.0, route.length)
            var next = done + moving * dt + (expected - done - moving * dt) * ease
            // A car does not back up because a position was a little behind: it waits
            if (next < done && done - expected < 25) next = done
            done = next.coerceIn(0.0, route.length)
            var i = 0
            var high = route.points.size - 2
            while (i < high) {
                val mid = (i + high + 1) / 2
                if (route.along[mid] <= done) i = mid else high = mid - 1
            }
            val length = route.along[i + 1] - route.along[i]
            val f = if (length > 0) ((done - route.along[i]) / length).coerceIn(0.0, 1.0) else 0.0
            shown = between(route.points[i], route.points[i + 1], f)
            way = bearing(route.points[i], route.points[i + 1])
            still = age >= coasting && kotlin.math.abs(expected - done) < 0.5 || s.speed < 0.3 && kotlin.math.abs(expected - done) < 0.5
        } else {
            val course = s.heading
            val expected = if (course != null && s.speed > 1) forward(s.point, course, s.speed * ahead) else s.point
            val from = point ?: s.point
            shown = between(from, expected, ease)
            way = course
            still = (age >= coasting || s.speed < 0.3) && distance(shown, expected) < 0.5
        }
        point = shown
        val old = heading
        heading = if (old == null || way == null) way else (old + ((way - old + 540) % 360 - 180) * (1 - exp(-8.0 * dt)) + 360) % 360
        if (still && way != null && kotlin.math.abs((way - (heading ?: way) + 540) % 360 - 180) > 1) still = false
        return Pose(shown, heading)
    }

    private fun forward(from: LatLon, course: Double, metres: Double): LatLon {
        val a = course * PI / 180
        return LatLon(from.lat + metres * cos(a) / 111_320.0, from.lon + metres * sin(a) / (111_320.0 * cos(from.lat * PI / 180)))
    }

    companion object {
        /** How long a position is carried forward, waiting for the next. */
        const val LEAD_SECONDS = 2.0
        /** Fast on the route with nothing heard: a tunnel. */
        const val TUNNEL_SPEED = 8.0
        const val TUNNEL_SECONDS = 45.0
    }
}
