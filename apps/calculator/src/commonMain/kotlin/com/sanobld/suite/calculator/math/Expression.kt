package com.sanobld.suite.calculator.math

/**
 * One key press in a calculation. [id] is a digit, ".", "E" (times ten to the power), an operator, a
 * function ("sin" stands for "sin("), a constant, or "val" for a whole result carried over in [value].
 */
data class Tok(val id: String, val value: Num? = null) {
    val isDigit: Boolean get() = id.length == 1 && id[0] in '0'..'9'
    val inNumber: Boolean get() = isDigit || id == "." || id == "E"
    val isBinary: Boolean get() = id in BINARY
    /** Opens a bracket that has to be closed. */
    val opens: Boolean get() = id == "(" || id in FUNCTIONS
    val isPrefix: Boolean get() = id == "sqrt" || id == "cbrt"
    val isPostfix: Boolean get() = id == "!" || id == "%" || id == "sq"
    /** A value can end here: an operator or a closing bracket may follow. */
    val endsValue: Boolean get() = isDigit || id == "." || id == ")" || id == "pi" || id == "e" || id == "val" || isPostfix

    companion object {
        val BINARY = setOf("+", "-", "*", "/", "^", "mod")
        val FUNCTIONS = setOf("sin", "cos", "tan", "asin", "acos", "atan", "ln", "log", "abs")
        private val OTHERS = setOf(".", "E", "!", "%", "sq", "sqrt", "cbrt", "pi", "e", "(", ")")

        fun known(id: String) = id.length == 1 && id[0] in '0'..'9' || id in BINARY || id in FUNCTIONS || id in OTHERS
    }
}

/** What is saved in the history: ids separated by spaces, a carried result as "=n/d". */
fun List<Tok>.save(): String = joinToString(" ") { if (it.value != null) "=" + it.value else it.id }

fun restoreTokens(saved: String): List<Tok> = saved.split(' ').filter { it.isNotEmpty() }.mapNotNull { s ->
    if (s[0] == '=') Num.restore(s.drop(1))?.let { Tok("val", it) } else if (Tok.known(s)) Tok(s) else null
}

/** The sign of a number, as opposed to a subtraction. */
private fun List<Tok>.isSign(i: Int): Boolean = this[i].id == "-" && (i == 0 || !this[i - 1].endsValue)

/** Everything but the operators and brackets still waiting for a value at the end. */
fun List<Tok>.complete(): List<Tok> = dropLastWhile { it.isBinary || it.opens || it.isPrefix || it.id == "E" }

/** There is something to compute, more than a number just typed. */
fun List<Tok>.isCalculation(): Boolean = indices.any { i -> !this[i].inNumber && this[i].id != "val" && !isSign(i) }

/** Computes [tokens]. Missing closing brackets are added. Throws a [CalcException]. */
fun evaluate(tokens: List<Tok>, deg: Boolean): Num = Parser(tokens, deg).run()

private class Parser(private val t: List<Tok>, private val deg: Boolean) {
    private var i = 0

    /** A value, and whether it was written as a plain percentage ("10%"). */
    private class Part(val v: Num, val percent: Boolean = false)

    fun run(): Num {
        if (t.isEmpty()) fail(CalcError.Syntax)
        val v = sum()
        if (i < t.size) fail(CalcError.Syntax)
        return v
    }

    private fun peek(): String? = t.getOrNull(i)?.id

    private fun sum(): Num {
        var a = product().v
        while (true) {
            val op = peek()
            if (op != "+" && op != "-") return a
            i++
            val b = product()
            // 200 + 10% adds a tenth of 200, as on every pocket calculator
            val v = if (b.percent) a * b.v else b.v
            a = if (op == "+") a + v else a - v
        }
    }

    private fun product(): Part {
        val first = signed()
        var a = first.v
        var alone = true
        while (true) {
            val op = peek()
            val next = t.getOrNull(i)
            when {
                op == "*" || op == "/" || op == "mod" -> {
                    i++
                    val b = signed().v
                    a = when (op) {
                        "*" -> a * b
                        "/" -> a / b
                        else -> Functions.mod(a, b)
                    }
                }
                // 2π, 3(4 + 1), 2√9
                next != null && !next.isBinary && !next.isPostfix && next.id != ")" -> a *= power().v
                else -> return Part(a, alone && first.percent)
            }
            alone = false
        }
    }

    private fun signed(): Part = when (peek()) {
        "-" -> {
            i++
            signed().let { Part(-it.v, it.percent) }
        }
        "+" -> {
            i++
            signed()
        }
        else -> power()
    }

    private fun power(): Part {
        val base = prefixed()
        if (peek() != "^") return base
        i++
        // Right to left: 2^3^2 is 2^9
        return Part(Functions.pow(base.v, signed().v))
    }

    private fun prefixed(): Part = when (peek()) {
        "sqrt" -> {
            i++
            Part(Functions.sqrt(prefixed().v))
        }
        "cbrt" -> {
            i++
            Part(Functions.cbrt(prefixed().v))
        }
        else -> postfixed()
    }

    private fun postfixed(): Part {
        var v = primary()
        var percent = false
        while (true) {
            percent = when (peek()) {
                "!" -> {
                    v = Functions.factorial(v)
                    false
                }
                "sq" -> {
                    v = v * v
                    false
                }
                "%" -> {
                    v = v / Num.int(100)
                    true
                }
                else -> return Part(v, percent)
            }
            i++
        }
    }

    private fun primary(): Num {
        val tok = t.getOrNull(i) ?: fail(CalcError.Syntax)
        if (tok.inNumber) return number()
        i++
        return when {
            tok.value != null -> tok.value
            tok.id == "pi" -> Functions.pi
            tok.id == "e" -> Functions.e
            tok.opens -> {
                val x = sum()
                if (i < t.size) {
                    if (peek() != ")") fail(CalcError.Syntax)
                    i++
                }
                function(tok.id, x)
            }
            else -> fail(CalcError.Syntax)
        }
    }

    private fun function(id: String, x: Num): Num = when (id) {
        "sin" -> Functions.sin(x, deg)
        "cos" -> Functions.cos(x, deg)
        "tan" -> Functions.tan(x, deg)
        "asin" -> Functions.asin(x, deg)
        "acos" -> Functions.acos(x, deg)
        "atan" -> Functions.atan(x, deg)
        "ln" -> Functions.ln(x)
        "log" -> Functions.log10(x)
        "abs" -> x.abs()
        else -> x
    }

    private fun number(): Num {
        val s = StringBuilder()
        while (i < t.size) {
            val id = t[i].id
            if (id == "E" && 'E' in s) fail(CalcError.Syntax)
            if (!t[i].inNumber && !(id == "-" && s.endsWith('E'))) break
            s.append(id)
            i++
        }
        return Num.parse(s.toString()) ?: fail(CalcError.Syntax)
    }
}
