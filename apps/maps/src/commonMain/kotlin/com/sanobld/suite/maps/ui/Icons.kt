package com.sanobld.suite.maps.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.ui.graphics.vector.ImageVector
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.data.Turn

fun Turn.icon(): ImageVector = turnPicture(this) ?: when (this) {
    Turn.Depart -> Icons.Rounded.Navigation
    Turn.Ferry -> Icons.Rounded.DirectionsBoat
    else -> Icons.Rounded.Flag
}

fun Travel.icon(): ImageVector = when (this) {
    Travel.Car -> Icons.Rounded.DirectionsCar
    Travel.Bike -> Icons.Rounded.DirectionsBike
    Travel.Walk -> Icons.Rounded.DirectionsWalk
    Travel.Transit -> Icons.Rounded.DirectionsTransit
}
