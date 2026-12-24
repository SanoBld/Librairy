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
import com.sanobld.suite.maps.data.Details
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.StreetPhoto
import com.sanobld.suite.maps.nav.Navigator
import com.sanobld.suite.maps.shareText
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.theme.m3Clickable
import org.jetbrains.compose.resources.decodeToImageBitmap

/** The card of a place: go there, keep it, share it, call it; its hours and a picture of the street. */
@Composable
internal fun PlaceContent(place: Poi, navigator: Navigator, isKept: Boolean, isParked: Boolean, onKeep: () -> Unit, onForgetCar: () -> Unit, onGo: () -> Unit) {
    var details by remember(place.point) { mutableStateOf<Details?>(null) }
    var photo by remember(place.point) { mutableStateOf<Pair<StreetPhoto, ImageBitmap>?>(null) }
    LaunchedEffect(place.point, place.name) {
        // Only a named shop, monument... has opening hours to look for
        if (place.kind.isNotEmpty() && place.name.isNotEmpty()) details = navigator.backend.details(place)
    }
    LaunchedEffect(place.point) {
        photo = navigator.backend.streetPhoto(place.point)?.let { p -> runCatching { p to p.bytes.decodeToImageBitmap() }.getOrNull() }
    }
    M3LabelButton(tx("maps_route"), onGo, icon = Icons.Rounded.Directions, expand = true)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        Action(if (isKept) Icons.Rounded.Star else Icons.Rounded.StarBorder, tx(if (isKept) "maps_forget_short" else "maps_keep_short"), Modifier.weight(1f), onKeep)
        Action(Icons.Rounded.Share, tx("maps_share"), Modifier.weight(1f)) {
            val link = "https://www.openstreetmap.org/?mlat=${place.point.lat}&mlon=${place.point.lon}#map=17/${place.point.lat}/${place.point.lon}"
            shareText(listOf(place.name, link).filter { it.isNotEmpty() }.joinToString("\n"))
        }
        val phone = details?.phone.orEmpty()
        if (phone.isNotEmpty()) Action(Icons.Rounded.Call, tx("maps_call"), Modifier.weight(1f)) { M3Overlay.openUrl("tel:" + phone.substringBefore(';').filter { it.isDigit() || it == '+' }) }
        val site = details?.website.orEmpty()
        if (site.startsWith("http")) Action(Icons.Rounded.Language, tx("maps_website"), Modifier.weight(1f)) { M3Overlay.openUrl(site) }
        if (isParked) Action(Icons.Rounded.LocalParking, tx("maps_forget_car"), Modifier.weight(1f), onForgetCar)
    }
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
        Info(
            Icons.Rounded.Place, tx("maps_coordinates"),
            listOf(place.detail, "${(place.point.lat * 1e5).toInt() / 1e5}, ${(place.point.lon * 1e5).toInt() / 1e5}").filter { it.isNotEmpty() }.joinToString("\n"),
        )
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Action(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier.m3Clickable(onClick, shape = RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Info(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
