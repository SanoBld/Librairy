package com.sanobld.suite.calculator

import com.sanobld.suite.calculator.math.CalcError
import com.sanobld.suite.calculator.math.CalcException
import com.sanobld.suite.calculator.math.Num
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.math.evaluate
import com.sanobld.suite.calculator.math.format
import com.sanobld.suite.calculator.math.fractionText
import com.sanobld.suite.calculator.math.readPasted
import com.sanobld.suite.calculator.math.render
import com.sanobld.suite.calculator.math.restoreTokens
import com.sanobld.suite.calculator.math.save
import com.sanobld.suite.calculator.math.toTokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The numbers: exact where they can be, right to many digits elsewhere (checked against mpmath). */
class MathTest {
    private val plain = NumberStyle.Comma

    private fun value(sum: String, deg: Boolean = true) = evaluate(readPasted(sum, plain) ?: error("cannot read $sum"), deg)

    private fun check(expected: String, sum: String, deg: Boolean = true, digits: Int = 12) =
        assertEquals(expected, value(sum, deg).format(digits, plain).replace(",", "").replace('\u2212', '-'), sum)

    private fun checkError(error: CalcError, sum: String, deg: Boolean = true) =
        assertEquals(error, assertFailsWith<CalcException>(sum) { value(sum, deg) }.error, sum)

    @Test
    fun exactDecimals() {
        check("0.3", "0.1+0.2")
        check("0", "0.1+0.2-0.3")
        check("1", "1/3*3")
        check("0.333333333333", "1/3")
        check("0.666666666667", "2/3")
        check("1000000000000000000001", "1000000000000000000000+1", digits = 22)
        check("0.01", "1.1-1.09")
        check("4.35", "435/100")
    }

    @Test
    fun orderOfOperations() {
        check("14", "2+3*4")
        check("20", "(2+3)*4")
        check("512", "2^3^2")
        check("-4", "-2^2")
        check("4", "(-2)^2")
        check("0.25", "2^-2")
        check("-15", "5*-3")
        check("8", "10-5+3")
        check("2", "8/2/2")
        check("26", "2(3+10)")
        check("12", "(1+2)(4)")
        check("6", "2√9")
        check("18", "2*3²")
        check("1", "7mod3")
        check("2", "-7mod3")
        check("24", "4!")
        check("720", "3!!")
        check("9", "(4+5") // missing bracket
    }

    @Test
    fun percent() {
        check("220", "200+10%")
        check("180", "200-10%")
        check("20", "200*10%")
        check("2000", "200/10%")
        check("0.1", "10%")
        check("242", "200+10%+10%")
        check("200.2", "200+2*10%")
        check("90", "50+50-10%")
    }

    @Test
    fun rootsAndPowers() {
        check("2", "√2*√2")
        check("0", "√2^2-2")
        check("1.5", "√2.25")
        check("2", "8^(1/3)")
        check("-2", "(-8)^(1/3)")
        check("-3", "³√-27".replace("-27", "(-27)"))
        check("1.4142135623730950488016887242", "√2", digits = 29)
        check("128190.94483396694165768788828709919821", "1.1^123.4", digits = 38)
        check("1.07150860719E301", "2^1000")
        check("1.41072265884E3010", "2^9999.5")
        check("1", "0^0")
        check("2.15443469003188372175929356651935", "³√10", digits = 33)
    }

    @Test
    fun trigonometry() {
        check("0.5", "sin(30)")
        check("0", "sin(180)")
        check("0", "cos(90)")
        check("1", "tan(45)")
        check("0.5", "cos(60)")
        check("0.5", "sin(360000000030)")
        check("-0.5", "sin(-30)")
        check("0.60181502315204827991797700044149", "sin(37)", digits = 32)
        check("0", "sin(π)", deg = false)
        check("-1", "cos(π)", deg = false)
        check("0.8414709848078965066525023216303", "sin(1)", deg = false, digits = 32)
        check("0.76397040444172830040014680273788", "cos(100000000000000000000)", deg = false, digits = 32)
        check("0.84228838046307944812813500221294", "tan(0.7)", deg = false, digits = 32)
        check("30", "asin(0.5)")
        check("-90", "asin(-1)")
        check("180", "acos(-1)")
        check("0", "acos(1)")
        check("90", "acos(0)")
        check("45", "atan(1)")
        check("101.536959032815487690137371510513", "acos(-0.2)", digits = 33)
        check("1.24904577239825442582991707728109", "atan(3)", deg = false, digits = 33)
        check("0.304692654015397507972002961227529", "asin(0.3)", deg = false, digits = 33)
        checkError(CalcError.Domain, "tan(90)")
        checkError(CalcError.Domain, "tan(-270)")
        checkError(CalcError.Domain, "asin(1.0000001)")
    }

    @Test
    fun logarithms() {
        check("3", "log(1000)")
        check("-5", "log(0.00001)")
        check("1", "ln(e)")
        check("2", "ln(e²)")
        check("0", "ln(1)")
        check("1.94591014905531330510535274344318", "ln(7)", digits = 33)
        check("0.301029995663981195213738894724493", "log(2)", digits = 33)
        check("12.182493960703473438070175951168", "e^2.5", digits = 33)
        check("3.72007597602083596295969580386312E-44", "e^-100", digits = 33)
        check("5", "e^ln(5)")
        checkError(CalcError.Domain, "ln(0)")
        checkError(CalcError.Domain, "log(-1)")
    }

    @Test
    fun factorials() {
        check("1", "0!")
        check("2432902008176640000", "20!")
        check("4.02387260077E2567", "1000!")
        checkError(CalcError.Domain, "2.5!")
        checkError(CalcError.Domain, "(-1)!")
        checkError(CalcError.TooBig, "4000!")
    }

    @Test
    fun errors() {
        checkError(CalcError.DivideByZero, "1/0")
        checkError(CalcError.DivideByZero, "0^-1")
        checkError(CalcError.DivideByZero, "5mod0")
        checkError(CalcError.Domain, "√(-1)")
        checkError(CalcError.Domain, "(-2)^0.5")
        checkError(CalcError.TooBig, "10^10001")
        checkError(CalcError.TooBig, "9^9^9")
        checkError(CalcError.TooBig, "2^-99999999")
        checkError(CalcError.TooBig, "1e99999")
        checkError(CalcError.Syntax, "()")
        checkError(CalcError.Syntax, "3)")
    }

    @Test
    fun writing() {
        fun f(sum: String, style: NumberStyle, digits: Int = 12) = value(sum).format(digits, style)
        assertEquals("1\u00A0234\u00A0567,5", f("1234567.5", NumberStyle.Space))
        assertEquals("1.234.567,5", f("1234567.5", NumberStyle.Dot))
        assertEquals("1,234,567.5", f("1234567.5", NumberStyle.Comma))
        assertEquals("\u2212123", f("-123", NumberStyle.Space))
        assertEquals("1,5E\u221210", f("1.5e-10", NumberStyle.Space))
        assertEquals("0,0000005", f("0.0000005", NumberStyle.Space))
        // Rounding that adds a digit
        assertEquals("1", f("0.99999", NumberStyle.Comma, 3))
        assertEquals("1,000", f("999.99", NumberStyle.Comma, 4))
        assertEquals("1.5E21", f("1500000000000000000000.5", NumberStyle.Comma))
        assertEquals("22/7", value("22/7").fractionText())
        assertEquals("\u22121/6", value("1/3-1/2").fractionText())
        assertNull(value("1/8").fractionText())
        assertNull(value("√2").fractionText())
    }

    @Test
    fun writingCalculations() {
        val r = render(readPasted("12345.6789*sin(30)-√2", plain)!!, NumberStyle.Space)
        assertEquals("12\u00A0345,6789×sin(30)\u2212√2", r.text)
        assertEquals(r.text.length, r.offsets.last())
        assertEquals(0, r.offsets[0])
        // The cursor is drawn after a separator, never before the first digit of the next group
        assertEquals('3', r.text[r.offsets[2]])
        assertEquals(3, r.tokenAt(4))
    }

    @Test
    fun pasting() {
        fun p(s: String, style: NumberStyle = NumberStyle.Space) = readPasted(s, style)?.save()?.replace(" ", "")
        assertEquals("1234.5", p("1 234,5"))
        assertEquals("1234.5", p("1.234,5"))
        assertEquals("1234.5", p("1,234.5"))
        assertEquals("1.234", p("1,234"))
        assertEquals("1234", p("1,234", NumberStyle.Comma))
        assertEquals("1234567", p("1.234.567"))
        assertEquals("1.5E-7", p("1.5e-7"))
        assertEquals("2*pi+e", p("= 2 × π + e"))
        assertNull(p("bonjour"))
        assertNull(p("1.2.3,4,5"))
        assertNull(p(""))
    }

    @Test
    fun savedAndRestored() {
        for (s in listOf("1/3", "√2", "-5", "10^500", "12.5")) {
            val v = value(s)
            assertEquals(v, Num.restore(v.toString()), s)
            assertEquals(v, evaluate(restoreTokens(v.toTokens().save()), true), s)
        }
        assertNull(Num.restore("n'importe quoi"))
        // A third keeps all of its value when the calculation goes on
        assertEquals(Num.ONE, evaluate(value("1/3").toTokens() + restoreTokens("* 3"), true))
        // A short result can be edited digit by digit, a negative one stays in one piece: (-5)² is 25
        assertEquals(4, value("10+2.5").toTokens().size)
        assertEquals(Num.int(25), evaluate(value("-5").toTokens() + restoreTokens("sq"), true))
    }
}
