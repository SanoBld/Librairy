package com.sanobld.suite.maps.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.TileId
import com.sanobld.suite.maps.data.TileStore
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What is drawn over the map. */
data class Overlay(
    /** The routes, and which one is chosen. The others are grey. */
    val routes: List<List<LatLon>> = emptyList(),
    val chosen: Int = 0,
    /** Point of the chosen route where the person is: before it, the route is faded. */
    val passed: Int = 0,
    val destination: LatLon? = null,
    val stops: List<LatLon> = emptyList(),
    val saved: List<LatLon> = emptyList(),
    val me: LatLon? = null,
    val heading: Double? = null,
    val accuracy: Float = 0f,
    /** The position is drawn as an arrow, for guidance. */
    val arrow: Boolean = false,
)

/** Draws the map. Keeps the measured texts from one frame to the next. */
class MapRenderer(private val measurer: TextMeasurer) {
    private val texts = HashMap<String, TextLayoutResult>()
    private var textColors: MapColors? = null

    fun DrawScope.draw(camera: Camera, tiles: TileStore<TileData>, colors: MapColors, overlay: Overlay, buildings: Boolean = true) {
        drawRect(colors.land)
        val drawn = visibleCells(camera).map { id -> id to source(tiles, id) }
        ground(camera, drawn, colors, buildings)
        routes(camera, overlay, colors)
        names(camera, drawn, colors)
        for (p in overlay.saved) dot(camera.toScreen(p, size, density), 7f * density, colors.marker, colors.halo)
        for (p in overlay.stops) dot(camera.toScreen(p, size, density), 9f * density, colors.routeCasing, colors.halo)
        overlay.destination?.let { pin(camera.toScreen(it, size, density), colors) }
        overlay.me?.let { me(camera, it, overlay, colors) }
    }

    /** The squares of the ground on screen. Above the zoom of the data (14), a square is a part of a tile. */
    private fun DrawScope.visibleCells(camera: Camera): List<TileId> {
        val z = floor(camera.zoom - 0.3).toInt().coerceIn(0, 18)
        val n = 1 shl z
        val corners = listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height))
            .map { camera.toWorld(it, size, density) }
        val x0 = floor(corners.minOf { it.first } * n).toInt().coerceIn(0, n - 1)
        val x1 = floor(corners.maxOf { it.first } * n).toInt().coerceIn(0, n - 1)
        val y0 = floor(corners.minOf { it.second } * n).toInt().coerceIn(0, n - 1)
        val y1 = floor(corners.maxOf { it.second } * n).toInt().coerceIn(0, n - 1)
        val out = mutableListOf<TileId>()
        for (x in x0..min(x1, x0 + 11)) for (y in y0..min(y1, y0 + 11)) out += TileId(z, x, y)
        return out
    }

    /** The tile of the square, or while it is on its way the part of a tile above it that covers the same ground. */
    private fun source(tiles: TileStore<TileData>, cell: TileId): Pair<TileId, TileData>? {
        var data = cell
        while (data.z > 14) data = data.parent()
        tiles.get(data)?.let { return data to it }
        repeat(4) {
            if (data.z == 0) return null
            data = data.parent()
            tiles.peek(data)?.let { return data to it }
        }
        return null
    }

    /** A square drawn once into a picture, then only moved and turned: drawing the roads at each frame is too slow. */
    private class Picture(val held: TileId, val size: Int, val image: ImageBitmap)

    private val pictures = LinkedHashMap<TileId, Picture>()
    private var drawnWith: Pair<MapColors, Boolean>? = null

    /** Some pictures are still the ones of another zoom: draw again. */
    var pending = false
        private set

    private fun DrawScope.ground(camera: Camera, cells: List<Pair<TileId, Pair<TileId, TileData>?>>, colors: MapColors, buildings: Boolean) {
        val withBuildings = buildings && camera.zoom >= 14.5
        if (drawnWith != colors to withBuildings) {
            pictures.clear()
            drawnWith = colors to withBuildings
        }
        pending = false
        var budget = 3
        val world = camera.worldSize(density)
        for ((cell, data) in cells) {
            val (held, tile) = data ?: continue
            val n = (1 shl cell.z).toDouble()
            val side = (world / n).toFloat()
            // Sizes in steps, so that a slow zoom does not draw everything at each frame
            val wanted = ((side / 96).roundToInt() * 96).coerceIn(192, 960)
            var picture = pictures.remove(cell)
            val exact = picture != null && picture.held == held && picture.size == wanted
            if (picture == null || picture.held != held || (!exact && budget > 0)) {
                picture = Picture(held, wanted, picture(cell, held, tile, wanted, side, camera.zoom, colors, withBuildings))
                budget--
            } else if (!exact) {
                pending = true
            }
            pictures[cell] = picture
            val origin = camera.toScreen(cell.x / n, cell.y / n, size, density)
            withTransform({
                translate(origin.x, origin.y)
                rotate(-camera.bearing.toFloat(), Offset.Zero)
                // Half a pixel of overlap hides the seam between two squares
                val scale = (side + 1f) / picture.image.width
                scale(scale, scale, Offset.Zero)
            }) { drawImage(picture.image, filterQuality = FilterQuality.Low) }
        }
        while (pictures.size > maxOf(32, cells.size + 8)) pictures.remove(pictures.keys.first())
    }

    /** Draws the square [cell] from the tile [held] into [px] pixels, which will cover [side] pixels of the screen. */
    private fun DrawScope.picture(cell: TileId, held: TileId, tile: TileData, px: Int, side: Float, zoom: Double, c: MapColors, buildings: Boolean): ImageBitmap {
        val image = ImageBitmap(px, px)
        val part = EXTENT / (1 shl (cell.z - held.z))
        val left = (cell.x - (held.x shl (cell.z - held.z))) * part
        val top = (cell.y - (held.y shl (cell.z - held.z))) * part
        val scale = px / part
        // Widths are meant on screen: the picture is stretched by side / px when shown
        val shrink = px / side
        val screen = Density(density * shrink, fontScale)
        CanvasDrawScope().draw(screen, layoutDirection, Canvas(image), Size(px.toFloat(), px.toFloat())) {
            drawRect(c.land)
            withTransform({
                scale(scale, scale, Offset.Zero)
                translate(-left, -top)
            }) {
                // The fills first, then the roads from the smallest to the biggest
                for (paint in Paint.entries) {
                    if (paint == Paint.Building && !buildings) continue
                    val path = tile.shapes[paint] ?: continue
                    val casing = casingWidth(paint, zoom)
                    if (casing > 0) drawPath(path, c.casing, style = stroke(casing / scale))
                    shape(paint, path, scale, zoom, c)
                }
            }
        }
        return image
    }

    private fun DrawScope.stroke(width: Float, effect: PathEffect? = null) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect)

    /** Width of a road on screen, in pixels, that grows with the zoom. */
    private fun DrawScope.roadWidth(paint: Paint, zoom: Double): Float {
        val (base, from) = when (paint) {
            Paint.Motorway -> 2.6 to 5.0
            Paint.Primary -> 2.2 to 8.0
            Paint.Secondary -> 1.8 to 10.0
            Paint.Minor -> 1.4 to 12.0
            Paint.Service -> 1.0 to 14.0
            Paint.Path -> 0.55 to 15.5
            else -> return 0f
        }
        if (zoom < from) return 0f
        return (base * 1.45.pow(max(0.0, zoom - 12)) * density).toFloat()
    }

    private fun DrawScope.casingWidth(paint: Paint, zoom: Double): Float {
        if (paint == Paint.Path || zoom < 13) return 0f
        val w = roadWidth(paint, zoom)
        return if (w > 0) w + 2f * density else 0f
    }

    private fun DrawScope.shape(paint: Paint, path: Path, scale: Float, zoom: Double, c: MapColors) {
        when (paint) {
            Paint.Park -> drawPath(path, c.park, style = Fill)
            Paint.Wood -> drawPath(path, c.wood, style = Fill)
            Paint.Residential -> drawPath(path, c.residential, style = Fill)
            Paint.Water -> drawPath(path, c.water, style = Fill)
            Paint.Building -> drawPath(path, c.building, style = Fill)
            Paint.River -> drawPath(path, c.water, style = stroke(2f * density / scale))
            Paint.Rail -> if (zoom >= 12) drawPath(path, c.rail, style = stroke(1.4f * density / scale))
            Paint.Boundary -> drawPath(path, c.boundary, style = stroke(1.2f * density / scale, PathEffect.dashPathEffect(floatArrayOf(8f * density / scale, 6f * density / scale))))
            Paint.Path -> roadWidth(paint, zoom).let { w ->
                if (w > 0) drawPath(path, c.path.copy(alpha = 0.6f), style = stroke(w / scale, PathEffect.dashPathEffect(floatArrayOf(1.5f * w / scale, 2.5f * w / scale))))
            }
            else -> roadWidth(paint, zoom).let { w ->
                val color: Color = when (paint) {
                    Paint.Motorway -> c.motorway
                    Paint.Primary -> c.primary
                    Paint.Secondary -> c.secondary
                    else -> c.road
                }
                if (w > 0) drawPath(path, color, style = stroke(w / scale))
            }
        }
    }

    private fun DrawScope.routes(camera: Camera, overlay: Overlay, c: MapColors) {
        fun path(points: List<LatLon>, from: Int, to: Int): Path {
            val path = Path()
            var last = Offset.Zero
            for (i in from..to) {
                val at = camera.toScreen(points[i], size, density)
                if (i == from) path.moveTo(at.x, at.y)
                // Points closer than a pixel add nothing: a long route has many thousands
                else if ((at - last).getDistanceSquared() < 2f && i != to) continue
                else path.lineTo(at.x, at.y)
                last = at
            }
            return path
        }
        overlay.routes.forEachIndexed { i, points ->
            if (i == overlay.chosen || points.size < 2) return@forEachIndexed
            drawPath(path(points, 0, points.lastIndex), c.routeOther, style = stroke(6f * density))
        }
        val points = overlay.routes.getOrNull(overlay.chosen)?.takeIf { it.size > 1 } ?: return
        val from = overlay.passed.coerceIn(0, points.lastIndex)
        if (from > 0) drawPath(path(points, 0, from), c.routeOther, style = stroke(6f * density))
        if (from < points.lastIndex) {
            val ahead = path(points, from, points.lastIndex)
            drawPath(ahead, c.routeCasing, style = stroke(11f * density))
            drawPath(ahead, c.route, style = stroke(7f * density))
        }
    }

    private fun DrawScope.text(value: String, style: TextStyle): TextLayoutResult =
        texts.getOrPut("${style.fontSize.value}|${style.color.value}|$value|${style.drawStyle != null}") {
            measurer.measure(value, style, maxLines = 1, density = this)
        }

    private fun DrawScope.names(camera: Camera, drawn: List<Pair<TileId, Pair<TileId, TileData>?>>, c: MapColors) {
        if (textColors != c || texts.size > 600) {
            texts.clear()
            textColors = c
        }
        val all = mutableListOf<Pair<Name, TileId>>()
        for (data in drawn.mapNotNull { it.second }.distinctBy { it.first }) {
            for (name in data.second.names) {
                if (name.kind == NameKind.Street && camera.zoom < if (name.rank == 3) 16.0 else 14.0) continue
                if (name.kind == NameKind.Place && camera.zoom < 11) continue
                all += name to data.first
            }
        }
        all.sortWith(compareBy({ it.first.kind != NameKind.Town }, { it.first.kind }, { it.first.rank }))
        val taken = mutableListOf<Rect>()
        val written = mutableSetOf<String>()
        for ((name, id) in all) {
            if (taken.size >= 60) break
            if (name.text in written) continue
            val n = (1 shl id.z).toDouble()
            val at = camera.toScreen((id.x + name.x / EXTENT) / n, (id.y + name.y / EXTENT) / n, size, density)
            if (at.x < 0 || at.y < 0 || at.x > size.width || at.y > size.height) continue
            val style = when (name.kind) {
                NameKind.Town -> TextStyle(c.text, 15.sp, FontWeight.Bold)
                NameKind.Place -> TextStyle(c.text, 12.sp, FontWeight.Medium)
                NameKind.Street -> TextStyle(c.text, 11.sp, FontWeight.Medium)
            }
            val layout = text(name.text, style)
            val w = layout.size.width.toFloat()
            val h = layout.size.height.toFloat()
            var angle = 0f
            if (name.kind == NameKind.Street) {
                // Not on a piece of road shorter than its name
                if (name.length * camera.worldSize(density) / n / EXTENT < w * 0.6f) continue
                angle = name.angle - camera.bearing.toFloat()
                while (angle > 90) angle -= 180
                while (angle < -90) angle += 180
            }
            val turned = kotlin.math.abs(angle) * (kotlin.math.PI / 180)
            val bw = (w * kotlin.math.cos(turned) + h * kotlin.math.sin(turned)).toFloat()
            val bh = (w * kotlin.math.sin(turned) + h * kotlin.math.cos(turned)).toFloat()
            val box = Rect(at.x - bw / 2 - 4, at.y - bh / 2 - 4, at.x + bw / 2 + 4, at.y + bh / 2 + 4)
            if (taken.any { it.overlaps(box) }) continue
            taken += box
            written += name.text
            val corner = Offset(at.x - w / 2, at.y - h / 2)
            val halo = text(name.text, style.copy(color = c.halo, drawStyle = Stroke(3f * density, join = StrokeJoin.Round)))
            rotate(angle, at) {
                drawText(halo, topLeft = corner)
                // Fill is explicit: Android keeps the stroke of the halo on the shared text paint otherwise
                drawText(layout, topLeft = corner, drawStyle = Fill)
            }
        }
    }

    private fun DrawScope.dot(at: Offset, radius: Float, color: Color, ring: Color) {
        drawCircle(ring, radius + 2.5f * density, at)
        drawCircle(color, radius, at)
    }

    private fun DrawScope.pin(at: Offset, c: MapColors) {
        val r = 13f * density
        val head = Offset(at.x, at.y - 2f * r)
        val tail = Path().apply {
            moveTo(at.x, at.y)
            lineTo(head.x - r * 0.8f, head.y + r * 0.55f)
            lineTo(head.x + r * 0.8f, head.y + r * 0.55f)
            close()
        }
        drawOval(Color(0x40000000), Offset(at.x - r * 0.5f, at.y - r * 0.18f), androidx.compose.ui.geometry.Size(r, r * 0.36f))
        drawPath(tail, c.marker)
        drawCircle(c.marker, r, head)
        drawCircle(c.onMarker, r * 0.4f, head)
    }

    private fun DrawScope.me(camera: Camera, p: LatLon, overlay: Overlay, c: MapColors) {
        val at = camera.toScreen(p, size, density)
        if (overlay.accuracy > 0 && !overlay.arrow) {
            val metres = 40_075_016.0 * kotlin.math.cos(p.lat * kotlin.math.PI / 180)
            val radius = (overlay.accuracy / metres * camera.worldSize(density)).toFloat()
            if (radius > 16 * density) drawCircle(c.me.copy(alpha = 0.14f), radius, at)
        }
        val heading = overlay.heading?.let { (it - camera.bearing).toFloat() }
        if (overlay.arrow) {
            drawCircle(Color(0x33000000), 21f * density, at)
            drawCircle(c.halo.copy(alpha = 1f), 19f * density, at)
            val s = 13f * density
            rotate(heading ?: 0f, at) {
                drawPath(Path().apply {
                    moveTo(at.x, at.y - s)
                    lineTo(at.x + s * 0.8f, at.y + s * 0.8f)
                    lineTo(at.x, at.y + s * 0.35f)
                    lineTo(at.x - s * 0.8f, at.y + s * 0.8f)
                    close()
                }, c.me)
            }
        } else {
            if (heading != null) rotate(heading, at) {
                drawPath(Path().apply {
                    moveTo(at.x, at.y - 24f * density)
                    lineTo(at.x + 9f * density, at.y - 9f * density)
                    lineTo(at.x - 9f * density, at.y - 9f * density)
                    close()
                }, c.me.copy(alpha = 0.7f))
            }
            dot(at, 8f * density, c.me, Color.White)
        }
    }
}
