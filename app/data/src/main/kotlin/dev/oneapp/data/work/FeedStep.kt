package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.research.Rhythm
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.core.feeds.FeedItem
import dev.oneapp.core.feeds.FeedReader
import dev.oneapp.core.feeds.ForumReader
import dev.oneapp.core.feeds.ListReader
import dev.oneapp.core.feeds.NewOnes
import dev.oneapp.core.feeds.NotAFeed
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import dev.oneapp.core.research.First
import dev.oneapp.core.research.Planner
import dev.oneapp.core.research.movingDays
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.Store
import java.io.IOException

private const val MINUTE_MS = 60_000L

/**
 * Reads the sources that are due (R1.1, R1.3, I7.1): every one that isn't a newsletter. A spare source is read only while another
 * source of one of its topics is BROKEN. A first check keeps every entry of the feed, so an undated entry is not new on the next check.
 */
class FeedStep(private val store: Store, private val http: Http, private val clock: AppClock) {
    private val settings = SettingsBook(store)

    suspend fun run(c: StepContext) {
        if (!c.online) return
        val now = clock.now()
        for (source in due(now)) {
            if (c.over()) return
            check(source, now)
        }
    }

    private suspend fun due(now: Long): List<Source> {
        val sources = store.db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source WHERE deletedAt IS NULL") { })
        val looks = store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE role = 'LOOKS_IN' AND deletedAt IS NULL") { })
        // The longest waiting first, so what a time limit leaves out goes first next time.
        return sources.sortedBy { it.nextCheckAt ?: 0L }.filter { s ->
            s.kind != SourceKind.NEWSLETTER && s.state != SourceState.STOPPED && (s.nextCheckAt ?: 0L) <= now &&
                (!isSpare(s) || anotherTopicBroken(s, sources, looks))
        }
    }

    private fun isSpare(s: Source): Boolean = First.sources.any { it.address == s.address && it.spare }

    private fun anotherTopicBroken(s: Source, sources: List<Source>, looks: List<Link>): Boolean {
        val topics = looks.filter { it.toId == s.id }.map { it.fromId }.toSet()
        val others = looks.filter { it.fromId in topics && it.toId != s.id }.map { it.toId }.toSet()
        return sources.any { it.id in others && it.state == SourceState.BROKEN }
    }

    /** One source: fetch, keep what is new, then set its state. A source that was binned while it was fetched is left alone. */
    private suspend fun check(listed: Source, now: Long) {
        val entries = fetch(listed)?.let { read(listed, it) }
        val adapts = settings.get(Settings.aloneRhythm) != "off"
        val picked = settings.get(Settings.feedMinutesPicked)
        val longest = settings.get(Settings.feedMinutesMax)
        store.quiet {
            val s = get(Tables.source, listed.id) ?: return@quiet
            val new = if (entries != null) keep(s, entries, now) else 0
            var after = Planner.sourceAfter(s, ok = entries != null, now = now)
            if (new > 0) after = after.copy(lastNewAt = now)
            if (entries != null && adapts && after.state != SourceState.STOPPED) {
                val minutes = minutes(after, entries, now, picked, longest)
                after = after.copy(everyMinutes = minutes, nextCheckAt = now + minutes * MINUTE_MS)
            }
            put(Tables.source, after)
        }
    }

    /** How long until this feed is asked again: a quiet one less often (R1.3), within my two settings. */
    private suspend fun minutes(s: Source, entries: List<Entry>, now: Long, pickedMax: Int, max: Int): Int {
        val since = now - 30 * DAY_MS
        // Entries without a date don't say how often they come: the usual gap while anything was new in the last month.
        if (entries.any { it.item.publishedAt == null } && (s.lastNewAt ?: s.createdAt) >= since) return minOf(360, if (s.picked) pickedMax else max)
        val dated = store.db.item().many(RoomRawQuery("SELECT * FROM item WHERE sourceId = ? AND publishedAt >= ?") {
            it.bindText(1, s.id)
            it.bindLong(2, since)
        }).size
        // A short feed that is full of this month's entries holds only the latest of them: its pace says more than its length.
        val times = entries.mapNotNull { it.item.publishedAt }
        val paced = if (times.size >= 5 && times.all { it >= since }) (times.size * 30 * DAY_MS / maxOf(now - times.min(), DAY_MS)).toInt() else 0
        return Rhythm.feedMinutes(maxOf(dated, paced), s.picked, pickedMax = pickedMax, max = max)
    }

    private suspend fun fetch(s: Source): Got? {
        val address = movingDays(s.address, clock.today())
        val secure = if (address.startsWith("http://")) "https://" + address.removePrefix("http://") else address
        return try {
            http.get(secure)
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private fun read(s: Source, got: Got): List<Entry>? {
        if (!got.ok) return null
        return try {
            when (s.kind) {
                // A forum's address may give JSON or a feed.
                SourceKind.FORUM -> if (isJson(got)) ForumReader.read(got.bytes, got.url).map { Entry(it.item, it.points, it.comments) } else feed(got)
                SourceKind.API, SourceKind.PAGE_LIST -> ListReader.read(got.bytes, got.url, s.title, clock.today()).items.map { Entry(it, null, null) }
                else -> feed(got)
            }
        } catch (e: NotAFeed) {
            null
        }
    }

    private fun feed(got: Got) = FeedReader.read(got.bytes, got.url, clock).items.map { Entry(it, null, null) }

    private fun isJson(got: Got) = got.text.trimStart().let { it.startsWith("{") || it.startsWith("[") }

    /** Writes the new entries as items and returns how many. Entries already known get their seenAt moved on, so they are not forgotten. */
    private suspend fun keep(s: Source, entries: List<Entry>, now: Long): Int {
        val byKey = entries.distinctBy { it.item.key }.associateBy { it.item.key }
        val items = store.db.item()
        val known = items.many(RoomRawQuery("SELECT * FROM item WHERE sourceId = ?") { it.bindText(1, s.id) }).associateBy { it.id }
        val seen = byKey.keys.filter { idOf(s, it) in known }.toSet()
        val first = s.lastOkAt == null
        val listed = NewOnes.of(byKey.values.map { it.item }, s.createdAt, first, seen).map { it.key }.toSet()
        for (e in byKey.values) {
            val id = idOf(s, e.item.key)
            val old = known[id]
            when {
                old != null -> items.change(old.copy(seenAt = now))
                e.item.key in listed -> items.add(row(s, id, e, now, ItemState.NEW, null))
                first -> items.add(row(s, id, e, now, ItemState.DROPPED, DropReason.OLD))
            }
        }
        return listed.count { idOf(s, it) !in known }
    }

    private fun row(s: Source, id: String, e: Entry, now: Long, state: ItemState, why: DropReason?) = Item(
        id = id, sourceId = s.id, url = e.item.url, canonicalUrl = Urls.canonical(e.item.url), title = e.item.title,
        summary = e.item.summary, author = e.item.author, publishedAt = e.item.publishedAt, seenAt = now, seconds = e.item.seconds,
        transcriptUrl = e.item.transcriptUrl, language = s.language, points = e.points, comments = e.comments, state = state, dropWhy = why,
    )

    private fun idOf(s: Source, key: String): String = Ids.from("item|${s.id}|$key")

    private class Entry(val item: FeedItem, val points: Int?, val comments: Int?)
}
