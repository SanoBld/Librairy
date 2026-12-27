package com.sanobld.suite.maps.data

import kotlin.math.abs
import kotlin.math.floor

/**
 * French law forbids telling where a speed camera is (Code de la route, R. 413-15). It allows "zones de danger":
 * stretches of road of at least 4 km on motorways, 2 km outside towns and 300 m in towns, in which the exact
 * place cannot be known. They are built here from the public list of fixed cameras of the Sécurité routière
 * (Licence Ouverte), and the list itself is never shown.
 */
class DangerZones(csv: String) {
    private class Camera(val at: LatLon, val limit: Int)

    private val grid = HashMap<Long, MutableList<Camera>>()

    init {
        for (line in csv.lineSequence()) {
            val f = line.split(',')
            val lat = f.getOrNull(0)?.toDoubleOrNull() ?: continue
            val lon = f.getOrNull(1)?.toDoubleOrNull() ?: continue
            grid.getOrPut(key(cell(lat), cell(lon))) { mutableListOf() } += Camera(LatLon(lat, lon), f.getOrNull(2)?.toIntOrNull() ?: 0)
        }
    }

    private fun cell(v: Double) = floor(v * 50).toInt()
    private fun key(a: Int, b: Int) = a.toLong() * 100_000 + b

    /** The zones of [route], in metres from its start, in order and never overlapping. */
    fun on(route: Route): List<Zone> {
        // Nearest point of the route to each camera close to it
        val near = HashMap<Camera, Pair<Double, Double>>()
        for (i in 0 until route.points.lastIndex) {
            val a = route.points[i]
            val b = route.points[i + 1]
            for (x in cell(minOf(a.lat, b.lat) - 0.001)..cell(maxOf(a.lat, b.lat) + 0.001)) {
                for (y in cell(minOf(a.lon, b.lon) - 0.001)..cell(maxOf(a.lon, b.lon) + 0.001)) {
                    for (c in grid[key(x, y)].orEmpty()) {
                        val (off, t) = project(c.at, a, b)
                        if (off > TOLERANCE) continue
                        if (off < (near[c]?.first ?: Double.MAX_VALUE)) near[c] = off to route.along[i] + (route.along[i + 1] - route.along[i]) * t
                    }
                }
            }
        }
        val zones = near.entries.map { (camera, hit) ->
            val index = route.along.indexOfLast { it <= hit.second }.coerceAtLeast(0)
            val length = lengthFor(maxOf(camera.limit, route.speedAt(index) ?: 0))
            // The camera is anywhere in the zone, never at a place one could work out; always the same for one camera
            val share = 0.2 + abs((camera.at.lat * 1e5 + camera.at.lon * 7e4).toLong() % 61) / 100.0
            val from = hit.second - length * share
            Zone(from.coerceAtLeast(0.0), (from + length).coerceAtMost(route.length))
        }.sortedBy { it.from }
        val merged = mutableListOf<Zone>()
        for (z in zones) {
            val last = merged.lastOrNull()
            if (last != null && z.from <= last.to) merged[merged.lastIndex] = last.copy(to = maxOf(last.to, z.to)) else merged += z
        }
        return merged
    }

    companion object {
        /** The list gives some places to a hundred metres only. */
        private const val TOLERANCE = 60.0

        /** At least what the agreement of 2011 asks; an unknown limit is taken as a road outside town. */
        fun lengthFor(limit: Int): Double = when {
            limit >= 110 -> 4_000.0
            limit in 1..50 -> 600.0
            else -> 2_000.0
        }
    }
}
