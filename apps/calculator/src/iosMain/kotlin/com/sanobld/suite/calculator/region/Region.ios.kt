package com.sanobld.suite.calculator.region

import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.countryCode
import platform.Foundation.currencyCode
import platform.Foundation.currentLocale
import platform.Foundation.decimalSeparator
import platform.Foundation.groupingSeparator

internal actual fun deviceRegion(): DeviceRegion {
    val locale = NSLocale.currentLocale
    return DeviceRegion(
        locale.countryCode.orEmpty(),
        locale.decimalSeparator.firstOrNull() ?: '.',
        locale.groupingSeparator.firstOrNull() ?: ',',
        locale.currencyCode,
        NSDateFormatter.dateFormatFromTemplate("yMMdd", 0u, locale) ?: "dd/MM/y",
    )
}
