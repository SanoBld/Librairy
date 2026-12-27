package com.sanobld.suite.maps.map

import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.BakeryDining
import androidx.compose.material.icons.rounded.Church
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.LocalBar
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalMall
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.LocalPostOffice
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import com.sanobld.suite.maps.data.PlaceKind

fun PlaceKind.icon(): ImageVector = when (this) {
    PlaceKind.Airport -> Icons.Rounded.Flight
    PlaceKind.Train -> Icons.Rounded.Train
    PlaceKind.Hospital -> Icons.Rounded.LocalHospital
    PlaceKind.Attraction -> Icons.Rounded.PhotoCamera
    PlaceKind.Museum -> Icons.Rounded.Museum
    PlaceKind.Park -> Icons.Rounded.Park
    PlaceKind.Fuel -> Icons.Rounded.LocalGasStation
    PlaceKind.Charging -> Icons.Rounded.EvStation
    PlaceKind.Parking -> Icons.Rounded.LocalParking
    PlaceKind.Supermarket -> Icons.Rounded.ShoppingCart
    PlaceKind.Restaurant -> Icons.Rounded.Restaurant
    PlaceKind.Cafe -> Icons.Rounded.LocalCafe
    PlaceKind.FastFood -> Icons.Rounded.Fastfood
    PlaceKind.Bar -> Icons.Rounded.LocalBar
    PlaceKind.Bakery -> Icons.Rounded.BakeryDining
    PlaceKind.Pharmacy -> Icons.Rounded.LocalPharmacy
    PlaceKind.Doctor -> Icons.Rounded.MedicalServices
    PlaceKind.Hotel -> Icons.Rounded.Hotel
    PlaceKind.Bank -> Icons.Rounded.LocalAtm
    PlaceKind.Post -> Icons.Rounded.LocalPostOffice
    PlaceKind.School -> Icons.Rounded.School
    PlaceKind.Culture -> Icons.Rounded.TheaterComedy
    PlaceKind.Sport -> Icons.Rounded.FitnessCenter
    PlaceKind.Worship -> Icons.Rounded.Church
    PlaceKind.Public -> Icons.Rounded.AccountBalance
    PlaceKind.Toilets -> Icons.Rounded.Wc
    PlaceKind.BikeShare -> Icons.Rounded.PedalBike
    PlaceKind.Rest -> Icons.Rounded.Weekend
    PlaceKind.Bus -> Icons.Rounded.DirectionsBus
    PlaceKind.Shop -> Icons.Rounded.LocalMall
}

/** The drawing of an icon as a path of 24 units, to paint it on the map itself. */
internal fun ImageVector.outline(): Path {
    val out = Path()
    fun add(group: VectorGroup) {
        for (node in group) when (node) {
            is VectorGroup -> add(node)
            is VectorPath -> out.addPath(node.pathData.toPath())
        }
    }
    add(root)
    return out
}
