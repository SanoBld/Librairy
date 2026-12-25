package com.sanobld.suite.maps.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.latAt
import com.sanobld.suite.maps.data.lonAt
import com.sanobld.suite.maps.data.worldX
import com.sanobld.suite.maps.data.worldY
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * What the map looks at. [zoom] is the usual web map zoom (256 dp wide world at 0), [bearing] the direction
 * at the top of the screen, [anchorY] where [center] sits on the height of the view.
 */
data class Camera(val center: LatLon, val zoom: Double = 15.0, val bearing: Double = 0.0, val anchorY: Float = 0.5f, val anchorX: Float = 0.5f) {
    fun worldSize(density: Float): Double = 256.0 * density * 2.0.pow(zoom)

    fun toScreen(p: LatLon, size: Size, density: Float): Offset = toScreen(worldX(p.lon), worldY(p.lat), size, density)

    fun toScreen(x: Double, y: Double, size: Size, density: Float): Offset {
        val w = worldSize(density)
        val dx = (x - worldX(center.lon)) * w
        val dy = (y - worldY(center.lat)) * w
        val a = -bearing * PI / 180
        return Offset(
            (size.width * anchorX + dx * cos(a) - dy * sin(a)).toFloat(),
            (size.height * anchorY + dx * sin(a) + dy * cos(a)).toFloat(),
        )
    }

    fun toWorld(at: Offset, size: Size, density: Float): Pair<Double, Double> {
        val w = worldSize(density)
        val sx = (at.x - size.width * anchorX).toDouble()
        val sy = (at.y - size.height * anchorY).toDouble()
        val a = bearing * PI / 180
        return (worldX(center.lon) + (sx * cos(a) - sy * sin(a)) / w) to (worldY(center.lat) + (sx * sin(a) + sy * cos(a)) / w)
    }

    fun toPoint(at: Offset, size: Size, density: Float): LatLon {
        val (x, y) = toWorld(at, size, density)
        return LatLon(latAt(y.coerceIn(0.0, 1.0)), lonAt(x))
    }

    /** The finger moved by [delta] pixels, and the map with it. */
    fun panned(delta: Offset, size: Size, density: Float): Camera =
        copy(center = toPoint(Offset(size.width * anchorX - delta.x, size.height * anchorY - delta.y), size, density))

    /** Zoom by [factor], keeping what is under [around] in place. */
    fun zoomed(factor: Float, around: Offset, size: Size, density: Float): Camera {
        if (factor <= 0f) return this
        val next = copy(zoom = (zoom + ln(factor.toDouble()) / ln(2.0)).coerceIn(3.0, 19.0))
        val held = toPoint(around, size, density)
        val moved = next.toScreen(held, size, density)
        return next.panned(around - moved, size, density)
    }

    /** Turns the map by [degrees], keeping what is under [around] in place. */
    fun rotated(degrees: Double, around: Offset, size: Size, density: Float): Camera {
        val next = copy(bearing = (bearing + degrees + 360) % 360)
        val held = toPoint(around, size, density)
        return next.panned(around - next.toScreen(held, size, density), size, density)
    }

    /** Part of the way from this view to [to], turning by the shorter side. */
    fun towards(to: Camera, t: Float): Camera {
        if (t >= 1f) return to
        fun mix(a: Double, b: Double) = a + (b - a) * t
        val z = mix(zoom, to.zoom)
        // While zooming, the centre moves so that one point of the screen stays put: the eye follows it
        val g = if (abs(to.zoom - zoom) < 0.05) t.toDouble() else (2.0.pow(-z) - 2.0.pow(-zoom)) / (2.0.pow(-to.zoom) - 2.0.pow(-zoom))
        val turn = (to.bearing - bearing + 540) % 360 - 180
        return Camera(
            LatLon(center.lat + (to.center.lat - center.lat) * g, center.lon + (to.center.lon - center.lon) * g),
            z, (bearing + turn * t + 360) % 360,
            anchorY + (to.anchorY - anchorY) * t, anchorX + (to.anchorX - anchorX) * t,
        )
    }

    companion object {
        /** Shows all of [points], with [margin] pixels around and [bottom] pixels hidden at the bottom. */
        fun fit(points: List<LatLon>, size: Size, density: Float, margin: Float = 48f * density, bottom: Float = 0f, top: Float = 0f, left: Float = 0f): Camera? {
            if (points.isEmpty() || size.width <= 0 || size.height <= 0) return null
            val xs = points.map { worldX(it.lon) }
            val ys = points.map { worldY(it.lat) }
            val w = max(xs.max() - xs.min(), 1e-7)
            val h = max(ys.max() - ys.min(), 1e-7)
            val height = max(size.height - bottom - top, size.height * 0.3f)
            val scale = min((size.width - left - 2 * margin) / w, (height - 2 * margin) / h).coerceAtLeast(1.0)
            val zoom = (ln(scale / (256 * density)) / ln(2.0)).coerceIn(3.0, 17.0)
            val center = LatLon(latAt((ys.max() + ys.min()) / 2), lonAt((xs.max() + xs.min()) / 2))
            return Camera(center, zoom, anchorY = (top + height / 2) / size.height, anchorX = (left + (size.width - left) / 2) / size.width)
        }
    }
}
