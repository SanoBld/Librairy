package com.sanobld.suite.maps

import com.sanobld.suite.maps.ui.StatsPage
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.NotificationImportant
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PrivacyTip
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteSettingsPage
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BackupSpec
import com.sanobld.suite.maps.resources.Res
import com.sanobld.suite.maps.ui.GuidancePage
import com.sanobld.suite.maps.ui.LookPage
import com.sanobld.suite.maps.ui.AlertsPage
import com.sanobld.suite.maps.ui.RoutePage
import com.sanobld.suite.maps.ui.MapsScreen
import com.sanobld.suite.maps.ui.OfflinePage
import com.sanobld.suite.maps.ui.PrivacyPage
import com.sanobld.suite.ui.theme.DesignStyle

/** What this app gives to the common base (see SuiteApp). Material You only, as asked. */
val MapsApp = SuiteApp(
    id = "maps",
    name = { tx("maps_app") },
    version = SUITE_VERSION,
    tabs = listOf(SuiteTab("map", Icons.Outlined.Map, Icons.Rounded.Map, { tx("maps_app") }) { MapsScreen() }),
    styles = setOf(DesignStyle.Material),
    // A bar under the map would cost a lot of it: "Update" is in the settings
    updatesAsTab = false,
    strings = { code -> Res.readBytes("files/strings/$code.json") },
    settingsPages = listOf(
        SuiteSettingsPage("route", Icons.Rounded.AltRoute, { tx("maps_routes") }, { tx("maps_routes_s") }) { RoutePage(it) },
        SuiteSettingsPage("guidance", Icons.Rounded.Navigation, { tx("maps_guidance") }, { tx("maps_guidance_s") }) { GuidancePage(it) },
        SuiteSettingsPage("alerts", Icons.Rounded.NotificationImportant, { tx("maps_alerts_page") }, { tx("maps_alerts_page_s") }) { AlertsPage(it) },
        SuiteSettingsPage("look", Icons.Rounded.Palette, { tx("maps_map") }, { tx("maps_map_s") }) { LookPage(it) },
        SuiteSettingsPage("stats", Icons.Rounded.BarChart, { tx("maps_stats") }, { tx("maps_stats_s") }) { StatsPage(it) },
        SuiteSettingsPage("offline", Icons.Rounded.Download, { tx("maps_offline_maps") }, { tx("maps_offline_maps_s") }) { OfflinePage(it) },
        SuiteSettingsPage("privacy", Icons.Rounded.PrivacyTip, { tx("maps_privacy") }, { tx("maps_privacy_s") }) { PrivacyPage(it) },
    ),
    // Offline areas and the downloaded voice stay on their device: their files are not saved
    backup = BackupSpec(exclude = setOf("maps_offline", "maps_voice_model")),
    // Asked by the licences and terms of the data
    credits = listOf(
        "© OpenStreetMap contributors (ODbL)" to "https://www.openstreetmap.org/copyright",
        "OpenFreeMap, © OpenMapTiles" to "https://openfreemap.org",
        "IGN Géoplateforme (Licence Ouverte 2.0)" to "https://geoservices.ign.fr",
        "Valhalla, FOSSGIS e.V." to "https://valhalla1.openstreetmap.de",
        "Bornes de recharge : base nationale IRVE, data.gouv.fr (Licence Ouverte 2.0)" to "https://www.data.gouv.fr/datasets/base-nationale-des-irve-infrastructures-de-recharge-pour-vehicules-electriques",
        "Open-Meteo, GeoNames (CC BY 4.0)" to "https://open-meteo.com",
        "Photon, Komoot (données OpenStreetMap)" to "https://photon.komoot.io",
        "OSRM, FOSSGIS e.V." to "https://routing.openstreetmap.de/about.html",
        "PeerJS (MIT)" to "https://peerjs.com",
        "TomTom Traffic (clé personnelle)" to "https://developer.tomtom.com",
        "Transitous" to "https://transitous.org/sources",
        "Prix des carburants, data.economie.gouv.fr (Licence Ouverte)" to "https://data.economie.gouv.fr",
        "Nominatim (OpenStreetMap)" to "https://nominatim.org",
        "Bison Futé, événements routiers (Licence Ouverte)" to "https://www.bison-fute.gouv.fr",
        "Panoramax" to "https://panoramax.fr",
        "MET Norway (météo)" to "https://api.met.no/doc/License",
        "Mangrove Reviews (avis, CC BY 4.0)" to "https://mangrove.reviews",
        "Wikipédia (CC BY-SA)" to "https://www.wikipedia.org",
        "Sécurité routière, radars fixes (Licence Ouverte)" to "https://www.data.gouv.fr/datasets/liste-des-radars-fixes-en-france",
    ),
)
