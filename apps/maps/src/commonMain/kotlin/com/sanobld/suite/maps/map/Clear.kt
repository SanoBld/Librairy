package com.sanobld.suite.maps.map

import androidx.compose.ui.geometry.Offset
import kotlin.math.floor

/**
 * The parts of the screen that must stay in sight, noted on a coarse grid: asking whether a building covers one
 * costs a few looks, even for hundreds of buildings at each frame.
 */
internal class Clear(private val cell: Float) {
    private val taken = HashSet<Long>()

    private fun key(x: Int, y: Int) = x.toLong() shl 32 or (y.toLong() and 0xFFFFFFFF)

    private fun at(x: Float, y: Float) {
        taken += key(floor(x / cell).toInt(), floor(y / cell).toInt())
    }

    fun line(from: Offset, to: Offset) {
        val steps = ((to - from).getDistance() / (cell / 2)).toInt().coerceIn(1, 400)
        for (i in 0..steps) at(from.x + (to.x - from.x) * i / steps, from.y + (to.y - from.y) * i / steps)
    }

    fun disc(centre: Offset, radius: Float) {
        var y = -radius
        while (y <= radius) {
            var x = -radius
            while (x <= radius) {
                if (x * x + y * y <= radius * radius) at(centre.x + x, centre.y + y)
                x += cell / 2
            }
            y += cell / 2
        }
    }

    fun meets(left: Float, top: Float, right: Float, bottom: Float): Boolean {
        if (taken.isEmpty()) return false
        val x0 = floor(left / cell).toInt()
        val x1 = floor(right / cell).toInt()
        val y0 = floor(top / cell).toInt()
        val y1 = floor(bottom / cell).toInt()
        // A huge box is one that covers the screen: no need to look
        if ((x1 - x0) * (y1 - y0) > 600) return true
        for (x in x0..x1) for (y in y0..y1) if (key(x, y) in taken) return true
        return false
    }
}
