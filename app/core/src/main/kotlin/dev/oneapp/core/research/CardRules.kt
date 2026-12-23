package dev.oneapp.core.research

import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Facts
import java.time.LocalDate

/** The rules' card (05-rules.md, 6). */
object CardRules {
    /**
     * Fills what, whyMe, unclear, body, facts and keep from the texts of the item. Always made, so every finding has a card.
     * hits = the plan's words it matched. followed = the name of a source I picked, when nothing else says why it is here.
     * lead = a sentence that must come first, such as one with a number the earlier story didn't have.
     */
    fun card(f: Finding, texts: List<String>, topic: Topic?, hits: List<String>, today: LocalDate, followed: String? = null, lead: String? = null): Finding {
        val joined = texts.filter { it.isNotBlank() }.joinToString(" ")
        val topicWords = listOfNotNull(topic?.title) + hits
        val top = if (joined.isBlank()) emptyList() else Shorten.keySentences(joined, 2, f.title, topicWords, today)
        val what = (listOfNotNull(lead?.takeIf { it.isNotBlank() }) + top).distinct().take(2).joinToString(" ").ifBlank { f.title }
        val quotes = if (joined.isBlank()) emptyList() else Shorten.keySentences(joined, 5, f.title, topicWords, today)
        val facts = quotes.filter { s -> Facts.numbers(s).isNotEmpty() || Facts.dates(s, today).isNotEmpty() }
            .map { s -> Fact(text = s, source = texts.indexOfFirst { it.contains(s) }.coerceAtLeast(0), quote = s) }
        val whyMe = when {
            topic?.kind == TopicKind.PROJECT_WATCH && hits.isNotEmpty() -> "Could help ${topic.title}: mentions ${hits.take(3).joinToString(", ")}."
            topic != null && hits.isNotEmpty() -> "Fits ${topic.title}: ${hits.take(3).joinToString(", ")}."
            followed != null -> "From $followed, which you follow."
            else -> null
        }
        val unclear = when {
            f.confirms == 1 && f.trust < 4 -> "Only one source so far."
            joined.isBlank() -> "Only the title could be read."
            else -> null
        }
        return f.copy(what = what, whyMe = whyMe, unclear = unclear, body = quotes.joinToString("\n\n") { "> $it" }, facts = facts, keep = keepOf(what, f, today))
    }

    /** What survives shortening: the numbers, dates and names of the card's words, and its deadline. */
    private fun keepOf(what: String, f: Finding, today: LocalDate): KeyFacts {
        val keep = Facts.of(what, today)
        return keep.copy(dates = (keep.dates + listOfNotNull(f.deadline)).distinct())
    }
}
