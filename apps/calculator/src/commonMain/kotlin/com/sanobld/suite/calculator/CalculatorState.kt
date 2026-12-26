package com.sanobld.suite.calculator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.calculator.math.CalcError
import com.sanobld.suite.calculator.math.CalcException
import com.sanobld.suite.calculator.math.Num
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.region.deviceRegion
import com.sanobld.suite.calculator.region.numberStyle
import com.sanobld.suite.calculator.math.Tok
import com.sanobld.suite.calculator.math.complete
import com.sanobld.suite.calculator.math.evaluate
import com.sanobld.suite.calculator.math.isCalculation
import com.sanobld.suite.calculator.math.restoreTokens
import com.sanobld.suite.calculator.math.save
import com.sanobld.suite.calculator.math.toTokens
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.collectAsState
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/** One line of the history. [sum] and [result] are saved forms (List<Tok>.save, Num.toString). */
@Serializable
data class HistoryEntry(val time: Long, val sum: String, val result: String, val deg: Boolean = true)

/** Longest calculation, in key presses. */
private const val MAX_TOKENS = 400
private const val MAX_HISTORY = 300

/**
 * What the calculator does, without any drawing: the calculation being typed with its cursor, the result,
 * the memory and the history. Everything is saved, so closing the app loses nothing.
 */
class CalculatorState(private val settings: SettingsStore) {
    var tokens by mutableStateOf(restoreTokens(settings.get(CalculatorPrefs.current)))
        private set

    /** Place of the cursor, from 0 to the number of tokens. */
    var cursor by mutableIntStateOf(tokens.size)
        private set

    /** The result once "=" was pressed. Typing goes on from it or starts again. */
    var result by mutableStateOf<Num?>(null)
        private set

    var error by mutableStateOf<CalcError?>(null)
        private set

    /** Changes each time "=" fails, so the shake starts again. */
    var errorCount by mutableIntStateOf(0)
        private set

    /** Changes each time everything is cleared, for its animation. */
    var clearCount by mutableIntStateOf(0)
        private set

    var degrees by mutableStateOf(settings.get(CalculatorPrefs.degrees))
        private set

    /** Second functions of the scientific keys. */
    var inverse by mutableStateOf(false)
        private set

    var memory by mutableStateOf(Num.restore(settings.get(CalculatorPrefs.memory)))
        private set

    /** Newest first. */
    var history by mutableStateOf(readHistory())
        private set

    /** The result so far, shown while typing. Null when there is nothing to compute or it makes no sense yet. */
    val preview: Num? by derivedStateOf {
        val t = tokens.complete()
        if (result != null || error != null || !t.isCalculation()) null else tryEvaluate(t)
    }

    private fun tryEvaluate(t: List<Tok>): Num? = try {
        evaluate(t, degrees)
    } catch (_: CalcException) {
        null
    }

    private fun readHistory(): List<HistoryEntry> = try {
        Json.decodeFromString<List<HistoryEntry>>(settings.get(CalculatorPrefs.history))
    } catch (_: Exception) {
        emptyList()
    }

    private fun set(t: List<Tok>, at: Int) {
        // Corrections are always possible, even over the limit
        if (t.size > MAX_TOKENS && t.size > tokens.size) return
        tokens = t
        cursor = at.coerceIn(0, t.size)
        settings.put(CalculatorPrefs.current, t.save())
    }

    private fun insert(at: Int, new: List<Tok>, dropBefore: Int = 0) =
        set(tokens.subList(0, at - dropBefore) + new + tokens.subList(at, tokens.size), at - dropBefore + new.size)

    // ── Keys ─────────────────────────────────────────────────────────────────

    /** Types one key: any id of [Tok], or "()" for the bracket that makes sense here. */
    fun type(id: String) {
        val shown = result
        error = null
        if (shown != null) {
            result = null
            // An operator goes on from the result, anything else starts a new calculation
            val goesOn = Tok(id).isBinary || Tok(id).isPostfix
            if (goesOn) shown.toTokens().let { set(it, it.size) } else set(emptyList(), 0)
        }
        val at = cursor
        val before = tokens.getOrNull(at - 1)
        val tok = Tok(id)
        when {
            tok.isDigit -> {
                // 05 is typed 5
                val loneZero = before?.id == "0" && tokens.getOrNull(at - 2)?.inNumber != true
                insert(at, listOf(tok), if (loneZero) 1 else 0)
            }
            id == "." -> {
                if (numberAround(at).any { it.id == "." || it.id == "E" }) return
                insert(at, if (before?.isDigit == true) listOf(tok) else listOf(Tok("0"), tok))
            }
            id == "E" -> if (before?.isDigit == true && numberAround(at).none { it.id == "E" }) insert(at, listOf(tok))
            tok.isBinary -> typeOperator(tok)
            tok.isPostfix -> if (before?.endsValue == true) insert(at, listOf(tok))
            id == "()" -> {
                var open = 0
                for (k in 0 until at) if (tokens[k].opens) open++ else if (tokens[k].id == ")") open--
                insert(at, listOf(Tok(if (open > 0 && before?.endsValue == true) ")" else "(")))
            }
            id == ")" -> if (before?.endsValue == true) insert(at, listOf(tok))
            else -> insert(at, listOf(tok))
        }
    }

    /** Several keys at once, as "eˣ" which types e, ^ and an opening bracket. */
    fun typeAll(ids: List<String>) = ids.forEach(::type)

    /** Tokens of the number that touches position [at]. */
    private fun numberAround(at: Int): List<Tok> {
        // The minus of 1E−7 belongs to the number too
        fun inside(i: Int) = tokens[i].inNumber || tokens[i].id == "-" && tokens.getOrNull(i - 1)?.id == "E"
        var a = at
        var b = at
        while (a > 0 && inside(a - 1)) a--
        while (b < tokens.size && inside(b)) b++
        return tokens.subList(a, b)
    }

    private fun typeOperator(tok: Tok) {
        val at = cursor
        var from = at
        val before = tokens.getOrNull(at - 1)
        if (tok.id == "-") {
            // A minus sign may start a value: 5 × −3, 2 ^ −1, 1E−7
            val sign = before == null || before.opens || before.isPrefix || before.id in setOf("*", "/", "^", "mod", "E")
            if (sign) return insert(at, listOf(tok))
        }
        while (from > 0 && tokens[from - 1].isBinary) from--
        // Nothing to compute with: the sign that is there stays
        if (from == 0 || !tokens[from - 1].endsValue) return
        insert(at, listOf(tok), at - from)
    }

    fun backspace() {
        error = null
        val shown = result
        if (shown != null) {
            // Back to the calculation, to correct it
            result = null
            cursor = tokens.size
            return
        }
        if (cursor > 0) insert(cursor, emptyList(), 1)
    }

    fun clear() {
        if (tokens.isNotEmpty() || result != null || error != null) clearCount++
        result = null
        error = null
        set(emptyList(), 0)
    }

    fun moveTo(position: Int) {
        if (result != null) result = null
        error = null
        cursor = position.coerceIn(0, tokens.size)
    }

    fun move(by: Int) = moveTo((if (result != null) tokens.size else cursor) + by)

    fun equals() {
        if (result != null) return
        val t = tokens.complete()
        if (t.isEmpty()) return
        try {
            val r = evaluate(t, degrees)
            if (!t.isCalculation()) return
            // The brackets left open are closed, so what is shown and kept is what was computed
            var open = 0
            for (tok in t) if (tok.opens) open++ else if (tok.id == ")") open--
            val whole = t + List(open.coerceAtLeast(0)) { Tok(")") }
            set(whole, whole.size)
            error = null
            result = r
            remember(whole, r)
        } catch (e: CalcException) {
            error = e.error
            errorCount++
        }
    }

    fun toggleDegrees() {
        degrees = !degrees
        settings.put(CalculatorPrefs.degrees, degrees)
        error = null
        // The result on screen follows the new unit
        if (result != null) {
            result = null
            equals()
        }
    }

    fun toggleInverse() {
        inverse = !inverse
    }

    /** Puts a pasted or saved calculation in place of what is there, or adds it at the cursor. */
    fun put(new: List<Tok>, replace: Boolean = false) {
        error = null
        if (replace || result != null) {
            result = null
            set(new, new.size)
        } else {
            insert(cursor, new)
        }
    }

    // ── Memory ───────────────────────────────────────────────────────────────

    private fun shownValue(): Num? = result ?: tokens.complete().takeIf { it.isNotEmpty() }?.let(::tryEvaluate)

    private fun saveMemory(v: Num?) {
        memory = v
        settings.put(CalculatorPrefs.memory, v?.toString().orEmpty())
    }

    /** "MC", "MR", "M+", "M-" or "MS". */
    fun memoryKey(key: String) {
        try {
            when (key) {
                "MC" -> saveMemory(null)
                "MR" -> memory?.let { put(it.toTokens()) }
                "MS" -> shownValue()?.let(::saveMemory)
                "M+" -> shownValue()?.let { saveMemory((memory ?: Num.ZERO) + it) }
                "M-" -> shownValue()?.let { saveMemory((memory ?: Num.ZERO) - it) }
            }
        } catch (e: CalcException) {
            error = e.error
            errorCount++
        }
    }

    // ── History ──────────────────────────────────────────────────────────────

    private fun saveHistory(list: List<HistoryEntry>) {
        history = list
        settings.put(CalculatorPrefs.history, Json.encodeToString(list))
    }

    private fun remember(t: List<Tok>, r: Num) {
        if (!settings.get(CalculatorPrefs.keepHistory)) return
        val entry = HistoryEntry(Clock.System.now().toEpochMilliseconds(), t.save(), r.toString(), degrees)
        // The same calculation twice in a row is kept once
        val rest = if (history.firstOrNull()?.let { it.sum == entry.sum && it.result == entry.result } == true) history.drop(1) else history
        saveHistory((listOf(entry) + rest).take(MAX_HISTORY))
    }

    fun clearHistory() = saveHistory(emptyList())

    /** Deletes one line, and gives back what puts it at its place again. */
    fun deleteEntry(entry: HistoryEntry): () -> Unit {
        val at = history.indexOf(entry)
        saveHistory(history - entry)
        return { if (at >= 0 && entry !in history) saveHistory(history.toMutableList().apply { add(at.coerceAtMost(size), entry) }.take(MAX_HISTORY)) }
    }

    /** Opens an old calculation again, in the angle unit it was made with. */
    fun reopen(entry: HistoryEntry) {
        if (entry.deg != degrees) toggleDegrees()
        put(restoreTokens(entry.sum), replace = true)
    }

    fun useResult(entry: HistoryEntry) {
        Num.restore(entry.result)?.let { put(it.toTokens()) }
    }

    companion object {
        private var last: Pair<SettingsStore, CalculatorState>? = null

        /** The one calculator of the running app: it outlives the screen (rotation, new window). */
        fun of(settings: SettingsStore): CalculatorState =
            last?.takeIf { it.first === settings }?.second ?: CalculatorState(settings).also { last = settings to it }
    }
}

@Composable
fun rememberCalculator(): CalculatorState {
    val settings = SuiteContainer.instance.settings
    return remember(settings) { CalculatorState.of(settings) }
}

/** The way to write numbers chosen in the settings. */
@Composable
fun rememberNumberStyle(): NumberStyle {
    val choice by SuiteContainer.instance.settings.collectAsState(CalculatorPrefs.numberStyle)
    // Read again when the app language changes: the phone settings may have changed with it
    val language by LocaleManager.code.collectAsState()
    return remember(choice, language) { NumberStyle.of(choice, deviceRegion().numberStyle()) }
}
