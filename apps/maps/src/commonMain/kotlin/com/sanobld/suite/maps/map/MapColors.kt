package com.sanobld.suite.maps.map

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.sanobld.suite.maps.data.PlaceKind

/** The faces of the map the person chooses from. */
enum class MapMode(val key: String) {
    Standard("standard"), Satellite("satellite"), Transit("transit"), Bike("bike");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Standard
    }
}

/** Colours of the map: calm and soft, light or dark. Over the satellite pictures, only lines and names are drawn. */
data class MapColors(
    val dark: Boolean,
    val mode: MapMode,
    val land: Color, val residential: Color, val commercial: Color, val industrial: Color, val school: Color, val hospital: Color,
    val sand: Color, val park: Color, val wood: Color, val water: Color, val plaza: Color,
    val building: Color, val buildingEdge: Color, val buildingWall: Color,
    val road: Color, val casing: Color, val secondary: Color, val primary: Color, val primaryCasing: Color,
    val motorway: Color, val motorwayCasing: Color, val path: Color, val cycleway: Color,
    val rail: Color, val subway: Color, val ferry: Color, val boundary: Color,
    val text: Color, val minorText: Color, val waterText: Color, val halo: Color,
    val route: Color, val routeCasing: Color, val routeOther: Color, val me: Color, val marker: Color, val onMarker: Color,
)

fun mapColors(dark: Boolean, scheme: ColorScheme, mode: MapMode = MapMode.Standard): MapColors {
    val route = if (dark) Color(0xFF4C9BFF) else Color(0xFF1C7CF5)
    val base = if (!dark) MapColors(
        false, mode,
        land = Color(0xFFF7F5F0), residential = Color(0xFFF2F0EA), commercial = Color(0xFFF7EFE6), industrial = Color(0xFFEBE9EC),
        school = Color(0xFFF2ECDD), hospital = Color(0xFFF8E6E4), sand = Color(0xFFF6ECC9), park = Color(0xFFCBEAB4),
        wood = Color(0xFFBBE0A8), water = Color(0xFF9FD4F5), plaza = Color(0xFFEDEAE3),
        building = Color(0xFFEAE6DE), buildingEdge = Color(0xFFD9D4CA), buildingWall = Color(0xFFCFC9BE),
        road = Color.White, casing = Color(0xFFDAD6CE), secondary = Color(0xFFFFFFFF), primary = Color(0xFFFFEBA8),
        primaryCasing = Color(0xFFEFCE6E), motorway = Color(0xFFFFCF6E), motorwayCasing = Color(0xFFE5A64B),
        path = Color(0xFFC3B9AA), cycleway = Color(0xFF5DAF6B), rail = Color(0xFFB4B2BA), subway = Color(0xFFC08AD0),
        ferry = Color(0xFF6FA8D6), boundary = Color(0xFFA89BB8),
        text = Color(0xFF34343C), minorText = Color(0xFF77767E), waterText = Color(0xFF2A6C9C), halo = Color(0xF5FFFFFF),
        route = route, routeCasing = Color(0xFF0B57C2), routeOther = Color(0xFF9FBBE0),
        me = Color(0xFF1C7CF5), marker = Color(0xFFE8453C), onMarker = Color.White,
    ) else MapColors(
        true, mode,
        land = Color(0xFF1B1C20), residential = Color(0xFF1F2025), commercial = Color(0xFF262327), industrial = Color(0xFF222328),
        school = Color(0xFF282620), hospital = Color(0xFF2D2124), sand = Color(0xFF34301F), park = Color(0xFF1D3224),
        wood = Color(0xFF192C20), water = Color(0xFF122B44), plaza = Color(0xFF26272D),
        building = Color(0xFF2A2B32), buildingEdge = Color(0xFF363842), buildingWall = Color(0xFF17181C),
        road = Color(0xFF404350), casing = Color(0xFF121317), secondary = Color(0xFF4A4D5A), primary = Color(0xFF645C40),
        primaryCasing = Color(0xFF2A2618), motorway = Color(0xFF86672F), motorwayCasing = Color(0xFF33270F),
        path = Color(0xFF53535A), cycleway = Color(0xFF3F8050), rail = Color(0xFF4E5059), subway = Color(0xFF7C5A8C),
        ferry = Color(0xFF3D6B8F), boundary = Color(0xFF6E6880),
        text = Color(0xFFE2E2E8), minorText = Color(0xFF9B9BA6), waterText = Color(0xFF82B4DA), halo = Color(0xE6121316),
        route = route, routeCasing = Color(0xFF0B3F8F), routeOther = Color(0xFF4A5B76),
        me = Color(0xFF4C9BFF), marker = Color(0xFFFF6B61), onMarker = Color.White,
    )
    return when (mode) {
        MapMode.Standard -> base
        // The roads are glass over the pictures, and the names are white with a dark edge
        MapMode.Satellite -> base.copy(
            road = Color(0x59FFFFFF), secondary = Color(0x66FFFFFF), primary = Color(0x99FFE28A), motorway = Color(0xB3FFB84D),
            path = Color(0x80FFFFFF), rail = Color(0x66FFFFFF), boundary = Color(0xB3FFFFFF),
            text = Color.White, minorText = Color(0xFFE6E6E6), waterText = Color(0xFFCDE9FF), halo = Color(0xCC000000),
        )
        // Public transport stands out, the rest steps back
        MapMode.Transit -> base.copy(
            primary = base.road, motorway = lerp(base.road, base.motorway, 0.35f), primaryCasing = base.casing,
            motorwayCasing = base.casing, rail = if (dark) Color(0xFFB9BDCB) else Color(0xFF5E6278), subway = Color(0xFFA23FC0),
        )
        MapMode.Bike -> base.copy(
            primary = lerp(base.road, base.primary, 0.4f), motorway = lerp(base.road, base.motorway, 0.4f),
            cycleway = if (dark) Color(0xFF4FD173) else Color(0xFF0F9D45),
        )
    }
}

/** The colour of the round mark of each kind of place. */
fun PlaceKind.color(): Color = Color(
    when (this) {
        PlaceKind.Restaurant, PlaceKind.FastFood -> 0xFFF08A24
        PlaceKind.Cafe, PlaceKind.Bakery -> 0xFFB9793E
        PlaceKind.Bar -> 0xFFC2569B
        PlaceKind.Supermarket, PlaceKind.Shop -> 0xFFE3A400
        PlaceKind.Hospital, PlaceKind.Pharmacy, PlaceKind.Doctor -> 0xFFE5484D
        PlaceKind.Hotel -> 0xFF7B61D9
        PlaceKind.Museum, PlaceKind.Culture, PlaceKind.Attraction -> 0xFFD6569A
        PlaceKind.Park, PlaceKind.Sport -> 0xFF35A852
        PlaceKind.Train, PlaceKind.Bus, PlaceKind.Airport -> 0xFF2F77D1
        PlaceKind.Fuel, PlaceKind.Parking, PlaceKind.Rest -> 0xFF3D8BE0
        PlaceKind.Charging -> 0xFF12A37F
        PlaceKind.School, PlaceKind.Public, PlaceKind.Post, PlaceKind.Bank -> 0xFF8C7A6B
        PlaceKind.Worship, PlaceKind.Toilets -> 0xFF7F8794
    },
)
