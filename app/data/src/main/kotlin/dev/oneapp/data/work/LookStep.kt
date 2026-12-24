package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.digest.away
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Planner
import dev.oneapp.core.research.Rhythm
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.TopicRules
import dev.oneapp.core.research.search.Hit
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.RunBook
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.awaySince
import java.time.LocalDate

/** When a look whose searches all failed is tried again. The topic's lastCheckedAt stays where it was. */
internal const val LOOK_RETRY_MS = 3 * HOUR_MS

/** A paused topic that found nothing is looked at once a month. */
private const val PAUSED_NO_NEWS_MS = 30 * DAY_MS

private const val QUESTION_REACH_MS = 30 * DAY_MS

/** The status row that keeps where a topic's quick looks have got to: "looked:<topicId>", the position in its queries. */
internal fun lookPosition(topicId: String) = "looked:$topicId"

/**
 * A quick look at each topic that is due (R1.2, R1.3): the night's step "looks" (due within 12 hours) and the two-hourly "due" (due now).
 * Each look is one run row, kind ONCE with the topic's id, which the step `watched` reads. Items get ids from the topic and the address,
 * so a look that is cut off and run again adds nothing twice.
 */
class LookStep(
    private val store: Store,
    private val status: StatusBook,
    private val runs: RunBook,
    private val desk: SearchDesk,
    private val settings: SettingsBook,
) {
    private val clock: AppClock get() = store.clock

    /** Looks at every topic whose nextCheckAt is at or before [until]. Offline: nothing. */
    suspend fun run(c: StepContext, until: Long) {
        if (!c.online) return
        desk.newRun()
        val topics = store.db.daoOf(Tables.topic).many(RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL") { })
        val taste = store.db.daoOf(Tables.taste).many(RoomRawQuery("SELECT * FROM taste WHERE deletedAt IS NULL") { })
        val idle = idle(topics)
        val likes = taste.filter { it.id.startsWith("topic:") }.associate { it.id.removePrefix("topic:") to it.weight }
        // While I'm away nothing counts as not opened.
        val away = away()
        for (topic in Planner.due(topics, likes, until, idle)) {
            if (c.over()) return
            runs.run(RunKind.ONCE, topic.id) { look(topic, away, this) }
        }
    }

    /**
     * "Look now" and a one-off question (R1.2): this topic, or an area's topics, due or not. Never a search for opportunities, nor the
     * watch of a project that isn't to be searched for. False when a topic's searches all failed.
     */
    suspend fun now(topicId: String, c: StepContext): Boolean {
        if (!c.online) return false
        desk.newRun()
        val topics = store.db.daoOf(Tables.topic).many(RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL") { })
        val idle = idle(topics)
        val away = away()
        var all = true
        val asked = topics.filter { t ->
            (t.id == topicId || t.parentId == topicId && t.kind != TopicKind.PROJECT_WATCH) && t.id !in idle &&
                t.kind != TopicKind.AREA && t.kind != TopicKind.OPPORTUNITY && t.state != TopicState.STOPPED && t.state != TopicState.ENDED
        }
        for (topic in asked) {
            if (c.over()) break
            var answered = false
            runs.run(RunKind.ONCE, topic.id) { answered = look(topic, away, this) }
            all = all && answered
        }
        return all
    }

    /** A project's watch waits while its project isn't ACTIVE, is sensitive, or is gone. */
    private suspend fun idle(topics: List<Topic>): Set<String> {
        val projects = store.db.daoOf(Tables.project).many(RoomRawQuery("SELECT * FROM project WHERE deletedAt IS NULL") { })
        return topics.filter { t ->
            t.kind == TopicKind.PROJECT_WATCH && projects.none { it.id == t.parentId && it.state == ProjectState.ACTIVE && !it.sensitive }
        }.map { it.id }.toSet()
    }

    /** True when a search answered, or there was nothing to ask. */
    private suspend fun look(t: Topic, away: Boolean, one: RunBook.OneRun): Boolean {
        val now = clock.now()
        val queries = t.plan.queries
        if (queries.isEmpty()) {
            store.quiet { get(Tables.topic, t.id)?.let { put(Tables.topic, it.copy(nextCheckAt = now + LOOK_RETRY_MS)) } }
            return true
        }
        val from = status.get(lookPosition(t.id))?.detail?.toIntOrNull() ?: 0
        val turn = Planner.turn(queries, from, settings.get(Settings.quickQueries))
        // The first look reaches back to when the topic was made; later ones to the last look.
        // A question looks a month back: what answers it was mostly written before it was asked.
        val since = t.lastCheckedAt ?: if (t.kind == TopicKind.QUESTION) t.createdAt - QUESTION_REACH_MS else t.createdAt
        val hits = mutableListOf<Hit>()
        var answered = false
        for (query in turn) {
            val looked = desk.look(query, since)
            one.found += looked.items.size
            one.inr += looked.inr
            hits += looked.items
            // A query answered when no source failed, or when it brought something.
            if (looked.failed.isEmpty() || looked.items.isNotEmpty()) answered = true
        }
        val share = openedShare(t.id, now, away)
        // Items and the topic's times are saved together: a look that is cut off leaves nothing half done, and run again still counts what is new.
        store.quiet {
            status.ok(lookPosition(t.id), Math.floorMod(from + turn.size, queries.size).toString())
            val kept = keep(t, hits, now)
            one.kept = kept
            val cur = get(Tables.topic, t.id) ?: return@quiet
            if (!answered) {
                put(Tables.topic, cur.copy(nextCheckAt = now + LOOK_RETRY_MS))
                return@quiet
            }
            val gap = cur.plan.everyDays ?: Rhythm.next(cur.everyDays, kept, share)
            val wait = if (cur.state == TopicState.PAUSED && kept == 0) PAUSED_NO_NEWS_MS else (gap * DAY_MS).toLong()
            put(Tables.topic, cur.copy(
                lastCheckedAt = now, lastFoundAt = if (kept > 0) now else cur.lastFoundAt,
                everyDays = gap, nextCheckAt = now + wait,
            ))
        }
        return answered
    }

    private suspend fun away(): Boolean {
        var since: LocalDate? = null
        store.quiet { since = awaySince(clock.zone())?.first }
        val after = settings.get(Settings.catchUpAfterDays)
        return since?.let { away(it, clock.today(), after) } == true
    }

    /** Writes the hits as items not yet known, and moves the seen time of those that are. Returns how many were new. */
    private suspend fun keep(t: Topic, hits: List<Hit>, now: Long): Int {
        val items = store.db.item()
        val known = items.many(RoomRawQuery("SELECT * FROM item WHERE topicId = ?") { it.bindText(1, t.id) }).associateBy { it.id }
        var added = 0
        for (hit in hits.distinctBy { Urls.canonical(it.url) }) {
            val canonical = Urls.canonical(hit.url)
            val id = Ids.from("item|${t.id}|$canonical")
            val old = known[id]
            if (old != null) {
                items.change(old.copy(seenAt = now))
                continue
            }
            items.add(Item(
                id = id, topicId = t.id, url = hit.url, canonicalUrl = canonical, title = hit.title, summary = hit.summary,
                publishedAt = hit.publishedAt, seenAt = now, language = hit.language, points = hit.points, comments = hit.comments,
            ))
            added++
        }
        return added
    }

    /** The share of what was shown on this topic in the last 14 days that I opened. */
    private suspend fun openedShare(topicId: String, now: Long, away: Boolean): Double? {
        val since = now - 14 * DAY_MS
        val shown = store.db.daoOf(Tables.finding)
            .many(RoomRawQuery("SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL") { it.bindText(1, topicId) })
            .filter { (it.lastShownAt ?: Long.MIN_VALUE) >= since }
        return TopicRules.openedShare(shown.size, shown.count { it.openedAt != null }, away)
    }
}
