package com.sanobld.suite.maps.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.ui.theme.m3Clickable

/** The signs and colours a kept place can wear. */
internal object PlaceMarks {
    val icons: List<Pair<String, ImageVector>> = listOf(
        "star" to Icons.Rounded.Star, "home" to Icons.Rounded.Home, "work" to Icons.Rounded.Work, "heart" to Icons.Rounded.Favorite,
        "school" to Icons.Rounded.School, "sport" to Icons.Rounded.FitnessCenter, "food" to Icons.Rounded.Restaurant, "family" to Icons.Rounded.Group,
    )
    val colors: List<Pair<String, Color>> = listOf(
        "amber" to Color(0xFFE3A400), "blue" to Color(0xFF2F77D1), "green" to Color(0xFF2E9E5B), "red" to Color(0xFFD8473F),
        "violet" to Color(0xFF7E57C2), "pink" to Color(0xFFD0568B), "brown" to Color(0xFF8C6A4F), "teal" to Color(0xFF00897B),
    )
    fun icon(key: String) = icons.firstOrNull { it.first == key }?.second ?: Icons.Rounded.Star
    fun color(key: String) = colors.firstOrNull { it.first == key }?.second ?: colors.first().second
}

/** Under the card of a kept place: its name, its sign, its colour. */
@Composable
internal fun PlaceStyle(place: Poi, onChange: (Poi) -> Unit) {
    var name by remember(place.point) { mutableStateOf(place.name) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(tx("maps_customise"))
        OutlinedTextField(
            name, {
                name = it.take(40)
                if (name.isNotBlank()) onChange(place.copy(name = name))
            },
            Modifier.fillMaxWidth(), singleLine = true,
        )
        for (isColor in listOf(false, true)) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val keys = if (isColor) PlaceMarks.colors.map { it.first } else PlaceMarks.icons.map { it.first }
            for (key in keys) {
                val on = if (isColor) key == place.color.ifEmpty { "amber" } else key == place.mark.ifEmpty { "star" }
                Surface(
                    Modifier.size(44.dp).m3Clickable({ onChange(if (isColor) place.copy(color = key) else place.copy(mark = key)) }, shape = CircleShape),
                    shape = CircleShape,
                    color = if (isColor) PlaceMarks.color(key) else MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = if (on) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    if (!isColor) Box(contentAlignment = Alignment.Center) { Icon(PlaceMarks.icon(key), key, Modifier.size(22.dp), tint = PlaceMarks.color(place.color)) }
                }
            }
        }
    }
}
