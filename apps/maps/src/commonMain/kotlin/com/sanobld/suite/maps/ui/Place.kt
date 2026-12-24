package com.sanobld.suite.maps.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.data.Article
import com.sanobld.suite.maps.data.Review
import com.sanobld.suite.maps.data.Weather
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3MorphSurface
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.components.M3PressRowScope
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Accessible
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Restaurant
import com.sanobld.suite.maps.data.Details
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.StreetPhoto
import com.sanobld.suite.maps.nav.Navigator
import com.sanobld.suite.maps.shareText
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.theme.m3Clickable
import org.jetbrains.compose.resources.decodeToImageBitmap

/** The card of a place: its hours, a picture of the street, the sky, what people say of it. */
@Composable
internal fun PlaceContent(place: Poi, navigator: Navigator) {
    var details by remember(place.point) { mutableStateOf<Details?>(null) }
    var photo by remember(place.point) { mutableStateOf<Pair<StreetPhoto, ImageBitmap>?>(null) }
    var weather by remember(place.point) { mutableStateOf<Weather?>(null) }
    var reviews by remember(place.point) { mutableStateOf<List<Review>>(emptyList()) }
    var article by remember(place.point) { mutableStateOf<Pair<Article, ImageBitmap?>?>(null) }
    // Only a named shop, monument... has opening hours, reviews or an article to look for
    val named = place.kind.isNotEmpty() && place.name.isNotEmpty()
    LaunchedEffect(place.point, place.name) {
        if (!named) return@LaunchedEffect
        val found = navigator.backend.details(place)
        details = found
        val tag = found?.wikipedia.orEmpty()
        if (tag.isNotEmpty()) navigator.backend.article(tag)?.let { a ->
            val image = a.image.takeIf { it.isNotEmpty() }?.let { navigator.backend.bytes(it) }?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
            article = a to image
        }
    }
    LaunchedEffect(place.point, place.name) { if (named) reviews = navigator.backend.reviews(place) }
    LaunchedEffect(place.point) { weather = navigator.backend.weather(place.point).firstOrNull() }
    LaunchedEffect(place.point) {
        photo = navigator.backend.streetPhoto(place.point)?.let { p -> runCatching { p to p.bytes.decodeToImageBitmap() }.getOrNull() }
    }
    val phone = details?.phone.orEmpty()
    val site = details?.website.orEmpty()
    if (phone.isNotEmpty() || site.startsWith("http")) M3PressRow(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        if (phone.isNotEmpty()) M3LabelButton(
            tx("maps_call"), { M3Overlay.openUrl("tel:" + phone.substringBefore(';').filter { it.isDigit() || it == '+' }) },
            Modifier.weight(1f), icon = Icons.Rounded.Call, kind = M3ButtonKind.Tonal, height = 48.dp,
        )
        if (site.startsWith("http")) M3LabelButton(tx("maps_website"), { M3Overlay.openUrl(site) }, Modifier.weight(1f), icon = Icons.Rounded.Language, kind = M3ButtonKind.Tonal, height = 48.dp)
    }
    article?.let { (a, image) -> ArticleCard(a, image) }
    photo?.let { (p, image) ->
        Column(Modifier.padding(top = 10.dp).m3Clickable({ M3Overlay.openUrl(p.page) }, shape = RoundedCornerShape(18.dp), bounce = false)) {
            Image(image, tx("maps_street_photo"), Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
            Text(
                listOf("Panoramax", p.author, p.date).filter { it.isNotEmpty() }.joinToString(" · "),
                Modifier.padding(4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Group(Modifier.padding(top = 10.dp)) {
        val hours = details?.hours.orEmpty()
        if (hours.isNotEmpty()) Info(Icons.Rounded.Schedule, tx("maps_hours"), hours.replace("; ", "\n"))
        val phone = details?.phone.orEmpty()
        if (phone.isNotEmpty()) Info(Icons.Rounded.Call, tx("maps_call"), phone)
        val cuisine = details?.cuisine.orEmpty()
        if (cuisine.isNotEmpty()) Info(Icons.Rounded.Restaurant, tx("maps_cuisine"), cuisine.replaceFirstChar { it.uppercase() })
        val wheelchair = details?.wheelchair.orEmpty()
        if (wheelchair in listOf("yes", "limited", "no")) Info(Icons.Rounded.Accessible, tx("maps_wheelchair"), tx("maps_wheelchair_$wheelchair"))
        Info(
            Icons.Rounded.Place, tx("maps_coordinates"),
            listOf(place.detail, "${(place.point.lat * 1e5).toInt() / 1e5}, ${(place.point.lon * 1e5).toInt() / 1e5}").filter { it.isNotEmpty() }.joinToString("\n"),
        )
    }
    weather?.let { w -> Group(Modifier.padding(top = 10.dp)) { WeatherRow(w, tx("maps_weather_there")) } }
    Reviews(reviews)
    Spacer(Modifier.height(4.dp))
}

/** Under the card, always in sight: go there, keep it, send it to someone. */
@Composable
internal fun PlaceBar(place: Poi, isKept: Boolean, isParked: Boolean, onKeep: () -> Unit, onForgetCar: () -> Unit, onGo: () -> Unit) {
    M3PressRow(Modifier.fillMaxWidth()) {
        M3LabelButton(tx("maps_route"), onGo, Modifier.weight(1f), icon = Icons.Rounded.Directions, height = 56.dp)
        SquareButton(if (isKept) Icons.Rounded.Star else Icons.Rounded.StarBorder, tx(if (isKept) "maps_forget_short" else "maps_keep_short"), onKeep)
        SquareButton(Icons.Rounded.Share, tx("maps_share")) {
            val link = "https://www.openstreetmap.org/?mlat=${place.point.lat}&mlon=${place.point.lon}#map=17/${place.point.lat}/${place.point.lon}"
            shareText(listOf(place.name, link).filter { it.isNotEmpty() }.joinToString("\n"))
        }
        if (isParked) SquareButton(Icons.Rounded.DeleteSweep, tx("maps_forget_car"), onForgetCar)
    }
}

@Composable
private fun M3PressRowScope.SquareButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    M3MorphSurface(
        rest = M3Corners.all(28.dp), pressed = M3Corners.all(14.dp), color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.ownWidth().width(56.dp).height(56.dp), onClick = onClick,
    ) { Icon(icon, label, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
}

@Composable
private fun Info(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
