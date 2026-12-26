package com.sanobld.suite.maps.nav

import com.sanobld.suite.maps.data.LatLon
import kotlin.random.Random
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The phone's end of a trip followed live: a direct link to the pages of those who were given its address
 * (WebRTC, matched by the public PeerJS service). Nothing is kept on any server.
 */
interface LiveLink {
    /** Starts answering at [id]. [onViewers] tells how many are watching. */
    fun open(id: String, onViewers: (Int) -> Unit)
    fun route(json: String)
    fun position(json: String)
    /** Joins the convoy [id], or leads it: [onMessage] receives what the other cars tell. */
    fun convoy(id: String, leading: Boolean, onMessage: (String) -> Unit) {}
    /** Tells the convoy where this car is, or which way it goes. */
    fun tell(json: String) {}
    /** Says the trip is over, then stops answering. */
    fun close()
}

/** The page that follows the trip, on the site of the suite. */
const val LIVE_PAGE = "https://sanobld.github.io/Librairy/assets/live/"

/** 128 random bits: the address cannot be guessed. */
@OptIn(ExperimentalStdlibApi::class)
fun liveId(random: Random = Random.Default): String = "map-" + random.nextBytes(16).toHexString()

fun liveRoute(points: List<LatLon>): String = buildJsonObject {
    put("t", "route")
    val step = (points.size / 600) + 1
    putJsonArray("points") {
        points.filterIndexed { i, _ -> i % step == 0 || i == points.lastIndex }.forEach { p ->
            addJsonArray {
                add(p.lon)
                add(p.lat)
            }
        }
    }
}.toString()

fun livePosition(at: LatLon, to: String, left: Double, arrival: Long, speed: String = "", road: String = ""): String = buildJsonObject {
    put("t", "pos")
    put("lat", at.lat)
    put("lon", at.lon)
    put("to", to)
    put("left", left)
    put("eta", arrival)
    put("speed", speed)
    put("road", road)
}.toString()
