package com.sanobld.suite.clock.model

import com.sanobld.suite.clock.resources.Res
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone

/** A line of cities.tsv: [names] is English first, then the other languages (empty = same as English). */
class City(val id: String, val zone: String, val country: String, val lat: Double, val lon: Double, private val names: List<String>) {
    fun name(language: Int): String = names.getOrNull(language)?.takeIf { it.isNotEmpty() } ?: names[0]
    internal val keys: List<String> = names.filter { it.isNotEmpty() }.map(::searchKey).distinct()
}

/** The cities the app knows, without any network. From GeoNames (CC BY 4.0), largest first. */
class CityBook private constructor(val cities: List<City>, private val countries: Map<String, List<String>>, private val languages: List<String>) {
    private val byId = cities.associateBy { it.id }
    private val byZone = cities.groupBy { it.zone }

    fun city(id: String): City? = byId[id]

    /** The largest city of a time zone, to name it. */
    fun ofZone(zone: String): City? = byZone[zone]?.firstOrNull()

    private fun column(language: String) = languages.indexOf(language).coerceAtLeast(0)

    fun name(city: City, language: String): String = city.name(column(language))

    fun country(city: City, language: String): String = countries[city.country]?.let { it.getOrNull(column(language)) } ?: city.country

    /** Cities whose name, in any language, or whose country begins like [text]; then those that contain it. */
    fun search(text: String, language: String, limit: Int = 80): List<City> {
        val q = searchKey(text)
        if (q.isEmpty()) return cities.take(limit)
        val found = countries.filterValues { names -> names.any { searchKey(it).startsWith(q) } }.keys
        val starts = mutableListOf<City>()
        val words = mutableListOf<City>()
        val land = mutableListOf<City>()
        for (c in cities) when {
            c.keys.any { it.startsWith(q) } -> starts += c
            c.keys.any { " $q" in it } -> words += c
            q.length >= 3 && c.country in found -> land += c
        }
        return (starts + words + land).take(limit)
    }

    companion object {
        private val lock = Mutex()
        private var loaded: CityBook? = null

        val now: CityBook? get() = loaded

        suspend fun get(): CityBook = lock.withLock {
            loaded ?: parse(Res.readBytes("files/cities.tsv").decodeToString(), Res.readBytes("files/countries.tsv").decodeToString()).also { loaded = it }
        }

        fun parse(cities: String, countries: String): CityBook {
            val lines = cities.lineSequence().iterator()
            val languages = lines.next().split('\t').drop(6)
            // An old phone may not know a recent time zone: its cities are left out
            val zones = TimeZone.availableZoneIds
            val list = buildList {
                for (l in lines) {
                    val c = l.split('\t')
                    if (c.size < 7) continue
                    val zone = c[1].takeIf { it in zones } ?: RENAMED[c[1]]?.takeIf { it in zones } ?: continue
                    add(City(c[0], zone, c[2], c[4].toDouble(), c[5].toDouble(), c.drop(6)))
                }
            }
            val names = countries.lines().drop(1).map { it.split('\t') }.filter { it.size > 1 }.associate { it[0] to it.drop(1) }
            return CityBook(list, names, languages)
        }

        private val RENAMED = mapOf(
            "Europe/Kyiv" to "Europe/Kiev", "America/Nuuk" to "America/Godthab", "America/Ciudad_Juarez" to "America/Denver",
            "Pacific/Kanton" to "Pacific/Enderbury", "Asia/Qostanay" to "Asia/Almaty", "America/Coyhaique" to "America/Punta_Arenas",
        )
    }
}

private const val ACCENTED = "àáâãäåāăąçćčďèéêëēęěğìíîïīįıłñńňòóôõöøōőřśšşșťțţùúûüūůűýÿźžżđßœæё"
private const val PLAIN = "aaaaaaaaacccdeeeeeeegiiiiiiilnnnoooooooorsssstttuuuuuuuyyzzzdsoaе"

/** Small letters without accents, dashes and apostrophes as spaces: "Saint-Étienne" is found with "saint etienne". */
fun searchKey(s: String): String = buildString {
    for (ch in s.trim().lowercase()) {
        val i = ACCENTED.indexOf(ch)
        append(
            when {
                i >= 0 -> PLAIN[i]
                ch == '-' || ch == '\'' || ch == '’' || ch == '.' -> ' '
                else -> ch
            },
        )
    }
}
