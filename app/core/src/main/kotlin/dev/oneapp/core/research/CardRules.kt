package dev.oneapp.core.research

import dev.oneapp.core.ai.CardDraft
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Facts
import java.time.LocalDate

/** The rules' card (05-rules.md, 6) and the checks every AI card has to pass (06-ai.md). */
object CardRules {
    private const val MAX_WEIGHT = 0.15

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

    /**
     * What an AI card may keep. A quote that isn't in the texts drops its fact; a number or date in what, title or unclear that isn't in the texts
     * falls back to the rules' version of that field; the weight moves importance by at most 0.15. A card left with no fact at all keeps the rules' card.
     */
    fun checked(draft: CardDraft, rules: Finding, texts: List<String>, today: LocalDate): Finding {
        val haystack = texts.map(::squash)
        val proven = draft.facts.filter { fd -> fd.source in texts.indices && squash(fd.quote).let { q -> q.isNotEmpty() && haystack.any { it.contains(q) } } }
        if (proven.isEmpty() && rules.facts.isNotEmpty()) return rules
        val joined = texts.joinToString(" ")
        val known = squash(joined)
        val textDates = Facts.dates(joined, today).toSet()
        fun fits(field: String): Boolean = Facts.numbers(field).all { known.contains(squash(it)) } && textDates.containsAll(Facts.dates(field, today))
        fun pick(field: String, fallback: String): String = if (fits(field)) field else fallback
        val what = pick(draft.what, rules.what)
        val title = pick(draft.title, rules.title)
        val unclear = draft.unclear?.let { if (fits(it)) it else rules.unclear }
        return rules.copy(
            title = title, what = what, whyMe = draft.whyMe.ifBlank { rules.whyMe }, unclear = unclear, body = draft.body.ifBlank { rules.body },
            facts = proven.map { Fact(text = it.text, source = it.source, quote = it.quote, guess = it.guess) }, keep = keepOf(what, rules, today),
            importance = (rules.importance + draft.weight.coerceIn(-MAX_WEIGHT, MAX_WEIGHT)).coerceIn(0.0, 1.0), by = WroteBy.AI)
    }

    /** What survives shortening: the numbers, dates and names of the card's words, and its deadline. */
    private fun keepOf(what: String, f: Finding, today: LocalDate): KeyFacts {
        val keep = Facts.of(what, today)
        return keep.copy(dates = (keep.dates + listOfNotNull(f.deadline)).distinct())
    }

    private fun squash(text: String): String = text.replace(Regex("\\s+"), " ").trim().lowercase()
}
