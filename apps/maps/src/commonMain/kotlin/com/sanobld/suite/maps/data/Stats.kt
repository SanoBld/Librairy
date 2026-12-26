package com.sanobld.suite.maps.data

import com.sanobld.suite.data.ListPref
import com.sanobld.suite.data.SettingsStore

/** What was driven in one month ("2026-12"). Sums only: no place, no road, no day is kept. */
data class MonthStat(val month: String, val metres: Double, val seconds: Double, val trips: Int, val longest: Double) {
    fun write() = "$month;${metres.toLong()};${seconds.toLong()};$trips;${longest.toLong()}"

    companion object {
        fun read(line: String): MonthStat? {
            val p = line.split(';')
            if (p.size != 5) return null
            return MonthStat(p[0], p[1].toDoubleOrNull() ?: return null, p[2].toDoubleOrNull() ?: return null, p[3].toIntOrNull() ?: return null, p[4].toDoubleOrNull() ?: return null)
        }
    }
}

val StatsPref = ListPref("maps_stats")

fun SettingsStore.stats(): List<MonthStat> = get(StatsPref).mapNotNull(MonthStat::read).sortedBy { it.month }

/** Adds a trip to its month. */
fun SettingsStore.addTrip(month: String, metres: Double, seconds: Double) {
    val all = stats()
    val old = all.firstOrNull { it.month == month } ?: MonthStat(month, 0.0, 0.0, 0, 0.0)
    val next = MonthStat(month, old.metres + metres, old.seconds + seconds, old.trips + 1, maxOf(old.longest, metres))
    put(StatsPref, (all.filter { it.month != month } + next).map { it.write() })
}
