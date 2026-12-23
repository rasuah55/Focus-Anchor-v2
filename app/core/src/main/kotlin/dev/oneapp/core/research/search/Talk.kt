package dev.oneapp.core.research.search

import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.net.Http
import dev.oneapp.core.text.Urls
import java.time.Instant

/** Hacker News stories about the query, newest first, from Algolia's search by date. */
suspend fun hackerNews(http: Http, q: PlanQuery, since: Long): List<Hit> = hackerNewsTagged(http, q, since, "story")

/** Hacker News "Show HN" posts about the query: the people's own projects, which the apps search reads too. */
suspend fun showHn(http: Http, q: PlanQuery, since: Long): List<Hit> = hackerNewsTagged(http, q, since, "show_hn")

private suspend fun hackerNewsTagged(http: Http, q: PlanQuery, since: Long, tag: String): List<Hit> {
    val got = http.get(
        "https://hn.algolia.com/api/v1/search_by_date?tags=$tag&query=${enc(q.text)}" +
            "&numericFilters=${enc("created_at_i>${since / 1000}")}&hitsPerPage=10",
    )
    return newest(hackerNewsItems(answer(got), q.language), since)
}

/** A story without its own link is linked to its item page on Hacker News. Points and comments are the ones Hacker News counted. */
private fun hackerNewsItems(text: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "hits").mapNotNull { story ->
        val id = story.field("objectID") ?: return@mapNotNull null
        val title = story.field("title") ?: return@mapNotNull null
        val url = story.field("url") ?: "https://news.ycombinator.com/item?id=$id"
        Hit(
            url = url, title = title, summary = null, site = Urls.site(url),
            publishedAt = story.number("created_at_i")?.times(1000), language = language,
            points = story.number("points")?.toInt(), comments = story.number("num_comments")?.toInt(),
        )
    }
}.getOrDefault(emptyList())

/**
 * Bluesky posts about the query, the latest first, between since and now. Posts are linked by their author's handle,
 * or their DID when the handle is missing. Likes and replies are kept as points and comments.
 */
suspend fun bluesky(http: Http, q: PlanQuery, since: Long, now: Long): List<Hit> {
    val got = http.get(
        "https://api.bsky.app/xrpc/app.bsky.feed.searchPosts?q=${enc(q.text)}&sort=latest" +
            "&since=${enc(Instant.ofEpochMilli(since).toString())}&until=${enc(Instant.ofEpochMilli(now).toString())}&limit=25",
    )
    return newest(blueskyPosts(answer(got), q.language), since)
}

private fun blueskyPosts(text: String, language: String): List<Hit> = runCatching {
    objectsAt(text, "posts").mapNotNull { post ->
        val rkey = post.field("uri")?.substringAfterLast('/') ?: return@mapNotNull null
        val author = post.obj("author")
        val who = author?.field("handle") ?: author?.field("did") ?: return@mapNotNull null
        val record = post.obj("record")
        val title = record?.field("text")?.let(::squash)?.ifBlank { null } ?: return@mapNotNull null
        val url = "https://bsky.app/profile/$who/post/$rkey"
        Hit(
            url = url, title = title, summary = null, site = Urls.site(url),
            publishedAt = record?.field("createdAt")?.let(::isoMillis), language = language,
            points = post.number("likeCount")?.toInt(), comments = post.number("replyCount")?.toInt(),
        )
    }
}.getOrDefault(emptyList())
