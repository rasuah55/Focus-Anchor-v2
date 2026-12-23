package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** An item with what is known about where it came from. topics = those whose search found it, or that look in its source. ownSearch = ids of topics that searched it. */
data class Candidate(val item: Item, val source: Source?, val topics: List<Topic>, val ownSearch: Set<String>)

/** A finding already told, with its sources. */
data class Told(val finding: Finding, val sources: List<FindingSource>)

/** What became of one item. Joins carries the finding's confirms and trust after the join; the caller stores them with the source. */
sealed interface Judged {
    data class New(val finding: Finding, val source: FindingSource) : Judged
    data class Joins(val findingId: String, val source: FindingSource, val confirms: Int, val trust: Int) : Judged
    data class Drop(val itemId: String, val reason: DropReason) : Judged
}

/** Turns new items into findings (05-rules.md, 6). Pure: the night passes in now and the zone. */
object Judge {
    private const val SAME_STORY_DAYS = 4L
    private const val JOIN_DAYS = 30L
    private const val SHARED_TITLE_WORDS = 3
    private const val FIRST_LOOK_DAYS = 30
    private const val OPEN_DAYS = 36_500
    private val RELEASE_WORDS = Regex("""(?i)\b(launch(?:es|ed)?|releases?|released|announces?)\b""")
    private val VERSION = Regex("""(?i)\bv\d+(?:\.\d+)*\b|\b\d+\.\d+(?:\.\d+)*\b(?!\s*%)""")

    /** Oldest item first. A finding made earlier in the same night is known to the items after it. */
    fun judge(items: List<Candidate>, told: List<Told>, trust: (String, SourceKind?) -> Trust, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Judged> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val known = told.toMutableList()
        return items.sortedBy { it.item.publishedAt ?: it.item.seenAt }.map { c ->
            val judged = judgeOne(c, known, trust, now, today)
            when (judged) {
                is Judged.New -> known += Told(judged.finding, listOf(judged.source))
                is Judged.Joins -> {
                    val at = known.indexOfFirst { it.finding.id == judged.findingId }
                    known[at] = Told(known[at].finding.copy(confirms = judged.confirms, trust = judged.trust), known[at].sources + judged.source)
                }
                is Judged.Drop -> Unit
            }
            judged
        }
    }

    private fun judgeOne(c: Candidate, known: List<Told>, trust: (String, SourceKind?) -> Trust, now: Long, today: LocalDate): Judged {
        val item = c.item
        val site = Urls.site(item.url)
        val tr = trust(site, c.source?.kind)
        val forum = c.source?.kind == SourceKind.FORUM
        val (topic, fit) = fit(c, now)
        fit.drop?.let { return Judged.Drop(item.id, it) }

        val story = Story(item.title, item.canonicalUrl, site, item.publishedAt ?: item.seenAt)
        val sameStory = known.firstOrNull { t ->
            now - t.finding.foundAt <= SAME_STORY_DAYS * DAY_MS && sharesWord(item.title, t.finding.title) &&
                SameStory.same(story, Story(t.finding.title, t.sources.firstOrNull()?.canonicalUrl.orEmpty(), t.sources.firstOrNull()?.site.orEmpty(), t.finding.foundAt))
        }
        if (sameStory != null) return join(sameStory, c, site, tr, forum)

        val parts = listOfNotNull(item.title, item.summary)
        val related = known.filter { now - it.finding.foundAt <= JOIN_DAYS * DAY_MS && sharedTitleWords(item.title, it.finding.title) >= SHARED_TITLE_WORDS }
        related.firstOrNull { keepCovers(parts, it.finding.keep, today) }?.let { return join(it, c, site, tr, forum) }

        val fid = "f-${item.id}"
        if (known.any { it.finding.id == fid }) return Judged.Drop(item.id, DropReason.REPEAT)
        val followed = c.source?.takeIf { it.picked && fit.hits.isEmpty() }?.title
        val lead = related.firstNotNullOfOrNull { t -> leadSentence(item.summary.orEmpty(), t.finding.keep, today) }
        val base = Finding(
            id = fid, kind = kindOf(c, topic, item.title), title = item.title, what = "", topicId = topic?.id, url = item.url,
            publishedAt = item.publishedAt, foundAt = now, language = item.language, seconds = item.seconds,
            trust = tr.level, confirms = 1, relevance = fit.relevance)
        val card = CardRules.card(base, listOf(item.summary.orEmpty()), topic, fit.hits, today, followed, lead)
        val finding = card.copy(importance = Weigh.importance(card, today))
        val source = FindingSource(
            id = "s-${item.id}", findingId = fid, position = 0, sourceId = c.source?.id, url = item.url, canonicalUrl = item.canonicalUrl,
            title = item.title, site = site, publishedAt = item.publishedAt, role = SourceRole.MAIN, trust = tr.level, trustWhy = tr.why,
            excerpt = item.summary.orEmpty())
        return Judged.New(finding, source)
    }

    /** The topic that fits best, with its fit. An item of no topic is listed only when I picked its source. */
    private fun fit(c: Candidate, now: Long): Pair<Topic?, Fit> {
        val picked = c.source?.picked == true
        val blocked = c.source?.myRule == SourceRule.BLOCK
        if (c.item.title.isBlank()) return null to Fit(0.0, DropReason.EMPTY, emptyList())
        if (blocked) return null to Fit(0.0, DropReason.BLOCKED, emptyList())
        if (c.topics.isEmpty()) return null to if (picked) Fit(0.30, null, emptyList()) else Fit(0.0, DropReason.OFF_TOPIC, emptyList())
        val fits = c.topics.map { t ->
            t to Fits.of(c.item, t.title, t.plan, now, ownSearch = t.id in c.ownSearch, picked = picked, maxAgeDays = maxAgeDays(c, t))
        }
        return fits.filter { it.second.drop == null }.maxByOrNull { it.second.relevance } ?: fits.first()
    }

    /** News and talk 14 days; a source's API 60; open opportunities no limit. On a topic's first look, news may be 30 days old. */
    private fun maxAgeDays(c: Candidate, t: Topic): Int = when {
        t.kind == TopicKind.OPPORTUNITY -> OPEN_DAYS
        t.lastCheckedAt == null -> FIRST_LOOK_DAYS
        c.source?.kind == SourceKind.API -> 60
        else -> 14
    }

    private fun kindOf(c: Candidate, topic: Topic?, title: String): FindingKind = when {
        topic?.kind == TopicKind.OPPORTUNITY -> FindingKind.OPPORTUNITY
        c.source?.kind == SourceKind.YOUTUBE -> FindingKind.VIDEO
        c.source?.kind == SourceKind.PODCAST -> FindingKind.EPISODE
        c.source?.kind == SourceKind.FORUM -> FindingKind.DISCUSSION
        VERSION.containsMatchIn(title) || RELEASE_WORDS.containsMatchIn(title) -> FindingKind.RELEASE
        else -> FindingKind.NEWS
    }

    /** A forum thread joins as DISCUSSION and confirms nothing; any other source confirms the finding and may raise its trust. */
    private fun join(t: Told, c: Candidate, site: String, tr: Trust, forum: Boolean): Judged.Joins {
        val source = FindingSource(
            id = "s-${c.item.id}", findingId = t.finding.id, position = t.sources.size, sourceId = c.source?.id, url = c.item.url,
            canonicalUrl = c.item.canonicalUrl, title = c.item.title, site = site, publishedAt = c.item.publishedAt,
            role = if (forum) SourceRole.DISCUSSION else SourceRole.CONFIRMS, trust = tr.level, trustWhy = tr.why, excerpt = c.item.summary.orEmpty())
        return if (forum) Judged.Joins(t.finding.id, source, t.finding.confirms, t.finding.trust)
        else Judged.Joins(t.finding.id, source, t.finding.confirms + 1, maxOf(t.finding.trust, tr.level))
    }

    /**
     * Every number and date of the item is already in the finding's keep. Names need at least one. Names are read per part (title, summary),
     * since the title's first word is capitalised for no reason and is not a name.
     */
    private fun keepCovers(parts: List<String>, keep: KeyFacts, today: LocalDate): Boolean {
        val text = parts.joinToString(" ")
        val numbers = Facts.numbers(text).all { it in keep.numbers }
        val dates = Facts.dates(text, today).all { it.toString() in keep.dates }
        val names = parts.flatMap { Facts.names(it) }.let { it.isEmpty() || it.any { n -> n in keep.names } }
        return numbers && dates && names
    }

    /** The first sentence with a number, date or name the earlier finding does not have. */
    private fun leadSentence(summary: String, keep: KeyFacts, today: LocalDate): String? = Words.sentences(summary).firstOrNull { s ->
        val facts = Facts.of(s, today)
        (facts.numbers - keep.numbers.toSet()).isNotEmpty() || (facts.dates - keep.dates.toSet()).isNotEmpty() || (facts.names - keep.names.toSet()).isNotEmpty()
    }

    private fun sharesWord(a: String, b: String): Boolean = sharedTitleWords(a, b) >= 1

    private fun sharedTitleWords(a: String, b: String): Int =
        (Words.of(SameStory.headline(a)).toSet() intersect Words.of(SameStory.headline(b)).toSet()).size

    /**
     * The line a digest shows for a topic with nothing new: "Nothing new since Thursday.", or "Nothing yet. Checked this morning.".
     * Null when something was found at or after the last check.
     */
    fun newsLine(lastFoundAt: Long?, lastCheckedAt: Long?, now: Long, zone: ZoneId): String? {
        val checked = lastCheckedAt ?: return null
        if (lastFoundAt == null) return "Nothing yet. Checked ${checkedWhen(checked, now, zone)}."
        if (lastFoundAt >= checked) return null
        val day = Instant.ofEpochMilli(lastFoundAt).atZone(zone).dayOfWeek
        return "Nothing new since ${day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}."
    }

    private fun checkedWhen(checked: Long, now: Long, zone: ZoneId): String {
        val at = Instant.ofEpochMilli(checked).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val day = at.toLocalDate()
        return when {
            day == today -> when {
                at.hour < 12 -> "this morning"
                at.hour < 17 -> "this afternoon"
                else -> "this evening"
            }
            day == today.minusDays(1) -> "yesterday"
            else -> "on ${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
        }
    }
}
