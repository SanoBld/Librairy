package com.sanobld.suite.maps.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.Step
import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.data.bearing
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The arrows of the guidance, drawn as one family: the same thick line and the same head. Where a road parts,
 * the way not to take is there too, faded, so that the picture reads without its sentence.
 */

/** A picture of 24 by 24 in the making. [mirror] draws the left turn from the right one. */
private class Arrow(name: String, private val mirror: Boolean = false) {
    private val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)

    private fun x(x: Float) = if (mirror) 24f - x else x

    fun line(alpha: Float = 1f, width: Float = 3.2f, draw: Pen.() -> Unit) {
        builder.addPath(
            pathData = PathBuilder().also { Pen(it).draw() }.nodes,
            stroke = SolidColor(Color.Black), strokeAlpha = alpha,
            strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }

    /** The head, its point at [tipX], [tipY], heading [degrees] clockwise from up. */
    fun head(tipX: Float, tipY: Float, degrees: Float, length: Float = 6f) {
        val a = degrees * kotlin.math.PI.toFloat() / 180
        val ux = sin(a)
        val uy = -cos(a)
        val bx = tipX - ux * length
        val by = tipY - uy * length
        val half = length * 0.87f
        builder.addPath(
            pathData = PathBuilder().apply {
                moveTo(x(tipX), tipY)
                lineTo(x(bx - uy * half), by + ux * half)
                lineTo(x(bx + uy * half), by - ux * half)
                close()
            }.nodes,
            fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black), strokeLineWidth = 1f, strokeLineJoin = StrokeJoin.Round,
        )
    }

    fun done() = builder.build()

    inner class Pen(private val path: PathBuilder) {
        fun from(x: Float, y: Float) { path.moveTo(x(x), y) }
        fun to(x: Float, y: Float) { path.lineTo(x(x), y) }
        fun curve(cx: Float, cy: Float, x: Float, y: Float) { path.quadTo(x(cx), cy, x(x), y) }
        fun arch(c1: Float, c2: Float, c3: Float, c4: Float, x: Float, y: Float) { path.curveTo(x(c1), c2, x(c3), c4, x(x), y) }
    }
}

private fun arrow(name: String, mirror: Boolean = false, draw: Arrow.() -> Unit) = Arrow(name, mirror).apply(draw).done()

private fun straight() = arrow("straight") {
    line { from(12f, 21.5f); to(12f, 8f) }
    head(12f, 2f, 0f)
}

private fun turn(left: Boolean) = arrow("turn", left) {
    line { from(7f, 21.5f); to(7f, 14f); curve(7f, 9f, 12f, 9f); to(16f, 9f) }
    head(22f, 9f, 90f)
}

private fun slight(left: Boolean) = arrow("slight", left) {
    line { from(8.5f, 21.5f); to(8.5f, 14f); curve(8.5f, 12f, 10f, 10.5f); to(13.5f, 7f) }
    head(17.8f, 2.7f, 45f)
}

private fun sharp(left: Boolean) = arrow("sharp", left) {
    line { from(6.5f, 21.5f); to(6.5f, 8f); curve(6.5f, 3.5f, 10f, 7f); to(14f, 11f) }
    head(18.8f, 15.8f, 135f)
}

private fun uTurn(left: Boolean) = arrow("uturn", left) {
    line { from(6f, 21.5f); to(6f, 9f); arch(6f, 1.5f, 17f, 1.5f, 17f, 9f); to(17f, 13f) }
    head(17f, 19.5f, 180f)
}

private fun keep(left: Boolean) = arrow("keep", left) {
    line(0.35f) { from(12f, 15f); curve(12f, 12f, 9.5f, 9f); to(6f, 4f) }
    line { from(12f, 21.5f); to(12f, 15f); curve(12f, 12f, 14.2f, 9.6f) }
    head(18.2f, 3.8f, 35f)
}

private fun leave(left: Boolean) = arrow("exit", left) {
    line(0.35f) { from(8f, 15f); to(8f, 2.5f) }
    line { from(8f, 21.5f); to(8f, 15f); curve(8f, 12f, 11f, 10f); to(13.5f, 8.2f) }
    head(19f, 4f, 52f)
}

private val Straight = straight()
private val Right = turn(false)
private val Left = turn(true)
private val SlightRight = slight(false)
private val SlightLeft = slight(true)
private val SharpRight = sharp(false)
private val SharpLeft = sharp(true)
private val UturnRight = uTurn(false)
private val UturnLeft = uTurn(true)
private val KeepRight = keep(false)
private val KeepLeft = keep(true)
private val ExitRight = leave(false)
private val ExitLeft = leave(true)
private val Merge = arrow("merge") {
    line(0.35f) { from(6f, 21.5f); curve(6f, 15f, 12f, 13f) }
    line { from(18f, 21.5f); curve(18f, 15f, 12f, 13f); to(12f, 8f) }
    head(12f, 2f, 0f)
}

private val roundabouts = HashMap<Int, ImageVector>()

/**
 * A roundabout as seen from above: the ring, the way round it as driven (on the right) and the exit where it
 * really is. [degrees] is the heading on leaving, clockwise from the heading on entering.
 */
fun roundabout(degrees: Double): ImageVector {
    val exit = ((degrees / 15).roundToInt() * 15).coerceIn(-150, 180)
    return roundabouts.getOrPut(exit) {
        val cx = 12f
        val cy = 12f
        val r = 5.6f
        fun at(a: Double, radius: Float) = (cx + radius * sin(a * kotlin.math.PI / 180).toFloat()) to (cy - radius * cos(a * kotlin.math.PI / 180).toFloat())
        // From the bottom of the ring, anticlockwise, to the exit; a U-turn goes nearly all the way round
        val end = if (exit >= 150) -150 else exit
        arrow("roundabout$exit") {
            line(0.35f, width = 2.6f) {
                from(at(0.0, r).first, at(0.0, r).second)
                for (a in 15..360 step 15) at(a.toDouble(), r).let { to(it.first, it.second) }
            }
            line(width = 2.8f) {
                from(cx, 22.5f)
                to(cx, cy + r)
                var a = 180
                while (a > end) {
                    a = maxOf(a - 15, end)
                    at(a.toDouble(), r).let { to(it.first, it.second) }
                }
                at(end.toDouble(), r + 1f).let { to(it.first, it.second) }
            }
            val tip = at(end.toDouble(), 11.8f)
            head(tip.first, tip.second, end.toFloat(), length = 5.2f)
        }
    }
}

/** How far round a roundabout [step] goes: 0 straight through, positive to the right. */
fun roundaboutAngle(step: Step, route: Route): Double {
    val points = route.points
    if (step.until < 0 || step.at < 1 || step.until >= points.lastIndex || step.at >= points.size) return 0.0
    val before = bearing(points[step.at - 1], points[step.at])
    val after = bearing(points[step.until], points[step.until + 1])
    return (after - before + 540) % 360 - 180
}

/** The side a step goes to: 1 to the right, -1 to the left, 0 straight on. */
fun turnSide(step: Step, route: Route): Int = when (step.turn) {
    Turn.Right, Turn.SlightRight, Turn.SharpRight, Turn.UturnRight, Turn.KeepRight, Turn.ExitRight -> 1
    Turn.Left, Turn.SlightLeft, Turn.SharpLeft, Turn.UturnLeft, Turn.KeepLeft, Turn.ExitLeft -> -1
    Turn.Roundabout -> roundaboutAngle(step, route).let { if (it > 30) 1 else if (it < -30) -1 else 0 }
    else -> 0
}

/** The picture of a step with, on a roundabout, the number of the exit in its ring. */
@Composable
internal fun TurnPicture(step: Step, route: Route, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), Alignment.Center) {
        Icon(step.picture(route), null, Modifier.size(size))
        if (step.turn == Turn.Roundabout && step.exit > 0) {
            // Sized with the picture and not with the fonts of the phone: it has to stay inside the ring
            val text = with(LocalDensity.current) { (size * if (step.exit > 9) 0.23f else 0.28f).toSp() }
            Text(
                "${step.exit}",
                style = TextStyle(fontSize = text, lineHeight = text, fontWeight = FontWeight.ExtraBold, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)),
            )
        }
    }
}

/** The picture of a step on its route: a roundabout shows its real exit. */
fun Step.picture(route: Route): ImageVector = if (turn == Turn.Roundabout) roundabout(roundaboutAngle(this, route)) else turn.icon()

internal fun turnPicture(turn: Turn): ImageVector? = when (turn) {
    Turn.Straight -> Straight
    Turn.Right -> Right
    Turn.Left -> Left
    Turn.SlightRight -> SlightRight
    Turn.SlightLeft -> SlightLeft
    Turn.SharpRight -> SharpRight
    Turn.SharpLeft -> SharpLeft
    Turn.UturnRight -> UturnRight
    Turn.UturnLeft -> UturnLeft
    Turn.KeepRight -> KeepRight
    Turn.KeepLeft -> KeepLeft
    Turn.ExitRight -> ExitRight
    Turn.ExitLeft -> ExitLeft
    Turn.Merge -> Merge
    Turn.Roundabout -> roundabout(90.0)
    Turn.Depart, Turn.Ferry, Turn.Arrive -> null
}
