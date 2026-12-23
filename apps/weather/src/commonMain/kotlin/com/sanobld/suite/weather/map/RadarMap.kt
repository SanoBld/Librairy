@file:OptIn(ExperimentalResourceApi::class)

package com.sanobld.suite.weather.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.data.RadarFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

/** What part of the world is on screen: its middle (0 to 1 on the mercator square) and how close. */
@Stable
class MapView(lat: Double, lon: Double, zoom: Double) {
    private val start = WorldMap.project(lat, lon)
    var x by mutableDoubleStateOf(start.first)
    var y by mutableDoubleStateOf(start.second)
    var zoom by mutableDoubleStateOf(zoom)
    var size by mutableStateOf(IntSize.Zero)

    fun moveTo(lat: Double, lon: Double, zoom: Double = this.zoom) {
        val (px, py) = WorldMap.project(lat, lon)
        x = px
        y = py
        this.zoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    /** Width of the world in pixels. */
    fun world(density: Float): Double = 256.0 * density * 2.0.pow(zoom)

    /** The point under [at] stays there while the map gets closer. */
    fun zoomBy(steps: Double, at: Offset, density: Float) {
        val before = world(density)
        zoom = (zoom + steps).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val after = world(density)
        val dx = at.x - size.width / 2.0
        val dy = at.y - size.height / 2.0
        move(dx / before - dx / after, dy / before - dy / after)
    }

    fun move(dx: Double, dy: Double) {
        x = ((x + dx) % 1.0 + 1.0) % 1.0
        y = (y + dy).coerceIn(0.03, 0.97)
    }

    companion object {
        const val MIN_ZOOM = 2.0
        const val MAX_ZOOM = 8.5
    }
}

/** A square picture of the rain. [column] can be outside of the world, on its next turn. */
private data class Tile(val zoom: Int, val column: Int, val row: Int) {
    private val count get() = 1 shl zoom

    fun url(frame: RadarFrame) = "${frame.base}/512/$zoom/${column.mod(count)}/$row/2/1_1.png"
}

/**
 * Rain pictures already received. The service allows 100 requests a minute: they go one by one, 80 a minute at
 * most, and big squares (512 px) are asked so that few are needed.
 */
@Stable
class RadarTiles {
    private val pictures = mutableStateMapOf<String, ImageBitmap>()
    private val order = ArrayDeque<String>()
    private val empty = mutableSetOf<String>()
    private val sent = ArrayDeque<Long>()

    operator fun get(url: String): ImageBitmap? = pictures[url]

    fun has(url: String) = url in pictures || url in empty

    /** False when the picture could not be had. */
    suspend fun fetch(url: String): Boolean {
        if (has(url)) return true
        val now = Weather.repository.now()
        while (sent.isNotEmpty() && now - sent.first() !in 0..60_000) sent.removeFirst()
        if (sent.size >= 80) delay(60_000 - (now - sent.first()))
        sent.addLast(Weather.repository.now())
        return try {
            val picture = Weather.repository.tile(url)?.decodeToImageBitmap()
            if (picture == null) {
                empty += url
            } else {
                pictures[url] = picture
                order.addLast(url)
                // About 1 MB each
                while (order.size > 48) pictures.remove(order.removeFirst())
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}

private fun visibleTiles(view: MapView, density: Float): List<Tile> {
    if (view.size == IntSize.Zero) return emptyList()
    val zoom = floor(view.zoom - 0.5).toInt().coerceIn(1, 7)
    val n = 1 shl zoom
    val world = view.world(density)
    val halfW = view.size.width / 2.0 / world
    val halfH = view.size.height / 2.0 / world
    return buildList {
        for (row in floor((view.y - halfH) * n).toInt()..floor((view.y + halfH) * n).toInt()) {
            if (row !in 0 until n) continue
            for (column in floor((view.x - halfW) * n).toInt()..floor((view.x + halfW) * n).toInt()) add(Tile(zoom, column, row))
        }
    }
}

/**
 * The rain over a map in the colours of the theme. [frame] is on screen; [ahead] are received after it, for the
 * animation, and [onReady] tells how many of them are here (0 to 1).
 */
@Composable
fun RadarMap(
    view: MapView,
    tiles: RadarTiles,
    frame: RadarFrame?,
    pin: Pair<Double, Double>?,
    modifier: Modifier = Modifier,
    ahead: List<RadarFrame> = emptyList(),
    interactive: Boolean = true,
    onReady: (Float) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val map by produceState<WorldMap?>(null) { value = WorldMap.load() }
    val texts = rememberTextMeasurer(128)
    val labels = MaterialTheme.typography.labelMedium
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val active = LocalPageActive.current
    val water = lerp(scheme.surface, scheme.onSurface, 0.05f)
    val land = lerp(scheme.surface, scheme.onSurface, 0.14f)
    val border = scheme.onSurface.copy(alpha = 0.5f)
    val region = scheme.onSurface.copy(alpha = 0.14f)

    if (active && frame != null) LaunchedEffect(frame, ahead, view) {
        snapshotFlow { visibleTiles(view, density) }.collectLatest { list ->
            // Wait for the finger to rest before asking
            delay(200)
            for (t in list) if (!tiles.fetch(t.url(frame))) return@collectLatest
            var done = 0
            for (f in ahead) {
                for (t in list) if (!tiles.fetch(t.url(f))) return@collectLatest
                done++
                onReady(done.toFloat() / ahead.size)
            }
        }
    }

    val gestures = if (!interactive) Modifier else Modifier
        .pointerInput(density) {
            detectTransformGestures { centre, pan, zoom, _ ->
                val world = view.world(density)
                view.move(-pan.x / world, -pan.y / world)
                if (zoom != 1f) view.zoomBy(kotlin.math.log2(zoom.toDouble()), centre, density)
            }
        }
        .pointerInput(density) { detectTapGestures(onDoubleTap = { view.zoomBy(1.0, it, density) }) }
        .pointerInput(density) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.type != PointerEventType.Scroll) continue
                    val c = e.changes.first()
                    view.zoomBy(-c.scrollDelta.y.coerceIn(-3f, 3f) * 0.25, c.position, density)
                    c.consume()
                }
            }
        }

    Canvas(modifier.clipToBounds().onSizeChanged { view.size = it }.then(gestures)) {
        drawRect(water)
        val world = view.world(density)
        val level = map?.let { if (view.zoom < 4.5) it.coarse else it.fine }
        val s = (world / WorldMap.SIZE).toFloat()
        val left = size.width / 2 - view.x * world
        val top = (size.height / 2 - view.y * world).toFloat()
        // The world again on its left and right, when the screen shows more than one
        for (turn in floor(-left / world).toInt()..floor((size.width - left) / world).toInt()) {
            val x = (left + turn * world).toFloat()
            val seen = Rect(-x / s, -top / s, (size.width - x) / s, (size.height - top) / s)
            if (level != null) withTransform({ translate(x, top); scale(s, s, Offset.Zero) }) {
                val thin = Stroke(0.8f * density / s, join = StrokeJoin.Round)
                for (c in level.countries) if (c.bounds.overlaps(seen)) drawPath(c.path, land)
                for (l in level.lakes) if (l.bounds.overlaps(seen)) drawPath(l.path, water)
                if (view.zoom > 3.5) for (r in level.regions) if (r.bounds.overlaps(seen)) drawPath(r.path, region, style = thin)
                for (c in level.countries) if (c.bounds.overlaps(seen)) drawPath(c.path, border, style = thin)
            }
        }
        if (frame != null) for (t in visibleTiles(view, density)) {
            val picture = tiles[t.url(frame)] ?: continue
            val step = world / (1 shl t.zoom)
            val x0 = (left + t.column * step).roundToInt()
            val y0 = (top + t.row * step).roundToInt()
            val x1 = (left + (t.column + 1) * step).roundToInt()
            val y1 = (top + (t.row + 1) * step).roundToInt()
            drawImage(picture, dstOffset = IntOffset(x0, y0), dstSize = IntSize(x1 - x0, y1 - y0), alpha = 0.8f, filterQuality = FilterQuality.Low)
        }
        val mark = pin?.let {
            val (px, py) = WorldMap.project(it.first, it.second)
            Offset(((left + px * world).let { x -> if (x < 0) x + world else if (x > size.width && x - world > 0) x - world else x }).toFloat(), (top + py * world).toFloat())
        }
        map?.let { towns(it, view, left, top.toDouble(), world, texts, labels, scheme.onSurface, scheme.surface, density, mark) }
        mark?.let { at ->
            drawCircle(scheme.surface, 9.dp.toPx(), at)
            drawCircle(scheme.tertiary, 6.dp.toPx(), at)
        }
    }
}

/** Names of the towns, the biggest first, never one over another. */
private fun DrawScope.towns(
    map: WorldMap, view: MapView, left: Double, top: Double, world: Double, texts: TextMeasurer, style: TextStyle, ink: Color, halo: Color, density: Float, mark: Offset?,
) {
    val most = when {
        view.zoom < 3.5 -> 0
        view.zoom < 4.5 -> 1
        view.zoom < 5.5 -> 3
        view.zoom < 6.5 -> 5
        else -> 7
    }
    val taken = ArrayList<Rect>()
    for (c in map.cities) {
        if (c.rank > most || taken.size >= 40) break
        var x = left + c.at.x / WorldMap.SIZE * world
        if (x < 0) x += world
        val y = top + c.at.y / WorldMap.SIZE * world
        if (x !in 0.0..size.width.toDouble() || y !in 0.0..size.height.toDouble()) continue
        val text = texts.measure(c.name, style, maxLines = 1)
        val at = Offset(x.toFloat(), y.toFloat())
        // The mark of the chosen place is wider than the point of a town: its name starts after it
        val clear = if (mark != null && (mark - at).getDistance() < 10 * density) mark.x - at.x + 13 * density else 5 * density
        val box = Rect(at + Offset(clear, -text.size.height / 2f), Size(text.size.width.toFloat(), text.size.height.toFloat()))
        if (taken.any { it.inflate(4 * density).overlaps(box) }) continue
        taken += box
        drawCircle(halo, 3.5f * density, at)
        drawCircle(ink, 2f * density, at)
        drawText(text, halo, box.topLeft, drawStyle = Stroke(3f * density, join = StrokeJoin.Round))
        drawText(text, ink, box.topLeft)
    }
}
