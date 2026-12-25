package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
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
    private val TALK_HOSTS = setOf("news.ycombinator.com", "bsky.app", "lobste.rs")
    private val PAPER_HOSTS = setOf("arxiv.org", "doi.org")
    private val APP_HOSTS = setOf("apt.izzysoft.de", "f-droid.org", "apps.apple.com", "play.google.com")
    private val VERSION = Regex("""(?i)\bv\d+(?:\.\d+)*\b|\b\d+\.\d+\.\d+\b""")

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
        val tr = Trust.ofItsOwn(c.source) ?: trust(site, c.source?.kind)
        val forum = c.source?.kind == SourceKind.FORUM
        val (topic, fit, others) = fit(c, site, now)
        fit.drop?.let { return Judged.Drop(item.id, it) }

        // The same page again, from another topic or another night, is not a second source.
        if (known.any { t -> t.sources.any { it.canonicalUrl == item.canonicalUrl } }) return Judged.Drop(item.id, DropReason.REPEAT)
        val story = Story(item.title, item.canonicalUrl, site, item.publishedAt ?: item.seenAt)
        val sameStory = known.firstOrNull { t ->
            now - t.finding.foundAt <= SAME_STORY_DAYS * DAY_MS && sharesWord(item.title, t.finding.title) &&
                SameStory.same(story, Story(t.finding.title, t.sources.firstOrNull()?.canonicalUrl.orEmpty(), t.sources.firstOrNull()?.site.orEmpty(), t.finding.foundAt))
        }
        if (sameStory != null) return join(sameStory, c, site, tr, forum)

        val related = known.filter { now - it.finding.foundAt <= JOIN_DAYS * DAY_MS && sharedTitleWords(item.title, it.finding.title) >= SHARED_TITLE_WORDS }
        val told = keepOf(related)
        val parts = listOfNotNull(item.title, item.summary)
        if (related.isNotEmpty() && covered(parts, told, today)) return join(related.first(), c, site, tr, forum)

        val fid = Ids.from("finding|${item.canonicalUrl}")
        if (known.any { it.finding.id == fid }) return Judged.Drop(item.id, DropReason.REPEAT)
        val followed = c.source?.takeIf { it.picked && fit.hits.isEmpty() }?.title
        val lead = if (related.isEmpty()) null else firstUntold(parts.reversed(), told, today)
        val base = Finding(
            id = fid, kind = kindOf(c, topic, item.title), title = item.title, what = "", topicId = topic?.id, url = item.url,
            publishedAt = item.publishedAt, foundAt = now, language = item.language, seconds = item.seconds,
            trust = tr.level, confirms = 1, relevance = fit.relevance)
        val card = CardRules.card(base, listOf(item.summary.orEmpty()), topic, fit.hits, today, followed, lead)
        val whyMe = if (others.isEmpty()) card.whyMe else listOfNotNull(card.whyMe, "Also fits ${others.joinToString(", ") { it.title }}.").joinToString(" ")
        val finding = card.copy(whyMe = whyMe, importance = Weigh.importance(card, today))
        return Judged.New(finding, sourceRow(c, fid, 0, site, tr, SourceRole.MAIN))
    }

    private data class Best(val topic: Topic?, val fit: Fit, val others: List<Topic>)

    /** The topic that fits best, with its fit and the others that fit too. An item of no topic is listed only when I picked its source. */
    private fun fit(c: Candidate, site: String, now: Long): Best {
        fun dropped(why: DropReason) = Best(null, Fit(0.0, why, emptyList()), emptyList())
        val picked = c.source?.picked == true
        if (c.item.title.isBlank()) return dropped(DropReason.EMPTY)
        if (c.source?.myRule == SourceRule.BLOCK) return dropped(DropReason.BLOCKED)
        if (c.topics.isEmpty()) return if (picked) Best(null, Fit(0.30, null, emptyList()), emptyList()) else dropped(DropReason.OFF_TOPIC)
        val fits = c.topics.map { t -> t to fitFor(c, t, site, picked, now) }
        val good = fits.filter { it.second.drop == null }.sortedByDescending { it.second.relevance }
        val best = good.firstOrNull() ?: fits.first()
        return Best(best.first, best.second, good.drop(1).map { it.first })
    }

    private fun fitFor(c: Candidate, t: Topic, site: String, picked: Boolean, now: Long): Fit {
        fun within(domains: List<String>) = domains.any { d -> Trust.bare(d).let { site == it || site.endsWith(".$it") } }
        if (within(t.plan.sitesNot)) return Fit(0.0, DropReason.BLOCKED, emptyList())
        if (t.plan.sitesOnly.isNotEmpty() && !within(t.plan.sitesOnly)) return Fit(0.0, DropReason.OFF_TOPIC, emptyList())
        val age = maxAgeDays(kindOf(c, t, c.item.title), t)
        return Fits.of(c.item, t.title, t.plan, now, ownSearch = t.id in c.ownSearch, picked = picked, maxAgeDays = age)
    }

    /** News and talk 14 days, releases 30, papers, repositories and apps 60; open opportunities no limit. A topic that never found anything takes news of 30 days. */
    private fun maxAgeDays(kind: FindingKind, t: Topic): Int = when (kind) {
        FindingKind.OPPORTUNITY -> OPEN_DAYS
        FindingKind.RELEASE, FindingKind.PHONE -> 30
        FindingKind.PAPER, FindingKind.REPO, FindingKind.APP -> 60
        FindingKind.NEWS -> if (t.lastFoundAt == null) FIRST_LOOK_DAYS else 14
        else -> 14
    }

    /** By where it came from: first what the source is, then what the address is, then what the title says. */
    private fun kindOf(c: Candidate, topic: Topic?, title: String): FindingKind {
        val address = c.item.url.substringAfter("://").removePrefix("www.")
        val host = address.substringBefore('/')
        return when {
            topic?.kind == TopicKind.OPPORTUNITY -> FindingKind.OPPORTUNITY
            c.source?.kind == SourceKind.NEWSLETTER -> FindingKind.ISSUE_ITEM
            c.source?.kind == SourceKind.YOUTUBE || host == "youtube.com" || host == "youtu.be" -> FindingKind.VIDEO
            c.source?.kind == SourceKind.PODCAST || host == "podcasts.apple.com" -> FindingKind.EPISODE
            c.source?.kind == SourceKind.FORUM || host in TALK_HOSTS -> FindingKind.DISCUSSION
            host in PAPER_HOSTS -> FindingKind.PAPER
            host in APP_HOSTS -> FindingKind.APP
            host == "github.com" && address.substringBefore('?').trimEnd('/').count { it == '/' } == 2 -> FindingKind.REPO
            topic != null && KindLines.aboutPhones(topic.title) && KindLines.isPhone(title) -> FindingKind.PHONE
            // A new version of software or a model: only where the topic is about such things, never for money, never for a decimal alone.
            topic != null && KindLines.isTech(topic) && announces(title) -> FindingKind.RELEASE
            else -> FindingKind.NEWS
        }
    }

    /** The title speaks of a release or a marked version. */
    internal fun announces(title: String): Boolean = VERSION.containsMatchIn(title) || RELEASE_WORDS.containsMatchIn(title)

    private fun sourceRow(c: Candidate, findingId: String, position: Int, site: String, tr: Trust, role: SourceRole) = FindingSource(
        id = Ids.from("source|$findingId|${c.item.canonicalUrl}"), findingId = findingId, position = position, sourceId = c.source?.id,
        url = c.item.url, canonicalUrl = c.item.canonicalUrl, title = c.item.title, site = site, publishedAt = c.item.publishedAt,
        role = role, trust = tr.level, trustWhy = tr.why, excerpt = c.item.summary.orEmpty())

    /** A forum thread joins as DISCUSSION and confirms nothing; a site the finding doesn't have yet confirms it and may raise its trust. */
    private fun join(t: Told, c: Candidate, site: String, tr: Trust, forum: Boolean): Judged.Joins {
        val role = if (forum) SourceRole.DISCUSSION else SourceRole.CONFIRMS
        val source = sourceRow(c, t.finding.id, t.sources.size, site, tr, role)
        if (forum) return Judged.Joins(t.finding.id, source, t.finding.confirms, t.finding.trust)
        val another = t.sources.none { it.role != SourceRole.DISCUSSION && it.site == site }
        return Judged.Joins(t.finding.id, source, t.finding.confirms + if (another) 1 else 0, maxOf(t.finding.trust, tr.level))
    }

    private fun keepOf(related: List<Told>) = KeyFacts(
        dates = related.flatMap { it.finding.keep.dates }, numbers = related.flatMap { it.finding.keep.numbers }, names = related.flatMap { it.finding.keep.names })

    /** The item has at least one number, date or name, and every one of them was told. Read per part, so a title's end and a summary's start stay apart. */
    private fun covered(parts: List<String>, told: KeyFacts, today: LocalDate): Boolean {
        val numbers = parts.flatMap { Facts.numbers(it) }
        val dates = parts.flatMap { Facts.dates(it, today) }.map { it.toString() }
        val names = parts.flatMap { Facts.names(it) }
        return (numbers.size + dates.size + names.size > 0) && told.numbers.containsAll(numbers) && told.dates.containsAll(dates) && told.names.containsAll(names)
    }

    /** The first sentence with a number, date or name that wasn't told. */
    private fun firstUntold(texts: List<String>, told: KeyFacts, today: LocalDate): String? = texts.flatMap { Words.sentences(it) }.firstOrNull { s ->
        Facts.numbers(s).any { it !in told.numbers } || Facts.dates(s, today).any { it.toString() !in told.dates } || Facts.names(s).any { it !in told.names }
    }

    private fun sharesWord(a: String, b: String): Boolean = sharedTitleWords(a, b) >= 1

    private fun sharedTitleWords(a: String, b: String): Int =
        (Words.of(SameStory.headline(a)).toSet() intersect Words.of(SameStory.headline(b)).toSet()).size

    /**
     * The line a digest shows for a topic with nothing new: "Nothing new since Thursday." (a date from a week back), or "Nothing yet. Checked this morning.".
     * Null when something was found at or after the last check.
     */
    fun newsLine(lastFoundAt: Long?, lastCheckedAt: Long?, now: Long, zone: ZoneId): String? {
        val checked = lastCheckedAt ?: return null
        if (lastFoundAt == null) return "Nothing yet. Checked ${checkedWhen(checked, now, zone)}."
        if (lastFoundAt >= checked) return null
        val found = Instant.ofEpochMilli(lastFoundAt).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val since = when {
            found == today -> checkedWhen(lastFoundAt, now, zone)
            found > today.minusDays(7) -> found.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            else -> "${found.dayOfMonth} ${found.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}" + if (found.year == today.year) "" else " ${found.year}"
        }
        return "Nothing new since $since."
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
