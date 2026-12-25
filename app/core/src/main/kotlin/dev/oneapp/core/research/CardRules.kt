package dev.oneapp.core.research

import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.CardDraft
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import dev.oneapp.core.text.Urls
import dev.oneapp.core.research.search.AppPrice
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
        val store = f.url?.let { Urls.site(it) } == "apps.apple.com"
        val read = if (store) AppPrice.without(raw) else raw
        val joined = if (money) KindLines.noAdvice(read) else read
        val topicWords = listOfNotNull(topic?.title) + hits
        val top = if (joined.isBlank()) emptyList() else Shorten.keySentences(joined, 2, f.title, topicWords, today)
        val base = (listOfNotNull(lead?.takeIf { it.isNotBlank() }) + top).distinct().take(2).joinToString(" ").ifBlank { f.title }
        // A topic that watches a project helps that project, when nothing closer was named.
        val project = helps ?: topic?.takeIf { it.kind == TopicKind.PROJECT_WATCH && hits.isNotEmpty() }?.title?.removePrefix("For ")
        val last = if (store) KindLines.app(AppPrice.of(raw), android = false, ios = true) else kindLine(f, f.confirms, joined, project)
        val what = listOfNotNull(base, last).joinToString(" ")
        val quotes = if (joined.isBlank()) emptyList() else Shorten.keySentences(joined, 5, f.title, topicWords, today)
        val facts = quotes.filter { s -> Facts.numbers(s).isNotEmpty() || Facts.dates(s, today).isNotEmpty() }
            .map { s -> Fact(text = s, source = texts.indexOfFirst { it.contains(s) }.coerceAtLeast(0), quote = s) }
        val whyMe = when {
            topic?.kind == TopicKind.PROJECT_WATCH && hits.isNotEmpty() -> "Could help ${topic.title.removePrefix("For ")}: mentions ${hits.take(3).joinToString(", ")}."
            topic != null && hits.isNotEmpty() -> "Fits ${topic.title}: ${hits.take(3).joinToString(", ")}."
            followed != null -> "From $followed, which you follow."
            else -> null
        }
        val unclear = when {
            f.confirms == 1 && f.trust < 4 -> "Only one source so far."
            joined.isBlank() -> "Only the title could be read."
            else -> null
        }
        val title = if (money) KindLines.title(f.title, site(f), topic!!.title) else f.title
        return f.copy(title = title, what = what, whyMe = whyMe, unclear = unclear, body = quotes.joinToString("\n\n") { "> $it" }, facts = facts,
            keep = keepOf(what, f, today))
    }

    /**
     * AI's card, when every check passes; otherwise the rules' card. The facts are the ones whose quote is in the source they name (the draft numbers from 1, a kept fact from 0).
     * A card left with no fact keeps the rules'. A number or date in what or title that no source has makes that field the rules' one.
     * Length limits cut at a sentence. weight moves the importance by at most 0.15, up or down, and is kept as aiWeight.
     * topic and helps as for [card]: the kind's last sentence ends AI's what too, and a money topic's card loses any advice.
     */
    fun checked(draft: CardDraft, rules: Finding, texts: List<String>, today: LocalDate, topic: Topic? = null, helps: String? = null): Finding {
        val money = topic != null && KindLines.isMoney(topic.plan, topic.title)
        fun clean(s: String) = if (money) KindLines.noAdvice(s) else s
        val facts = draft.facts.filter { valid(it.source - 1, it.quote, texts) && clean(it.text).isNotBlank() }
            .map { Fact(clean(it.text), it.source - 1, it.quote, it.guess) }
        if (facts.isEmpty()) return rules
        val all = texts.joinToString(" ")
        val store = rules.url?.let { Urls.site(it) } == "apps.apple.com"
        fun holds(s: String) = Facts.numbers(s).all { all.contains(it) } && Facts.dates(s, today).all { it in Facts.dates(all, today) }
        val project = helps ?: topic?.takeIf { it.kind == TopicKind.PROJECT_WATCH && rules.whyMe != null }?.title?.removePrefix("For ")
        val what = draft.what.takeIf(::holds)?.let { within(clean(it), WHAT_WORDS) }
            ?.let { listOfNotNull(it, if (store) KindLines.app(AppPrice.of(all), android = false, ios = true) else
                kindLine(rules, rules.confirms, clean(all), project)).joinToString(" ") } ?: rules.what
        val title = draft.title.takeIf { holds(it) && it.length <= TITLE_CHARS }?.let { if (money) KindLines.title(it, site(rules), topic!!.title) else it }
            ?: rules.title
        val whyMe = within(clean(draft.whyMe), WHY_WORDS) ?: rules.whyMe
        val unclear = draft.unclear?.let { within(clean(it), UNCLEAR_WORDS) } ?: rules.unclear
        // Cleaned paragraph by paragraph, so the paragraphs stay.
        val written = draft.body.split("\n\n").map(::clean).filter { it.isNotBlank() }.joinToString("\n\n")
        val body = if (written.isNotBlank() && Words.all(written).size <= BODY_WORDS) written else within(written, BODY_WORDS) ?: rules.body
        val aiWeight = draft.weight.coerceIn(-WEIGHT_MOVE, WEIGHT_MOVE)
        return rules.copy(
            title = title, what = what, whyMe = whyMe, unclear = unclear, body = body, facts = facts, keep = keepOf(what, rules, today),
            aiWeight = aiWeight, importance = (rules.importance + aiWeight).coerceIn(0.0, 1.0), by = WroteBy.AI,
        )
    }

    /** After a second report: the quotes alone, each checked against its source. No fact left: a line that says so. */
    fun quotesOnly(f: Finding, texts: List<String>): Finding {
        val facts = f.facts.filter { valid(it.source, it.quote, texts) }
        val what = facts.take(2).joinToString(" ") { it.quote }.ifBlank { COULD_NOT_FIND }
        return f.copy(what = what, body = facts.joinToString("\n\n") { "> ${it.quote}" }, facts = facts)
    }

    /** The last sentence of a card of some kinds; null for the others, and for a phone when there is neither a text nor a price in the title. */
    private fun kindLine(f: Finding, confirms: Int, text: String, helps: String?): String? = when (f.kind) {
        FindingKind.RELEASE -> KindLines.release(helps)
        FindingKind.PAPER -> KindLines.technique(confirms, helps)
        FindingKind.PHONE -> KindLines.phonePrice("${f.title}. $text").takeIf { text.isNotBlank() || it != KindLines.NO_PRICE }
        FindingKind.APP -> KindLines.appAt(f.url)
        // A release of something a project leans on stays news in a topic that isn't about tech, and still says what it could change.
        FindingKind.NEWS -> helps?.takeIf { Judge.announces(f.title) }?.let { KindLines.release(it) }
        else -> null
    }

    /** The host a finding is from, without "www.". */
    private fun site(f: Finding): String = f.url?.substringAfter("://")?.substringBefore('/')?.removePrefix("www.").orEmpty().ifEmpty { "a source" }

    /** Its quote is in the source it names, by position: from 0. */
    private fun valid(source: Int, quote: String, texts: List<String>): Boolean =
        source in texts.indices && AiRequest.quoted(quote, texts[source])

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
