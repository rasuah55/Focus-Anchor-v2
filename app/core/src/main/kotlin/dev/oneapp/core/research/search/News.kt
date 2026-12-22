package dev.oneapp.core.research.search

import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import dev.oneapp.core.text.Urls
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.IOException
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** One answer of a search, before it is judged. publishedAt = null when the source gave no date. */
data class Hit(
    val url: String, val title: String, val summary: String?, val site: String, val publishedAt: Long?,
    val language: String, val points: Int? = null, val comments: Int? = null,
)

/** Google News for the last seven days, in the query's language and the country of that language. The links are Google's own; they are kept as they are. */
suspend fun googleNews(http: Http, q: PlanQuery, since: Long): List<Hit> {
    val country = if (q.language == "ja") "JP" else "IN"
    val hl = if (q.language == "en") "en-IN" else q.language
    val got = http.get("https://news.google.com/rss/search?q=${enc("${q.text} when:7d")}&hl=$hl&gl=$country&ceid=$country:${q.language}")
    return newest(rssItems(answer(got), q.language, sourced = true), since)
}

/** Bing News, as its RSS. */
suspend fun bingNews(http: Http, q: PlanQuery, since: Long): List<Hit> {
    val got = http.get("https://www.bing.com/news/search?q=${enc(q.text)}&format=rss")
    return newest(rssItems(answer(got), q.language, sourced = false), since)
}

/** The text of a successful answer. Anything else is a failed search, which the caller sees as an error. */
internal fun answer(got: Got): String = if (got.ok) got.text else throw IOException("Search answered ${got.code}")

internal fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")

/** The ten newest that are not older than since. Items without a date come last. */
internal fun newest(items: List<Hit>, since: Long): List<Hit> =
    items.filter { it.publishedAt == null || it.publishedAt >= since }.sortedByDescending { it.publishedAt ?: Long.MIN_VALUE }.take(10)

/** Items of an RSS answer. A broken body gives none. sourced = the site is the item's own <source url>, else the link's host. */
private fun rssItems(text: String, language: String, sourced: Boolean): List<Hit> = runCatching {
    Jsoup.parse(text, "", Parser.xmlParser()).select("item").mapNotNull { item ->
        val link = item.childText("link")?.let(::behindBing) ?: return@mapNotNull null
        val title = item.childText("title") ?: return@mapNotNull null
        val source = if (sourced) item.select("source").firstOrNull()?.attr("url")?.takeIf { it.isNotBlank() } else null
        Hit(
            url = link, title = title,
            summary = item.childText("description")?.let { Jsoup.parse(it).text().ifBlank { null } },
            site = source?.let(Urls::site) ?: Urls.site(link),
            publishedAt = item.childText("pubDate")?.let(::rfc1123),
            language = language,
        )
    }
}.getOrDefault(emptyList())

/** Bing wraps each address in one of its own, with the real one as "url". Without this every item would seem to come from bing.com. */
private fun behindBing(link: String): String {
    val at = link.toHttpUrlOrNull() ?: return link
    return if (at.host.endsWith("bing.com") && at.encodedPath.startsWith("/news/apiclick")) at.queryParameter("url") ?: link else link
}

/** The text of the first element with that name, or null. */
internal fun Element.childText(name: String): String? = select(name).firstOrNull()?.text()?.trim()?.ifEmpty { null }

private fun rfc1123(text: String): Long? = runCatching { OffsetDateTime.parse(text.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
