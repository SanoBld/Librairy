package com.sanobld.suite.maps.map

import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.distance

/**
 * What tells its position now and then, moved from one to the next instead of jumping. Each way takes as long
 * as the wait before it, so that the mark is still under way when the next position comes.
 */
internal class Glide {
    class Mark(val point: LatLon, val heading: Double?)

    private class Run(var from: Mark, var to: Mark, var since: Long, var millis: Long)

    private val runs = HashMap<String, Run>()

    /** Some mark is still under way: draw another frame. */
    var moving = false
        private set

    fun at(id: String, point: LatLon, heading: Double?, now: Long): Mark {
        val told = Mark(point, heading)
        val run = runs.getOrPut(id) { Run(told, told, now, 0) }
        if (run.to.point != point || run.to.heading != heading) {
            // Too far to have been driven: it is simply there
            val jump = distance(run.to.point, point) > 600
            run.from = if (jump) told else between(run, now)
            run.to = told
            run.millis = if (jump) 0 else (now - run.since).coerceIn(300, 4_000)
            run.since = now
        }
        if (now - run.since < run.millis) moving = true
        return between(run, now)
    }

    /** Before the marks of a frame: those that are gone are forgotten. */
    fun frame(ids: Set<String>) {
        moving = false
        runs.keys.retainAll(ids)
    }

    private fun between(run: Run, now: Long): Mark {
        val t = if (run.millis <= 0) 1.0 else ((now - run.since).toDouble() / run.millis).coerceIn(0.0, 1.0)
        if (t >= 1.0) return run.to
        val a = run.from
        val b = run.to
        val heading = if (a.heading != null && b.heading != null) a.heading + ((b.heading - a.heading + 540) % 360 - 180) * t else b.heading
        return Mark(LatLon(a.point.lat + (b.point.lat - a.point.lat) * t, a.point.lon + (b.point.lon - a.point.lon) * t), heading)
    }
}
