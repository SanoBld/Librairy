package com.sanobld.suite.calculator.math

import com.ionspin.kotlin.bignum.integer.BigInteger

/** Why a calculation has no result. */
enum class CalcError { Syntax, DivideByZero, Domain, TooBig }

class CalcException(val error: CalcError) : Exception(error.name)

internal fun fail(error: CalcError): Nothing = throw CalcException(error)

private val B0 = BigInteger.ZERO
private val B1 = BigInteger.ONE
private val B2 = BigInteger.TWO
private val B10 = BigInteger.TEN

/** Bits kept by a value that is not exact: about 84 decimal digits, far more than what is ever shown. */
private const val PRECISION = 280

/** Fractional bits used while a function is computed. */
private const val WORK = 360

/** An exact fraction bigger than this becomes a [Num.Real]. */
private const val EXACT_BITS = 2048

/** Below this many bits under the numbers it comes from, a difference is only rounding noise. */
private const val NOISE_BITS = 230

/** Biggest and smallest power of ten of a result. */
private const val MAX_POWER = 10_000

/**
 * A number of the calculator. It stays an exact fraction as long as it can ([Rat]), so 0.1 + 0.2 is 0.3 and
 * 1 ÷ 3 × 3 is 1. Roots, powers and trigonometry give a [Real], m × 2^e with [PRECISION] bits.
 */
sealed class Num {
    /** n / d, reduced, d > 0. */
    class Rat internal constructor(val n: BigInteger, val d: BigInteger) : Num() {
        val isInteger: Boolean get() = d == B1
    }

    class Real internal constructor(internal val m: BigInteger, internal val e: Int) : Num()

    val sign: Int
        get() = when (this) {
            is Rat -> n.signum()
            is Real -> m.signum()
        }

    val isZero: Boolean get() = sign == 0

    operator fun unaryMinus(): Num = when (this) {
        is Rat -> Rat(n.negate(), d)
        is Real -> Real(m.negate(), e)
    }

    fun abs(): Num = if (sign < 0) -this else this

    operator fun plus(o: Num): Num {
        if (this is Rat && o is Rat) return rat(n * o.d + o.n * d, d * o.d)
        if (isZero) return o
        if (o.isZero) return this
        val a = real()
        val b = o.real()
        val (hi, lo) = if (a.top >= b.top) a to b else b to a
        val gap = hi.e - lo.e
        // The small one is under the last bit of the big one
        if (gap > 2 * PRECISION) return hi
        val base = minOf(hi.e, lo.e)
        val sum = hi.m.shl(hi.e - base) + lo.m.shl(lo.e - base)
        if (sum.isZero() || sum.bitLength() + base < hi.top - NOISE_BITS) return ZERO
        return real(sum, base).snap()
    }

    operator fun minus(o: Num): Num = this + (-o)

    operator fun times(o: Num): Num {
        if (isZero || o.isZero) return ZERO
        if (this is Rat && o is Rat) return rat(n * o.n, d * o.d)
        val a = real()
        val b = o.real()
        return real(a.m * b.m, a.e + b.e).snap()
    }

    operator fun div(o: Num): Num {
        if (o.isZero) fail(CalcError.DivideByZero)
        if (isZero) return ZERO
        if (this is Rat && o is Rat) return rat(n * o.d, d * o.n)
        val a = real()
        val b = o.real()
        val up = PRECISION + 8
        return real(a.m.shl(up) / b.m, a.e - b.e - up).snap()
    }

    /** Largest whole number that is not above this one. */
    fun floor(): Num = when (this) {
        is Rat -> {
            val q = n.divrem(d)
            Rat(if (n.signum() < 0 && !q.remainder.isZero()) q.quotient - B1 else q.quotient, B1)
        }
        is Real -> when {
            e >= 0 -> this
            top <= 0 -> if (sign < 0) int(-1) else ZERO
            else -> {
                val whole = m.abs().shr(-e)
                Rat(if (sign < 0) (whole + B1).negate() else whole, B1)
            }
        }
    }

    operator fun compareTo(o: Num): Int = (this - o).sign

    override fun equals(other: Any?): Boolean = when {
        this is Rat && other is Rat -> n == other.n && d == other.d
        this is Real && other is Real -> m == other.m && e == other.e
        else -> false
    }

    override fun hashCode(): Int = when (this) {
        is Rat -> n.hashCode() * 31 + d.hashCode()
        is Real -> m.hashCode() * 31 + e
    }

    override fun toString(): String = when (this) {
        is Rat -> "$n/$d"
        is Real -> "$m|$e"
    }

    /** Power of two just above the value. */
    internal val Real.top: Int get() = m.abs().bitLength() + e

    internal fun real(): Real = when (this) {
        is Real -> this
        is Rat -> {
            val up = (PRECISION + 8 + d.bitLength() - n.abs().bitLength()).coerceAtLeast(0)
            real(n.shl(up) / d, -up)
        }
    }

    /** Fixed point with [bits] fractional bits. */
    internal fun fixed(bits: Int): BigInteger = when (this) {
        is Rat -> n.shl(bits) / d
        is Real -> m.shift(e + bits)
    }

    companion object {
        val ZERO: Num = Rat(B0, B1)
        val ONE: Num = Rat(B1, B1)

        fun int(v: Long): Num = Rat(BigInteger.fromLong(v), B1)
        fun int(v: Int): Num = int(v.toLong())

        /** [n] / [d], reduced. Turns into a [Real] when it gets too long to stay exact. */
        fun rat(n: BigInteger, d: BigInteger): Num {
            if (d.isZero()) fail(CalcError.DivideByZero)
            if (n.isZero()) return ZERO
            val g = if (d == B1) B1 else n.abs().gcd(d.abs())
            val negative = d.signum() < 0
            val nn = (if (g == B1) n else n / g).let { if (negative) it.negate() else it }
            val dd = (if (g == B1) d else d / g).abs()
            val r = Rat(nn, dd)
            return if (nn.abs().bitLength() > EXACT_BITS || dd.bitLength() > EXACT_BITS) r.real() else r
        }

        /** Keeps [PRECISION] bits, and refuses what is out of the calculator's range. */
        internal fun real(m: BigInteger, e: Int): Real {
            val extra = m.abs().bitLength() - PRECISION
            val r = if (extra > 0) Real(m.shift(-extra), e + extra) else Real(m, e)
            if (!m.isZero() && kotlin.math.abs(r.m.abs().bitLength() + r.e) > MAX_POWER * 3.3219281) fail(CalcError.TooBig)
            return r
        }

        /** Reads "12.5", "-3", "1.5E-7". Null when it is not a number. */
        fun parse(text: String): Num? {
            val m = NUMBER.matchEntire(text) ?: return null
            val (sign, whole, _, frac, exp) = m.destructured
            if (whole.isEmpty() && frac.isEmpty()) return null
            val power = if (exp.isEmpty()) 0 else exp.toIntOrNull() ?: fail(CalcError.TooBig)
            if (power > MAX_POWER || power < -MAX_POWER) fail(CalcError.TooBig)
            val digits = BigInteger.parseString((whole + frac).trimStart('0').ifEmpty { "0" }, 10)
            val shift = power - frac.length
            val v = if (shift >= 0) rat(digits * B10.pow(shift), B1) else rat(digits, B10.pow(-shift))
            return if (sign == "-") -v else v
        }

        private val NUMBER = Regex("([+-]?)(\\d*)(\\.?)(\\d*)(?:[eE]([+-]?\\d+))?")

        /** The opposite of [toString], for what is saved. */
        fun restore(saved: String): Num? = try {
            when {
                '/' in saved -> rat(BigInteger.parseString(saved.substringBefore('/')), BigInteger.parseString(saved.substringAfter('/')))
                '|' in saved -> real(BigInteger.parseString(saved.substringBefore('|')), saved.substringAfter('|').toInt())
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}

/** Shift to the left when [by] is positive, to the right otherwise. Works on the size, so it rounds towards zero. */
private fun BigInteger.shift(by: Int): BigInteger = when {
    by == 0 || isZero() -> this
    by > 0 -> shl(by)
    signum() < 0 -> abs().shr(-by).negate()
    else -> shr(-by)
}

/** Digits of a number, for display: 0.[digits] × 10^([power] + 1). No zero at the end. */
class Decimal(val negative: Boolean, val digits: String, val power: Int)

/** This number rounded to [count] significant digits. */
fun Num.toDecimal(count: Int): Decimal {
    if (isZero) return Decimal(false, "0", 0)
    val a = abs()
    val bits = when (a) {
        is Num.Rat -> a.n.bitLength() - a.d.bitLength()
        is Num.Real -> a.m.bitLength() + a.e
    }
    var power = kotlin.math.floor(bits * 0.30102999566398).toInt()
    // The estimate may be one too high or too low
    while (true) {
        val scale = count - 1 - power
        val ten = B10.pow(if (scale < 0) -scale else scale)
        val (num, den) = when (a) {
            is Num.Rat -> a.n to a.d
            is Num.Real -> if (a.e >= 0) a.m.shl(a.e) to B1 else a.m to B1.shl(-a.e)
        }
        val top = if (scale >= 0) num * ten else num
        val low = if (scale >= 0) den else den * ten
        val rounded = (top * B2 + low) / (low * B2)
        val s = rounded.toString()
        if (s.length > count) {
            // 9.99 rounded up gives 10.0: the same digits one power higher
            if (s.length == count + 1 && s.trimEnd('0') == "1") return Decimal(sign < 0, "1", power + 1)
            power++
            continue
        }
        if (s.length < count) {
            power--
            continue
        }
        return Decimal(sign < 0, s.trimEnd('0'), power)
    }
}

/** A computed value that is a short decimal but for its last bits becomes that decimal: sin 30° is 0.5, √2² is 2. */
internal fun Num.Real.snap(): Num {
    val high = m.abs().bitLength() + e
    if (m.isZero()) return Num.ZERO
    if (high > 130 || high < -130) return this
    val d = toDecimal(66)
    if (d.digits.length > 26) return this
    return Num.parse((if (d.negative) "-" else "") + d.digits + "E" + (d.power - d.digits.length + 1)) ?: this
}

// ── Functions ────────────────────────────────────────────────────────────────

/** Fixed point constants and series. Every value here has [WORK] fractional bits unless told otherwise. */
private object Fix {
    val one: BigInteger = B1.shl(WORK)

    fun mul(a: BigInteger, b: BigInteger, bits: Int = WORK): BigInteger = (a * b).shift(-bits)

    /** atan(1 / x) for a whole x. */
    private fun atanInv(x: Int, bits: Int): BigInteger {
        val sq = BigInteger.fromInt(x * x)
        var term = B1.shl(bits) / BigInteger.fromInt(x)
        var sum = term
        var k = 1
        while (!term.isZero()) {
            term = term / sq
            k += 2
            val t = term / BigInteger.fromInt(k)
            sum = if (k % 4 == 3) sum - t else sum + t
        }
        return sum
    }

    private var piBits = 0
    private var piValue = B0

    /** Pi with [bits] fractional bits (Machin's formula), kept for the next time. */
    fun pi(bits: Int = WORK): BigInteger {
        if (piBits < bits) {
            val b = bits + 32
            piValue = atanInv(5, b) * BigInteger.fromInt(16) - atanInv(239, b) * BigInteger.fromInt(4)
            piBits = b
        }
        return piValue.shift(bits - piBits)
    }

    /** 2 × atanh(z), which is ln((1 + z) / (1 - z)). */
    fun atanh2(z: BigInteger): BigInteger {
        val sq = mul(z, z)
        var power = z
        var sum = z
        var k = 1
        while (!power.isZero()) {
            power = mul(power, sq)
            k += 2
            sum += power / BigInteger.fromInt(k)
        }
        return sum.shift(1)
    }

    val ln2: BigInteger by lazy { atanh2(one / BigInteger.fromInt(3)) }

    /** e^x for x between 0 and 1. */
    fun exp(x: BigInteger): BigInteger {
        val halvings = 10
        val r = x.shift(-halvings)
        var term = one
        var sum = one
        var k = 1
        while (!term.isZero()) {
            term = mul(term, r) / BigInteger.fromInt(k++)
            sum += term
        }
        repeat(halvings) { sum = mul(sum, sum) }
        return sum
    }

    /** Sine and cosine of x between -pi/4 and pi/4. */
    fun sinCos(x: BigInteger): Pair<BigInteger, BigInteger> {
        val sq = mul(x, x)
        var term = x
        var sin = x
        var k = 1
        while (!term.isZero()) {
            term = (mul(term, sq) / BigInteger.fromInt((k + 1) * (k + 2))).negate()
            sin += term
            k += 2
        }
        term = one
        var cos = one
        k = 0
        while (!term.isZero()) {
            term = (mul(term, sq) / BigInteger.fromInt((k + 1) * (k + 2))).negate()
            cos += term
            k += 2
        }
        return sin to cos
    }

    /** atan(x) for x between 0 and 1. */
    fun atan(x: BigInteger): BigInteger {
        var y = x
        // atan(x) = 2 atan(x / (1 + √(1 + x²)))
        val halvings = 3
        repeat(halvings) { y = y.shl(WORK) / (one + isqrt((one + mul(y, y)).shl(WORK))) }
        val sq = mul(y, y)
        var power = y
        var sum = y
        var k = 1
        while (!power.isZero()) {
            power = mul(power, sq).negate()
            k += 2
            sum += power / BigInteger.fromInt(k)
        }
        return sum.shl(halvings)
    }
}

/** Whole part of the square root (Newton). */
internal fun isqrt(v: BigInteger): BigInteger {
    if (v.isZero()) return v
    var x = B1.shl((v.bitLength() + 1) / 2)
    while (true) {
        val y = (x + v / x).shr(1)
        if (y >= x) return x
        x = y
    }
}

private fun fromFixed(v: BigInteger, bits: Int = WORK): Num = if (v.isZero()) Num.ZERO else Num.real(v, -bits).snap()

/** Same, for a value where anything under the noise is a zero. */
private fun fromFixedClean(v: BigInteger): Num = if (v.abs().bitLength() < WORK - NOISE_BITS) Num.ZERO else fromFixed(v)

private val Num.topBit: Int
    get() = when (this) {
        is Num.Rat -> n.abs().bitLength() - d.bitLength()
        is Num.Real -> m.abs().bitLength() + e
    }

/** The numbers and functions of the scientific keys. Angles are in radians unless [deg]. */
object Functions {
    val pi: Num by lazy { Num.real(Fix.pi(), -WORK) }
    val e: Num by lazy { Num.real(Fix.exp(Fix.one), -WORK) }
    private val halfTurn = Num.int(180)

    fun sqrt(x: Num): Num {
        if (x.sign < 0) fail(CalcError.Domain)
        if (x.isZero) return x
        if (x is Num.Rat) {
            val n = isqrt(x.n)
            val d = isqrt(x.d)
            if (n * n == x.n && d * d == x.d) return Num.rat(n, d)
        }
        val r = x.real()
        var up = 2 * PRECISION
        if ((r.e - up) % 2 != 0) up++
        return Num.real(isqrt(r.m.shl(up)), (r.e - up) / 2).snap()
    }

    fun cbrt(x: Num): Num = if (x.sign < 0) -cbrt(-x) else pow(x, Num.ONE / Num.int(3))

    fun exp(x: Num): Num {
        if (x.isZero) return Num.ONE
        if (x.topBit > 16) fail(CalcError.TooBig)
        // Whole powers of two are taken out, the rest is between 0 and ln 2
        val v = x.fixed(WORK)
        val q = v.divrem(Fix.ln2)
        var k = q.quotient.intValue(true)
        var r = q.remainder
        if (r.signum() < 0) {
            r += Fix.ln2
            k--
        }
        return Num.real(Fix.exp(r), k - WORK).snap()
    }

    fun ln(x: Num): Num {
        if (x.sign <= 0) fail(CalcError.Domain)
        if (x == Num.ONE) return Num.ZERO
        return fromFixedClean(lnFixed(x))
    }

    private fun lnFixed(x: Num): BigInteger {
        val r = x.real()
        val bits = r.m.bitLength()
        var k = bits + r.e - 1
        var m = r.m.shift(WORK - bits + 1) // 1 to 2
        if (m > Fix.one + Fix.one.shift(-1) - Fix.one.shift(-4)) {
            m = m.shift(-1)
            k++
        }
        val z = (m - Fix.one).shl(WORK) / (m + Fix.one)
        return Fix.atanh2(z) + Fix.ln2 * BigInteger.fromInt(k)
    }

    fun log10(x: Num): Num = ln(x) / ln(Num.int(10))

    fun pow(a: Num, b: Num): Num {
        if (b.isZero) return Num.ONE
        if (a.isZero) return if (b.sign > 0) Num.ZERO else fail(CalcError.DivideByZero)
        if (a == Num.ONE) return a
        if (b is Num.Rat && b.isInteger && b.n.abs().bitLength() <= 24) {
            val n = b.n.abs().intValue(true)
            val size = if (a is Num.Rat) maxOf(a.n.abs().bitLength(), a.d.bitLength()) else 0
            val p = if (a is Num.Rat && size.toLong() * n <= EXACT_BITS) Num.rat(a.n.pow(n), a.d.pow(n)) else powInt(a, n)
            return if (b.sign < 0) Num.ONE / p else p
        }
        if (a.sign < 0) {
            // A root of odd order exists for a negative number: (-8)^(1/3) is -2
            if (b !is Num.Rat || b.d.isEven()) fail(CalcError.Domain)
            val p = pow(-a, b)
            return if (b.n.isEven()) p else -p
        }
        if (b.topBit > 60) fail(CalcError.TooBig)
        return exp(b * Num.real(lnFixed(a), -WORK))
    }

    private fun powInt(a: Num, n: Int): Num {
        var base: Num = a.real()
        var left = n
        var out: Num = Num.ONE
        while (left > 0) {
            if (left and 1 == 1) out *= base
            left = left shr 1
            if (left > 0) base *= base
        }
        return out
    }

    fun factorial(x: Num): Num {
        if (x !is Num.Rat || !x.isInteger || x.sign < 0) fail(CalcError.Domain)
        // 3249! has more than 10,000 digits
        if (x.n.bitLength() > 12 || x.n.intValue(true) > 3248) fail(CalcError.TooBig)
        var out: Num = Num.ONE
        for (i in 2..x.n.intValue(true)) out *= Num.int(i)
        return out
    }

    /** What is left of [a] once [b] is taken out as often as possible. It has the sign of [b]. */
    fun mod(a: Num, b: Num): Num {
        if (b.isZero) fail(CalcError.DivideByZero)
        return a - b * (a / b).floor()
    }

    private fun toRadians(x: Num, deg: Boolean): Num {
        if (!deg) return x
        // Whole turns are taken out of the exact angle, so sin(360000000030°) is as good as sin(30°)
        val turn = if (x is Num.Rat) mod(x, Num.int(360)) else x
        return turn * pi / halfTurn
    }

    private fun sinCos(angle: Num): Pair<BigInteger, BigInteger> {
        val top = angle.topBit.coerceAtLeast(0)
        if (top > 1000) fail(CalcError.TooBig)
        val bits = WORK + top
        val x = angle.fixed(bits)
        val quarter = Fix.pi(bits).shift(-1)
        // Nearest number of quarter turns
        val twice = x.shl(1) + (if (x.signum() < 0) quarter.negate() else quarter)
        val k = twice / quarter.shl(1)
        val rest = (x - k * quarter).shift(WORK - bits)
        val (s, c) = Fix.sinCos(rest)
        return when (((k % BigInteger.fromInt(4)).intValue(true) + 4) % 4) {
            0 -> s to c
            1 -> c to s.negate()
            2 -> s.negate() to c.negate()
            else -> c.negate() to s
        }
    }

    /** So close to zero that sin x, tan x and x have the same digits. */
    private fun tiny(x: Num) = x.topBit < -NOISE_BITS / 2

    fun sin(x: Num, deg: Boolean): Num {
        val a = toRadians(x, deg)
        return if (a.isZero || tiny(a)) a else fromFixedClean(sinCos(a).first)
    }

    fun cos(x: Num, deg: Boolean): Num {
        val a = toRadians(x, deg)
        return if (a.isZero || tiny(a)) Num.ONE else fromFixedClean(sinCos(a).second)
    }

    fun tan(x: Num, deg: Boolean): Num {
        val a = toRadians(x, deg)
        if (a.isZero || tiny(a)) return a
        val (s, c) = sinCos(a)
        val cos = fromFixedClean(c)
        if (cos.isZero) fail(CalcError.Domain)
        return fromFixedClean(s) / cos
    }

    private fun fromRadians(x: Num, deg: Boolean): Num = if (deg) x * halfTurn / pi else x

    fun atan(x: Num, deg: Boolean): Num = fromRadians(atanRad(x), deg)

    private fun atanRad(x: Num): Num {
        if (x.isZero || tiny(x)) return x
        if (x.sign < 0) return -atanRad(-x)
        if (x <= Num.ONE) return fromFixed(Fix.atan(x.fixed(WORK)))
        return pi / Num.int(2) - fromFixed(Fix.atan((Num.ONE / x).fixed(WORK)))
    }

    fun asin(x: Num, deg: Boolean): Num {
        val over = x.abs() - Num.ONE
        if (over.sign > 0) fail(CalcError.Domain)
        if (over.isZero) return fromRadians(pi / Num.int(2), deg).let { if (x.sign < 0) -it else it }
        return fromRadians(atanRad(x / sqrt(Num.ONE - x * x)), deg)
    }

    fun acos(x: Num, deg: Boolean): Num {
        if (x == Num.ONE) return Num.ZERO
        val s = asin(x, false)
        return fromRadians(pi / Num.int(2) - s, deg)
    }
}
