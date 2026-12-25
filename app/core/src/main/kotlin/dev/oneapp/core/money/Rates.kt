package dev.oneapp.core.money

import dev.oneapp.core.net.Http
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Rupees to the dollar, from two free sources tried in turn. */
class Rates(private val http: Http) {
    /** The dollar in rupees; null when neither source answers. Never throws. */
    suspend fun fetch(): Double? = fetchAll()?.get("USD")

    /** Rupees to the dollar, the euro and the pound, by code, from one answer. The first source that passes parseAll(); null when neither does. */
    suspend fun fetchAll(): Map<String, Double>? {
        for (url in SOURCES) {
            val rates = try {
                http.get(url).takeIf { it.ok }?.let { parseAll(it.text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (rates != null) return rates
        }
        return null
    }

    companion object {
        val SOURCES = listOf("https://open.er-api.com/v6/latest/USD", "https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR,EUR,GBP")

        fun parse(body: String): Double? = parseAll(body)?.get("USD")

        /**
         * Reads rates.INR, EUR and GBP, each per dollar. A dollar rate outside 50 to 200 refuses the whole answer: it is broken.
         * A euro or pound that is missing or odd is left out.
         */
        fun parseAll(body: String): Map<String, Double>? = try {
            val rates = Json.parseToJsonElement(body).jsonObject["rates"]?.jsonObject
            val inr = rates?.get("INR")?.jsonPrimitive?.doubleOrNull?.takeIf { it in 50.0..200.0 }
            if (inr == null) null else buildMap {
                put("USD", inr)
                for (code in listOf("EUR", "GBP")) rates[code]?.jsonPrimitive?.doubleOrNull?.takeIf { it in 0.4..1.6 }?.let { put(code, inr / it) }
            }
        } catch (e: Exception) {
            null
        }
    }
}
