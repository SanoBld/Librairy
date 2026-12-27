package com.sanobld.suite.maps.android.car

import android.graphics.Rect
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.coroutineScope
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.bearing
import com.sanobld.suite.maps.data.slice
import com.sanobld.suite.maps.map.Camera
import com.sanobld.suite.maps.map.MapLook
import com.sanobld.suite.maps.map.MapRenderer
import com.sanobld.suite.maps.map.Overlay
import com.sanobld.suite.maps.map.mapColors
import com.sanobld.suite.maps.nav.Trip
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The map on the screen of the car, drawn by the same code as on the phone. */
class CarMap(private val car: CarContext, lifecycle: Lifecycle) : SurfaceCallback {
    private val scope = lifecycle.coroutineScope
    private var surface: SurfaceContainer? = null
    private var visible: Rect? = null
    private var renderer: MapRenderer? = null
    private var waiting: Job? = null
    private var camera: Camera? = null
    private var follow = true

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                car.getCarService(AppManager::class.java).setSurfaceCallback(this@CarMap)
            }
        })
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) car.getCarService(AppManager::class.java).setSurfaceCallback(this)
        scope.launch { Maps.navigator.tiles.version.collect { redraw() } }
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        surface = surfaceContainer
        renderer = null
        redraw()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        visible = visibleArea
        redraw()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        surface = null
    }

    private val size get() = Size((surface?.width ?: 0).toFloat(), (surface?.height ?: 0).toFloat())
    private val density get() = (surface?.dpi ?: 160) / 160f

    override fun onScroll(distanceX: Float, distanceY: Float) {
        move { it.panned(Offset(-distanceX, -distanceY), size, density) }
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        val around = if (focusX < 0 || focusY < 0) Offset(size.width / 2, size.height / 2) else Offset(focusX, focusY)
        move { it.zoomed(scaleFactor, around, size, density) }
    }

    private fun move(change: (Camera) -> Camera) {
        val now = camera ?: return
        follow = false
        camera = change(now)
        redraw()
    }

    fun zoom(factor: Float) {
        val now = camera ?: return
        camera = now.zoomed(factor, Offset(size.width * now.anchorX, size.height * now.anchorY), size, density)
        redraw()
    }

    fun recenter() {
        follow = true
        redraw()
    }

    /** At most ten pictures a second: the car does not need more, and the phone stays cool. */
    fun redraw() {
        if (waiting?.isActive == true) return
        waiting = scope.launch {
            delay(100)
            waiting = null
            draw()
        }
    }

    internal fun draw() {
        val target = surface?.surface?.takeIf { it.isValid } ?: return
        if (size.width <= 0 || size.height <= 0) return
        val navigator = Maps.navigator
        val trip = navigator.trip.value
        val fix = navigator.position.value
        val area = visible?.takeIf { it.width() > 0 && it.height() > 0 } ?: Rect(0, 0, size.width.toInt(), size.height.toInt())
        fun anchored(c: Camera, height: Float) = c.copy(anchorX = area.exactCenterX() / size.width, anchorY = (area.top + area.height() * height) / size.height)

        val driving = trip as? Trip.Driving
        val planning = trip as? Trip.Planning
        var next = camera ?: Camera(navigator.lastKnown() ?: LatLon(46.6, 2.4), if (navigator.lastKnown() != null) 15.0 else 5.5)
        if (follow) {
            if (driving != null) {
                val p = driving.progress
                val speed = fix?.speed ?: 0.0
                val zoom = if (p.toNext < 150) 17.0 else if (speed > 22) 15.0 else 16.0
                next = anchored(Camera(p.on, zoom, bearing(driving.route.points[p.index], driving.route.points[p.index + 1])), 0.7f)
            } else if (planning != null && planning.routes.isNotEmpty()) {
                val fitted = Camera.fit(planning.routes[planning.chosen].points, Size(area.width().toFloat(), area.height().toFloat()), density)
                if (fitted != null) next = anchored(fitted, 0.5f)
            } else {
                next = anchored(Camera(fix?.point ?: next.center, maxOf(next.zoom, if (fix != null) 15.0 else 5.5)), 0.5f)
            }
        }
        camera = next

        val overlay = Overlay(
            routes = driving?.let { listOf(it.route.points) } ?: planning?.routes?.map { it.points }.orEmpty(),
            chosen = if (driving != null) 0 else planning?.chosen ?: 0,
            passed = driving?.progress?.index ?: 0,
            destination = driving?.to?.point ?: planning?.to?.point,
            me = driving?.progress?.takeIf { it.off < 40 }?.on ?: fix?.point,
            heading = driving?.let { next.bearing } ?: fix?.heading,
            arrow = driving != null,
            zones = (driving?.route ?: planning?.routes?.getOrNull(planning.chosen))?.let { r -> r.zones.map(r::slice) }.orEmpty(),
        )
        val theme = navigator.settings.get(MapsPrefs.mapTheme)
        val dark = if (theme == "auto") car.isDarkMode else theme == "dark"
        val look = MapLook(navigator.settings.get(MapsPrefs.routeColor), navigator.settings.get(MapsPrefs.meColor), navigator.settings.get(MapsPrefs.tinted))
        val colors = mapColors(dark, if (dark) darkColorScheme(primary = Color(0xFFADC6FF)) else lightColorScheme(primary = Color(0xFF2F62C9)), look = look)
        val screen = Density(density)
        val map = renderer ?: MapRenderer(TextMeasurer(createFontFamilyResolver(car), screen, LayoutDirection.Ltr), scope, onReady = ::redraw).also { renderer = it }

        val canvas = runCatching { target.lockHardwareCanvas() }.getOrNull() ?: runCatching { target.lockCanvas(null) }.getOrNull() ?: return
        try {
            CanvasDrawScope().draw(screen, LayoutDirection.Ltr, Canvas(canvas), size) {
                with(map) { draw(next, navigator.tiles, colors, overlay, buildings = false, marks = driving == null) }
            }
        } finally {
            runCatching { target.unlockCanvasAndPost(canvas) }
        }
    }
}
