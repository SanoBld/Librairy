package com.sanobld.suite.calculator.convert

import com.sanobld.suite.calculator.math.Functions
import com.sanobld.suite.calculator.math.Num

/**
 * A unit. A value in it becomes value × [factor] + [offset] in the base unit of its category, or
 * [factor] ÷ value when [inverse] (litres per 100 km against kilometres per litre).
 */
class MeasureUnit(val id: String, val symbol: String, factor: () -> Num, private val offset: Num = Num.ZERO, private val inverse: Boolean = false) {
    private val factor by lazy(factor)

    fun toBase(v: Num): Num = if (inverse) factor / v else v * factor + offset
    fun fromBase(v: Num): Num = if (inverse) factor / v else (v - offset) / factor
}

/** [first] and [second] are the units shown at first. */
class UnitCategory(val id: String, val units: List<MeasureUnit>, val first: String, val second: String)

fun convert(v: Num, from: MeasureUnit, to: MeasureUnit): Num = if (from === to) v else to.fromBase(from.toBase(v))

private fun n(s: String): Num = s.split('/').map { checkNotNull(Num.parse(it)) { s } }.reduce { a, b -> a / b }

private fun u(id: String, symbol: String, factor: String) = MeasureUnit(id, symbol, { n(factor) })

/** Every factor is the exact legal or conventional one. A month is a twelfth of a year of 365.2425 days. */
val Categories: List<UnitCategory> = listOf(
    UnitCategory("length", listOf(
        u("km", "km", "1000"), u("m", "m", "1"), u("cm", "cm", "0.01"), u("mm", "mm", "0.001"), u("um", "µm", "1E-6"), u("nm", "nm", "1E-9"),
        u("mi", "mi", "1609.344"), u("yd", "yd", "0.9144"), u("ft", "ft", "0.3048"), u("in", "in", "0.0254"), u("nmi", "nmi", "1852"), u("chi", "chi", "1/3"), u("li", "li", "500"), u("ly", "ly", "9460730472580800"),
    ), "km", "mi"),
    UnitCategory("mass", listOf(
        u("t", "t", "1000"), u("kg", "kg", "1"), u("g", "g", "0.001"), u("mg", "mg", "1E-6"),
        u("lb", "lb", "0.45359237"), u("oz", "oz", "0.028349523125"), u("st", "st", "6.35029318"), u("ct", "ct", "0.0002"),
        u("tonus", "ton (US)", "907.18474"), u("tonuk", "ton (UK)", "1016.0469088"), u("jin", "jin", "0.5"), u("liang", "liang", "0.05"), u("tola", "tola", "0.0116638038"),
    ), "kg", "lb"),
    UnitCategory("temperature", listOf(
        u("c", "°C", "1"), MeasureUnit("f", "°F", { n("5/9") }, n("-160/9")), MeasureUnit("k", "K", { Num.ONE }, n("-273.15")),
    ), "c", "f"),
    UnitCategory("area", listOf(
        u("km2", "km²", "1000000"), u("ha", "ha", "10000"), u("m2", "m²", "1"), u("cm2", "cm²", "0.0001"),
        u("ac", "ac", "4046.8564224"), u("mi2", "mi²", "2589988.110336"), u("ft2", "ft²", "0.09290304"), u("in2", "in²", "0.00064516"),
        u("are", "a", "100"), u("mu", "mu", "2000/3"), u("tsubo", "tsubo", "400/121"),
    ), "m2", "ft2"),
    UnitCategory("volume", listOf(
        u("m3", "m³", "1000"), u("l", "L", "1"), u("cl", "cL", "0.01"), u("ml", "mL", "0.001"),
        u("galus", "gal (US)", "3.785411784"), u("galuk", "gal (UK)", "4.54609"), u("ptus", "pt (US)", "0.473176473"),
        u("cup", "cup (US)", "0.2365882365"), u("floz", "fl oz (US)", "0.0295735295625"),
        u("tbsp", "tbsp (US)", "0.01478676478125"), u("tsp", "tsp (US)", "0.00492892159375"), u("ft3", "ft³", "28.316846592"),
        u("ptuk", "pt (UK)", "0.56826125"), u("flozuk", "fl oz (UK)", "0.0284130625"), u("cupm", "cup", "0.25"),
    ), "l", "galus"),
    UnitCategory("speed", listOf(
        u("kmh", "km/h", "1/3.6"), u("ms", "m/s", "1"), u("mph", "mph", "0.44704"), u("kn", "kn", "1852/3600"),
    ), "kmh", "mph"),
    UnitCategory("time", listOf(
        u("msec", "ms", "0.001"), u("s", "s", "1"), u("min", "min", "60"), u("h", "h", "3600"), u("d", "d", "86400"),
        u("wk", "wk", "604800"), u("mo", "mo", "2629746"), u("y", "y", "31556952"),
    ), "h", "min"),
    UnitCategory("data", listOf(
        u("bit", "bit", "0.125"), u("b", "B", "1"), u("kb", "kB", "1E3"), u("mb", "MB", "1E6"), u("gb", "GB", "1E9"), u("tb", "TB", "1E12"),
        u("kib", "KiB", "1024"), u("mib", "MiB", "1048576"), u("gib", "GiB", "1073741824"), u("tib", "TiB", "1099511627776"),
    ), "gb", "gib"),
    UnitCategory("fuel", listOf(
        // Base: kilometres per litre
        MeasureUnit("l100", "L/100 km", { Num.int(100) }, inverse = true), u("kml", "km/L", "1"),
        u("mpgus", "mpg (US)", "1.609344/3.785411784"), u("mpguk", "mpg (UK)", "1.609344/4.54609"),
    ), "l100", "mpgus"),
    UnitCategory("pressure", listOf(
        u("pa", "Pa", "1"), u("hpa", "hPa", "100"), u("kpa", "kPa", "1000"), u("bar", "bar", "100000"),
        u("psi", "psi", "4.4482216152605/0.00064516"), u("atm", "atm", "101325"), u("mmhg", "mmHg", "133.322387415"),
    ), "bar", "psi"),
    UnitCategory("energy", listOf(
        u("j", "J", "1"), u("kj", "kJ", "1000"), u("cal", "cal", "4.184"), u("kcal", "kcal", "4184"),
        u("wh", "Wh", "3600"), u("kwh", "kWh", "3600000"), u("ev", "eV", "1.602176634E-19"), u("btu", "BTU", "1055.05585262"),
    ), "kcal", "kj"),
    UnitCategory("power", listOf(
        u("w", "W", "1"), u("kw", "kW", "1000"), u("ps", "PS", "735.49875"), u("hp", "hp", "745.69987158227022"), u("btuh", "BTU/h", "1055.05585262/3600"),
    ), "kw", "ps"),
    UnitCategory("angle", listOf(
        // Base: a full turn, so that every angle but the radian stays exact
        u("deg", "°", "1/360"), MeasureUnit("rad", "rad", { Num.ONE / (Functions.pi * Num.int(2)) }), u("grad", "gon", "1/400"),
        u("arcmin", "′", "1/21600"), u("arcsec", "″", "1/1296000"), u("turn", "tr", "1"),
    ), "deg", "rad"),
)

/** The French write bytes "octets". */
fun MeasureUnit.symbolIn(language: String): String =
    if (language == "fr" && id in FRENCH_BYTES) symbol.dropLast(1) + "o" else symbol

private val FRENCH_BYTES = setOf("b", "kb", "mb", "gb", "tb", "kib", "mib", "gib", "tib")
