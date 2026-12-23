package dev.oneapp.core.research.search

import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.net.Http
import dev.oneapp.core.text.Urls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private val WORD = Regex("[\\p{L}\\p{N}]+")

/** Apps in the Apple store (India) about the query, released lately: releaseDate is the date kept. */
suspend fun itunes(http: Http, q: PlanQuery, since: Long): List<Hit> {
    val got = http.get("https://itunes.apple.com/search?term=${enc(q.text)}&country=IN&entity=software&limit=20")
    return newest(itunesApps(answer(got), q.language), since)
}

private fun itunesApps(text: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "results").mapNotNull { app ->
        val url = app.field("trackViewUrl") ?: return@mapNotNull null
        val title = app.field("trackName") ?: return@mapNotNull null
        Hit(
            url = url, title = title, summary = app.field("description"), site = Urls.site(url),
            publishedAt = app.field("releaseDate")?.let(::isoMillis), language = language,
        )
    }
}.getOrDefault(emptyList())

/**
 * Apps in IzzyOnDroid's index (`index-v2.json`, which the caller fetches weekly) that came in since the given time and whose
 * name or summary holds every word of the query, as whole words and without case. A query with no words finds nothing.
 */
fun izzy(json: String, q: String, since: Long): List<Hit> = runCatching {
    val words = WORD.findAll(q.lowercase()).map { it.value }.toSet()
    if (words.isEmpty()) return emptyList()
    val packages = (Json.parseToJsonElement(json) as? JsonObject)?.obj("packages") ?: return emptyList()
    val found = packages.mapNotNull { (id, entry) ->
        val meta = (entry as? JsonObject)?.obj("metadata") ?: return@mapNotNull null
        val name = meta.field("name")
        val summary = meta.field("summary")
        val text = listOfNotNull(name, summary).joinToString(" ").lowercase()
        val inText = WORD.findAll(text).map { it.value }.toSet()
        if (!inText.containsAll(words)) return@mapNotNull null
        Hit(
            url = "https://apt.izzysoft.de/fdroid/index/apk/$id", title = name ?: id, summary = summary,
            site = "apt.izzysoft.de", publishedAt = meta.number("added"), language = "en",
        )
    }
    newest(found, since)
}.getOrDefault(emptyList())
