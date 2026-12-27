package com.sanobld.suite.maps.ui

import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.maps.data.Backend
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.map.PersonPin
import com.sanobld.suite.maps.map.PinKind
import com.sanobld.suite.maps.readContacts
import kotlinx.coroutines.CancellationException

/** "Léa Martin" is written "Léa": the whole name is too long on a map. */
internal fun shortName(name: String) = name.trim().substringBefore(' ').take(14)

/**
 * The contacts with an address, placed on the map. Each address is looked up once, with the same service as the
 * search, and its place kept on the device.
 */
internal suspend fun contactPins(settings: SettingsStore, backend: Backend): List<PersonPin> {
    val contacts = readContacts()
    val known = settings.get(MapsPrefs.contactPlaces).mapNotNull { line ->
        val p = line.split('|')
        if (p.size != 3) null else p[0] to (p[1].toDoubleOrNull()?.let { lat -> p[2].toDoubleOrNull()?.let { LatLon(lat, it) } })
    }.toMap().toMutableMap()
    var asked = 0
    val pins = contacts.mapNotNull { c ->
        val address = c.address.replace('|', ' ')
        if (address !in known && asked < 40) {
            asked++
            try {
                // No place found is kept too, so that the same address is not asked at each start
                known[address] = backend.search(address, null, "fr").firstOrNull()?.point
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline: asked again another time
            }
        }
        known[address]?.let { PersonPin(shortName(c.name), it, PinKind.Contact) }
    }
    val kept = contacts.map { it.address.replace('|', ' ') }.toSet()
    settings.put(MapsPrefs.contactPlaces, known.filterKeys { it in kept }.map { (a, p) -> "$a|${p?.lat ?: ""}|${p?.lon ?: ""}" })
    return pins
}
