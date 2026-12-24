package com.sanobld.suite.maps.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StarHalf
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.data.Article
import com.sanobld.suite.maps.data.Review
import com.sanobld.suite.maps.data.Sky
import com.sanobld.suite.maps.data.Weather
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.theme.m3Clickable
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private fun Sky.icon() = when (this) {
    Sky.Clear -> Icons.Rounded.WbSunny
    Sky.PartCloudy -> Icons.Rounded.FilterDrama
    Sky.Cloudy -> Icons.Rounded.Cloud
    Sky.Fog -> Icons.Rounded.BlurOn
    Sky.Rain -> Icons.Rounded.WaterDrop
    Sky.Sleet -> Icons.Rounded.Grain
    Sky.Snow -> Icons.Rounded.AcUnit
    Sky.Thunder -> Icons.Rounded.Thunderstorm
}

@Composable
internal fun WeatherChip(weather: Weather, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = scheme.surfaceContainerHigh, shadowElevation = 4.dp) {
        Row(
            Modifier.m3Clickable({ M3Overlay.openUrl("https://www.met.no") }, shape = RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(weather.sky.icon(), tx("maps_sky_${weather.sky.name.lowercase()}") + " · MET Norway", Modifier.size(20.dp), tint = scheme.primary)
            Text("${weather.celsius}°", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** The sky at a place, with the source that asks to be named. */
@Composable
internal fun WeatherRow(weather: Weather, title: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().m3Clickable({ M3Overlay.openUrl("https://www.met.no") }, shape = RoundedCornerShape(18.dp), bounce = false).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(weather.sky.icon(), null, Modifier.size(30.dp), tint = scheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title + " · " + tx("maps_sky_${weather.sky.name.lowercase()}"), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                tx("maps_wind", mapOf("v" to "${weather.windKmh}")) + (if (weather.rainMm > 0) " · ${weather.rainMm} mm" else "") + " · MET Norway",
                style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
            )
        }
        Text("${weather.celsius}°", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun Stars(rating: Double, size: Int = 16) {
    Row {
        for (i in 1..5) Icon(
            if (rating >= i - 0.25) Icons.Rounded.Star else if (rating >= i - 0.75) Icons.Rounded.StarHalf else Icons.Rounded.StarBorder,
            null, Modifier.size(size.dp), tint = Color(0xFFE3A400),
        )
    }
}

private fun date(seconds: Long): String = if (seconds <= 0) "" else Instant.fromEpochSeconds(seconds).toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()

/** What visitors wrote on Mangrove, the open service of reviews. */
@Composable
internal fun Reviews(reviews: List<Review>) {
    if (reviews.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Heading(tx("maps_reviews"))
    Group {
        val rated = reviews.filter { it.rating >= 0 }
        if (rated.isNotEmpty()) Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val mean = rated.sumOf { it.rating } / rated.size
            Text("${(mean * 10).toInt() / 10.0}", Modifier.padding(end = 10.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Stars(mean, 20)
            Text(tx("maps_reviews_count", mapOf("n" to "${reviews.size}")), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        for (r in reviews.take(5)) Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (r.rating >= 0) Stars(r.rating, 14)
                Text(
                    listOf(r.author, date(r.seconds)).filter { it.isNotEmpty() }.joinToString(" · "),
                    Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1,
                )
            }
            if (r.text.isNotEmpty()) Text(r.text, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
        }
        Text(
            "Mangrove Reviews · CC BY 4.0",
            Modifier.fillMaxWidth().m3Clickable({ M3Overlay.openUrl("https://mangrove.reviews") }, bounce = false).padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ArticleCard(article: Article, image: ImageBitmap?) {
    Group(Modifier.padding(top = 10.dp)) {
        Column(Modifier.m3Clickable({ M3Overlay.openUrl(article.page) }, shape = RoundedCornerShape(18.dp), bounce = false)) {
            if (image != null) Image(image, article.title, Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
            Text(article.text, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
            Text(
                "Wikipédia · CC BY-SA", Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
