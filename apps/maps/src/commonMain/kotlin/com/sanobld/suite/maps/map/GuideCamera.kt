package com.sanobld.suite.maps.map

import com.sanobld.suite.maps.data.LatLon
import androidx.compose.ui.geometry.Size
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.data.Zone
import com.sanobld.suite.maps.data.bearing
import com.sanobld.suite.maps.data.slice

/** How the map is held while guiding: [tilt] is how far it leans back. */
data class GuideView(val zoom: Double, val bearing: Double, val anchorX: Float, val anchorY: Float, val tilt: Float)

private fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t

/** How far the view from above is leaned: enough to see farther ahead and the buildings stand. */
const val OVERHEAD_TILT = 35f

/** Which side a turn goes to: 1 right, -1 left, 0 straight on. */
private fun side(turn: Turn?) = when (turn) {
    Turn.SlightRight, Turn.Right, Turn.SharpRight, Turn.ExitRight, Turn.UturnRight, Turn.KeepRight -> 1
    Turn.SlightLeft, Turn.Left, Turn.SharpLeft, Turn.ExitLeft, Turn.UturnLeft, Turn.KeepLeft -> -1
    else -> 0
}

/** Whether [turn] is something to show on the map. */
fun notable(turn: Turn?) = turn != null && turn != Turn.Depart && turn != Turn.Straight && turn != Turn.Arrive

/**
 * The camera of the guidance, [toNext] metres before [turn]. [incoming] is the direction of the road now,
 * [outgoing] the one after the turn. "Smart" frames the turn as it comes: closer, more from above, and seen a
 * little from the side it goes to. "Classic" stays behind the car.
 */
fun guideView(
    view: String, smart: Boolean, walking: Boolean, speed: Double, toNext: Double, turn: Turn?, incoming: Double, outgoing: Double?,
    /** In a big town, with much to tell apart. */
    dense: Boolean = false,
    /** How much a roundabout being gone round still holds the camera close, see [roundaboutHold]. */
    held: Double = 0.0,
): GuideView {
    val tilted = view == "tilted"
    val north = view == "north"
    // Farther at high speed, with a soft passage from one to the other
    var cruise = if (walking) 17.5 else mix(16.6, 15.4, ((speed - 8) / 20).coerceIn(0.0, 1.0))
    // A long way on a fast road: farther still, and looking farther ahead
    val open = if (walking || !smart) 0.0 else ((speed - 22) / 8).coerceIn(0.0, 1.0) * ((toNext - 900) / 900).coerceIn(0.0, 1.0)
    cruise -= 0.4 * open
    if (dense && !walking) cruise += 0.4
    // Leaned, the far road is in view anyway: closer, so that the buildings show their volumes
    if (tilted && !walking) cruise += 0.5
    val from = if (walking) 90.0 else 320 + speed * 7
    // In town there is a lot to tell apart at a junction: much closer than on a fast road
    // From one to the other little by little, so that a car changing pace never makes the zoom jump
    val town = if (walking) 0.0 else if (dense) 1.0 else ((19.0 - speed) / 4).coerceIn(0.0, 1.0)
    val round = mix(17.4, 17.9, town)
    fun holding(zoom: Double) = if (held <= 0) zoom else maxOf(zoom, mix(cruise, maxOf(cruise, round), held))
    val full = if (walking) 25.0 else 70.0
    val t = ((from - toNext) / (from - full)).coerceIn(0.0, 1.0)
    val near = if (notable(turn)) t * t * (3 - 2 * t) else 0.0
    val bearing = if (north) 0.0 else incoming
    val anchorY = if (north) 0.5f else 0.7f
    // From above, slightly leaned and calm: only the distance follows the speed, the turns move nothing
    if (view == "flat") return GuideView(cruise, bearing, 0.5f, anchorY, OVERHEAD_TILT)
    if (!smart) return GuideView(holding(mix(cruise, maxOf(cruise, mix(17.2, 18.0, town)), near)), bearing, 0.5f, anchorY, if (tilted) 52f else 0f)
    val way = side(turn)
    val off = if (outgoing == null || turn == Turn.Roundabout) 0.0 else (outgoing - incoming + 540) % 360 - 180
    return GuideView(
        zoom = holding(mix(cruise, maxOf(cruise, if (turn == Turn.Roundabout) round else mix(17.8, 18.4, town)), near)),
        // Turned part of the way towards the road that comes
        bearing = if (north) 0.0 else (bearing + (off * 0.4).coerceIn(-40.0, 40.0) * near + 360) % 360,
        // The side of the turn gets more room
        anchorX = 0.5f - if (north) 0f else (way * 0.13 * near).toFloat(),
        anchorY = if (north) 0.5f else mix(0.7, 0.66, near).toFloat(),
        tilt = if (tilted) mix(55.0 + 4 * open, 34.0, maxOf(near, held)).toFloat() else 0f,
    )
}

/**
 * The zoom at which the junction of the coming turn is on screen, between the banner above and the position
 * below: the zoom of [view], or a little farther when that one would leave it out.
 */
fun zoomKeeping(view: GuideView, here: LatLon, turn: LatLon, anchorX: Float, screen: Size, density: Float): Double {
    if (screen.width <= 0 || screen.height <= 0) return view.zoom
    val side = 36f * density
    // Below the banner of the instruction and its lanes
    val top = 200f * density
    fun shows(zoom: Double): Boolean {
        val at = Camera(here, zoom, view.bearing, view.anchorY, anchorX).toScreen(turn, screen, density)
        val seen = if (view.tilt > 0) Lens(view.tilt, screen, view.anchorY, anchorX).project(at) else at
        return seen.x >= side && seen.x <= screen.width - side && seen.y >= top && seen.y <= screen.height
    }
    if (shows(view.zoom)) return view.zoom
    var out = view.zoom - 2.0
    if (!shows(out)) return out
    // Halved until exact enough: by fixed steps the zoom would move by jolts
    var close = view.zoom
    repeat(8) {
        val middle = (out + close) / 2
        if (shows(middle)) out = middle else close = middle
    }
    return out
}

/**
 * How much the roundabout at hand holds the camera close, [done] metres along [route]: fully all the way round
 * and a little after the way out, then letting go gently.
 */
fun roundaboutHold(route: Route, done: Double): Double {
    var held = 0.0
    for (step in route.steps) {
        if (step.turn != Turn.Roundabout) continue
        val entry = route.along[step.at.coerceIn(0, route.points.lastIndex)]
        val exit = if (step.until > step.at) route.along[step.until.coerceIn(0, route.points.lastIndex)] else entry + 60
        if (done >= entry - 5) held = maxOf(held, 1.0 - ((done - exit - AFTER_ROUND) / LETTING_GO).coerceIn(0.0, 1.0))
    }
    return held
}

private const val AFTER_ROUND = 40.0
private const val LETTING_GO = 90.0

/** The direction of the route from [from] to [to] metres along it: a chord, steadier than one short segment. */
private fun chord(route: Route, from: Double, to: Double): Double {
    val a = from.coerceIn(0.0, (route.length - 1).coerceAtLeast(0.0))
    val points = route.slice(Zone(a, to.coerceIn(a + 1, route.length.coerceAtLeast(a + 1))))
    return bearing(points.first(), points.last())
}

/**
 * The direction the camera looks along, [done] metres along [route]. Round a roundabout it does not spin: it
 * keeps the direction of the road that led there, until the road out is taken.
 */
fun roadBearing(route: Route, done: Double, speed: Double = 0.0): Double {
    for (step in route.steps) {
        if (step.turn != Turn.Roundabout) continue
        val entry = route.along[step.at.coerceIn(0, route.points.lastIndex)]
        val exit = if (step.until > step.at) route.along[step.until.coerceIn(0, route.points.lastIndex)] else entry + 60
        if (done >= entry - 45 && done < exit + 8) return chord(route, entry - 45, entry - 3)
    }
    // Faster, one looks farther: the camera does not follow each small bend
    return chord(route, done - 3, done + (speed * 3).coerceIn(35.0, 110.0))
}

/** The direction of the road once [step] is done. */
fun bearingAfter(route: Route, step: com.sanobld.suite.maps.data.Step): Double {
    val at = route.along[(if (step.until > step.at) step.until else step.at).coerceIn(0, route.points.lastIndex)]
    return chord(route, at + 4, at + 34)
}
