package com.sanobld.suite.weather

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.weather.resources.Res
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.TabPage

/** What this app gives to the common base (see SuiteApp). */
val WeatherApp = SuiteApp(
    id = "weather",
    name = { tx("weather_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("forecast", Icons.Outlined.WbSunny, Icons.Rounded.WbSunny, { tx("weather_tab_forecast") }) { SoonTab("weather_tab_forecast", Icons.Rounded.WbSunny) },
        SuiteTab("places", Icons.Outlined.Place, Icons.Rounded.Place, { tx("weather_tab_places") }) { SoonTab("weather_tab_places", Icons.Rounded.Place) },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
)

/** Takes the place of a screen that is not written yet. */
@Composable
private fun SoonTab(titleKey: String, icon: ImageVector) {
    TabPage(tx(titleKey)) { EmptyState(icon, tx(titleKey), tx("weather_soon")) }
}
