package com.sanobld.suite.maps.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.map.color
import com.sanobld.suite.maps.map.icon
import com.sanobld.suite.ui.theme.m3Clickable

/** A round coloured mark with its icon. */
@Composable
fun Mark(icon: ImageVector, color: Color, size: Int = 36) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color), Alignment.Center) {
        Icon(icon, null, Modifier.size((size * 0.56f).dp), tint = Color.White)
    }
}

/** A mark with its word under it: favourites and kinds of places. */
@Composable
fun MarkTile(icon: ImageVector, color: Color, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.m3Clickable(onClick, shape = RoundedCornerShape(16.dp)).padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Mark(icon, color, 48)
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** A round button of the head of a sheet. */
@Composable
fun RoundButton(icon: ImageVector, label: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).m3Clickable(onClick, shape = CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        Alignment.Center,
    ) { Icon(icon, label, Modifier.size(20.dp), tint = tint) }
}

/** Title of a sheet, with what is under it and the cross that closes. */
@Composable
fun SheetTitle(title: String, under: String = "", onClose: () -> Unit, extra: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (under.isNotEmpty()) Text(under, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        extra()
        Spacer(Modifier.width(8.dp))
        RoundButton(Icons.Rounded.Close, tx("maps_close"), onClick = onClose)
    }
}

/** A rounded block that groups rows. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(content = content)
    }
}

@Composable
fun Heading(text: String) {
    Text(text, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}

/** One place of a list. */
@Composable
fun PlaceRow(place: Poi, icon: ImageVector? = null, metres: Double? = null, units: String = "km", onClick: () -> Unit) {
    val kind = PlaceKind.byKey(place.kind)
    Row(Modifier.fillMaxWidth().m3Clickable(onClick, shape = RoundedCornerShape(14.dp), bounce = false).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(icon ?: kind?.icon() ?: defaultPlaceIcon, kind?.color() ?: MaterialTheme.colorScheme.primary, 34)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(place.name.ifEmpty { kind?.let { tx("maps_kind_${it.key}") } ?: tx("maps_pin") }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            val under = listOfNotNull(metres?.let { distanceText(it, units) }, place.detail.takeIf { it.isNotEmpty() }).joinToString(" · ")
            if (under.isNotEmpty()) Text(under, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (place.note.isNotEmpty()) Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Text(place.note, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
fun Note(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}
