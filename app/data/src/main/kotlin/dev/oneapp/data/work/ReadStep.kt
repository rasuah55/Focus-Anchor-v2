package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.PageText
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.research.First
import dev.oneapp.core.research.RepoFacts
import dev.oneapp.core.research.Trust
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.LongReader
import dev.oneapp.data.Store
import dev.oneapp.data.action.link
import dev.oneapp.data.action.linkId
import java.io.IOException

/** How long after it was found a finding's card may still be read for and written. */
internal const val FRESH_MS = 2 * DAY_MS

/** A finding made from items that hasn't been shown yet: the ones whose pages are read and whose cards are written. */
internal suspend fun fresh(store: Store): List<Pair<Finding, Item>> {
    val since = store.clock.now() - FRESH_MS
    val findings = store.db.daoOf(Tables.finding).many(RoomRawQuery(
        "SELECT * FROM finding WHERE deletedAt IS NULL AND state = 'NEW' AND shown = 0 AND foundAt >= $since AND kind NOT IN ('ACCOUNT', 'SHIFT', 'ANSWER')"))
    val items = store.db.item().many(RoomRawQuery(
        "SELECT * FROM item WHERE findingId IN (SELECT id FROM finding WHERE foundAt >= $since) ORDER BY seenAt, id")).groupBy { it.findingId }
    // The item the finding was made from, when several joined it.
    return findings.mapNotNull { f -> items[f.id]?.let { all -> f to (all.firstOrNull { it.url == f.url } ?: all.first()) } }
}

internal fun fromMail(item: Item): Boolean = item.transcriptUrl?.startsWith("mail:") == true

/**
 * The night's step "read": the pages of the best 40 findings, what GitHub says about a repository, and every video and episode.
 * A paywalled site and a newsletter's item are never fetched. A page is read once.
 */
class ReadStep(private val store: Store, private val http: Http, private val long: LongReader, private val keys: Keys) {
    private val clock get() = store.clock

    suspend fun run(c: StepContext) {
        val found = fresh(store)
        val pages = mutableListOf<Pair<String, String>>()
        // A newsletter's own text is its page, fetched with the mail.
        for ((f, item) in found.filter { fromMail(it.second) }) pages += f.id to Ids.from("page|mail|" + item.transcriptUrl!!.removePrefix("mail:"))
        val paid = First.sources.filter { it.paywall == "full" }.map { Trust.bare(it.home ?: it.address) }.toSet()
        // The App Store's own answer already holds an app's text and price; its web page would lose the price.
        val (media, rest) = found.filterNot { fromMail(it.second) || Urls.site(it.second.url) in paid || Urls.site(it.second.url) == "apps.apple.com" }
            .sortedByDescending { it.first.relevance + it.first.importance }
            .partition { it.first.kind == FindingKind.VIDEO || it.first.kind == FindingKind.EPISODE }
        val best = rest.take(PAGES)
        for ((f, item) in best) {
            if (c.over() || !c.online) break
            val id = Ids.from("page|" + Urls.canonical(item.url))
            val old = store.any(Tables.page, id)
            if (old?.text == null) {
                val page = fetch(f, item, old ?: Page(id = id, url = item.url, canonicalUrl = Urls.canonical(item.url))) ?: continue
                keep(f.id, page)
            }
            pages += f.id to id
        }
        // Every video and episode gets its length and its line, not only the best; without a network the line still comes from the description.
        for ((f, _) in media) {
            if (c.over()) break
            long.read(f.id, asked = false)
        }
        linkThem(c.day, pages)
    }

    /** Null = not read this time; the card then uses the feed's own summary. */
    private suspend fun fetch(f: Finding, item: Item, page: Page): Page? {
        val repo = if (f.kind == FindingKind.REPO) REPO.find(item.url)?.let { "${it.groupValues[1]}/${it.groupValues[2]}" } else null
        return try {
            if (repo != null) facts(repo, page) else read(item.url, page)
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private suspend fun read(url: String, page: Page): Page? {
        val got = http.get(url)
        val type = got.headers["content-type"].orEmpty().lowercase()
        if (!got.ok || type.startsWith("image/") || type.startsWith("audio/") || type.startsWith("video/") || "application/" in type && "xml" !in type) return null
        val read = PageText.of(got.text, got.url, clock)
        return page.copy(title = read.title ?: page.title, author = read.author, publishedAt = read.publishedAt, text = read.text,
            state = if (read.paywall) PageState.PAYWALL else PageState.OK, why = null, fetchedAt = clock.now())
    }

    private suspend fun facts(repo: String, page: Page): Page? {
        val key = keys.get(KeyName.GITHUB_READ)
        val got = http.get("https://api.github.com/repos/$repo", if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key"))
        if (!got.ok) return null
        val info = RepoFacts.read(got.text) ?: return null
        val lines = listOfNotNull("${RepoFacts.detail(info)}.", RepoFacts.careLine(info, clock.today())).joinToString(" ")
        return page.copy(title = info.name, text = lines, state = PageState.OK, why = null, fetchedAt = clock.now())
    }

    private suspend fun keep(findingId: String, page: Page) = store.quiet {
        put(Tables.page, page)
        if (page.state != PageState.PAYWALL) return@quiet
        for (source in many(Tables.findingSource, "SELECT * FROM finding_source WHERE findingId = ? AND canonicalUrl = ?", findingId, page.canonicalUrl)) {
            put(Tables.findingSource, source.copy(paywall = true))
        }
    }

    /** One line for all of them: a link can't be made without one. */
    private suspend fun linkThem(day: String, pages: List<Pair<String, String>>) {
        if (pages.isEmpty()) return
        store.write(By.APP, Action.BuildDigest(day)) {
            val new = pages.filter { (finding, page) -> get(Tables.link, linkId(finding, page, LinkRole.HAS_PAGE)) == null && get(Tables.page, page) != null }
            new.forEach { (finding, page) -> link(Kind.FINDING to finding, Kind.PAGE to page, LinkRole.HAS_PAGE, By.APP) }
            did = "Kept the text of ${new.size} ${if (new.size == 1) "story" else "stories"}"
            undo = if (new.isEmpty()) Undo.CAN else Undo.NEVER
        }
    }

    private companion object {
        const val PAGES = 40
        val REPO = Regex("""github\.com/([\w.-]+)/([\w.-]+?)(?:\.git)?/?(?:[?#].*)?$""")
    }
}
