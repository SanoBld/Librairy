package com.sanobld.suite.maps

import kotlinx.coroutines.flow.MutableStateFlow
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.maps.data.OnlineBackend
import com.sanobld.suite.maps.nav.Navigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The parts of the app that live as long as it does. */
object Maps {
    /** The app is shown in a small window over another: only the map and the next turn fit. */
    val small = MutableStateFlow(false)

    /** Only in a trial build: a trip can be driven on screen without moving, to try the guidance. */
    var testDrive = false

    private var made: Navigator? = null

    /** Made at the first use, after SuiteBootstrap. Shared by the screens, the service and the car. */
    val navigator: Navigator
        get() = made ?: Navigator(
            SuiteContainer.instance.settings, OnlineBackend(), platformPositioner(), platformSpeaker(),
            CoroutineScope(SupervisorJob() + Dispatchers.Main),
            compass = platformCompass(),
            live = platformLiveLink(),
            newLink = ::platformLiveLink,
        ).also { made = it }

    /** The tests put their own. */
    fun install(navigator: Navigator) {
        made = navigator
    }

    /** A "geo:" link or a search asked by another app, waiting for the screen. */
    val asked = kotlinx.coroutines.flow.MutableStateFlow<Asked?>(null)
}

/** What another app asks: a point to show, or words to search. */
data class Asked(val point: com.sanobld.suite.maps.data.LatLon? = null, val query: String = "")

/** Reads "geo:48.85,2.35", "geo:0,0?q=48.85,2.35(Name)" and "geo:0,0?q=some+address". */
fun parseGeo(uri: String): Asked? {
    if (!uri.startsWith("geo:") && !uri.startsWith("google.navigation:")) return null
    fun point(text: String): com.sanobld.suite.maps.data.LatLon? {
        val p = text.substringBefore('(').split(',')
        val lat = p.getOrNull(0)?.trim()?.toDoubleOrNull() ?: return null
        val lon = p.getOrNull(1)?.substringBefore(';')?.trim()?.toDoubleOrNull() ?: return null
        return com.sanobld.suite.maps.data.LatLon(lat, lon).takeIf { lat in -90.0..90.0 && lon in -180.0..180.0 && (lat != 0.0 || lon != 0.0) }
    }
    val rest = uri.substringAfter(':')
    val q = Regex("(^|[?&])q=([^&]*)").find(rest)?.groupValues?.get(2)?.let(::percent)
    if (q != null) return point(q)?.let { Asked(it) } ?: q.takeIf { it.isNotBlank() }?.let { Asked(query = it) }
    return point(rest.substringBefore('?'))?.let { Asked(it) }
}

private fun percent(text: String): String {
    val out = ArrayList<Byte>()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        val code = if (c == '%' && i + 2 < text.length) text.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (code != null) {
            out.add(code.toByte())
            i += 3
        } else {
            (if (c == '+') " " else c.toString()).encodeToByteArray().forEach { out.add(it) }
            i++
        }
    }
    return out.toByteArray().decodeToString()
}
