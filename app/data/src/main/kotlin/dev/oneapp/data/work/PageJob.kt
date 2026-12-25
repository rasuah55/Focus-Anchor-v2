package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.feeds.PageText
import dev.oneapp.core.model.Page
import dev.oneapp.core.model.PageState
import dev.oneapp.core.model.Tables
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import dev.oneapp.data.Store
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.net.URI
import java.net.URLEncoder

/**
 * Keeps the text of each saved page (N1.5). One page at a time: first try at once, then after 1, 6 and 24 hours.
 * Four tries that fail give FAILED; a missing page gives GONE at once. Being offline, or a host that rests, is not a try.
 */
class PageJob(private val store: Store, private val http: Http, private val arrived: suspend (pageId: String) -> Unit = {},
    private val connected: () -> Boolean) {
    private val clock: AppClock get() = store.clock

    /** Fetches every page that is due now. Returns when the next one is due, or null when no page waits. */
    suspend fun run(): Long? {
        var later = false
        for (page in waiting().filter { dueAt(it) <= clock.now() }) {
            val got = try {
                http.get(page.url)
            } catch (e: IOException) {
                // With internet, a host that can't be reached is a dead link, and has to end as one.
                if (e is Blocked || !connected()) {
                    later = true
                    continue
                }
                null
            } catch (e: IllegalArgumentException) {
                null   // not a web address: a try that failed
            }
            val done = after(page, got)
            // Looked up again: I may have binned it while it was being fetched, and this must not bring it back.
            store.quiet { if (get(Tables.page, page.id) != null) put(Tables.page, done) }
            // Its words are here: a note that found no place may find one now.
            if (!done.text.isNullOrBlank() && done.state != PageState.WAITING) arrived(page.id)
        }
        return if (later) clock.now() + OFFLINE_MS else waiting().minOfOrNull(::dueAt)
    }

    private suspend fun after(page: Page, got: Got?): Page {
        val now = clock.now()
        if (got == null) return failed(page, now)
        if (got.code == 404 || got.code == 410) return page.copy(state = PageState.GONE, why = GONE_WHY, fetchedAt = now)
        if (!got.ok) return failed(page, now)
        // A file that isn't text (a PDF, a picture) would only put noise into search.
        val type = got.headers["content-type"].orEmpty().lowercase()
        if (listOf("image/", "audio/", "video/", "application/pdf", "application/zip", "application/octet-stream").any { type.startsWith(it) } && "<html" !in got.text.take(2000).lowercase()) {
            return page.copy(state = PageState.FAILED, why = FAILED_WHY, fetchedAt = now)
        }
        val read = PageText.of(got.text, got.url, clock)
        return page.copy(
            title = oembedTitle(page.url) ?: read.title ?: page.title,
            author = read.author ?: page.author,
            publishedAt = read.publishedAt ?: page.publishedAt,
            text = read.text,
            state = if (read.paywall) PageState.PAYWALL else PageState.OK,
            why = null, fetchedAt = now)
    }

    private fun failed(page: Page, now: Long): Page {
        val tries = triesOf(page) + 1
        return if (tries >= TRIES) page.copy(state = PageState.FAILED, why = FAILED_WHY, fetchedAt = now)
        else page.copy(why = "try:$tries", fetchedAt = now)
    }

    /** When the page is next due: at once when it was never tried, else after the wait for its last try. */
    private fun dueAt(page: Page): Long {
        val last = page.fetchedAt ?: return 0L
        val tries = triesOf(page)
        return if (tries == 0) last else last + WAITS_MS[minOf(tries, WAITS_MS.size) - 1]
    }

    /** Tries so far, kept in `why` as "try:2". */
    private fun triesOf(page: Page): Int = page.why?.takeIf { it.startsWith("try:") }?.removePrefix("try:")?.toIntOrNull() ?: 0

    private suspend fun waiting(): List<Page> = store.db.daoOf(Tables.page).many(RoomRawQuery("SELECT * FROM page WHERE state = ? AND deletedAt IS NULL") {
        it.bindText(1, PageState.WAITING.name)
    })

    /** YouTube and Spotify give their titles through oEmbed. Anything else, or any failure here, gives null. */
    private suspend fun oembedTitle(url: String): String? {
        val host = runCatching { URI(url).host?.lowercase()?.removePrefix("www.") }.getOrNull() ?: return null
        val endpoint = when (host) {
            "youtube.com", "m.youtube.com", "youtu.be" -> "https://www.youtube.com/oembed?format=json&url="
            "open.spotify.com" -> "https://open.spotify.com/oembed?url="
            else -> return null
        }
        val got = try {
            http.get(endpoint + URLEncoder.encode(url, "UTF-8"))
        } catch (e: IOException) {
            return null
        }
        return if (!got.ok) null else runCatching { Json.parseToJsonElement(got.text).jsonObject["title"]?.jsonPrimitive?.contentOrNull }.getOrNull()
    }

    private companion object {
        const val TRIES = 4
        val WAITS_MS = listOf(HOUR_MS, 6 * HOUR_MS, 24 * HOUR_MS)
        const val OFFLINE_MS = 15 * 60_000L
        const val FAILED_WHY = "Couldn't read that page. The link is saved."
        const val GONE_WHY = "That page is gone. The link is saved."
    }
}
