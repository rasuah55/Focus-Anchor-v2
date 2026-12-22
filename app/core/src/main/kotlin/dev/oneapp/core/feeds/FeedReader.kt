package dev.oneapp.core.feeds

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.SystemClock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** The bytes were not a feed: an HTML page, another kind of file, or nothing readable. */
class NotAFeed : Exception()

class Feed(val title: String, val home: String?, val language: String?, val items: List<FeedItem>)

class FeedItem(
    val key: String, val url: String, val title: String, val summary: String?, val author: String?, val publishedAt: Long?,
    val seconds: Int? = null, val transcriptUrl: String? = null, val site: String? = null,
)

/** Reads RSS 2, RSS 1 (RDF), Atom and JSON Feed. Anything that is not one of them throws [NotAFeed], and nothing else. */
object FeedReader {
    private val RFC_822 = Regex("""^(?:[A-Za-z]{3},\s*)?(\d{1,2})\s+([A-Za-z]{3})\s+(\d{4})\s+(\d{1,2}):(\d{2})(?::(\d{2}))?\s*(.*)$""")
    private val NUMERIC_ZONE = Regex("""^[+-]\d{2}:?\d{2}$""")
    private val DURATION_CLOCK = Regex("""^(\d+):(\d{1,2})(?::(\d{1,2}))?$""")
    private val ENCODING_DECL = Regex("""encoding\s*=\s*["']([A-Za-z0-9._:-]+)["']""")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val ZONES = mapOf(
        "UT" to "Z", "GMT" to "Z", "UTC" to "Z", "Z" to "Z", "EST" to "-05:00", "EDT" to "-04:00", "CST" to "-06:00", "CDT" to "-05:00",
        "MST" to "-07:00", "MDT" to "-06:00", "PST" to "-08:00", "PDT" to "-07:00", "BST" to "+01:00", "CET" to "+01:00", "CEST" to "+02:00",
        "IST" to "+05:30", "JST" to "+09:00",
    )

    /** [clock] is the time the feed is read at: a date more than a day after it is not taken as the publish date. */
    fun read(bytes: ByteArray, url: String, clock: AppClock = SystemClock): Feed {
        val now = clock.now()
        return runCatching { parse(bytes, url, now) }.getOrElse { throw if (it is NotAFeed) it else NotAFeed() }
    }

    private fun parse(bytes: ByteArray, url: String, now: Long): Feed {
        val text = decode(bytes)
        if (text.trimStart().startsWith("{")) {
            val obj = Json.parseToJsonElement(text.trim()) as? JsonObject ?: throw NotAFeed()
            return jsonFeed(obj, url, now)
        }
        val root = Jsoup.parse(text, url, Parser.xmlParser()).children().firstOrNull() ?: throw NotAFeed()
        return when {
            root.tagName().equals("rss", ignoreCase = true) -> rssFeed(root, url, now)
            root.tagName().endsWith("RDF", ignoreCase = true) -> rdfFeed(root, url, now)
            root.tagName().equals("feed", ignoreCase = true) -> atomFeed(root, url, now)
            else -> throw NotAFeed()
        }
    }

    private fun rssFeed(root: Element, url: String, now: Long): Feed {
        val channel = root.child("channel") ?: root
        return Feed(
            title = channel.childText("title") ?: "",
            home = absolute(url, channel.childText("link")).ifEmpty { null },
            language = primaryLanguage(channel.childText("language")),
            items = root.allElements.filter { it.tagName().equals("item", ignoreCase = true) }.map { rssItem(it, url, now) },
        )
    }

    private fun rdfFeed(root: Element, url: String, now: Long): Feed {
        val channel = root.child("channel") ?: root
        return Feed(
            title = channel.childText("title") ?: "",
            home = absolute(url, channel.childText("link")).ifEmpty { null },
            language = primaryLanguage(channel.childText("dc:language")),
            items = root.allElements.filter { it.tagName().equals("item", ignoreCase = true) }.map { rssItem(it, url, now) },
        )
    }

    private fun atomFeed(root: Element, url: String, now: Long): Feed =
        Feed(
            title = root.childText("title") ?: "",
            home = atomHref(root)?.let { absolute(url, it) }?.ifEmpty { null },
            language = primaryLanguage(root.attr("xml:lang")),
            items = root.children().filter { it.tagName().equals("entry", ignoreCase = true) }.map { atomEntry(it, url, now) },
        )

    private fun jsonFeed(obj: JsonObject, url: String, now: Long): Feed {
        val items = obj["items"] as? JsonArray ?: throw NotAFeed()
        return Feed(
            title = str(obj["title"]) ?: "",
            home = str(obj["home_page_url"])?.let { absolute(url, it) }?.ifEmpty { null },
            language = primaryLanguage(str(obj["language"])),
            items = items.mapNotNull { (it as? JsonObject)?.let { item -> jsonItem(item, url, now) } },
        )
    }

    private fun rssItem(el: Element, url: String, now: Long): FeedItem {
        // Podcast items often have no <link>: then the permanent guid, then the audio file.
        val link = absolute(url, el.childText("link") ?: el.childText("guid")?.takeIf { it.startsWith("http") } ?: el.child("enclosure")?.attr("url"))
        val title = el.childText("title") ?: ""
        val transcript = el.children()
            .filter { it.tagName().equals("podcast:transcript", ignoreCase = true) && it.attr("url").isNotBlank() }
            .minByOrNull { transcriptRank(it.attr("type")) }
        return FeedItem(
            key = el.childText("guid") ?: el.attr("rdf:about").trim().ifEmpty { null } ?: link.ifEmpty { title },
            url = link,
            title = title,
            summary = plain(listOf(el.childText("description"), el.childText("content:encoded"), el.deepText("media:description"))),
            author = listOfNotNull(el.childText("dc:creator"), el.childText("author"), el.childText("itunes:author")).firstOrNull(),
            publishedAt = listOfNotNull(el.childText("pubDate"), el.childText("dc:date")).firstNotNullOfOrNull { parseDate(it, now) },
            seconds = el.childText("itunes:duration")?.let { duration(it) },
            transcriptUrl = transcript?.let { absolute(url, it.attr("url")) }?.ifEmpty { null },
        )
    }

    private fun atomEntry(el: Element, url: String, now: Long): FeedItem {
        val link = atomHref(el)?.let { absolute(url, it) } ?: ""
        val title = el.childText("title") ?: ""
        return FeedItem(
            key = el.childText("id") ?: link.ifEmpty { title },
            url = link,
            title = title,
            summary = plain(listOf(el.childText("summary"), el.childText("content"), el.deepText("media:description"))),
            author = el.child("author")?.childText("name"),
            publishedAt = listOfNotNull(el.childText("published"), el.childText("updated")).firstNotNullOfOrNull { parseDate(it, now) },
        )
    }

    private fun jsonItem(o: JsonObject, url: String, now: Long): FeedItem {
        val link = str(o["url"])?.let { absolute(url, it) } ?: ""
        val title = str(o["title"]) ?: ""
        val authors = o["authors"] as? JsonArray
        return FeedItem(
            key = str(o["id"]) ?: link.ifEmpty { title },
            url = link,
            title = title,
            summary = plain(listOf(str(o["summary"]), str(o["content_text"]), str(o["content_html"]))),
            author = str((o["author"] as? JsonObject)?.get("name")) ?: authors?.firstNotNullOfOrNull { str((it as? JsonObject)?.get("name")) },
            publishedAt = listOfNotNull(str(o["date_published"]), str(o["date_modified"])).firstNotNullOfOrNull { parseDate(it, now) },
        )
    }

    /** VTT first, then SRT, then any other text. */
    private fun transcriptRank(type: String): Int = when {
        type.contains("vtt", ignoreCase = true) -> 0
        type.contains("srt", ignoreCase = true) || type.contains("subrip", ignoreCase = true) -> 1
        else -> 2
    }

    /** "3723", "01:02:03", "62:03" or "1:02". Anything else is no duration. */
    private fun duration(raw: String): Int? {
        val s = raw.trim()
        if (s.isNotEmpty() && s.all { it.isDigit() }) return s.toLongOrNull()?.takeIf { it <= Int.MAX_VALUE }?.toInt()
        val m = DURATION_CLOCK.find(s) ?: return null
        val parts = m.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.toLong() }
        val seconds = when (parts.size) {
            2 -> if (parts[1] < 60) parts[0] * 60 + parts[1] else null
            else -> if (parts[1] < 60 && parts[2] < 60) parts[0] * 3600 + parts[1] * 60 + parts[2] else null
        } ?: return null
        return seconds.takeIf { it <= Int.MAX_VALUE }?.toInt()
    }

    /** A date in ISO 8601 (a plain date is midnight UTC) or in the RFC 822 form of RSS. Unknown zones and other text give null. */
    private fun parseDate(raw: String, now: Long): Long? {
        val s = raw.trim()
        val at = runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
            .recoverCatching { LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli() }
            .recoverCatching { LocalDate.parse(s).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
            .getOrNull() ?: rfc822(s) ?: return null
        return at.takeIf { it <= now + DAY_MS }
    }

    private fun rfc822(s: String): Long? {
        val m = RFC_822.find(s) ?: return null
        val (day, month, year, hour, minute, second, zone) = m.destructured
        val monthNumber = MONTHS.indexOf(month.lowercase()) + 1
        if (monthNumber == 0) return null
        val offset = zoneOffset(zone) ?: return null
        val local = runCatching {
            LocalDateTime.of(year.toInt(), monthNumber, day.toInt(), hour.toInt(), minute.toInt(), second.ifEmpty { "0" }.toInt())
        }.getOrNull() ?: return null
        return local.atOffset(offset).toInstant().toEpochMilli()
    }

    /** No zone means UTC, as RFC 822 allows; a zone not in the list means the date can't be trusted. */
    private fun zoneOffset(zone: String): ZoneOffset? {
        val z = zone.trim()
        if (z.isEmpty()) return ZoneOffset.UTC
        val text = if (NUMERIC_ZONE.matches(z)) (if (z.contains(':')) z else z.substring(0, 3) + ":" + z.substring(3)) else ZONES[z.uppercase()]
        return text?.let { runCatching { ZoneOffset.of(it) }.getOrNull() }
    }

    /** Reads the bytes as UTF-8 when they are valid UTF-8, whatever the file declares; otherwise as the declared encoding. */
    private fun decode(bytes: ByteArray): String {
        fun has(vararg b: Int) = bytes.size >= b.size && b.indices.all { (bytes[it].toInt() and 0xFF) == b[it] }
        when {
            has(0xEF, 0xBB, 0xBF) -> return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            has(0xFE, 0xFF) -> return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            has(0xFF, 0xFE) -> return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        val strict = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        runCatching { strict.decode(ByteBuffer.wrap(bytes)).toString() }.getOrNull()?.let { return it }
        val head = String(bytes, 0, minOf(bytes.size, 300), Charsets.ISO_8859_1)
        val declared = ENCODING_DECL.find(head)?.groupValues?.get(1)?.let { name -> runCatching { Charset.forName(name) }.getOrNull() }
        return String(bytes, declared ?: Charset.forName("windows-1252"))
    }

    private fun absolute(base: String, link: String?): String {
        val l = link?.trim().orEmpty()
        if (l.isEmpty()) return ""
        return runCatching { URI(base).resolve(l).toString() }.getOrDefault(l)
    }

    /** The first link that is the article itself: rel "alternate", or no rel. */
    private fun atomHref(el: Element): String? =
        el.children().firstOrNull { it.tagName().equals("link", ignoreCase = true) && (it.attr("rel").isEmpty() || it.attr("rel") == "alternate") }
            ?.attr("href")?.trim()?.ifEmpty { null }

    /** Plain text of the first of the given HTML or text values that is not blank. */
    private fun plain(values: List<String?>): String? =
        values.firstNotNullOfOrNull { v -> v?.let { Jsoup.parse(it).text().trim().ifEmpty { null } } }

    private fun primaryLanguage(tag: String?): String? =
        tag?.trim()?.substringBefore('-')?.substringBefore('_')?.lowercase()?.ifEmpty { null }

    private fun str(e: JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.ifEmpty { null }

    private fun Element.child(name: String): Element? = children().firstOrNull { it.tagName().equals(name, ignoreCase = true) }

    private fun Element.childText(name: String): String? = child(name)?.text()?.trim()?.ifEmpty { null }

    /** The first element of that name anywhere inside, e.g. `media:description` inside `media:group`. */
    private fun Element.deepText(name: String): String? =
        allElements.firstOrNull { it.tagName().equals(name, ignoreCase = true) }?.text()?.trim()?.ifEmpty { null }
}
