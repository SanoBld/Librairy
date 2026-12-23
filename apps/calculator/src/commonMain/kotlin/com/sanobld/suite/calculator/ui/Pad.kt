package com.sanobld.suite.calculator.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.utf16CodePoint
import com.sanobld.suite.calculator.CalculatorState
import com.sanobld.suite.calculator.math.MINUS
import com.sanobld.suite.calculator.math.NumberStyle

private fun digit(state: CalculatorState, d: Int) = PadKey("$d", "$d", KeyRole.Digit) { state.type("$d") }

private fun operator(state: CalculatorState, id: String, label: String, name: String) =
    PadKey(id, label, KeyRole.Operator, name) { state.type(id) }

/** The main keys, in the order of Google's calculator. */
fun mainKeys(state: CalculatorState, style: NumberStyle): List<List<PadKey>> = listOf(
    listOf(
        PadKey("clear", "AC", KeyRole.Action, "calculator_k_clear") { state.clear() },
        PadKey("()", "( )", KeyRole.Action, "calculator_k_brackets") { state.type("()") },
        PadKey("%", "%", KeyRole.Action, "calculator_k_percent") { state.type("%") },
        operator(state, "/", "÷", "calculator_k_divide"),
    ),
    listOf(digit(state, 7), digit(state, 8), digit(state, 9), operator(state, "*", "×", "calculator_k_multiply")),
    listOf(digit(state, 4), digit(state, 5), digit(state, 6), operator(state, "-", "$MINUS", "calculator_k_minus")),
    listOf(digit(state, 1), digit(state, 2), digit(state, 3), operator(state, "+", "+", "calculator_k_plus")),
    listOf(
        digit(state, 0),
        PadKey(".", style.decimal.toString(), KeyRole.Digit, "calculator_k_decimal") { state.type(".") },
        PadKey("back", "", KeyRole.Digit, "calculator_k_back", repeats = true, icon = Icons.AutoMirrored.Outlined.Backspace) { state.backspace() },
        PadKey("=", "=", KeyRole.Equals, "calculator_k_equals") { state.equals() },
    ),
)

private fun science(id: String, label: String, name: String? = null, on: Boolean = false, action: () -> Unit) =
    PadKey(id, label, KeyRole.Science, name, on = on, action = action)

/**
 * The scientific keys: 3 rows of 4 on a phone, 5 rows of 3 beside the main keys on a wide window. The key INV
 * switches the others to their second function.
 */
fun scienceKeys(state: CalculatorState, wide: Boolean): List<List<PadKey>> {
    val inv = state.inverse
    fun f(id: String) = science(id, id) { state.type(id) }
    fun trig(id: String) = if (inv) science(id, "$id^${MINUS}1", "calculator_k_a$id") { state.type("a$id") } else science(id, id, "calculator_k_$id") { state.type(id) }
    val root = if (inv) science("sqrt", "x^2", "calculator_k_square") { state.type("sq") } else science("sqrt", "√", "calculator_k_sqrt") { state.type("sqrt") }
    val pi = if (inv) science("pi", "mod", "calculator_k_mod") { state.type("mod") } else science("pi", "π", "calculator_k_pi") { state.type("pi") }
    val power = if (inv) science("^", "³√", "calculator_k_cbrt") { state.type("cbrt") } else science("^", "^", "calculator_k_power") { state.type("^") }
    val factorial = if (inv) science("!", "|x|", "calculator_k_abs") { state.type("abs") } else science("!", "!", "calculator_k_factorial") { state.type("!") }
    val unit = science("deg", if (state.degrees) "DEG" else "RAD", if (state.degrees) "calculator_degrees" else "calculator_radians") { state.toggleDegrees() }
    val second = science("inv", "INV", "calculator_k_inverse", on = inv) { state.toggleInverse() }
    val e = science("e", "e", "calculator_k_e") { state.type("e") }
    val ln = if (inv) science("ln", "e^x", "calculator_k_exp") { state.typeAll(listOf("e", "^", "(")) } else science("ln", "ln", "calculator_k_ln") { state.type("ln") }
    val log = if (inv) science("log", "10^x", "calculator_k_exp10") { state.typeAll(listOf("1", "0", "^", "(")) } else science("log", "log", "calculator_k_log") { state.type("log") }
    return if (!wide) listOf(
        listOf(root, pi, power, factorial),
        listOf(unit, trig("sin"), trig("cos"), trig("tan")),
        listOf(second, e, ln, log),
    ) else listOf(
        listOf(second, unit, root),
        listOf(trig("sin"), trig("cos"), trig("tan")),
        listOf(ln, log, e),
        listOf(power, factorial, pi),
        listOf(f("("), f(")"), science("E", "EXP", "calculator_k_exponent") { state.type("E") }),
    )
}

/** What a keyboard key does: the id of the pad key that lights up, and its action. Null for the others. */
fun keyboardAction(state: CalculatorState, event: KeyEvent, copy: () -> Unit, paste: () -> Unit): Pair<String, () -> Unit>? {
    if (event.isCtrlPressed || event.isMetaPressed) return when (event.key) {
        Key.C -> "copy" to copy
        Key.V -> "paste" to paste
        else -> null
    }
    when (event.key) {
        Key.Enter, Key.NumPadEnter -> return "=" to { state.equals() }
        Key.Backspace -> return "back" to { state.backspace() }
        Key.Delete, Key.Escape -> return "clear" to { state.clear() }
        Key.DirectionLeft -> return "left" to { state.move(-1) }
        Key.DirectionRight -> return "right" to { state.move(1) }
        Key.MoveHome -> return "home" to { state.moveTo(0) }
        Key.MoveEnd -> return "end" to { state.moveTo(state.tokens.size) }
    }
    fun type(id: String, pad: String = id) = pad to { state.type(id) }
    // The number pad, whatever character its keys give
    when (event.key) {
        Key.NumPadAdd -> return type("+")
        Key.NumPadSubtract -> return type("-")
        Key.NumPadMultiply -> return type("*")
        Key.NumPadDivide -> return type("/")
        Key.NumPadDot, Key.NumPadComma -> return type(".")
    }
    return when (val c = event.utf16CodePoint.takeIf { it in 33..0xFFFF }?.toChar()?.lowercaseChar()) {
        in '0'..'9' -> type(c.toString())
        '.', ',' -> type(".")
        '+', '%', '^', '!' -> type(c.toString())
        '(', ')' -> type(c.toString(), "()")
        '-', MINUS -> type("-")
        '*', '×', 'x' -> type("*")
        '/', ':', '÷' -> type("/")
        '²' -> type("sq", "sqrt")
        '=' -> "=" to { state.equals() }
        's' -> type("sin")
        'c' -> type("cos")
        't' -> type("tan")
        'l' -> type("log")
        'n' -> type("ln")
        'r' -> type("sqrt")
        'p' -> type("pi")
        'e' -> type("e")
        'd' -> "deg" to { state.toggleDegrees() }
        'i' -> "inv" to { state.toggleInverse() }
        else -> null
    }
}
