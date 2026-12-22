package dev.oneapp.core.research.search

import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.net.Http
import dev.oneapp.core.text.Urls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** arXiv preprints, newest submitted first. Its own gap of 3 seconds is kept by the Pacer. */
suspend fun arxiv(http: Http, q: PlanQuery, since: Long): List<Hit> {
    val got = http.get("https://export.arxiv.org/api/query?search_query=${enc("all:${q.text}")}&sortBy=submittedDate&sortOrder=descending&max_results=10")
    return newest(atomEntries(answer(got), q.language), since)
}

/** Crossref works, newest first. */
suspend fun crossref(http: Http, q: PlanQuery, since: Long): List<Hit> {
    val got = http.get("https://api.crossref.org/works?query=${enc(q.text)}&rows=10&sort=published&order=desc&select=DOI,URL,title,created")
    return newest(crossrefItems(answer(got), q.language), since)
}

/** OpenAlex works, newest publication first. */
suspend fun openAlex(http: Http, q: PlanQuery, since: Long): List<Hit> {
    val got = http.get("https://api.openalex.org/works?search=${enc(q.text)}&per-page=10&sort=publication_date:desc")
    return newest(openAlexItems(answer(got), q.language), since)
}

private fun atomEntries(text: String, language: String): List<Hit> = runCatching {
    Jsoup.parse(text, "", Parser.xmlParser()).select("entry").mapNotNull { entry ->
        val url = entry.childText("id") ?: entry.select("link").firstOrNull()?.attr("href")?.ifBlank { null } ?: return@mapNotNull null
        val title = entry.childText("title")?.let(::collapse) ?: return@mapNotNull null
        Hit(
            url = url, title = title, summary = entry.childText("summary")?.let(::collapse), site = Urls.site(url),
            publishedAt = entry.childText("published")?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() },
            language = language,
        )
    }
}.getOrDefault(emptyList())

private fun crossrefItems(text: String, language: String): List<Hit> = runCatching {
    jsonItems(text, "message", "items").mapNotNull { item ->
        val url = item.str("URL") ?: return@mapNotNull null
        val title = (item["title"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: return@mapNotNull null
        Hit(
            url = url, title = title, summary = null, site = Urls.site(url),
            publishedAt = (item["created"] as? JsonObject)?.get("timestamp")?.jsonPrimitive?.longOrNull,
            language = language,
        )
    }
}.getOrDefault(emptyList())

private fun openAlexItems(text: String, language: String): List<Hit> = runCatching {
    jsonItems(text, "results").mapNotNull { work ->
        val url = work.str("doi") ?: (work["primary_location"] as? JsonObject)?.str("landing_page_url") ?: work.str("id") ?: return@mapNotNull null
        val title = work.str("display_name") ?: return@mapNotNull null
        Hit(
            url = url, title = title, summary = null, site = Urls.site(url),
            publishedAt = work.str("publication_date")?.let { runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() },
            language = language,
        )
    }
}.getOrDefault(emptyList())

/** The objects of a JSON list found by walking the given keys from the top. */
private fun jsonItems(text: String, vararg path: String): List<JsonObject> {
    var node = Json.parseToJsonElement(text)
    for (key in path) node = (node as JsonObject)[key] ?: return emptyList()
    return (node as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
}

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.ifBlank { null }

private fun collapse(text: String): String = text.replace(Regex("\\s+"), " ").trim()
