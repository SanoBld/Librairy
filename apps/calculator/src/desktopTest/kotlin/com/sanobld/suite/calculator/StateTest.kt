package com.sanobld.suite.calculator

import com.sanobld.suite.calculator.convert.Categories
import com.sanobld.suite.calculator.convert.ConverterState
import com.sanobld.suite.calculator.convert.RatesSource
import com.sanobld.suite.calculator.convert.convert
import com.sanobld.suite.calculator.math.CalcError
import com.sanobld.suite.calculator.math.Num
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.math.format
import com.sanobld.suite.calculator.math.render
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.tx
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The rules of the keys, the memory, the history and the converter, without a screen. */
class StateTest {
    private val style = NumberStyle.Comma

    private fun state() = CalculatorState(newSettings())

    /** Types keys: the ids of the pad, separated by spaces. "=", "<" (delete) and "AC" too. */
    private fun CalculatorState.keys(all: String): CalculatorState {
        for (k in all.split(' ')) when (k) {
            "=" -> equals()
            "<" -> backspace()
            "AC" -> clear()
            else -> type(k)
        }
        return this
    }

    private fun CalculatorState.sum() = render(tokens, style).text.replace('\u2212', '-')
    private fun Num?.shown() = this?.format(12, style)?.replace('\u2212', '-')

    @Test
    fun typingRules() {
        assertEquals("5", state().keys("0 5").sum())
        assertEquals("0.05", state().keys(". 0 5 .").sum())
        assertEquals("3+", state().keys("3 * / +").sum())
        assertEquals("3×-2", state().keys("3 * - 2").sum())
        assertEquals("3+", state().keys("3 * - +").sum())
        assertEquals("", state().keys("+ * / % !").sum())
        assertEquals("-", state().keys("- +").sum())
        assertEquals("(2+3)", state().keys("() 2 + 3 ()").sum())
        assertEquals("2(", state().keys("2 ()").sum())
        assertEquals("1.5E-7", state().keys("1 . 5 E - 7 E .").sum())
        assertEquals("1,234,567", state().keys("1 2 3 4 5 6 7").sum())
        assertEquals("100+5", state().keys("1 0 0 + 0 5").sum())
    }

    @Test
    fun previewAndResult() {
        val s = state().keys("1 2")
        assertNull(s.preview)
        s.keys("+ 3 *")
        assertEquals("15", s.preview.shown())
        s.keys("=")
        assertEquals("15", s.result.shown())
        assertEquals("12+3", s.sum())
        // A digit starts again, an operator goes on
        assertEquals("15×2", state().keys("1 2 + 3 = * 2").sum())
        assertEquals("7", state().keys("1 2 + 3 = 7").sum())
        // Delete after "=" goes back to the calculation
        assertEquals("12+", state().keys("1 2 + 3 = < <").sum())
        // One third stays exact
        assertEquals("1", state().keys("1 / 3 = * 3 =").result.shown())
        assertEquals("25", state().keys("0 - 5 = sq =").result.shown())
    }

    @Test
    fun errorsLeaveTheCalculation() {
        val s = state().keys("1 / 0 =")
        assertEquals(CalcError.DivideByZero, s.error)
        assertEquals("1÷0", s.sum())
        s.keys("< 4 =")
        assertNull(s.error)
        assertEquals("0.25", s.result.shown())
        // A key that is not finished is left out, nothing to compute does nothing
        assertEquals("3", state().keys("3 + =").let { it.tokens.first().id })
        assertNull(state().keys("=").error)
    }

    @Test
    fun cursor() {
        val s = state().keys("1 2 + 3")
        s.moveTo(1)
        s.keys("9")
        assertEquals("192+3", s.sum())
        s.keys("<")
        assertEquals("12+3", s.sum())
        s.moveTo(0)
        s.keys("<")
        assertEquals("12+3", s.sum())
        s.move(-5)
        assertEquals(0, s.cursor)
    }

    @Test
    fun memory() {
        val s = state().keys("5 * 2")
        s.memoryKey("MR")
        assertEquals("5×2", s.sum())
        s.memoryKey("MS")
        s.memoryKey("M+")
        assertEquals("20", s.memory.shown())
        s.keys("AC 5")
        s.memoryKey("M-")
        assertEquals("15", s.memory.shown())
        s.keys("AC 1 +")
        s.memoryKey("MR")
        assertEquals("1+15", s.sum())
        s.memoryKey("MC")
        assertNull(s.memory)
    }

    @Test
    fun historyAndAngles() {
        val s = state().keys("sin 3 0 =")
        assertEquals("0.5", s.result.shown())
        s.toggleDegrees()
        assertEquals("-0.988031624093", s.result.shown())
        s.keys("AC 2 + 2 = AC")
        assertEquals(3, s.history.size)
        // An old calculation comes back with its own unit
        s.reopen(s.history.last())
        assertTrue(s.degrees)
        assertEquals("0.5", s.preview.shown())
        s.useResult(s.history.first())
        assertEquals("sin(30)4", s.sum())
        s.deleteEntry(s.history.first())
        assertEquals(2, s.history.size)
        s.clearHistory()
        assertTrue(s.history.isEmpty())
    }

    @Test
    fun everythingIsSaved() {
        val settings = newSettings()
        val s = CalculatorState(settings).keys("1 / 3 = + 2")
        s.memoryKey("MS")
        s.toggleDegrees()
        val again = CalculatorState(settings)
        assertEquals(s.tokens, again.tokens)
        assertEquals(s.memory, again.memory)
        assertEquals(1, again.history.size)
        assertEquals(false, again.degrees)
        settings.put(CalculatorPrefs.keepHistory, false)
        again.keys("AC 1 + 1 =")
        assertEquals(1, again.history.size)
        // Damaged settings are ignored
        settings.put(CalculatorPrefs.history, "{oops")
        settings.put(CalculatorPrefs.current, "1 what =x/0 2")
        assertEquals("12", CalculatorState(settings).sum())
    }

    // ── Converter ────────────────────────────────────────────────────────────

    private fun of(category: String, amount: String, from: String, to: String): String {
        val c = Categories.first { it.id == category }
        return convert(Num.parse(amount)!!, c.units.first { it.id == from }, c.units.first { it.id == to }).shown()!!
    }

    @Test
    fun units() {
        assertEquals("1.609344", of("length", "1", "mi", "km"))
        assertEquals("12", of("length", "1", "ft", "in"))
        assertEquals("32", of("temperature", "0", "c", "f"))
        assertEquals("-40", of("temperature", "-40", "f", "c"))
        assertEquals("-273.15", of("temperature", "0", "k", "c"))
        assertEquals("100", of("temperature", "212", "f", "c"))
        assertEquals("16", of("mass", "1", "lb", "oz"))
        assertEquals("8", of("volume", "1", "galus", "ptus"))
        assertEquals("36", of("speed", "10", "ms", "kmh"))
        assertEquals("1,024", of("data", "1", "gib", "mib"))
        assertEquals("8", of("data", "1", "b", "bit"))
        assertEquals("47.0429166667", of("fuel", "5", "l100", "mpgus"))
        assertEquals("5", of("fuel", "20", "kml", "l100"))
        assertEquals("14.503773773", of("pressure", "1", "bar", "psi"))
        assertEquals("3.6", of("energy", "1", "wh", "kj"))
        assertEquals("3.14159265359", of("angle", "180", "deg", "rad"))
        assertEquals("180", of("angle", "0.5", "turn", "deg"))
        // There and back gives the same number, for every pair
        val v = Num.parse("12.5")!!
        for (c in Categories) for (a in c.units) for (b in c.units) {
            assertEquals("12.5", convert(convert(v, a, b), b, a).shown(), "${c.id} ${a.id} ${b.id}")
        }
    }

    @Test
    fun converterKeys() {
        val settings = newSettings()
        savedRates(settings)
        val s = ConverterState(settings)
        "12".forEach { s.type(it.toString()) }
        s.type(".")
        s.type("5")
        assertEquals("12.5", s.amount)
        s.choose("temperature")
        s.type("4")
        s.type("0")
        s.negate()
        assertEquals("-40", s.amount)
        assertEquals("-40", s.converted.shown())
        s.choose("length")
        assertEquals("40", s.amount)
        s.pick(0, "mi")
        assertEquals(listOf("mi", "km"), s.units.map { it.id })
        s.swap()
        assertEquals(listOf("km", "mi"), s.units.map { it.id })
        s.choose("currency")
        s.clear()
        s.type("100")
        assertEquals("125", s.converted.shown())
        s.pick(0, "GBP")
        assertEquals("156.25", s.converted.shown())
        assertEquals("2026-12-22", s.rates.date("GBP", "USD"))
        s.activate(1, "156.25")
        assertEquals("100", s.converted.shown())
        // The next digit replaces the amount
        s.type("5")
        assertEquals("5", s.amount)
        // The choices are kept
        val again = ConverterState(settings)
        assertEquals("currency", again.category.id)
        assertEquals(listOf("GBP", "USD"), again.units.map { it.id })
        // 0 km per litre has no value in litres per 100 km
        again.choose("fuel")
        again.clear()
        assertNull(again.converted)
    }

    @Test
    fun ratesAnswer() {
        val rates = RatesSource.parse(
            """[{"date":"2026-12-22","base":"EUR","quote":"AAVE","rate":0.01153},{"date":"2026-12-23","base":"EUR","quote":"USD","rate":1.0693},
            {"date":"2026-12-23","base":"EUR","quote":"JPY","rate":1.6e2},{"base":"EUR","quote":"GBP"},{"date":"2026-12-23","quote":"CHF","rate":0}]""",
        )
        // Crypto-currencies and unusable lines are left out
        assertEquals(setOf("USD", "JPY"), rates.keys)
        assertEquals("1.0693", rates.getValue("USD").value)
    }

    /** The names built from an id, which StringsTest cannot see in the code. */
    @Test
    fun everyNameExists() {
        StringTable.addSource { code -> com.sanobld.suite.calculator.resources.Res.readBytes("files/strings/$code.json") }
        StringTable.load("fr")
        for (key in Categories.flatMap { c -> listOf("calculator_c_${c.id}") + c.units.map { "calculator_u_${it.id}" } }) assertNotEquals(key, tx(key))
        assertNotNull(StringTable.getOrNull("tx_calculator_c_currency"))
    }
}
