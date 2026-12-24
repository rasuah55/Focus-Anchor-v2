package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Words

/** How well an item fits a topic. drop = why it isn't a finding, or null when it is one. hits = the plan's words it matched, for "why it's here". */
data class Fit(val relevance: Double, val drop: DropReason?, val hits: List<String>)

object Fits {
    const val KEEP_FROM = 0.45

    /**
     * ownSearch = the item came from this topic's own search, not from a feed. picked = from a source I chose, which is always listed.
     * An item in another language is measured by the plan's searches in that language, since must and may are English. One of their words is enough.
     * maxAgeDays depends on the kind: news and talk 14, releases 30, papers, repositories and apps 60.
     */
    fun of(item: Item, title: String, plan: TopicPlan, now: Long, ownSearch: Boolean, picked: Boolean = false, blocked: Boolean = false, maxAgeDays: Int = 14): Fit {
        if (item.title.isBlank()) return Fit(0.0, DropReason.EMPTY, emptyList())
        if (blocked) return Fit(0.0, DropReason.BLOCKED, emptyList())
        if (item.publishedAt != null && now - item.publishedAt > maxAgeDays * DAY_MS) return Fit(0.0, DropReason.OLD, emptyList())
        val head = Words.all(item.title).toSet(); val whole = head + Words.all(item.summary.orEmpty())
        val terms = (plan.must + plan.may).distinct()
        val inTitle = terms.filter { Words.has(head, it) }; val inText = terms.filter { it !in inTitle && Words.has(whole, it) }
        val theirs = plan.queries.filter { it.language == item.language }.flatMap { Words.of(it.text) }
        val foreignHit = item.language != "en" && (theirs.isEmpty() || theirs.any { it in whole })
        val offTopic = plan.not.any { Words.has(head, it) } || (plan.must.isNotEmpty() && !foreignHit && plan.must.none { it in inTitle || it in inText })
        val nameHit = Words.of(title).toSet().let { it.isNotEmpty() && (it intersect head).size >= minOf(2, it.size) }
        val score = ((if (ownSearch) 0.35 else 0.30) + 0.30 * minOf(1.0, inTitle.size / 2.0) + 0.15 * minOf(1.0, inText.size / 3.0) + (if (nameHit) 0.20 else 0.0)).coerceIn(if (foreignHit) KEEP_FROM else 0.0, 1.0)
        val drop = if (picked) null else if (offTopic || score < KEEP_FROM - 1e-9) DropReason.OFF_TOPIC else null
        return Fit(if (picked) maxOf(score, 0.30) else score, drop, inTitle + inText)
    }
}
