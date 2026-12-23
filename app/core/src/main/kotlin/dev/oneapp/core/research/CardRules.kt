package dev.oneapp.core.research

import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.CardDraft
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import java.time.LocalDate

/** The rules' card (05-rules.md, 6), and the checks that AI's card must pass (06-ai.md). */
object CardRules {
    private const val COULD_NOT_FIND = "I couldn't find this on the page any more."
    private const val WHAT_WORDS = 45
    private const val WHY_WORDS = 25
    private const val UNCLEAR_WORDS = 20
    private const val BODY_WORDS = 180
    private const val TITLE_CHARS = 90
    private const val WEIGHT_MOVE = 0.15

    /**
     * Fills what, whyMe, unclear, body, facts and keep from the texts of the item. Always made, so every finding has a card.
     * hits = the plan's words it matched. followed = the name of a source I picked, when nothing else says why it is here.
     * lead = a sentence that must come first, such as one with a number the earlier story didn't have.
     * helps = the name of a project this could help, if any: the kind's last sentence depends on it.
     * For a money topic, the advice in the texts is left out first.
     */
    fun card(
        f: Finding, texts: List<String>, topic: Topic?, hits: List<String>, today: LocalDate,
        followed: String? = null, lead: String? = null, helps: String? = null,
    ): Finding {
        val money = topic != null && KindLines.isMoney(topic.plan, topic.title)
        val raw = texts.filter { it.isNotBlank() }.joinToString(" ")
        val joined = if (money) KindLines.noAdvice(raw) else raw
        val topicWords = listOfNotNull(topic?.title) + hits
        val top = if (joined.isBlank()) emptyList() else Shorten.keySentences(joined, 2, f.title, topicWords, today)
        val base = (listOfNotNull(lead?.takeIf { it.isNotBlank() }) + top).distinct().take(2).joinToString(" ").ifBlank { f.title }
        val what = listOfNotNull(base, kindLine(f, joined, helps)).joinToString(" ")
        val quotes = if (joined.isBlank()) emptyList() else Shorten.keySentences(joined, 5, f.title, topicWords, today)
        val facts = quotes.filter { s -> Facts.numbers(s).isNotEmpty() || Facts.dates(s, today).isNotEmpty() }
            .map { s -> Fact(text = s, source = texts.indexOfFirst { it.contains(s) }.coerceAtLeast(0) + 1, quote = s) }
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

    /**
     * AI's card, when every check passes; otherwise the rules' card. The facts are the ones whose quote is in the source they name (numbered from 1).
     * A card left with no fact keeps the rules'. A number or date in what or title that no source has makes that field the rules' one.
     * Length limits cut at a sentence. weight moves the importance by at most 0.15, up or down.
     */
    fun checked(draft: CardDraft, rules: Finding, texts: List<String>, today: LocalDate): Finding {
        val facts = draft.facts.filter { valid(it.source, it.quote, texts) }.map { Fact(it.text, it.source, it.quote, it.guess) }
        if (facts.isEmpty()) return rules
        val all = texts.joinToString(" ")
        fun holds(s: String) = Facts.numbers(s).all { all.contains(it) } && Facts.dates(s, today).all { it in Facts.dates(all, today) }
        val what = draft.what.takeIf(::holds)?.let { within(it, WHAT_WORDS) } ?: rules.what
        val title = draft.title.takeIf { holds(it) && it.length <= TITLE_CHARS } ?: rules.title
        val whyMe = within(draft.whyMe, WHY_WORDS) ?: rules.whyMe
        val unclear = draft.unclear?.let { within(it, UNCLEAR_WORDS) } ?: rules.unclear
        val body = if (Words.all(draft.body).size <= BODY_WORDS) draft.body else within(draft.body, BODY_WORDS) ?: rules.body
        val importance = (rules.importance + draft.weight.coerceIn(-WEIGHT_MOVE, WEIGHT_MOVE)).coerceIn(0.0, 1.0)
        return rules.copy(
            title = title, what = what, whyMe = whyMe, unclear = unclear, body = body, facts = facts,
            keep = keepOf(what, rules, today), importance = importance, by = WroteBy.AI,
        )
    }

    /** After a second report: the quotes alone, each checked against its source. No fact left: a line that says so. */
    fun quotesOnly(f: Finding, texts: List<String>): Finding {
        val facts = f.facts.filter { valid(it.source, it.quote, texts) }
        val what = facts.take(2).joinToString(" ") { it.quote }.ifBlank { COULD_NOT_FIND }
        return f.copy(what = what, body = facts.joinToString("\n\n") { "> ${it.quote}" }, facts = facts)
    }

    /** The last sentence of a card of some kinds; null for the others, and for a phone when there is no text to read a price from. */
    private fun kindLine(f: Finding, text: String, helps: String?): String? = when (f.kind) {
        FindingKind.RELEASE -> KindLines.release(helps)
        FindingKind.PAPER -> KindLines.technique(f.confirms, helps)
        FindingKind.PHONE -> text.takeIf { it.isNotBlank() }?.let { KindLines.phonePrice(it) }
        else -> null
    }

    /** Its quote is in the source it names. Source numbers start at 1. */
    private fun valid(source: Int, quote: String, texts: List<String>): Boolean =
        source in 1..texts.size && AiRequest.quoted(quote, texts[source - 1])

    /** The leading sentences of a text that fit in the word limit; null when even the first one doesn't, or the text is blank. */
    private fun within(text: String, words: Int): String? {
        val kept = mutableListOf<String>()
        var count = 0
        for (sentence in Words.sentences(text)) {
            val n = Words.all(sentence).size
            if (count + n > words) break
            kept += sentence
            count += n
        }
        return kept.joinToString(" ").takeIf { it.isNotBlank() }
    }

    /** What survives shortening: the numbers, dates and names of the card's words, and its deadline. */
    private fun keepOf(what: String, f: Finding, today: LocalDate): KeyFacts {
        val keep = Facts.of(what, today)
        return keep.copy(dates = (keep.dates + listOfNotNull(f.deadline)).distinct())
    }
}
