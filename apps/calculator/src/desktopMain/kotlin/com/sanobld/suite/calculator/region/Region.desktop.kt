package com.sanobld.suite.calculator.region

import java.text.DecimalFormatSymbols
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale

internal actual fun deviceRegion(): DeviceRegion {
    val locale = Locale.getDefault(Locale.Category.FORMAT)
    val symbols = DecimalFormatSymbols.getInstance(locale)
    val currency = try {
        Currency.getInstance(locale)?.currencyCode
    } catch (_: IllegalArgumentException) {
        null
    }
    val date = DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale)
    return DeviceRegion(locale.country, symbols.decimalSeparator, symbols.groupingSeparator, currency, date)
}
