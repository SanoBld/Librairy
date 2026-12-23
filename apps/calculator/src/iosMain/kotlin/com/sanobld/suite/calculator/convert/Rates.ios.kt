package com.sanobld.suite.calculator.convert

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCurrencyCode

internal actual fun newHttpClient(): HttpClient = HttpClient(Darwin)

internal actual fun currencyName(code: String, language: String): String? =
    NSLocale(localeIdentifier = language).displayNameForKey(NSLocaleCurrencyCode, code)?.takeIf { it != code }
