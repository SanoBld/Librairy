package com.sanobld.suite.maps.map

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Colours of the map: a calm base, light or dark, tinted by the Material You colour of the app. */
data class MapColors(
    val dark: Boolean,
    val land: Color, val residential: Color, val park: Color, val wood: Color, val water: Color, val building: Color,
    val road: Color, val casing: Color, val secondary: Color, val primary: Color, val motorway: Color, val path: Color,
    val rail: Color, val boundary: Color, val text: Color, val waterText: Color, val halo: Color,
    val route: Color, val routeCasing: Color, val routeOther: Color, val me: Color, val marker: Color, val onMarker: Color,
)

fun mapColors(dark: Boolean, scheme: ColorScheme): MapColors {
    fun tint(c: Color, amount: Float = 0.06f) = lerp(c, scheme.primary, amount)
    val route = scheme.primary
    return if (!dark) MapColors(
        false,
        land = tint(Color(0xFFF6F4F0), 0.03f), residential = tint(Color(0xFFEFEDE9), 0.04f), park = tint(Color(0xFFD3ECC8)),
        wood = tint(Color(0xFFC3E3BB)), water = tint(Color(0xFFA9D3F2), 0.10f), building = tint(Color(0xFFE4E0DA)),
        road = Color.White, casing = Color(0xFFD5D2CC), secondary = Color(0xFFFFF3C4), primary = Color(0xFFFFE39A),
        motorway = Color(0xFFFFC978), path = Color(0xFFB9AFA3), rail = Color(0xFFA8A8B0), boundary = Color(0xFF9A8FA8),
        text = Color(0xFF3D3D45), waterText = Color(0xFF2E6A93), halo = Color(0xF2FFFFFF),
        route = route, routeCasing = lerp(route, Color.Black, 0.3f), routeOther = Color(0xFF9AA0AA),
        me = Color(0xFF2F7CF6), marker = scheme.tertiary, onMarker = scheme.onTertiary,
    ) else MapColors(
        true,
        land = tint(Color(0xFF17181C), 0.05f), residential = tint(Color(0xFF1C1D22), 0.05f), park = tint(Color(0xFF1B2A20)),
        wood = tint(Color(0xFF18261D)), water = tint(Color(0xFF12263A), 0.10f), building = tint(Color(0xFF25262D), 0.08f),
        road = Color(0xFF3A3C45), casing = Color(0xFF0F1013), secondary = Color(0xFF4A4A52), primary = Color(0xFF5C5542),
        motorway = Color(0xFF7A5F36), path = Color(0xFF4A4A50), rail = Color(0xFF45464F), boundary = Color(0xFF6E6880),
        text = Color(0xFFD6D6DE), waterText = Color(0xFF7FA9C9), halo = Color(0xE6101114),
        route = route, routeCasing = lerp(route, Color.Black, 0.55f), routeOther = Color(0xFF5E636E),
        me = Color(0xFF5B9BFF), marker = scheme.tertiary, onMarker = scheme.onTertiary,
    )
}
