package com.sanobld.suite.weather

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.WbSunny
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteSettingsPage
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.weather.map.RadarTab
import com.sanobld.suite.weather.resources.Res
import com.sanobld.suite.weather.ui.ForecastTab
import com.sanobld.suite.weather.ui.PlacesTab
import com.sanobld.suite.weather.ui.ScreenPage
import com.sanobld.suite.weather.ui.UnitsPage

/** What this app gives to the common base (see SuiteApp). The order of the tabs is used by ui/ForecastTab.kt. */
val WeatherApp = SuiteApp(
    id = "weather",
    name = { tx("weather_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("forecast", Icons.Outlined.WbSunny, Icons.Rounded.WbSunny, { tx("weather_tab_forecast") }) { ForecastTab() },
        SuiteTab("map", Icons.Outlined.Map, Icons.Rounded.Map, { tx("weather_tab_map") }) { RadarTab() },
        SuiteTab("places", Icons.Outlined.Place, Icons.Rounded.Place, { tx("weather_tab_places") }) { PlacesTab() },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
    settingsPages = listOf(
        SuiteSettingsPage("units", Icons.Rounded.Straighten, { tx("weather_units") }, { tx("weather_units_s") }) { UnitsPage(it) },
        SuiteSettingsPage("screen", Icons.Rounded.Dashboard, { tx("weather_screen") }, { tx(if (backgroundWarnings) "weather_screen_s" else "weather_screen_pc") }) { ScreenPage(it) },
    ),
    // Asked by the licences of the data (CC BY 4.0) and by RainViewer
    credits = listOf(
        "Weather data by Open-Meteo.com (CC BY 4.0)" to "https://open-meteo.com",
        "CAMS ENSEMBLE, Copernicus Atmosphere" to "https://atmosphere.copernicus.eu",
        "MeteoAlarm, EUMETNET" to "https://meteoalarm.org",
        "National Weather Service" to "https://www.weather.gov",
        "RainViewer" to "https://www.rainviewer.com",
        "GeoNames" to "https://www.geonames.org",
        "Natural Earth" to "https://www.naturalearthdata.com",
    ),
)
