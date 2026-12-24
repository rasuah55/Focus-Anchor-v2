package dev.oneapp.core.opps

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.text.Words

/** One complaint. author is null for a web result, which cannot be told apart from other people, so it never counts as one. */
data class Complaint(val author: String?, val text: String, val url: String, val at: Long)

/** A gap: complaints from at least three different people about one thing. people = the distinct authors, as given (salted ids, never names). */
data class Gap(val title: String, val complaints: List<Complaint>, val people: List<String>)

/** Groups complaints of the last 90 days into gaps. Rules only. */
object Gaps {
    private const val WINDOW_DAYS = 90L
    private const val MIN_PEOPLE = 3
    private const val SHARED_WORDS = 2
    private val COMPLAINT = Regex(
        """(?i)\b(i wish (there (was|were)|i could)|is there (an?|any) (app|tool|site|way|software)|why (is|are) there no|why can'?t (i|you)|""" +
            """someone should (build|make)|i'?d (gladly |happily )?pay for|(looking for|need) an? (app|tool) (that|to|which)|there'?s no (good )?way to|""" +
            """please add|feature request|frustrat\w+|so annoying|still (no|not possible))\b""",
    )
    private val OWN_PRODUCT = Regex("""(?i)\bI built\b|check out my""")

    /** [today] is the time now, in milliseconds. [terms] are the topic's plan words: a complaint must hold one. Oldest first. */
    fun group(complaints: List<Complaint>, terms: List<String>, today: Long): List<Gap> {
        val from = today - WINDOW_DAYS * DAY_MS
        val termWords = terms.flatMap(Words::of).toSet()
        val groups = mutableListOf<Pair<String, MutableList<Pair<Complaint, String>>>>()
        complaints.filter { it.at in from..today && !OWN_PRODUCT.containsMatchIn(it.text) }.sortedBy { it.at }.forEach { c ->
            val sentence = Words.sentences(c.text).firstOrNull { s ->
                COMPLAINT.containsMatchIn(s.replace('’', '\'')) && terms.any { Words.has(Words.of(s).toSet(), it) }
            }
                ?: return@forEach
            val words = Words.of(sentence).toSet() - termWords
            val group = groups.firstOrNull { (first, _) -> (Words.of(first).toSet() - termWords).intersect(words).size >= SHARED_WORDS }
            if (group != null) group.second += c to sentence else groups += sentence to mutableListOf(c to sentence)
        }
        return groups.mapNotNull { (_, items) ->
            val people = items.mapNotNull { it.first.author }.distinct()
            if (people.size < MIN_PEOPLE) return@mapNotNull null
            // The quote is the complaining sentence, and the same one found twice is one.
            val quotes = items.map { (c, sentence) -> c.copy(text = sentence) }.distinct()
            Gap(title = items.minBy { it.second.length }.second, complaints = quotes, people = people)
        }
    }
}
