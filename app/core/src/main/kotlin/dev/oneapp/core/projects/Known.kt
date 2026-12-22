package dev.oneapp.core.projects

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Page
import dev.oneapp.core.text.Words

/** A finding or saved page that already covers a subject. matched = how many of the subject's words it has. */
data class KnownHit(val kind: Kind, val id: String, val title: String, val at: Long, val matched: Int)

/** What the app already knows about a subject, looked at before any new search is sent. */
object Known {
    private const val KEEP_DAYS = 30

    /** Findings found and pages fetched in the last 30 days, never dismissed ones, that share at least two of the subject's words (all of them, when it has one). Most words first, then newest. */
    fun known(subject: String, findings: List<Finding>, pages: List<Page>, now: Long): List<KnownHit> {
        val words = Words.of(subject).toSet()
        if (words.isEmpty()) return emptyList()
        val from = now - KEEP_DAYS * DAY_MS
        val need = minOf(2, words.size)
        val fromFindings = findings
            .filter { it.deletedAt == null && it.state != FindingState.DISMISSED && it.foundAt >= from }
            .map { KnownHit(Kind.FINDING, it.id, it.title, it.foundAt, matches(words, it.title, it.what)) }
        val fromPages = pages
            .filter { it.deletedAt == null && (it.fetchedAt ?: 0L) >= from }
            .map { KnownHit(Kind.PAGE, it.id, it.title.orEmpty(), it.fetchedAt ?: 0L, matches(words, it.title.orEmpty(), it.text.orEmpty())) }
        return (fromFindings + fromPages)
            .filter { it.matched >= need }
            .sortedWith(compareByDescending<KnownHit> { it.matched }.thenByDescending { it.at })
    }

    private fun matches(words: Set<String>, title: String, text: String): Int = (words intersect (Words.of(title) + Words.of(text)).toSet()).size
}
