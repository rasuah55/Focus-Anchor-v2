package dev.oneapp.core.feeds

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

/**
 * Reads the lists that are not feeds: a JSON list of objects (models, papers, stories), a two-column series such as FRED's, and the links
 * of a web page's main part. Anything else, or a body that breaks while it is read, throws [NotAFeed].
 */
object ListReader {
    private val TITLE_KEYS = listOf("title", "story_title", "name", "full_name", "im:name.label")
    private val ADDRESS_KEYS = listOf("html_url", "url", "link", "story_url", "canonical_url", "primary_location.landing_page_url")
    private val DAY_KEYS = listOf("created_at", "createdAt", "published_at", "publishedAt", "publication_date", "published", "created")
    private val TEXT_KEYS = listOf("description", "summary", "abstract", "text")
    private val THING_KEYS = listOf("paper", "post", "story")
    private val CONTAINERS = setOf("li", "article", "tr", "section", "div")
    private val SERIES_ROW = Regex("""^\s*(\d{4}-\d{2}-\d{2})\s*,\s*(-?[\d.]+)\s*$""")
    private val EPOCH_NUMBER = Regex("""^\d{9,13}(\.\d+)?$""")
    private const val TITLE_CHARS = 120
    private const val MIN_WORDS = 4
    private const val MAX_LINKS = 40

    /** [title] is the name the list was added under. [today] keeps a date from the far future out. */
    fun read(bytes: ByteArray, url: String, title: String, today: LocalDate): Feed {
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        return runCatching { parse(text, url, title, today) }.getOrElse { throw if (it is NotAFeed) it else NotAFeed() }
    }

    private fun parse(text: String, url: String, title: String, today: LocalDate): Feed {
        val trimmed = text.trimStart()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return feed(title, url, null, jsonItems(Json.parseToJsonElement(trimmed), url, today))
        seriesItem(text, url, title)?.let { return feed(title, url, null, listOf(it)) }
        if (trimmed.startsWith("<")) return pageFeed(text, url, title, today)
        throw NotAFeed()
    }

    private fun feed(title: String, url: String, language: String?, items: List<FeedItem>): Feed {
        if (items.isEmpty()) throw NotAFeed()
        return Feed(title, url, language, items)
    }

    // JSON: the first list of objects, looking level by level from the top

    private fun jsonItems(root: JsonElement, url: String, today: LocalDate): List<FeedItem> {
        val list = firstListOfObjects(root) ?: throw NotAFeed()
        val host = hostOf(url)
        return list.filterIsInstance<JsonObject>().mapNotNull { jsonItem(it, url, host, today) }
    }

    private fun firstListOfObjects(root: JsonElement): JsonArray? {
        val queue = ArrayDeque<JsonElement>().apply { add(root) }
        while (queue.isNotEmpty()) {
            when (val e = queue.removeFirst()) {
                is JsonArray -> if (e.any { it is JsonObject }) return e else queue.addAll(e)
                is JsonObject -> queue.addAll(e.values)
                else -> Unit
            }
        }
        return null
    }

    /** An object inside (paper, post, story) counts as the thing itself: its fields come first, then the object's own. */
    private fun jsonItem(o: JsonObject, url: String, host: String, today: LocalDate): FeedItem? {
        val thing = THING_KEYS.firstNotNullOfOrNull { o[it] as? JsonObject }
        fun find(key: String): JsonElement? = listOf(thing, o).firstNotNullOfOrNull { lookup(it, key) }
        fun text(key: String): String? = prim(find(key))?.takeIf { it.isString }?.content?.trim()?.ifEmpty { null }
        val id = prim(find("id"))?.content?.trim()?.ifEmpty { null }

        val title = TITLE_KEYS.firstNotNullOfOrNull { text(it) }
            ?: id?.takeIf { it.contains('/') }
            ?: (text("text") ?: text("content"))?.let { firstSentence(plain(it)) }
            ?: ""
        val address = ADDRESS_KEYS.firstNotNullOfOrNull { text(it) }?.let { absolute(url, it) }
            ?: text("doi")?.let { if (it.startsWith("http")) it else "https://doi.org/$it" }
            ?: id?.let { modelPage(host, it) }
            ?: text("id.label")?.takeIf { it.startsWith("http") }
            ?: ""
        if (title.isEmpty() && address.isEmpty()) return null
        val summary = TEXT_KEYS.firstNotNullOfOrNull { text(it)?.let(::plain)?.ifEmpty { null } }
        return FeedItem(
            key = id ?: address.ifEmpty { title }, url = address, title = title, summary = summary, author = null,
            publishedAt = DAY_KEYS.firstNotNullOfOrNull { dayOf(find(it), today) },
        )
    }

    /** Reads a dotted path such as primary_location.landing_page_url; a key with a dot of its own, such as im:name.label, is read whole. */
    private fun lookup(obj: JsonObject?, key: String): JsonElement? {
        obj ?: return null
        val path = if (obj.containsKey(key)) listOf(key) else key.split('.')
        return path.fold<String, JsonElement?>(obj) { cur, part -> (cur as? JsonObject)?.get(part) }?.takeUnless { it is JsonNull }
    }

    private fun prim(e: JsonElement?): JsonPrimitive? = (e as? JsonPrimitive)?.takeUnless { it is JsonNull }

    private fun modelPage(host: String, id: String): String? = when {
        host.endsWith("huggingface.co") -> "https://huggingface.co/$id"
        host.endsWith("openrouter.ai") -> "https://openrouter.ai/$id"
        else -> null
    }

    /** Epoch seconds or milliseconds, or an ISO date or date-time. Nothing later than tomorrow. */
    private fun dayOf(e: JsonElement?, today: LocalDate): Long? {
        val p = prim(e) ?: return null
        val number = p.content.trim().takeIf { EPOCH_NUMBER.matches(it) }?.toDouble()?.toLong()
        val at = when {
            number != null -> if (number > 100_000_000_000L) number else number * 1000
            p.isString -> parseIso(p.content.trim())
            else -> null
        }
        return at?.takeIf { it <= endOf(today) }
    }

    private fun parseIso(s: String): Long? = runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        .recoverCatching { LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli() }
        .recoverCatching { LocalDate.parse(s).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        .getOrNull()

    private fun endOf(today: LocalDate): Long = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    // Two comma-separated columns with a day in front: one item, the latest value and the value a month before

    private fun seriesItem(text: String, url: String, title: String): FeedItem? {
        val rows = text.lines().mapNotNull { line ->
            val m = SERIES_ROW.matchEntire(line) ?: return@mapNotNull null
            val day = runCatching { LocalDate.parse(m.groupValues[1]) }.getOrNull() ?: return@mapNotNull null
            if (m.groupValues[2].toDoubleOrNull() == null) null else day to m.groupValues[2]
        }
        val latest = rows.maxByOrNull { it.first } ?: return null
        val prior = rows.filter { it.first <= latest.first.minusMonths(1) }.maxByOrNull { it.first }
        val day = latest.first
        val sentence = "${latest.second} on ${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}" +
            (prior?.let { ", ${it.second} a month before" } ?: "") + "."
        return FeedItem(
            key = day.toString(), url = url, title = if (title.isBlank()) latest.second else "$title: ${latest.second}", summary = sentence,
            author = null, publishedAt = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
    }

    // A web page: the links of its main part that go to the same site, further down than the list's own address, with 4 to 40 words

    private fun pageFeed(html: String, url: String, title: String, today: LocalDate): Feed {
        val doc = Jsoup.parse(html, url)
        val host = hostOf(url)
        val main = doc.select("main, [role=main]").firstOrNull() ?: doc.body().also { it.select("nav, header, footer, aside").remove() }
        val items = main.select("a[href]").mapNotNull { a ->
            val link = a.absUrl("href")
            val words = a.text().trim().split(Regex("\\s+")).count { it.isNotEmpty() }
            if (link.isEmpty() || hostOf(link) != host || link.length <= url.length || words < MIN_WORDS) return@mapNotNull null
            FeedItem(key = link, url = link, title = a.text().trim(), summary = null, author = null, publishedAt = dayNear(a, today))
        }.distinctBy { it.url }.take(MAX_LINKS)
        val language = doc.select("html").attr("lang").substringBefore('-').lowercase().ifEmpty { null }
        return feed(title.ifBlank { doc.title() }, url, language, items)
    }

    /** The day of the nearest <time> in the link's own item of the list, when there is one. */
    private fun dayNear(a: Element, today: LocalDate): Long? {
        val box = a.parents().firstOrNull { it.tagName() in CONTAINERS } ?: return null
        val datetime = box.selectFirst("time[datetime]")?.attr("datetime")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return parseIso(datetime)?.takeIf { it <= endOf(today) }
    }

    // Shared helpers

    private fun firstSentence(text: String): String =
        (Regex("""^.*?[.!?](?=\s|$)""").find(text)?.value ?: text).trim().take(TITLE_CHARS).trim()

    private fun plain(html: String): String = Jsoup.parse(html).text().trim()

    private fun absolute(base: String, link: String): String =
        runCatching { URI(base).resolve(link.trim()).toString() }.getOrDefault(link.trim())

    private fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull()?.lowercase()?.removePrefix("www.").orEmpty()
}
