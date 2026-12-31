package com.sanobld.suite.maps.map

import com.sanobld.suite.maps.data.Travel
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
    val onMe: Color = Color.White,
    /** The stops on the way. */
    val stop: Color = marker,
    val onStop: Color = Color.White,
    /** How the person is being guided: what that way of going cannot take steps back. Null when not guiding. */
    val travel: Travel? = null,
    /** The colour of the phone, that warms the marks. */
    val accent: Color = route,
    /** The chip that names the road to take, in the tones of the phone. */
    val chip: Color = route,
    val onChip: Color = Color.White,
    val chipMark: Color = route,
    val onChipMark: Color = Color.White,
) {
    /** What is written over the colour of the route. */
    val onRoute: Color get() = if (route.red * 0.3f + route.green * 0.6f + route.blue * 0.1f > 0.62f) Color(0xFF10131C) else Color.White
}

/** What the person chose for the look: the colour of the route and of the position, a map in the colours of the phone. */
data class MapLook(val route: String = "accent", val me: String = "accent", val tinted: Boolean = true)

/** The colours the route and the position can take; "accent" is the one of the phone. */
val LineColors = listOf("accent", "blue", "green", "purple", "pink", "orange")

fun lineColor(key: String, dark: Boolean, scheme: ColorScheme): Color = when (key) {
    "blue" -> if (dark) Color(0xFF4C9BFF) else Color(0xFF1C7CF5)
    "green" -> if (dark) Color(0xFF4FCB7A) else Color(0xFF14935A)
    "purple" -> if (dark) Color(0xFFB69DF8) else Color(0xFF7B52D9)
    "pink" -> if (dark) Color(0xFFFF82B2) else Color(0xFFD6336C)
    "orange" -> if (dark) Color(0xFFFFA354) else Color(0xFFE8650A)
    // Dark keeps the pale accent; on a light map the same hue, soft: deep enough to be followed, never flashy
    else -> if (dark) scheme.primary else soft(scheme.primary)
}

/** [color] with its hue, moderately saturated and a little light: the calm cousin of the line of the dark map. */
fun soft(color: Color, lightness: Float = 0.56f): Color {
    val high = maxOf(color.red, color.green, color.blue)
    val low = minOf(color.red, color.green, color.blue)
    val spread = high - low
    // A grey accent has no hue to keep
    if (spread < 0.04f) return color
    val hue = 60f * when (high) {
        color.red -> ((color.green - color.blue) / spread).mod(6f)
        color.green -> (color.blue - color.red) / spread + 2f
        else -> (color.red - color.green) / spread + 4f
    }
    val saturation = spread / (1f - kotlin.math.abs(high + low - 1f)).coerceAtLeast(0.001f)
    return Color.hsl(hue.mod(360f), saturation.coerceIn(0.56f, 0.62f), lightness)
}

/** The colour of the stops: the theme's hue turned towards a quieter neighbour, well apart from the line and the arrival. */
fun stopColor(theme: Color, dark: Boolean): Color {
    val high = maxOf(theme.red, theme.green, theme.blue)
    val low = minOf(theme.red, theme.green, theme.blue)
    val spread = high - low
    val hue = if (spread < 0.04f) 220f else 60f * when (high) {
        theme.red -> ((theme.green - theme.blue) / spread).mod(6f)
        theme.green -> (theme.blue - theme.red) / spread + 2f
        else -> (theme.red - theme.green) / spread + 4f
    }
    return Color.hsl((hue - 60f).mod(360f), 0.55f, if (dark) 0.7f else 0.34f)
}

fun mapColors(dark: Boolean, scheme: ColorScheme, mode: MapMode = MapMode.Standard, look: MapLook = MapLook()): MapColors {
    val route = lineColor(look.route, dark, scheme)
    val me = lineColor(look.me, dark, scheme)
    val plain = if (!dark) MapColors(
        false, mode,
        land = Color(0xFFF9F8F5), residential = Color(0xFFF5F4F0), commercial = Color(0xFFF7EFE6), industrial = Color(0xFFEBE9EC),
        school = Color(0xFFF2ECDD), hospital = Color(0xFFF8E6E4), sand = Color(0xFFF6ECC9), park = Color(0xFFCBEAB4),
        wood = Color(0xFFBBE0A8), water = Color(0xFF9FD4F5), plaza = Color(0xFFEDEAE3),
        building = Color(0xFFEAE6DE), buildingEdge = Color(0xFFD9D4CA), buildingWall = Color(0xFFCFC9BE),
        road = Color.White, casing = Color(0xFFDAD6CE), secondary = Color(0xFFFFFFFF), primary = Color(0xFFFFEBA8),
        primaryCasing = Color(0xFFEFCE6E), motorway = Color(0xFFFFCF6E), motorwayCasing = Color(0xFFE5A64B),
        path = Color(0xFFC3B9AA), cycleway = Color(0xFF5DAF6B), rail = Color(0xFFB4B2BA), subway = Color(0xFFC08AD0),
        ferry = Color(0xFF6FA8D6), boundary = Color(0xFFA89BB8),
        text = Color(0xFF34343C), minorText = Color(0xFF77767E), waterText = Color(0xFF2A6C9C), halo = Color(0xF5FFFFFF),
        route = route, routeCasing = lerp(route, Color.Black, 0.22f), routeOther = Color(0xFFAFB6C6),
        me = me, marker = Color(0xFFE8453C), onMarker = Color.White,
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
        route = route, routeCasing = lerp(route, Color.Black, 0.55f), routeOther = Color(0xFF565D6E),
        me = me, marker = Color(0xFFFF6B61), onMarker = Color.White,
    )
    // Arrows and icons on a pale colour are dark
    val onMe = if (me.red * 0.3f + me.green * 0.6f + me.blue * 0.1f > 0.6f) Color(0xFF14151A) else Color.White
    val tone = scheme.primary
    fun Color.warm(by: Float) = lerp(this, tone, by)
    val base = if (!look.tinted) plain.copy(onMe = onMe, accent = tone, stop = stopColor(tone, dark), onStop = if (dark) Color(0xFF10201C) else Color.White) else plain.copy(
        onMe = onMe, accent = tone, stop = stopColor(tone, dark), onStop = if (dark) Color(0xFF10201C) else Color.White,
        // The ground takes a breath of the colour of the phone, as the rest of Material You does
        land = plain.land.warm(if (dark) 0.07f else 0.022f), residential = plain.residential.warm(if (dark) 0.08f else 0.032f),
        commercial = lerp(plain.commercial, scheme.tertiaryContainer, 0.3f), industrial = plain.industrial.warm(0.07f),
        plaza = plain.plaza.warm(0.08f), park = plain.park.warm(0.05f), wood = plain.wood.warm(0.05f),
        water = plain.water.warm(if (dark) 0.14f else 0.12f), building = lerp(plain.building, scheme.primaryContainer, if (dark) 0.16f else 0.34f),
        buildingEdge = lerp(plain.buildingEdge, scheme.primaryContainer, if (dark) 0.2f else 0.6f),
        buildingWall = lerp(plain.buildingWall, scheme.primaryContainer, if (dark) 0.06f else 0.4f).let { if (dark) it else lerp(it, tone, 0.08f) },
        casing = plain.casing.warm(if (dark) 0.04f else 0.08f),
    )
    val toned = base.copy(chip = scheme.primaryContainer, onChip = scheme.onPrimaryContainer, chipMark = scheme.primary, onChipMark = scheme.onPrimary)
    return when (mode) {
        MapMode.Standard -> toned
        // The roads are glass over the pictures, and the names are white with a dark edge
        MapMode.Satellite -> toned.copy(
            road = Color(0x59FFFFFF), secondary = Color(0x66FFFFFF), primary = Color(0x99FFE28A), motorway = Color(0xB3FFB84D),
            path = Color(0x80FFFFFF), rail = Color(0x66FFFFFF), boundary = Color(0xB3FFFFFF),
            text = Color.White, minorText = Color(0xFFE6E6E6), waterText = Color(0xFFCDE9FF), halo = Color(0xCC000000),
        )
        // Public transport stands out, the rest steps back
        MapMode.Transit -> toned.copy(
            primary = toned.road, motorway = lerp(toned.road, toned.motorway, 0.35f), primaryCasing = toned.casing,
            motorwayCasing = toned.casing, rail = if (dark) Color(0xFFB9BDCB) else Color(0xFF5E6278), subway = Color(0xFFA23FC0),
        )
        MapMode.Bike -> toned.copy(
            primary = lerp(toned.road, toned.primary, 0.4f), motorway = lerp(toned.road, toned.motorway, 0.4f),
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
        PlaceKind.BikeShare -> 0xFF0F9D45
        PlaceKind.Worship, PlaceKind.Toilets -> 0xFF7F8794
    },
)
