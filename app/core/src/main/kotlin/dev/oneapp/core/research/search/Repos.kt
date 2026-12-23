package dev.oneapp.core.research.search

import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.net.Http
import dev.oneapp.core.text.Urls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

private const val DAY_MS = 24L * 60 * 60 * 1000

/** GitHub repositories created in the last 60 days, most stars first. key = the GITHUB_READ token when set; without it GitHub's anonymous quota applies. */
suspend fun githubNew(http: Http, q: PlanQuery, since: Long, now: Long, key: String?): List<Hit> =
    repos(http, q, since, key, search = "${q.text} created:>${dayOf(now - 60 * DAY_MS)}", sort = "stars", dateField = "created_at")

/** GitHub repositories pushed to in the last 21 days and not yet popular, most recently updated first. */
suspend fun githubActive(http: Http, q: PlanQuery, since: Long, now: Long, key: String?): List<Hit> =
    repos(http, q, since, key, search = "${q.text} pushed:>${dayOf(now - 21 * DAY_MS)} stars:10..2000", sort = "updated", dateField = "pushed_at")

private suspend fun repos(http: Http, q: PlanQuery, since: Long, key: String?, search: String, sort: String, dateField: String): List<Hit> {
    val headers = buildMap {
        put("Accept", "application/vnd.github+json")
        if (!key.isNullOrBlank()) put("Authorization", "Bearer $key")
    }
    val got = http.get("https://api.github.com/search/repositories?q=${enc(search)}&sort=$sort&order=desc&per_page=10", headers)
    return newest(repoItems(answer(got), dateField, q.language), since)
}

private fun repoItems(text: String, dateField: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "items").mapNotNull { repo ->
        val url = repo.field("html_url") ?: return@mapNotNull null
        val title = repo.field("full_name") ?: return@mapNotNull null
        Hit(
            url = url, title = title, summary = repo.field("description"), site = Urls.site(url),
            publishedAt = repo.field(dateField)?.let(::isoMillis), language = language,
        )
    }
}.getOrDefault(emptyList())

private fun dayOf(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

/** The objects of the list under one key of a JSON object. Anything else gives none. */
internal fun objectsAt(text: String, key: String): List<JsonObject> =
    (Json.parseToJsonElement(text) as? JsonObject)?.get(key)
        ?.let { list -> (list as? JsonArray)?.mapNotNull { it as? JsonObject } }
        ?: emptyList()

/** The text of a string field, or null when it is missing, not a string or blank. */
internal fun JsonObject.field(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.ifBlank { null }

/** The whole number of a numeric field, or null. */
internal fun JsonObject.number(key: String): Long? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull

/** The object under a key, or null. */
internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

/** An ISO-8601 time as epoch milliseconds, or null when it cannot be read. */
internal fun isoMillis(text: String): Long? = runCatching { OffsetDateTime.parse(text.trim()).toInstant().toEpochMilli() }.getOrNull()

/** Text on one line, with runs of spaces and line breaks made into single spaces. */
internal fun squash(text: String): String = text.replace(Regex("\\s+"), " ").trim()
