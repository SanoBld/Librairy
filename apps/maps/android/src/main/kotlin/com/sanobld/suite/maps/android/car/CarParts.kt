package com.sanobld.suite.maps.android.car

import android.graphics.Bitmap
import androidx.car.app.CarContext
import androidx.car.app.model.CarIcon
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.model.Distance
import androidx.car.app.navigation.model.Destination
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.Step as CarStep
import androidx.car.app.navigation.model.TravelEstimate
import androidx.car.app.navigation.model.Trip as CarTrip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.drawable.IconCompat
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.Step
import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.distanceParts
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.ui.icon
import java.util.TimeZone

private val drawn = HashMap<ImageVector, CarIcon>()

/** The icons of the phone, as pictures for the car. */
internal fun carIcon(vector: ImageVector): CarIcon = drawn.getOrPut(vector) {
    val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(128f, 128f)) {
        scale(128f / vector.viewportWidth, 128f / vector.viewportHeight, androidx.compose.ui.geometry.Offset.Zero) {
            fun draw(group: VectorGroup) {
                for (node in group) {
                    if (node is VectorPath) drawPath(node.pathData.toPath(), Color.White)
                    if (node is VectorGroup) draw(node)
                }
            }
            draw(vector.root)
        }
    }
    CarIcon.Builder(IconCompat.createWithBitmap(bitmap)).build()
}

internal fun carDistance(metres: Double): Distance {
    val (value, unit) = distanceParts(metres, Maps.navigator.settings.get(MapsPrefs.units))
    val decimal = value != value.toInt().toDouble() || (unit == "km" || unit == "mi") && value < 10
    return Distance.create(
        value,
        when (unit) {
            "m" -> Distance.UNIT_METERS
            "ft" -> Distance.UNIT_FEET
            "mi" -> if (decimal) Distance.UNIT_MILES_P1 else Distance.UNIT_MILES
            else -> if (decimal) Distance.UNIT_KILOMETERS_P1 else Distance.UNIT_KILOMETERS
        },
    )
}

internal fun estimate(metres: Double, seconds: Double): TravelEstimate = TravelEstimate.Builder(
    carDistance(metres),
    DateTimeWithZone.create(System.currentTimeMillis() + (seconds * 1000).toLong(), TimeZone.getDefault()),
).setRemainingTimeSeconds(seconds.toLong()).build()

internal fun maneuver(step: Step): Maneuver {
    val type = when (step.turn) {
        Turn.Depart -> Maneuver.TYPE_DEPART
        Turn.Straight -> Maneuver.TYPE_STRAIGHT
        Turn.SlightRight -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
        Turn.Right -> Maneuver.TYPE_TURN_NORMAL_RIGHT
        Turn.SharpRight -> Maneuver.TYPE_TURN_SHARP_RIGHT
        Turn.UturnRight -> Maneuver.TYPE_U_TURN_RIGHT
        Turn.UturnLeft -> Maneuver.TYPE_U_TURN_LEFT
        Turn.SharpLeft -> Maneuver.TYPE_TURN_SHARP_LEFT
        Turn.Left -> Maneuver.TYPE_TURN_NORMAL_LEFT
        Turn.SlightLeft -> Maneuver.TYPE_TURN_SLIGHT_LEFT
        Turn.KeepRight -> Maneuver.TYPE_KEEP_RIGHT
        Turn.KeepLeft -> Maneuver.TYPE_KEEP_LEFT
        Turn.ExitRight -> Maneuver.TYPE_OFF_RAMP_NORMAL_RIGHT
        Turn.ExitLeft -> Maneuver.TYPE_OFF_RAMP_NORMAL_LEFT
        Turn.Merge -> Maneuver.TYPE_MERGE_SIDE_UNSPECIFIED
        // Traffic turns counter-clockwise where one drives on the right
        Turn.Roundabout -> if (step.exit > 0) Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW else Maneuver.TYPE_ROUNDABOUT_ENTER_CCW
        Turn.Ferry -> Maneuver.TYPE_FERRY_BOAT
        Turn.Arrive -> Maneuver.TYPE_DESTINATION
    }
    return Maneuver.Builder(type).apply {
        if (type == Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW) setRoundaboutExitNumber(step.exit)
        setIcon(carIcon(step.turn.icon()))
    }.build()
}

internal fun carStep(step: Step): CarStep = CarStep.Builder(step.text).setManeuver(maneuver(step)).apply { if (step.street.isNotEmpty()) setRoad(step.street) }.build()

/** What the car is told about the trip, also for the screen behind the wheel. */
internal fun carTrip(car: CarContext, trip: Trip.Driving): CarTrip {
    val p = trip.progress
    val builder = CarTrip.Builder()
    builder.addDestination(
        Destination.Builder().setName(trip.to.name).apply { if (trip.to.detail.isNotEmpty()) setAddress(trip.to.detail) }.build(),
        estimate(p.remaining, p.secondsLeft),
    )
    val step = p.next
    if (trip.rerouting) builder.setLoading(true)
    else if (step != null) builder.addStep(carStep(step), estimate(p.toNext, if (p.remaining > 0) p.secondsLeft * p.toNext / p.remaining else 0.0))
    if (p.street.isNotEmpty() && !trip.rerouting) builder.setCurrentRoad(p.street)
    return builder.build()
}
