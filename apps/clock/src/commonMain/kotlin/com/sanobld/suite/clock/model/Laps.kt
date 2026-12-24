package com.sanobld.suite.clock.model

/** One lap: its number from 1, its own length and the total time at its end. */
data class Lap(val number: Int, val length: Long, val total: Long, val best: Boolean, val worst: Boolean)

/** Newest first. The best and the slowest are marked from three laps on. */
fun Stopwatch.lapList(): List<Lap> {
    val lengths = laps.mapIndexed { i, t -> t - (laps.getOrNull(i - 1) ?: 0) }
    val marks = lengths.size >= 3
    val min = lengths.minOrNull()
    val max = lengths.maxOrNull()
    return lengths.mapIndexed { i, l -> Lap(i + 1, l, laps[i], marks && min != max && l == min, marks && min != max && l == max) }.reversed()
}
