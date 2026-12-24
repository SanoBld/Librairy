package com.sanobld.suite.calculator.convert

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sanobld.suite.calculator.CalculatorPrefs
import com.sanobld.suite.calculator.math.CalcException
import com.sanobld.suite.calculator.math.Num
import com.sanobld.suite.calculator.region.DeviceRegion
import com.sanobld.suite.calculator.region.defaultUnits
import com.sanobld.suite.calculator.region.deviceRegion
import com.sanobld.suite.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock

const val CURRENCY = "currency"

/** The converter without its drawing: two units of one category, an amount typed on one side. */
class ConverterState(private val settings: SettingsStore, private val region: DeviceRegion = deviceRegion()) {
    private val system = settings.get(CalculatorPrefs.unitSystem)

    var rates by mutableStateOf(RatesSource.saved(settings))
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    private val currencies by derivedStateOf {
        val units = rates.units()
        val names = POPULAR.mapNotNull { c -> units.firstOrNull { it.id == c } }
        // The money of the country against the dollar, or the euro for the dollar
        val local = region.currency?.takeIf { it == "EUR" || it in rates.list } ?: "EUR"
        val other = if (local == "USD") "EUR" else if ("USD" in rates.list) "USD" else "EUR"
        UnitCategory(CURRENCY, names + (units - names.toSet()).sortedBy { it.id }, local, other)
    }

    val categories: List<String> = Categories.map { it.id }.toMutableList().apply { add(1, CURRENCY) }

    private fun category(id: String): UnitCategory = if (id == CURRENCY) currencies else Categories.firstOrNull { it.id == id } ?: Categories.first()

    private var categoryId by mutableStateOf(settings.get(CalculatorPrefs.unitCategory))
    val category: UnitCategory get() = category(categoryId)

    private var pairs by mutableStateOf(
        settings.get(CalculatorPrefs.unitPairs).split(';').filter { '=' in it && ',' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=').split(',') },
    )

    /** The two units on screen, top then bottom. */
    val units: List<MeasureUnit> by derivedStateOf {
        val c = category
        val saved = pairs[c.id].orEmpty()
        val habit = defaultUnits(c.id, system, region.country) ?: (c.first to c.second)
        listOf(habit.first, habit.second).mapIndexed { i, d -> c.units.firstOrNull { it.id == saved.getOrNull(i) } ?: c.units.first { it.id == d } }
    }

    /** The side being typed: 0 on top, 1 below. */
    var active by mutableIntStateOf(0)
        private set

    /** The amount as typed: "-12.50". */
    var amount by mutableStateOf(settings.get(CalculatorPrefs.unitAmount).takeIf { Num.parse(it) != null } ?: "1")
        private set

    /** The next digit starts a new number: after a change of side, as on a calculator after "=". */
    private var fresh = true

    val canBeNegative: Boolean get() = category.id == "temperature"

    /** The amount of the other side, or null when there is none (0 km per litre). */
    val converted: Num? by derivedStateOf {
        try {
            val v = Num.parse(amount) ?: Num.ZERO
            if (category.id == CURRENCY && rates.list.isEmpty()) null else convert(v, units[active], units[1 - active])
        } catch (_: CalcException) {
            null
        }
    }

    private fun change(text: String) {
        amount = text
        settings.put(CalculatorPrefs.unitAmount, text)
    }

    fun type(digits: String) {
        val negative = !fresh && amount.startsWith('-')
        val old = if (fresh) "0" else amount.removePrefix("-")
        fresh = false
        val new = when {
            digits == "." -> if ('.' in old) old else "$old."
            old == "0" -> digits.trimStart('0').ifEmpty { "0" }
            else -> old + digits
        }
        if (new.length <= 24) change((if (negative) "-" else "") + new)
    }

    fun backspace() {
        fresh = false
        change(amount.dropLast(1).takeIf { it.isNotEmpty() && it != "-" } ?: "0")
    }

    fun clear() {
        fresh = false
        change("0")
    }

    fun negate() {
        fresh = false
        change(if (amount.startsWith('-')) amount.drop(1) else "-$amount")
    }

    fun choose(id: String) {
        categoryId = id
        settings.put(CalculatorPrefs.unitCategory, id)
        if (!canBeNegative && amount.startsWith('-')) change(amount.drop(1))
        fresh = true
    }

    /** Types on the other side, starting from the amount it shows. */
    fun activate(side: Int, shown: String) {
        if (side == active) return
        active = side
        if (Num.parse(shown) != null) change(shown)
        fresh = true
    }

    private fun setUnits(list: List<String>) {
        pairs = pairs + (category.id to list)
        settings.put(CalculatorPrefs.unitPairs, pairs.entries.joinToString(";") { "${it.key}=${it.value.joinToString(",")}" })
    }

    /** Picking the unit of the other side swaps the two. */
    fun pick(side: Int, id: String) {
        val now = units.map { it.id }.toMutableList()
        if (now[1 - side] == id) now[1 - side] = now[side]
        now[side] = id
        setUnits(now)
    }

    fun swap() = setUnits(units.map { it.id }.reversed())

    /** New rates when the saved ones are old, or at once when [force]d. */
    suspend fun loadRates(force: Boolean = false) {
        val now = Clock.System.now().toEpochMilliseconds()
        if (loading || !force && now - rates.asked < RatesSource.FRESH_MS) return
        loading = true
        failed = false
        try {
            rates = RatesSource.refresh(settings, now)
        } catch (e: CancellationException) {
            // Leaving the page is not a failure, a time out is
            if (e !is kotlinx.coroutines.TimeoutCancellationException) throw e
            failed = true
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    private companion object {
        val POPULAR = listOf("EUR", "USD", "GBP", "CHF", "CAD", "JPY", "CNY", "AUD")
    }
}
