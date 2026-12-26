package com.sanobld.suite.maps.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A flat map leaned back by [degrees] around the point of the screen at [anchorY] of its height, seen in
 * perspective. Worked out here rather than by a layer of the system, so that all systems show the same.
 */
class Lens(degrees: Float, private val screen: Size, anchorY: Float, anchorX: Float = 0.5f) {
    val pivot = Offset(screen.width * anchorX, screen.height * anchorY)
    private val c = cos(degrees * PI / 180).toFloat()
    private val s = sin(degrees * PI / 180).toFloat()
    /** Distance of the eye. */
    private val d = screen.height * 2f

    /** Where a point of the flat map is seen. */
    fun project(flat: Offset): Offset {
        val u = flat.x - pivot.x
        val v = flat.y - pivot.y
        val w = 1 - v * s / d
        return Offset(pivot.x + u / w, pivot.y + v * c / w)
    }

    /** Where the point [height] pixels above [flat] is seen: what gives the buildings their walls. */
    fun lift(x: Float, y: Float, height: Float): Offset {
        val u = x - pivot.x
        val v = y - pivot.y
        val w = 1 - (v * s + height * c) / d
        return Offset(pivot.x + u / w, pivot.y + (v * c - height * s) / w)
    }

    /** How much the ground is shortened at the pivot: what stands there is drawn with the same. */
    val squash get() = c

    /** The point of the flat map under the eye: walls turned towards it are seen. */
    val eye get() = Offset(pivot.x, pivot.y + d * s)

    /** The point of the flat map seen at [at]. */
    fun unproject(at: Offset): Offset {
        val y = at.y - pivot.y
        val v = y * d / (d * c + y * s)
        return Offset(pivot.x + (at.x - pivot.x) * (1 - v * s / d), pivot.y + v)
    }

    /** The part of the flat map that the screen shows. */
    val area: Rect = run {
        val left = unproject(Offset(0f, 0f))
        val right = unproject(Offset(screen.width, 0f))
        val bottom = unproject(Offset(0f, screen.height))
        Rect(minOf(left.x, 0f), left.y, maxOf(right.x, screen.width), bottom.y)
    }

    /** How many times smaller across the point at [y] of the flat map is seen: 1 at the pivot. */
    fun depth(y: Float): Float = 1 - (y - pivot.y) * s / d

    /** The same as [project], for a canvas. */
    val matrix: Matrix = Matrix().also { m ->
        val k1 = -s / d
        val k0 = 1 + pivot.y * s / d
        m[1, 0] = pivot.x * k1
        m[3, 0] = pivot.x * (k0 - 1)
        m[1, 1] = c + pivot.y * k1
        m[3, 1] = pivot.y * (k0 - c)
        m[1, 3] = k1
        m[3, 3] = k0
    }
}
