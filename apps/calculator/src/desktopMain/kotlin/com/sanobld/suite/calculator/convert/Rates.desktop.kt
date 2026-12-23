package com.sanobld.suite.calculator.convert

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.Currency
import java.util.Locale

internal actual fun newHttpClient(): HttpClient = HttpClient(OkHttp)

internal actual fun currencyName(code: String, language: String): String? = try {
    Currency.getInstance(code).getDisplayName(Locale.forLanguageTag(language)).takeIf { it != code }
} catch (_: IllegalArgumentException) {
    null
}
