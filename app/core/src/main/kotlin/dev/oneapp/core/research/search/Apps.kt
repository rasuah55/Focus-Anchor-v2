package dev.oneapp.core.research.search

import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.net.Http
import dev.oneapp.core.text.Urls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private val WORD = Regex("[\\p{L}\\p{N}]+")

/** The line an App Store summary starts with, so the price is still known when the card is written. */
object AppPrice {
    private const val LEAD = "Price on the App Store: "
    private val LINE = Regex("^" + LEAD + "(.+?)\\.(?:\\s+|$)")

    fun line(price: String): String = "$LEAD$price."

    /** The price the text starts with, or null when it names none. */
    fun of(text: String): String? = LINE.find(text)?.groupValues?.get(1)

    /** The text without that line. */
    fun without(text: String): String = text.replaceFirst(LINE, "")
}

/** Podcasts in Apple's list (India) about the query. The date kept is the show's latest episode. */
suspend fun itunes(http: Http, q: PlanQuery, since: Long): List<Hit> {
    val got = http.get("https://itunes.apple.com/search?term=${enc(q.text)}&country=IN&entity=podcast&limit=20")
    return newest(itunesShows(answer(got), q.language), since)
}

/**
 * Apps in Apple's App Store (India) about the query, released since the given time. The price leads the summary, as the card's last
 * sentence is made from it.
 */
suspend fun appStore(http: Http, q: PlanQuery, since: Long): List<Hit> {
    val got = http.get("https://itunes.apple.com/search?media=software&entity=software&country=in&limit=50&term=${enc(q.text)}")
    return newest(storeApps(answer(got), q.language), since)
}

private fun storeApps(text: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "results").mapNotNull { app ->
        val url = app.field("trackViewUrl") ?: return@mapNotNull null
        val title = app.field("trackName") ?: return@mapNotNull null
        val price = app.field("formattedPrice")?.let { AppPrice.line(it) }
        Hit(
            url = url, title = title, summary = listOfNotNull(price, app.field("description")).joinToString("\n").ifEmpty { null },
            site = Urls.site(url), publishedAt = app.field("releaseDate")?.let(::isoMillis), language = language,
        )
    }
}.getOrDefault(emptyList())

private fun itunesShows(text: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "results").mapNotNull { show ->
        val url = show.field("collectionViewUrl") ?: return@mapNotNull null
        val title = show.field("collectionName") ?: return@mapNotNull null
        Hit(
            url = url, title = title, summary = show.field("artistName"), site = Urls.site(url),
            publishedAt = show.field("releaseDate")?.let(::isoMillis), language = language,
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
