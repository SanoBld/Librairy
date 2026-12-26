package com.sanobld.suite.maps.nav

import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.distance
import kotlin.random.Random
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Another car of the convoy. [colour] is its place in the palette, kept for as long as it is there. */
data class Car(
    val id: String, val name: String, val colour: Int,
    val point: LatLon? = null, val heading: Double? = null, val to: String = "",
    val way: List<LatLon> = emptyList(), val seen: TimeMark = TimeSource.Monotonic.markNow(),
)

data class ConvoyState(val code: String, val leading: Boolean, val cars: List<Car> = emptyList())

/** What this car has to tell: where it is, and the way it follows when guided. */
class Here(val point: LatLon, val heading: Double?, val to: String, val way: List<LatLon>)

/** Two or three cars, or a few more, on each other's maps. Phone to phone: nothing is kept anywhere. */
class Convoy(private val link: () -> LiveLink?, private val scope: CoroutineScope, private val here: () -> Here?) {
    private val _state = MutableStateFlow<ConvoyState?>(null)
    val state: StateFlow<ConvoyState?> = _state

    private var open: LiveLink? = null
    private var telling: Job? = null
    private val me = Random.nextBytes(6).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    val possible: Boolean by lazy { link() != null }

    fun start(name: String) = enter(newCode(), leading = true, name)

    /** False when [typed] is not a code. */
    fun join(typed: String, name: String): Boolean {
        val code = readCode(typed) ?: return false
        enter(code, leading = false, name)
        return true
    }

    private fun enter(code: String, leading: Boolean, name: String) {
        leave()
        val l = link() ?: return
        open = l
        _state.value = ConvoyState(code, leading)
        l.convoy("map-convoy-$code", leading, ::hear)
        telling = scope.launch {
            var sent: List<LatLon>? = null
            var ticks = 0
            // A day at most, should it be forgotten
            while (ticks++ < 12 * 60 * 60) {
                here()?.let { h ->
                    if (sent !== h.way) {
                        sent = h.way
                        l.tell(wayMessage(me, h.way))
                    }
                    l.tell(carMessage(me, name, h))
                }
                _state.update { s -> s?.copy(cars = s.cars.filter { it.seen.elapsedNow().inWholeSeconds < 45 }) }
                delay(2_000)
            }
            leave()
        }
    }

    fun hear(json: String) {
        _state.update { s -> s?.let { it.copy(cars = heard(it.cars, json, me)) } }
    }

    fun leave() {
        telling?.cancel()
        telling = null
        if (_state.value == null) return
        _state.value = null
        open?.close()
        open = null
    }
}

/** No 0, O, 1, I or L: read aloud and typed without doubt. */
private const val LETTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

fun newCode(random: Random = Random.Default): String = buildString { repeat(8) { append(LETTERS[random.nextInt(LETTERS.length)]) } }

fun readCode(typed: String): String? = typed.uppercase().filter { it.isLetterOrDigit() }.takeIf { it.length == 8 && it.all { c -> c in LETTERS } }

fun writtenCode(code: String): String = code.take(4) + "-" + code.drop(4)

fun carMessage(id: String, name: String, here: Here): String = buildJsonObject {
    put("t", "car")
    put("id", id)
    put("name", name)
    put("lat", here.point.lat)
    put("lon", here.point.lon)
    here.heading?.let { put("head", it) }
    put("to", here.to)
}.toString()

fun wayMessage(id: String, way: List<LatLon>): String = buildJsonObject {
    put("t", "way")
    put("id", id)
    val step = (way.size / 500) + 1
    putJsonArray("points") {
        way.filterIndexed { i, _ -> i % step == 0 || i == way.lastIndex }.forEach { p ->
            addJsonArray {
                add(p.lon)
                add(p.lat)
            }
        }
    }
}.toString()

/** The cars after one message. What comes from another phone is read with care: anything odd is left out. */
fun heard(cars: List<Car>, json: String, me: String): List<Car> = runCatching {
    val o = Json.parseToJsonElement(json).jsonObject
    val id = o["id"]!!.jsonPrimitive.content.take(20)
    if (id == me) return cars
    val kind = o["t"]!!.jsonPrimitive.content
    if (kind == "gone") return cars.filter { it.id != id }
    val known = cars.firstOrNull { it.id == id }
    if (known == null && cars.size >= 7) return cars
    val car = known ?: Car(id, "", (0..6).first { n -> cars.none { it.colour == n } })
    fun point(lat: Double?, lon: Double?) = if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) LatLon(lat, lon) else null
    val next = when (kind) {
        "car" -> car.copy(
            name = o["name"]!!.jsonPrimitive.content.take(16),
            point = point(o["lat"]?.jsonPrimitive?.doubleOrNull, o["lon"]?.jsonPrimitive?.doubleOrNull) ?: return cars,
            heading = o["head"]?.jsonPrimitive?.doubleOrNull,
            to = o["to"]?.jsonPrimitive?.content.orEmpty().take(60),
            seen = TimeSource.Monotonic.markNow(),
        )
        "way" -> car.copy(way = o["points"]!!.jsonArray.take(600).mapNotNull { p -> point(p.jsonArray[1].jsonPrimitive.doubleOrNull, p.jsonArray[0].jsonPrimitive.doubleOrNull) }, seen = TimeSource.Monotonic.markNow())
        else -> return cars
    }
    if (known == null) cars + next else cars.map { if (it.id == id) next else it }
}.getOrDefault(cars)

/** Whether another car goes the same way: most of what it has ahead lies along ours. */
fun sameWay(mine: List<LatLon>, theirs: List<LatLon>): Boolean {
    if (mine.size < 2 || theirs.size < 2) return false
    val samples = (0..20).map { theirs[it * theirs.lastIndex / 20] }
    return samples.count { p -> nearLine(p, mine) } >= 15
}

private fun nearLine(p: LatLon, line: List<LatLon>): Boolean {
    for (i in 1 until line.size) {
        val a = line[i - 1]
        val b = line[i]
        val long = distance(a, b)
        val steps = (long / 60).toInt() + 1
        // Far from a short stretch: no need to walk along it
        if (distance(p, a) > long + 80) continue
        for (s in 0..steps) {
            val t = s.toDouble() / steps
            if (distance(p, LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)) < 70) return true
        }
    }
    return false
}
