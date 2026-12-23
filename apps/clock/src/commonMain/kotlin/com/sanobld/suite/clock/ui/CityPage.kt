package com.sanobld.suite.clock.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sanobld.suite.clock.model.City
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3EmptyState
import com.sanobld.suite.ui.components.M3SearchField
import com.sanobld.suite.ui.components.M3SegmentTile
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingTile
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Search among the cities, in any language and without accents. */
@Composable
fun CityPage(nav: NavController, onPick: (City) -> Unit) {
    val book = useCityBook()
    val language by LocaleManager.code.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val now by rememberNow(60_000)
    val found = remember(book, query, language) { book?.search(query, language).orEmpty() }
    val s = MaterialTheme.colorScheme
    PageScaffold(tx("clock_add_city"), { nav.pop() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                M3SearchField(tx("clock_search_city"), { query = it }, onSearch = { found.firstOrNull()?.let { onPick(it); nav.pop() } })
                if (book != null && found.isEmpty()) M3EmptyState(Icons.Rounded.TravelExplore, tx("clock_city_unknown"))
                val list = rememberLazyListState()
                LaunchedEffect(query) { list.scrollToItem(0) }
                LazyColumn(Modifier.fillMaxSize().imePadding(), list, contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp)) {
                    itemsIndexed(found, key = { _, c -> c.id }) { i, c ->
                        M3SegmentTile(i, found.size) {
                            val t = Instant.fromEpochMilliseconds(now).toLocalDateTime(TimeZone.of(c.zone))
                            SettingTile(
                                book!!.name(c, language), subtitle = book.country(c, language),
                                trailing = { Text(timeText(t.hour, t.minute), style = MaterialTheme.typography.titleMedium, color = s.onSurfaceVariant) },
                                onClick = { onPick(c); nav.pop() },
                            )
                        }
                    }
                }
            }
        }
    }
}
