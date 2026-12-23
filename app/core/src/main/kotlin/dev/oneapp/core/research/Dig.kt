package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Topic
import dev.oneapp.core.money.inrOf
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import kotlin.math.max

/** A proper dig: how many rounds, which queries, when to stop, what it costs, and which finding gets one by itself (R1.2, 05-rules 8). */
object Dig {
    private const val MAX_NEXT_QUERIES = 3
    private const val SEARCH_USD = 0.008
    private const val PAGE_FEE_USD = 0.02
    private val SETTLED_AFTER_MS = 7 * DAY_MS
    private val NOT_A_WORD = Regex("""[^\p{L}\p{M}\p{N}+#.%-]+|\.(?!\p{N})""")

    /** Round 1: the subject; the subject with its two heaviest words; the subject with "analysis". A question's third query is its own words. */
    fun roundOne(subject: String, heavy: List<String>, question: Boolean): List<String> {
        val third = if (question) questionWords(subject) else "$subject analysis"
        val said = Words.all(subject).toSet()
        val added = heavy.filter { Words.all(it).any { word -> word !in said } }.take(2)
        return listOf(subject, "$subject ${added.joinToString(" ")}", third).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    /** The question without its "what", "is", "the": whole words, since a search engine reads them. */
    private fun questionWords(question: String): String =
        question.split(NOT_A_WORD).filter { it.isNotEmpty() && Words.plain(it) !in Words.STOP }.joinToString(" ")

    /** The names and numbers seen most in the pages that no query has used yet, as the next round's queries. */
    fun nextQueries(pages: List<String>, asked: List<String>): List<String> {
        val askedLower = asked.map { it.lowercase() }
        val counts = LinkedHashMap<String, Int>()
        val spelling = HashMap<String, String>()
        pages.flatMap { page -> Facts.numbers(page) + Facts.names(page) }.forEach { term ->
            val key = term.lowercase()
            if (askedLower.none { it.contains(key) }) {
                counts[key] = (counts[key] ?: 0) + 1
                spelling.putIfAbsent(key, term)
            }
        }
        return counts.entries.sortedByDescending { it.value }.take(MAX_NEXT_QUERIES).map { spelling.getValue(it.key) }
    }

    /** Another round only when at least 2 facts of this round are new, and they are at least a tenth of it. */
    fun worthAnotherRound(seen: Set<String>, round: Set<String>): Boolean {
        val new = round.count { it !in seen }
        return new >= 2 && new * 10 >= round.size
    }

    /** Rough cost in rupees of a dig: 3 searches a round, the first [freeLeft] free, plus a fixed page fee. */
    fun roughInr(freeLeft: Int, rounds: Int, rate: Double, fee: Double, tax: Double): Double =
        inrOf(max(0, 3 * rounds - freeLeft) * SEARCH_USD + PAGE_FEE_USD, rate, fee, tax)

    /** The body of a topic's account: a heading with the subject, then each known text as its own paragraph. Empty when there is nothing. */
    fun account(subject: String, texts: List<String>): String {
        val paragraphs = texts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (paragraphs.isEmpty()) return ""
        return (listOf("# $subject") + paragraphs).joinToString("\n\n")
    }

    /**
     * The finding that gets a dig by itself: the most important one (0.6 or more) with something unclear, still wanted,
     * whose topic had no dig in the last 7 days.
     */
    fun byItself(findings: List<Finding>, topics: List<Topic>, now: Long): Finding? {
        val settled = topics.filter { topic -> topic.lastDigAt?.let { now - it >= SETTLED_AFTER_MS } != false }.map { it.id }.toSet()
        return findings
            .filter { it.state != FindingState.DISMISSED && it.reportedAt == null && it.deletedAt == null }
            .filter { it.importance >= Weigh.IMPORTANT && !it.unclear.isNullOrBlank() && it.topicId in settled }
            .maxByOrNull { it.importance }
    }
}
