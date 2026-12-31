package com.sanobld.suite.maps.ui

import androidx.compose.material.icons.rounded.Signpost
import com.sanobld.suite.data.SettingsStore
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.runtime.collectAsState
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.maps.nav.VoiceModel
import com.sanobld.suite.maps.nav.VoiceModels
import com.sanobld.suite.maps.nav.Voices
import com.sanobld.suite.maps.rememberContactsAsk
import com.sanobld.suite.maps.canReadContacts
import com.sanobld.suite.maps.canControlMusic
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.VolumeDown
import com.sanobld.suite.maps.allowBubble
import com.sanobld.suite.maps.canBubble
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Lock
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.usualRange
import com.sanobld.suite.ui.settings.SettingTextRow
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.NotificationImportant
import com.sanobld.suite.ui.settings.SettingHourFormatRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Videocam
import com.sanobld.suite.maps.map.LineColors
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Storefront
import com.sanobld.suite.maps.data.Fuel
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.ChoiceOption
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingChoiceRow
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingsNote
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection

@Composable
private fun Switch(icon: ImageVector, key: String, pref: BoolPref, changes: Boolean = false) {
    val settings = Maps.navigator.settings
    val on by settings.collectAsState(pref)
    SettingSwitchRow(icon, tx(key), on, {
        settings.put(pref, it)
        if (changes) Maps.navigator.replan()
    })
}

@Composable
fun RoutePage(nav: NavController) {
    val settings = Maps.navigator.settings
    SettingsPageFrame(nav, tx("maps_routes")) {
        SettingsSection(tx("maps_routes")) {
            row { Switch(Icons.Rounded.Toll, "maps_avoid_tolls", MapsPrefs.avoidTolls, changes = true) }
            row { Switch(Icons.Rounded.AltRoute, "maps_avoid_highways", MapsPrefs.avoidHighways, changes = true) }
            row { Switch(Icons.Rounded.DirectionsBoat, "maps_avoid_ferries", MapsPrefs.avoidFerries, changes = true) }
        }
        SettingsSection(tx("maps_long_trips")) {
            row { Switch(Icons.Rounded.EvStation, "maps_long_stops", MapsPrefs.longStops) }
            row {
                val value by settings.collectAsState(MapsPrefs.energy)
                SettingChoiceRow(Icons.Rounded.DirectionsCar, tx("maps_energy"), listOf("fuel", "electric").map { ChoiceOption(it, tx("maps_energy_$it")) }, value, { settings.put(MapsPrefs.energy, it) })
            }
            row {
                val value by settings.collectAsState(MapsPrefs.range)
                val energy by settings.collectAsState(MapsPrefs.energy)
                SettingTextRow(Icons.Rounded.Straighten, tx("maps_range"), "${usualRange(energy == "electric")} km", value, { settings.put(MapsPrefs.range, it.filter(Char::isDigit).take(4)) }, numeric = true)
            }
            row {
                val value by settings.collectAsState(MapsPrefs.fuel)
                SettingChoiceRow(Icons.Rounded.LocalGasStation, tx("maps_my_fuel"), Fuel.entries.map { ChoiceOption(it.key, it.label) }, value, { settings.put(MapsPrefs.fuel, it) })
            }
            row { Switch(Icons.Rounded.Event, "maps_trips", MapsPrefs.trips) }
        }
    }
}

@Composable
fun AlertsPage(nav: NavController) {
    val settings = Maps.navigator.settings
    SettingsPageFrame(nav, tx("maps_alerts_page")) {
        SettingsSection(tx("maps_voice")) {
            row { Switch(Icons.Rounded.VolumeUp, "maps_voice", MapsPrefs.voice) }
            row { Switch(Icons.Rounded.VolumeDown, "maps_voice_soft", MapsPrefs.softVoice) }
            row { Switch(Icons.Rounded.ShortText, "maps_voice_brief", MapsPrefs.briefVoice) }
            row { Switch(Icons.Rounded.MusicNote, "maps_chime", MapsPrefs.chime) }
            row { Switch(Icons.Rounded.Campaign, "maps_alerts_only", MapsPrefs.alertsOnly) }
        }
        VoiceRows(settings)
        SettingsSection(tx("maps_alerts_section")) {
            row { Switch(Icons.Rounded.Speed, "maps_speed_limit", MapsPrefs.speedLimit) }
            row {
                val value by settings.collectAsState(MapsPrefs.speedWarn)
                SettingChoiceRow(Icons.Rounded.NotificationImportant, tx("maps_speed_alert"), listOf("voice", "sound", "off").map { ChoiceOption(it, tx("maps_warn_$it")) }, value, { settings.put(MapsPrefs.speedWarn, it) })
            }
            row {
                val value by settings.collectAsState(MapsPrefs.tolerance)
                SettingChoiceRow(Icons.Rounded.Speed, tx("maps_tolerance"), listOf("0", "5", "10", "20").map { ChoiceOption(it, "+$it km/h") }, value, { settings.put(MapsPrefs.tolerance, it) })
            }
            row { Switch(Icons.Rounded.Warning, "maps_dangers", MapsPrefs.dangers, changes = true) }
            row { Switch(Icons.Rounded.Construction, "maps_events", MapsPrefs.events, changes = true) }
            row { Switch(BumpIcon, "maps_bumps", MapsPrefs.bumps) }
        }
        SettingsNote(Icons.Rounded.Info, tx("maps_no_radar"), tone = 1)
        SettingsSection(tx("maps_traffic")) {
            row {
                val key by settings.collectAsState(MapsPrefs.trafficKey)
                SettingTextRow(Icons.Rounded.Key, tx("maps_traffic_key"), tx("maps_traffic_key_hint"), key, {
                    settings.put(MapsPrefs.trafficKey, it.filter(Char::isLetterOrDigit))
                    Maps.navigator.flow.forget()
                    Maps.navigator.replan()
                })
            }
            row {
                SettingActionRow(Icons.Rounded.OpenInNew, tx("maps_traffic_get"), subtitle = "developer.tomtom.com", onClick = {
                    M3Overlay.openUrl("https://developer.tomtom.com/user/register")
                })
            }
            row {
                val key by settings.collectAsState(MapsPrefs.trafficKey)
                val scope = rememberCoroutineScope()
                SettingActionRow(Icons.Rounded.NetworkCheck, tx("maps_traffic_test"), onClick = {
                    scope.launch {
                        // A few streets of Lyon: enough to know whether the key is taken
                        val answer = key.takeIf { it.isNotEmpty() }?.let { Maps.navigator.backend.traffic(it, listOf(LatLon(45.76, 4.83), LatLon(45.77, 4.85))) }
                        M3Overlay.toast(tx(if (answer != null) "maps_traffic_ok" else "maps_traffic_bad"))
                    }
                })
            }
        }
        SettingsNote(Icons.Rounded.Info, tx("maps_traffic_note"), tone = 1)
    }
}

@Composable
fun GuidancePage(nav: NavController) {
    val settings = Maps.navigator.settings
    SettingsPageFrame(nav, tx("maps_guidance")) {
        SettingsSection(tx("maps_guidance")) {
            row {
                val value by settings.collectAsState(MapsPrefs.camera)
                SettingChoiceRow(Icons.Rounded.Videocam, tx("maps_camera"), listOf("smart", "classic").map { ChoiceOption(it, tx("maps_camera_$it")) }, value, { settings.put(MapsPrefs.camera, it) })
            }
            row { Switch(Icons.Rounded.LightMode, "maps_keep_screen", MapsPrefs.keepScreen) }
            row { Switch(Icons.Rounded.Lock, "maps_lock_screen", MapsPrefs.lockScreen) }
            row {
                val value by settings.collectAsState(MapsPrefs.away)
                val choices = listOfNotNull("window", "bubble".takeIf { canBubble() }, "off")
                SettingChoiceRow(Icons.Rounded.PictureInPicture, tx("maps_away"), choices.map { ChoiceOption(it, tx("maps_away_$it")) }, value, {
                    settings.put(MapsPrefs.away, it)
                    // Android asks the person itself before anything may float over other apps
                    if (it == "bubble" && !allowBubble()) M3Overlay.toast(tx("maps_away_allow"))
                })
            }
            row { Switch(Icons.Rounded.BatterySaver, "maps_saver", MapsPrefs.saver) }
            if (canControlMusic()) row { Switch(Icons.Rounded.LibraryMusic, "maps_music", MapsPrefs.music) }
            row { Switch(Icons.Rounded.LocalParking, "maps_parking_offer", MapsPrefs.parkingOffer) }
        }
    }
}

@Composable
fun LookPage(nav: NavController) {
    val settings = Maps.navigator.settings
    SettingsPageFrame(nav, tx("maps_map")) {
        SettingsSection(tx("maps_map")) {
            row {
                val value by settings.collectAsState(MapsPrefs.mapTheme)
                SettingChoiceRow(Icons.Rounded.DarkMode, tx("maps_map_theme"), listOf("auto", "light", "dark").map { ChoiceOption(it, tx("maps_theme_$it")) }, value, { settings.put(MapsPrefs.mapTheme, it) })
            }
            row {
                val value by settings.collectAsState(MapsPrefs.units)
                SettingChoiceRow(Icons.Rounded.Straighten, tx("maps_units"), listOf(ChoiceOption("km", "km"), ChoiceOption("mi", "mi")), value, { settings.put(MapsPrefs.units, it) })
            }
            row { SettingHourFormatRow() }
            row {
                val value by settings.collectAsState(MapsPrefs.routeColor)
                SettingChoiceRow(Icons.Rounded.Timeline, tx("maps_color_route"), LineColors.map { ChoiceOption(it, tx("maps_color_$it")) }, value, { settings.put(MapsPrefs.routeColor, it) })
            }
            row {
                val value by settings.collectAsState(MapsPrefs.meColor)
                SettingChoiceRow(Icons.Rounded.Navigation, tx("maps_color_me"), LineColors.map { ChoiceOption(it, tx("maps_color_$it")) }, value, { settings.put(MapsPrefs.meColor, it) })
            }
            row { Switch(Icons.Rounded.Palette, "maps_tinted", MapsPrefs.tinted) }
            row {
                val value by settings.collectAsState(MapsPrefs.signExtra)
                SettingChoiceRow(Icons.Rounded.Signpost, tx("maps_sign"), listOf("off", "none", "distance", "arrow").map { ChoiceOption(it, tx("maps_sign_$it")) }, value, { settings.put(MapsPrefs.signExtra, it) })
            }
            row {
                val value by settings.collectAsState(MapsPrefs.puck)
                SettingChoiceRow(Icons.Rounded.NearMe, tx("maps_puck"), listOf("arrow", "chevron", "dot").map { ChoiceOption(it, tx("maps_puck_$it")) }, value, { settings.put(MapsPrefs.puck, it) })
            }
            row { Switch(Icons.Rounded.Navigation, "maps_cruise", MapsPrefs.cruise) }
        }
        BuildingsRow(settings)
        SettingsSection(tx("maps_show")) {
            row { Switch(Icons.Rounded.Storefront, "maps_marks", MapsPrefs.marks) }
            if (canReadContacts()) row {
                val on by settings.collectAsState(MapsPrefs.contacts)
                val ask = rememberContactsAsk { ok ->
                    settings.put(MapsPrefs.contacts, ok)
                    if (!ok) M3Overlay.toast(tx("maps_contacts_denied"))
                }
                SettingSwitchRow(Icons.Rounded.Contacts, tx("maps_contacts"), on, { if (it) ask() else settings.put(MapsPrefs.contacts, false) }, subtitle = tx("maps_contacts_s"))
            }
            row { FilterRows(settings) }
        }
    }
}

@Composable
fun PrivacyPage(nav: NavController) {
    val settings = Maps.navigator.settings
    SettingsPageFrame(nav, tx("maps_privacy")) {
        SettingsNote(Icons.Rounded.Info, tx("maps_privacy_text"), tone = 1)
        SettingsSection(tx("maps_history")) {
            row {
                val on by settings.collectAsState(MapsPrefs.learn)
                SettingSwitchRow(Icons.Rounded.AltRoute, tx("maps_learn"), on, {
                    settings.put(MapsPrefs.learn, it)
                    if (!it) settings.put(MapsPrefs.habits, emptyList())
                }, subtitle = tx("maps_learn_s"))
            }
            row {
                val on by settings.collectAsState(MapsPrefs.history)
                SettingSwitchRow(Icons.Rounded.History, tx("maps_history_keep"), on, {
                    settings.put(MapsPrefs.history, it)
                    if (!it) settings.put(MapsPrefs.recent, emptyList())
                })
            }
            row {
                SettingActionRow(Icons.Rounded.DeleteSweep, tx("maps_erase"), subtitle = tx("maps_erase_s"), onClick = {
                    settings.put(MapsPrefs.contactPlaces, emptyList())
                    settings.put(MapsPrefs.habits, emptyList())
                    for (p in listOf(MapsPrefs.recent, MapsPrefs.favorites, com.sanobld.suite.maps.data.StatsPref)) settings.put(p, emptyList())
                    for (p in listOf(MapsPrefs.home, MapsPrefs.work, MapsPrefs.parked, MapsPrefs.lastPosition)) settings.remove(p)
                    Maps.navigator.tiles.clear()
                    Maps.navigator.pictures.clear()
                    M3Overlay.toast(tx("maps_erased"))
                })
            }
        }
    }
}

/** The voices of the language of the app: the one of the phone, and neural ones to download. */
@Composable
internal fun VoiceRows(settings: SettingsStore) {
    val packs = Voices.packs?.takeIf { it.capable() } ?: return
    val language by LocaleManager.code.collectAsState()
    val voices = VoiceModels.filter { language.take(2) in it.pack.languages }
    val pack = voices.firstOrNull()?.pack ?: return
    val chosen by settings.collectAsState(MapsPrefs.voiceModel)
    val loading by packs.progress.collectAsState()
    // Whether the pack is on the phone is read from its files: read again after a download or a removal
    var changed by remember { mutableStateOf(0) }
    fun label(v: VoiceModel) = tx(if (v.female) "maps_voice_female" else "maps_voice_male") + " " + v.number
    fun take(v: VoiceModel) {
        settings.put(MapsPrefs.voiceModel, v.id)
        packs.speak(v, tx("maps_voice_sample"), language, 1f) {}
    }
    Heading(tx("maps_voice_choice"))
    Group {
        changed
        val here = packs.installed(pack)
        val on = voices.firstOrNull { it.id == chosen && here }
        SettingActionRow(if (on == null) Icons.Rounded.CheckCircle else Icons.Rounded.PhoneAndroid, tx("maps_voice_phone"), onClick = { settings.put(MapsPrefs.voiceModel, "") })
        if (here) {
            for (v in voices) SettingActionRow(if (v == on) Icons.Rounded.CheckCircle else Icons.Rounded.RecordVoiceOver, label(v), onClick = { take(v) })
            SettingActionRow(Icons.Rounded.DeleteSweep, tx("maps_voice_remove"), onClick = {
                packs.remove(pack)
                settings.put(MapsPrefs.voiceModel, "")
                changed++
            })
        } else {
            val percent = loading?.takeIf { it.first == pack.archive }?.let { "${(it.second * 100).toInt()} %" }
            SettingActionRow(
                Icons.Rounded.Download, tx("maps_voice_natural"),
                subtitle = percent ?: tx("maps_voice_download", mapOf("n" to "${pack.megabytes}")),
                onClick = {
                    if (loading == null) packs.install(pack) { ok ->
                        if (ok) {
                            changed++
                            take(voices.first())
                        } else M3Overlay.toast(tx("maps_voice_failed"))
                    }
                },
            )
        }
    }
}
