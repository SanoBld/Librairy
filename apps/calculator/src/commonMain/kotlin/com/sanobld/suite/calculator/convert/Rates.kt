package com.sanobld.suite.calculator.convert

import com.sanobld.suite.calculator.CalculatorPrefs
import com.sanobld.suite.calculator.math.Num
import com.sanobld.suite.data.SettingsStore
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A client of this system, without any setting. */
internal expect fun newHttpClient(): HttpClient

/** Name of a currency in [language], or null when the system does not know this code. */
internal expect fun currencyName(code: String, language: String): String?

/** How much of a currency one euro buys, and the day of this rate (2026-12-23). */
@Serializable
data class Rate(val value: String, val date: String)

/** Every rate, and when they were asked. */
@Serializable
data class Rates(val asked: Long = 0, val list: Map<String, Rate> = emptyMap()) {
    /** One unit for each currency. The base is the euro. */
    fun units(): List<MeasureUnit> = (listOf("EUR") + list.keys).distinct().map { code ->
        MeasureUnit(code, code, { list[code]?.let { Num.parse(it.value) }?.let { Num.ONE / it } ?: Num.ONE })
    }

    /** The rates are published once a day or so: the oldest of the two used is the honest date to show. */
    fun date(from: String, to: String): String? = listOfNotNull(list[from]?.date, list[to]?.date).minOrNull()
}

/**
 * Exchange rates of Frankfurter (central banks), free and without a key. One request gives them all; they are
 * kept on the device, so the converter also works offline with the last ones.
 */
object RatesSource {
    const val NAME = "Frankfurter"
    const val URL = "https://frankfurter.dev"
    private const val API = "https://api.frankfurter.dev/v2/rates?base=EUR"

    /** The service itself lets its answer be kept about this long. */
    const val FRESH_MS = 6 * 3_600_000L

    fun saved(settings: SettingsStore): Rates = try {
        Json.decodeFromString<Rates>(settings.get(CalculatorPrefs.rates))
    } catch (_: Exception) {
        Rates()
    }

    /** Asks for new rates and saves them. Throws when there is no network or the answer is not usable. */
    suspend fun refresh(settings: SettingsStore, now: Long): Rates {
        val client = newHttpClient()
        try {
            val body = withTimeout(15_000) {
                val r = client.get(API)
                check(r.status.isSuccess()) { "HTTP ${r.status.value}" }
                r.bodyAsText()
            }
            val rates = Rates(now, parse(body))
            check(rates.list.isNotEmpty()) { "no rates" }
            settings.put(CalculatorPrefs.rates, Json.encodeToString(rates))
            return rates
        } finally {
            client.close()
        }
    }

    /** [{"date":"2026-12-23","base":"EUR","quote":"USD","rate":1.0693}, …]. Only what the system knows as a currency is kept. */
    fun parse(body: String): Map<String, Rate> = Json.parseToJsonElement(body).jsonArray.mapNotNull { e ->
        val o = e.jsonObject
        val code = o["quote"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val value = o["rate"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val date = o["date"]?.jsonPrimitive?.content ?: return@mapNotNull null
        if (Num.parse(value)?.let { it.sign > 0 } != true || currencyName(code, "en") == null) null else code to Rate(value, date)
    }.toMap()
}
