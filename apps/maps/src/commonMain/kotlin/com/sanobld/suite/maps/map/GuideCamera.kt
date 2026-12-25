package com.sanobld.suite.maps.map

import com.sanobld.suite.maps.data.Turn

/** How the map is held while guiding: [tilt] is how far it leans back. */
data class GuideView(val zoom: Double, val bearing: Double, val anchorX: Float, val anchorY: Float, val tilt: Float)

private fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t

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
): GuideView {
    val tilted = view == "tilted"
    val north = view == "north"
    // Farther at high speed, with a soft passage from one to the other
    val cruise = if (walking) 17.5 else mix(16.6, 15.4, ((speed - 8) / 20).coerceIn(0.0, 1.0))
    val from = if (walking) 90.0 else 260 + speed * 6
    val full = if (walking) 25.0 else 70.0
    val t = ((from - toNext) / (from - full)).coerceIn(0.0, 1.0)
    val near = if (notable(turn)) t * t * (3 - 2 * t) else 0.0
    val bearing = if (north) 0.0 else incoming
    val anchorY = if (north) 0.5f else 0.7f
    if (!smart) return GuideView(mix(cruise, maxOf(cruise, 17.2), near), bearing, 0.5f, anchorY, if (tilted) 52f else 0f)
    val way = side(turn)
    val off = if (outgoing == null) 0.0 else (outgoing - incoming + 540) % 360 - 180
    return GuideView(
        zoom = mix(cruise, maxOf(cruise, 17.8), near),
        // Turned part of the way towards the road that comes
        bearing = if (north) 0.0 else (bearing + (off * 0.4).coerceIn(-40.0, 40.0) * near + 360) % 360,
        // The side of the turn gets more room
        anchorX = 0.5f - if (north) 0f else (way * 0.13 * near).toFloat(),
        anchorY = if (north) 0.5f else mix(0.7, 0.66, near).toFloat(),
        tilt = if (tilted) mix(55.0, 34.0, near).toFloat() else 0f,
    )
}
