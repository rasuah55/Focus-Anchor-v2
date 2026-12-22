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
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** What a web page says about itself and its main text. Anything not found is null, or "" for the text. */
class PageRead(
    val title: String?, val author: String?, val publishedAt: Long?, val text: String,
    val paywall: Boolean, val language: String?, val jsonLd: List<JsonObject>,
)

/** Reads a web page. Broken input never throws: it gives nulls and "". */
object PageText {
    private const val TEXT_MAX = 200_000
    private const val SHORT = 200
    private const val PAYWALL_SHORT_PAGE = 1_500
    private val PAYWALL_PHRASES = listOf("subscribe to continue", "subscribe to read", "to continue reading")
    private const val REMOVED_TAGS = "script, style, noscript, nav, aside, footer, header, form, iframe, svg, button, [hidden], [aria-hidden=true]"
    private val KEPT_TAGS = setOf("html", "body", "article", "main")
    private val NOISE = listOf("comment", "sidebar", "share", "related", "promo", "advert", "cookie", "newsletter", "breadcrumb", "footer", "menu", "paywall")
    private val DATE_META = listOf("article:published_time", "date", "pubdate", "publish-date", "dc.date")

    /** [clock] is the time the page is read at: a date more than a day after it is not taken as the publish date. */
    fun of(html: String, url: String, clock: AppClock = SystemClock): PageRead =
        runCatching { read(Jsoup.parse(html, url), clock.now()) }.getOrElse { PageRead(null, null, null, "", false, null, emptyList()) }

    private fun read(doc: Document, now: Long): PageRead {
        val ld = jsonLd(doc)
        val title = firstOf(
            meta(doc, "og:title"),
            ld.firstNotNullOfOrNull { str(it["headline"]) },
            doc.selectFirst("title")?.text()?.let { stripSite(it) },
            doc.selectFirst("h1")?.text(),
        )
        val publishedAt = (ld.mapNotNull { str(it["datePublished"]) } + DATE_META.flatMap { metas(doc, it) } + doc.select("time[datetime]").map { it.attr("datetime") })
            .firstNotNullOfOrNull { parseDate(it, now) }
        val author = firstOf(ld.firstNotNullOfOrNull { authorName(it["author"]) }, meta(doc, "author"), doc.selectFirst("[rel=author]")?.text())
        val paywall = ld.any { (it["isAccessibleForFree"] as? JsonPrimitive)?.content.equals("false", ignoreCase = true) } ||
            doc.allElements.any { marks(it, listOf("paywall")) } || shortPageSaysPaywall(doc)
        val ogDescription = meta(doc, "og:description")
        val tagged = listOf(doc.selectFirst("html")?.attr("lang"), meta(doc, "og:locale")).firstNotNullOfOrNull { tag -> tag?.let { primaryLanguage(it) } }
        val text = runCatching { bodyText(doc, ogDescription) }.getOrDefault("")
        return PageRead(title, author, publishedAt, text, paywall, tagged ?: script(text.ifBlank { title.orEmpty() }), ld)
    }

    /** Every JSON-LD object of the page: arrays are opened, an object's @graph is taken in its place. Broken blocks are skipped. */
    private fun jsonLd(doc: Document): List<JsonObject> {
        val out = ArrayList<JsonObject>()
        fun add(e: JsonElement) {
            when (e) {
                is JsonArray -> e.forEach { add(it) }
                is JsonObject -> {
                    val graph = e["@graph"]
                    if (graph != null) add(graph) else out.add(e)
                }
                else -> Unit
            }
        }
        for (script in doc.select("script")) {
            if (!script.attr("type").contains("ld+json", ignoreCase = true)) continue
            runCatching { add(Json.parseToJsonElement(script.data())) }
        }
        return out
    }

    /** The page's main text: noise removed, the best-scoring block of paragraphs, then the article or the description if that is too short. */
    private fun bodyText(doc: Document, ogDescription: String?): String {
        doc.select(REMOVED_TAGS).remove()
        doc.allElements.filter { it.tagName() !in KEPT_TAGS && marks(it, NOISE) }.forEach { it.remove() }

        val scores = LinkedHashMap<Element, Double>()
        for (p in doc.select("p, pre, blockquote, li")) {
            val own = p.text()
            if (own.length < 25) continue
            val score = 1 + own.count { it == ',' || it == '，' || it == '、' } + minOf(own.length / 100.0, 3.0)
            p.parent()?.let { parent -> scores.merge(parent, score) { a, b -> a + b } }
            p.parent()?.parent()?.let { grand -> scores.merge(grand, score / 2) { a, b -> a + b } }
        }
        val best = scores.maxByOrNull { entry -> entry.value * (1 - linkShare(entry.key)) }?.key
        return fallbacks(doc, best?.let { joinBlocks(it) }.orEmpty(), ogDescription)
    }

    private fun joinBlocks(container: Element): String {
        val picked = container.select("p, h2, h3, h4, li, pre, blockquote")
        val set = picked.toHashSet()
        return picked
            .filter { e -> e.parents().none { it in set } && !mostlyLink(e) }
            .map { it.text() }
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
    }

    private fun fallbacks(doc: Document, body: String, ogDescription: String?): String {
        var text = body
        if (text.length < SHORT) {
            for (candidate in listOfNotNull(doc.selectFirst("article")?.text(), ogDescription)) {
                if (candidate.isNotBlank() && candidate.length > text.length) text = candidate
            }
        }
        return text.trim().take(TEXT_MAX)
    }

    private fun linkShare(el: Element): Double {
        val total = el.text().length
        return if (total == 0) 0.0 else minOf(1.0, el.select("a").sumOf { it.text().length }.toDouble() / total)
    }

    private fun mostlyLink(e: Element): Boolean = e.select("a").sumOf { it.text().length } * 2 > e.text().length

    /** Searches the page as it was, before its noise is removed: a short page that asks for a subscription is a paywall. */
    private fun shortPageSaysPaywall(doc: Document): Boolean {
        val body = doc.body().text()
        return body.length < PAYWALL_SHORT_PAGE && PAYWALL_PHRASES.any { body.contains(it, ignoreCase = true) }
    }

    /** Takes off the site's name: the last " | X" or " - X" of a title. */
    private fun stripSite(title: String): String {
        val at = maxOf(title.lastIndexOf(" | "), title.lastIndexOf(" - "))
        return (if (at > 0) title.substring(0, at) else title).trim()
    }

    /** A plain date is midnight UTC. Dates more than a day after [now] are not taken; the next candidate is tried. */
    private fun parseDate(raw: String, now: Long): Long? {
        val s = raw.trim()
        val at = runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
            .recoverCatching { LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli() }
            .recoverCatching { LocalDate.parse(s).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
            .getOrNull() ?: return null
        return at.takeIf { it <= now + DAY_MS }
    }

    private fun authorName(e: JsonElement?): String? = when (e) {
        is JsonObject -> str(e["name"])
        is JsonArray -> e.firstNotNullOfOrNull { authorName(it) }
        else -> str(e)
    }

    private fun str(e: JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }

    private fun metas(doc: Document, key: String): List<String> =
        doc.select("meta")
            .filter { it.attr("name").equals(key, ignoreCase = true) || it.attr("property").equals(key, ignoreCase = true) }
            .mapNotNull { it.attr("content").trim().takeIf { c -> c.isNotEmpty() } }

    private fun meta(doc: Document, key: String): String? = metas(doc, key).firstOrNull()

    private fun marks(el: Element, words: List<String>): Boolean {
        val s = (el.attr("class") + " " + el.id()).lowercase()
        return words.any { s.contains(it) }
    }

    private fun firstOf(vararg values: String?): String? = values.firstOrNull { !it.isNullOrBlank() }?.trim()

    private fun primaryLanguage(tag: String): String? =
        tag.substringBefore('-').substringBefore('_').trim().lowercase().takeIf { it.isNotEmpty() }

    /** Kana means Japanese, Han alone Chinese, Devanagari Hindi, Latin letters English; otherwise not known. */
    private fun script(text: String): String? = when {
        text.any { it in '\u3040'..'\u30FF' } -> "ja"
        text.any { it in '\u4E00'..'\u9FFF' } -> "zh"
        text.any { it in '\u0900'..'\u097F' } -> "hi"
        text.any { it in 'a'..'z' || it in 'A'..'Z' } -> "en"
        else -> null
    }
}
