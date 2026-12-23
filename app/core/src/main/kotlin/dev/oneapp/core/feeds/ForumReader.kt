package dev.oneapp.core.feeds

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.parser.Parser
import java.net.URI
import java.time.OffsetDateTime

/** One post of a forum answer. points and comments are null when the forum does not give them. */
data class ForumPost(val item: FeedItem, val points: Int?, val comments: Int?)

/** Reads the four forum answers: Hacker News (Algolia), Lobsters, Discourse and Stack Exchange. Pinned Discourse topics are skipped. */
object ForumReader {
    /** [url] is the address the answer came from; a Discourse topic's link is built on its site. */
    fun read(bytes: ByteArray, url: String): List<ForumPost> {
        val root = runCatching { Json.parseToJsonElement(String(bytes, Charsets.UTF_8).trim()) }.getOrElse { throw NotAFeed() }
        return when (root) {
            is JsonArray -> root.mapNotNull { (it as? JsonObject)?.let(::lobsters) }
            is JsonObject -> when {
                root["hits"] is JsonArray -> (root["hits"] as JsonArray).mapNotNull { (it as? JsonObject)?.let(::hackerNews) }
                root["topic_list"] is JsonObject -> discourse(root["topic_list"] as JsonObject, url)
                root["items"] is JsonArray -> (root["items"] as JsonArray).mapNotNull { (it as? JsonObject)?.let(::stackExchange) }
                else -> throw NotAFeed()
            }
            else -> throw NotAFeed()
        }
    }

    private fun hackerNews(o: JsonObject): ForumPost? {
        val id = str(o["objectID"])
        val url = str(o["url"]) ?: id?.let { "https://news.ycombinator.com/item?id=$it" }
        return post(key = id, url = url, title = str(o["title"]), at = int(o["created_at_i"])?.let { it * 1000L },
            points = int(o["points"]), comments = int(o["num_comments"]))
    }

    private fun lobsters(o: JsonObject): ForumPost? {
        val id = str(o["short_id"])
        val url = str(o["url"]) ?: str(o["comments_url"])
        return post(key = id, url = url, title = str(o["title"]), at = str(o["created_at"])?.let(::isoMillis),
            points = int(o["score"]), comments = int(o["comment_count"]))
    }

    private fun discourse(list: JsonObject, url: String): List<ForumPost> {
        val topics = list["topics"] as? JsonArray ?: throw NotAFeed()
        val base = siteOf(url)
        return topics.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            if (o["pinned"] == JsonPrimitive(true)) return@mapNotNull null
            val id = int(o["id"])?.toString()
            val slug = str(o["slug"])
            val link = if (id == null || base == null) null else if (slug == null) "$base/t/$id" else "$base/t/$slug/$id"
            post(key = id, url = link, title = str(o["title"]), at = str(o["created_at"])?.let(::isoMillis),
                points = int(o["like_count"]), comments = int(o["reply_count"]))
        }
    }

    private fun stackExchange(o: JsonObject): ForumPost? {
        val id = int(o["question_id"])?.toString()
        // Stack Exchange sends titles with HTML entities still in them, such as &#39;.
        val title = str(o["title"])?.let { Parser.unescapeEntities(it, false) }
        return post(key = id, url = str(o["link"]), title = title, at = int(o["creation_date"])?.let { it * 1000L },
            points = int(o["score"]), comments = int(o["answer_count"]))
    }

    /** A post needs a title or an address; without either there is nothing to show. The key falls back to the address, then the title. */
    private fun post(key: String?, url: String?, title: String?, at: Long?, points: Int?, comments: Int?): ForumPost? {
        if (title == null && url == null) return null
        val link = url.orEmpty()
        val shown = title.orEmpty()
        return ForumPost(
            item = FeedItem(key = key ?: link.ifEmpty { shown }, url = link, title = shown, summary = null, author = null, publishedAt = at),
            points = points, comments = comments,
        )
    }

    /** The address of the site a topic list came from: scheme and host only. */
    private fun siteOf(url: String): String? = runCatching { URI(url).let { "${it.scheme}://${it.authority}" } }.getOrNull()

    private fun isoMillis(text: String): Long? = runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()

    private fun str(e: JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.ifEmpty { null }

    private fun int(e: JsonElement?): Int? = (e as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()
}
