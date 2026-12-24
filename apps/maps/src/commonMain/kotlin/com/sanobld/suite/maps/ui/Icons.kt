package com.sanobld.suite.maps.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.ForkLeft
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.RampLeft
import androidx.compose.material.icons.rounded.RampRight
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.UTurnRight
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.ui.graphics.vector.ImageVector
import com.sanobld.suite.maps.data.Nearby
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.data.Turn

fun Turn.icon(): ImageVector = when (this) {
    Turn.Depart -> Icons.Rounded.Navigation
    Turn.Straight -> Icons.Rounded.Straight
    Turn.SlightRight -> Icons.Rounded.TurnSlightRight
    Turn.Right -> Icons.Rounded.TurnRight
    Turn.SharpRight -> Icons.Rounded.TurnSharpRight
    Turn.UturnRight -> Icons.Rounded.UTurnRight
    Turn.UturnLeft -> Icons.Rounded.UTurnLeft
    Turn.SharpLeft -> Icons.Rounded.TurnSharpLeft
    Turn.Left -> Icons.Rounded.TurnLeft
    Turn.SlightLeft -> Icons.Rounded.TurnSlightLeft
    Turn.KeepRight -> Icons.Rounded.ForkRight
    Turn.KeepLeft -> Icons.Rounded.ForkLeft
    Turn.ExitRight -> Icons.Rounded.RampRight
    Turn.ExitLeft -> Icons.Rounded.RampLeft
    Turn.Merge -> Icons.Rounded.Merge
    Turn.Roundabout -> Icons.Rounded.RoundaboutRight
    Turn.Ferry -> Icons.Rounded.DirectionsBoat
    Turn.Arrive -> Icons.Rounded.Flag
}

fun Travel.icon(): ImageVector = when (this) {
    Travel.Car -> Icons.Rounded.DirectionsCar
    Travel.Bike -> Icons.Rounded.DirectionsBike
    Travel.Walk -> Icons.Rounded.DirectionsWalk
}

fun Nearby.icon(): ImageVector = when (this) {
    Nearby.Fuel -> Icons.Rounded.LocalGasStation
    Nearby.Parking -> Icons.Rounded.LocalParking
    Nearby.Rest -> Icons.Rounded.Weekend
    Nearby.Station -> Icons.Rounded.Train
}
