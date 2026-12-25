package dev.oneapp.core.research.search

import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.Place
import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.text.Urls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** A paid search service: its name in status lines, what one call costs in dollars, the key it needs, and how it asks. The key is passed in; `since` is the oldest time wanted. */
class Paid(val name: String, val usd: Double, val key: KeyName, val search: suspend (Http, String, PlanQuery, Long) -> List<Hit>)

/** A paid service answered with something other than 2xx: 401/403 a bad or spent key, 429 a quota, 5xx a fault. The run skips that service. */
class ServiceDown(val name: String, val code: Int) : IOException("$name answered $code")

/** Exa, the lite search: $0.004 a call. */
val EXA_LITE = Paid("exa", 0.004, KeyName.EXA) { http, key, q, since -> exa(http, key, q, since) }

/** Tavily, the basic search: $0.008 a call. */
val TAVILY_BASIC = Paid("tavily", 0.008, KeyName.TAVILY) { http, key, q, since -> tavily(http, key, q, since) }

/** Brave Search: $0.005 a call. */
val BRAVE = Paid("brave", 0.005, KeyName.BRAVE) { http, key, q, since -> brave(http, key, q, since) }

/** DeepSeek's own search, $0.00075 a call. Only searches go there: the AI's work goes through OpenRouter. */
val DEEPSEEK = Paid("deepseek", 0.00075, KeyName.DEEPSEEK) { http, key, q, since -> deepseek(http, key, q, since) }

private suspend fun exa(http: Http, key: String, q: PlanQuery, since: Long): List<Hit> {
    val body = buildJsonObject {
        put("query", q.text)
        put("type", "lite")
        put("numResults", 10)
        if (q.place == Place.NEWS) put("category", "news")
        put("startPublishedDate", utcStamp(since))
        put("userLocation", "IN")
    }
    val got = http.post("https://api.exa.ai/search", body.toString(), mapOf("x-api-key" to key))
    return newest(exaItems(answered(EXA_LITE.name, got), q.language), since)
}

private suspend fun tavily(http: Http, key: String, q: PlanQuery, since: Long): List<Hit> {
    val body = buildJsonObject {
        put("query", q.text)
        put("search_depth", "basic")
        put("topic", if (q.place == Place.NEWS) "news" else "general")
        put("start_date", utcDay(since))
        put("max_results", 10)
        put("country", "india")
    }
    val got = http.post("https://api.tavily.com/search", body.toString(), mapOf("Authorization" to "Bearer $key"))
    return newest(tavilyItems(answered(TAVILY_BASIC.name, got), q.language), since)
}

private suspend fun brave(http: Http, key: String, q: PlanQuery, since: Long): List<Hit> {
    val got = http.get(
        "https://api.search.brave.com/res/v1/web/search?q=${enc(q.text)}&country=IN&search_lang=${q.language}&count=20",
        mapOf("X-Subscription-Token" to key, "Accept" to "application/json"),
    )
    return newest(braveItems(answered(BRAVE.name, got), q.language), since)
}

/** `after:` is DeepSeek's own word for a first day. */
private suspend fun deepseek(http: Http, key: String, q: PlanQuery, since: Long): List<Hit> {
    val body = buildJsonObject {
        put("query", "${q.text} after:${utcDay(since)}")
        put("count", 10)
    }
    val got = http.post("https://api.deepseek.com/v1/tools/search", body.toString(), mapOf("Authorization" to "Bearer $key"))
    return newest(deepseekItems(answered(DEEPSEEK.name, got), q.language), since)
}

/** The text of a 2xx answer. Anything else is a ServiceDown, which the run turns into a skipped service. */
private fun answered(name: String, got: Got): String =
    if (got.code in 200..299) got.text else throw ServiceDown(name, got.code)

private fun exaItems(text: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "results").mapNotNull { r ->
        val url = r.field("url") ?: return@mapNotNull null
        val title = r.field("title") ?: return@mapNotNull null
        Hit(url = url, title = title, summary = null, site = Urls.site(url), publishedAt = r.field("publishedDate")?.let(::whenMillis), language = language)
    }
}.getOrDefault(emptyList())

private fun tavilyItems(text: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "results").mapNotNull { r ->
        val url = r.field("url") ?: return@mapNotNull null
        val title = r.field("title") ?: return@mapNotNull null
        Hit(
            url = url, title = title, summary = r.field("content"), site = Urls.site(url),
            publishedAt = r.field("published_date")?.let(::whenMillis), language = language,
        )
    }
}.getOrDefault(emptyList())

private fun deepseekItems(text: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "results").mapNotNull { r ->
        val url = r.field("url") ?: return@mapNotNull null
        val title = r.field("title") ?: return@mapNotNull null
        // Its times carry China's offset.
        val at = r.field("date")?.let { d -> runCatching { OffsetDateTime.parse(d).toInstant().toEpochMilli() }.getOrNull() ?: whenMillis(d) }
        Hit(url = url, title = title, summary = r.field("summary") ?: r.field("snippet"), site = Urls.site(url), publishedAt = at, language = language)
    }
}.getOrDefault(emptyList())

/** Brave's results sit under "web". They carry no date, so they stay with publishedAt = null. */
private fun braveItems(text: String, language: String): List<Hit> = runCatching {
    val web = (Json.parseToJsonElement(text) as JsonObject)["web"] as? JsonObject ?: return emptyList()
    val results = web["results"] as? JsonArray ?: return emptyList()
    results.mapNotNull { it as? JsonObject }.mapNotNull { r ->
        val url = r.field("url") ?: return@mapNotNull null
        val title = r.field("title") ?: return@mapNotNull null
        Hit(url = url, title = title, summary = r.field("description"), site = Urls.site(url), publishedAt = null, language = language)
    }
}.getOrDefault(emptyList())

/** A time as epoch milliseconds: a full ISO time, or a plain date read as its start of day UTC. */
private fun whenMillis(text: String): Long? =
    isoMillis(text) ?: runCatching { LocalDate.parse(text).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()

/** The time in the form Exa's example uses: 2026-12-15T00:00:00.000Z. */
private fun utcStamp(millis: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(millis))

/** The day in the form Tavily's start_date uses: 2026-12-15. */
private fun utcDay(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
