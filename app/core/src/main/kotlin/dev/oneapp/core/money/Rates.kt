package dev.oneapp.core.money

import dev.oneapp.core.net.Http
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Rupees to the dollar, from two free sources tried in turn. */
class Rates(private val http: Http) {
    /** The first rate that answers and passes parse(); null when neither does. Never throws. */
    suspend fun fetch(): Double? {
        for (url in SOURCES) {
            val rate = try {
                http.get(url).takeIf { it.ok }?.let { parse(it.text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (rate != null) return rate
        }
        return null
    }

    companion object {
        val SOURCES = listOf("https://open.er-api.com/v6/latest/USD", "https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR")

        /** Reads rates.INR. A rate outside 50 to 200 is refused: it is a broken answer, not a rate. */
        fun parse(body: String): Double? = try {
            Json.parseToJsonElement(body).jsonObject["rates"]?.jsonObject?.get("INR")?.jsonPrimitive?.doubleOrNull?.takeIf { it in 50.0..200.0 }
        } catch (e: Exception) {
            null
        }
    }
}
