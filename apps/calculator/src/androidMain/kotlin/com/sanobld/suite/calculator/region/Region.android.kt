package com.sanobld.suite.calculator.region

import android.content.res.Resources
import android.text.format.DateFormat
import java.text.DecimalFormatSymbols
import java.util.Currency

internal actual fun deviceRegion(): DeviceRegion {
    // The settings of the phone, not the language chosen for the app
    val locale = Resources.getSystem().configuration.locales.get(0)
    val symbols = DecimalFormatSymbols.getInstance(locale)
    val currency = try {
        Currency.getInstance(locale)?.currencyCode
    } catch (_: IllegalArgumentException) {
        null
    }
    return DeviceRegion(locale.country, symbols.decimalSeparator, symbols.groupingSeparator, currency, DateFormat.getBestDateTimePattern(locale, "yMMdd"))
}
