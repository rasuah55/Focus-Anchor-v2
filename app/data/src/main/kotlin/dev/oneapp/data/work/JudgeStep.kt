package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.dayOf
import dev.oneapp.core.feeds.SourceSuggest
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Candidate
import dev.oneapp.core.research.CardRules
import dev.oneapp.core.research.First
import dev.oneapp.core.research.Judge
import dev.oneapp.core.research.Judged
import dev.oneapp.core.research.Known
import dev.oneapp.core.research.Told
import dev.oneapp.core.research.Trust
import dev.oneapp.core.research.Weigh
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.Store

/** A story is told apart from, or joined to, the findings of this long ago. */
private const val TOLD_DAYS = 30L
private const val ONE_SOURCE = "Only one source so far."

/** The night's step "judge": every new item becomes a finding, another source of one, or is left out with the reason (05-rules.md, 6). */
class JudgeStep(private val store: Store) {
    private val clock get() = store.clock

    suspend fun run(c: StepContext) {
        val items = store.db.item().many(RoomRawQuery("SELECT * FROM item WHERE state = 'NEW' ORDER BY seenAt, id"))
        if (items.isEmpty()) return
        val sources = many(Tables.source, "SELECT * FROM source WHERE deletedAt IS NULL")
        val byId = sources.associateBy { it.id }
        val blocked = sources.filter { it.myRule == SourceRule.BLOCK && !oneOfMany(it) }.map { domain(it) to it }
        val topics = many(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL AND state IN ('ACTIVE', 'PAUSED')").associateBy { it.id }
        val looks = many(Tables.link, "SELECT * FROM link WHERE role = 'LOOKS_IN' AND state = 'ACTIVE' AND deletedAt IS NULL").groupBy({ it.toId }, { it.fromId })
        // The same page found for two topics is one story, so the best topic gets it and the others are named on its card.
        val groups = items.groupBy { it.canonicalUrl }.values.map { same ->
            val item = same.firstOrNull { it.sourceId != null } ?: same.first()
            val source = item.sourceId?.let { byId[it] } ?: Urls.site(item.url).let { site -> blocked.firstOrNull { site == it.first || site.endsWith(".${it.first}") }?.second }
            val wanted = same.flatMap { i -> i.topicId?.let { listOf(it) } ?: looks[i.sourceId].orEmpty() }.distinct()
            Candidate(item, source, wanted.mapNotNull { topics[it] }, same.mapNotNull { it.topicId }.toSet()) to same
        }.sortedBy { it.first.item.publishedAt ?: it.first.item.seenAt }
        val judged = Judge.judge(groups.map { it.first }, told(), trustBy(sources), clock.now(), clock.zone())
        // In the order they were judged, so a story made tonight is there when the next one joins it.
        for ((group, result) in groups.zip(judged)) {
            if (c.over()) return
            apply(group.second, result)
        }
    }

    /**
     * A finding from one item that belongs to no topic, for what is found outside the looks. Returns its id, also when it was there already;
     * null when it can't be one, or it is in the bin.
     */
    suspend fun findingFrom(item: Item): String? {
        val id = Ids.from("finding|${item.canonicalUrl}")
        store.any(Tables.finding, id)?.let { old -> return id.takeIf { old.deletedAt == null } }
        if (item.title.isBlank()) return null
        val sources = many(Tables.source, "SELECT * FROM source WHERE deletedAt IS NULL")
        val site = Urls.site(item.url)
        if (sources.any { it.myRule == SourceRule.BLOCK && !oneOfMany(it) && (site == domain(it) || site.endsWith(".${domain(it)}")) }) return null
        val trust = Trust.ofItsOwn(sources.firstOrNull { it.id == item.sourceId }) ?: trustBy(sources)(site, null)
        val now = clock.now()
        val base = Finding(id = id, kind = FindingKind.NEWS, title = item.title, what = "", url = item.url, publishedAt = item.publishedAt, foundAt = now,
            language = item.language, trust = trust.level, relevance = 1.0)
        val card = CardRules.card(base, listOf(item.summary.orEmpty()), null, emptyList(), clock.today())
        store.quiet {
            put(Tables.finding, card.copy(importance = Weigh.importance(card, clock.today())))
            put(Tables.findingSource, FindingSource(
                id = Ids.from("source|$id|${item.canonicalUrl}"), findingId = id, position = 0, url = item.url, canonicalUrl = item.canonicalUrl,
                title = item.title, site = site, publishedAt = item.publishedAt, trust = trust.level, trustWhy = trust.why, excerpt = item.summary.orEmpty(),
            ))
        }
        return id
    }

    private suspend fun told(): List<Told> {
        val since = clock.now() - TOLD_DAYS * DAY_MS
        val findings = many(Tables.finding, "SELECT * FROM finding WHERE deletedAt IS NULL AND foundAt >= $since AND kind NOT IN ('ACCOUNT', 'SHIFT', 'ANSWER')")
        val sources = many(Tables.findingSource, "SELECT * FROM finding_source WHERE deletedAt IS NULL AND findingId IN " +
            "(SELECT id FROM finding WHERE foundAt >= $since) ORDER BY position").groupBy { it.findingId }
        return findings.map { Told(it, sources[it.id].orEmpty()) }
    }

    /** The starter list, with what I ruled and what was learned about my sources laid over it. */
    private fun trustBy(sources: List<Source>): (String, SourceKind?) -> Trust {
        val known = First.known.toMutableMap()
        for (s in sources.filter { it.kind != SourceKind.FORUM && it.kind != SourceKind.NEWSLETTER && !oneOfMany(it) }) {
            val domain = domain(s)
            if (s.myRule != SourceRule.NONE || domain !in known || s.trustBy == By.APP && s.trust > (known[domain]?.trust ?: 0)) {
                if (s.myRule == SourceRule.NONE && s.trust <= 1 && domain !in known) continue
                known[domain] = Known(s.trust, s.trustWhy, s.stateRun, s.paidBy, s.title, s.myRule)
            }
        }
        return { site, kind -> Trust.of(site, kind, known) }
    }

    private suspend fun apply(items: List<Item>, result: Judged) = store.quiet {
        var findingId: String? = null
        var why: DropReason? = null
        when (result) {
            is Judged.New -> if (any(Tables.finding, result.finding.id) != null) why = DropReason.REPEAT else {
                put(Tables.finding, result.finding)
                put(Tables.findingSource, result.source)
                findingId = result.finding.id
            }
            is Judged.Joins -> {
                val old = get(Tables.finding, result.findingId)
                if (old == null) why = DropReason.REPEAT else {
                    if (any(Tables.findingSource, result.source.id) == null) put(Tables.findingSource, result.source)
                    put(Tables.finding, joined(old, result))
                    findingId = old.id
                }
            }
            is Judged.Drop -> why = result.reason
        }
        val state = if (findingId != null) ItemState.KEPT else ItemState.DROPPED
        items.forEach { store.db.item().change(it.copy(state = state, dropWhy = why, findingId = findingId)) }
    }

    /** With another source, the card stops saying that there is only one. */
    private fun joined(old: Finding, j: Judged.Joins): Finding {
        val more = old.copy(confirms = j.confirms, trust = j.trust)
        val what = if (j.confirms > 1) more.what.replace("Tried only by its authors so far.", "${j.confirms} sources report it working.") else more.what
        val unclear = more.unclear.takeUnless { it == ONE_SOURCE && (j.confirms > 1 || j.trust >= 4) }
        val changed = more.copy(what = what, unclear = unclear)
        val importance = (Weigh.importance(changed, clock.dayOf(old.foundAt)) + old.aiWeight).coerceIn(0.0, 1.0)
        return changed.copy(importance = maxOf(old.importance, importance))
    }

    private fun domain(s: Source): String = Trust.bare(s.home ?: s.address)

    /** One channel or author in a house of many: what I rule about it says nothing about the house. */
    private fun oneOfMany(s: Source): Boolean = s.kind != SourceKind.SITE && SourceSuggest.manyAuthors(domain(s))

    private suspend fun <T : KeptRow> many(table: Table<T>, sql: String): List<T> = store.db.daoOf(table).many(RoomRawQuery(sql))
}
