@file:OptIn(ExperimentalResourceApi::class)

package com.sanobld.suite.weather.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.weather.resources.Res
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.tan

/** One outline of the map, in map units. Its path is only built when it comes on screen. */
class MapShape(private val points: FloatArray, private val closed: Boolean) {
    val bounds: Rect

    init {
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        for (i in points.indices step 2) {
            l = minOf(l, points[i]); r = maxOf(r, points[i])
            t = minOf(t, points[i + 1]); b = maxOf(b, points[i + 1])
        }
        bounds = Rect(l, t, r, b)
    }

    val path: Path by lazy(LazyThreadSafetyMode.NONE) {
        Path().apply {
            moveTo(points[0], points[1])
            for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
            if (closed) close()
        }
    }
}

class MapCity(val rank: Int, val at: Offset, val name: String)

class MapLevel(val countries: List<MapShape>, val lakes: List<MapShape>, val regions: List<MapShape>)

/** The map inside the app (tools/make_map.py): coarse for the whole world, fine from close. */
class WorldMap(val fine: MapLevel, val coarse: MapLevel, val cities: List<MapCity>) {
    companion object {
        /** The world is a square of this many units. */
        const val SIZE = 262_144f

        private var loaded: WorldMap? = null
        private val lock = Mutex()

        suspend fun load(): WorldMap = lock.withLock {
            loaded ?: withContext(IoDispatcher) { read(Res.readBytes("files/map.bin")) }.also { loaded = it }
        }

        internal fun read(data: ByteArray): WorldMap {
            var pos = 0
            fun number(): Int {
                var out = 0
                var shift = 0
                while (true) {
                    val b = data[pos++].toInt()
                    out = out or ((b and 127) shl shift)
                    if (b >= 0) return out
                    shift += 7
                }
            }
            fun signed(): Int = number().let { (it ushr 1) xor -(it and 1) }
            fun shapes(closed: Boolean): List<MapShape> = List(number()) {
                val n = number()
                var x = 0
                var y = 0
                val pts = FloatArray(n * 2)
                for (i in 0 until n) {
                    x += signed()
                    y += signed()
                    pts[i * 2] = x.toFloat()
                    pts[i * 2 + 1] = y.toFloat()
                }
                MapShape(pts, closed)
            }
            val countries = shapes(true)
            val countriesFar = shapes(true)
            val lakes = shapes(true)
            val lakesFar = shapes(true)
            val regions = shapes(false)
            val regionsFar = shapes(false)
            val cities = List(number()) {
                val rank = number()
                val x = number()
                val y = number()
                val n = number()
                MapCity(rank, Offset(x.toFloat(), y.toFloat()), data.decodeToString(pos, pos + n)).also { pos += n }
            }
            return WorldMap(MapLevel(countries, lakes, regions), MapLevel(countriesFar, lakesFar, regionsFar), cities)
        }

        /** Position on the web mercator square, 0 to 1 on both sides. */
        fun project(lat: Double, lon: Double): Pair<Double, Double> {
            val rad = lat.coerceIn(-85.05, 85.05) * PI / 180
            return (lon + 180) / 360 to (1 - ln(tan(rad) + 1 / kotlin.math.cos(rad)) / PI) / 2
        }
    }
}
