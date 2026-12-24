package com.sanobld.suite.calculator.dates

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sanobld.suite.calculator.CalculatorPrefs
import com.sanobld.suite.data.SettingsStore
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

const val MODE_GAP = "gap"
const val MODE_SHIFT = "shift"

/** Years, months, weeks, days: the order of [DatesState.amounts]. */
const val FIELDS = 4

/** The date page without its drawing. The days start as today each time; the rest is kept. */
class DatesState(private val settings: SettingsStore, val today: LocalDate = currentDay()) {
    var mode by mutableStateOf(if (settings.get(CalculatorPrefs.dateMode) == MODE_SHIFT) MODE_SHIFT else MODE_GAP)
        private set
    var from by mutableStateOf(today)
    var to by mutableStateOf(today)
    var start by mutableStateOf(today)

    var back by mutableStateOf(settings.get(CalculatorPrefs.dateBack))
        private set
    var amounts by mutableStateOf(
        settings.get(CalculatorPrefs.dateAmounts).split(',').map { it.toIntOrNull()?.coerceIn(0, MAX) ?: 0 }
            .let { if (it.size == FIELDS) it else List(FIELDS) { 0 } },
    )
        private set

    /** The amount being typed. */
    var field by mutableIntStateOf(3)
        private set

    /** The next digit starts a new number. */
    private var fresh = true

    val result: LocalDate? get() = shift(start, back, amounts[0], amounts[1], amounts[2], amounts[3])

    fun choose(value: String) {
        mode = value
        settings.put(CalculatorPrefs.dateMode, value)
    }

    fun direction(subtract: Boolean) {
        back = subtract
        settings.put(CalculatorPrefs.dateBack, subtract)
    }

    fun swap() {
        from = to.also { to = from }
    }

    fun select(index: Int) {
        field = index
        fresh = true
    }

    fun next() = select((field + 1) % FIELDS)

    private fun set(value: Int) {
        amounts = amounts.toMutableList().also { it[field] = value }
        settings.put(CalculatorPrefs.dateAmounts, amounts.joinToString(","))
    }

    fun type(digits: String) {
        val old = if (fresh) 0 else amounts[field]
        val new = "$old$digits".toLongOrNull() ?: return
        if (new > MAX) return
        fresh = false
        set(new.toInt())
    }

    fun backspace() {
        fresh = false
        set(amounts[field] / 10)
    }

    /** Empties the four amounts. */
    fun clear() {
        amounts = List(FIELDS) { 0 }
        settings.put(CalculatorPrefs.dateAmounts, amounts.joinToString(","))
        fresh = true
    }

    private companion object {
        const val MAX = 99_999
        fun currentDay(): LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    }
}
