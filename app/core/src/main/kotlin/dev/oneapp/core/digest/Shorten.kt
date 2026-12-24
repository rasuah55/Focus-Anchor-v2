package dev.oneapp.core.digest

import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.Form
import dev.oneapp.core.research.Weigh
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import java.time.LocalDate

/** Shortens by choosing sentences, never by rewriting them, so a "not" or a number can't get lost. */
object Shorten {
    private val FILLER = Regex("""(?i)\b(subscribe|sign up|newsletter|cookies?|read more|click here|follow us|advertisement|sponsored|all rights reserved)\b""")
    private val UNSPACED = Regex("""[\p{IsHan}\p{IsHiragana}\p{IsKatakana}]""")     // Japanese and Chinese: no spaces to count
    private val LEANS_BACK = setOf("he", "she", "it", "this", "that", "they", "these", "those", "but", "however", "also")

    /** The best sentences of a text, in their own order. */
    fun keySentences(text: String, count: Int, title: String = "", topicWords: List<String> = emptyList(), today: LocalDate): List<String> {
        val all = Words.sentences(text).filter { !FILLER.containsMatchIn(it) && (it.count { c -> c == ' ' } >= 3 || UNSPACED.findAll(it).count() >= 12) }
        if (all.size <= count) return all
        val head = Words.of(title).toSet(); val topic = topicWords.flatMap(Words::of).toSet()
        val scored = all.mapIndexed { i, s ->
            val words = Words.of(s).toSet(); val facts = Facts.of(s, today); val length = s.count { it == ' ' } + 1
            val score = 0.35 / (1 + i) + 0.25 * share(words, head) + 0.15 * share(words, topic) + (if (facts.numbers.isNotEmpty() || facts.dates.isNotEmpty()) 0.15 else 0.0) +
                (if (facts.names.isNotEmpty()) 0.10 else 0.0) - (if (length < 6 || length > 45) 0.20 else 0.0) - (if (Words.plain(s).substringBefore(' ') in LEANS_BACK) 0.15 else 0.0)
            i to score
        }
        return scored.sortedByDescending { it.second }.take(count).sortedBy { it.first }.map { all[it.first] }
    }

    /** What a card shows once it has gone unread: two short lines, or one. Every deadline, number and name of the card is still there or is added at the end. */
    fun line(f: Finding, form: Form, today: LocalDate): String {
        val base = when (form) {
            Form.FULL -> f.what
            Form.TWO_LINES -> clip(keySentences(f.what, 1, f.title, today = today).firstOrNull() ?: f.title, 160)
            Form.ONE_LINE, Form.RESTED -> clip(f.title, 90)
        }
        val missing = (listOfNotNull(f.deadline?.let { "closes " + dayWords(it, today) }) + f.keep.numbers.take(if (form == Form.TWO_LINES) 2 else 1)).filter { !holds(base, it) }
        return if (form == Form.FULL || missing.isEmpty()) base else base.trimEnd('.') + " · " + missing.joinToString(" · ")
    }

    /**
     * The form after a digest in which it was shown and not opened. Important things shrink half as fast; faint ones go straight to one line.
     * shown = how many digests it has been in, this one included.
     */
    fun next(form: Form, importance: Double, shown: Int): Form = when {
        importance >= Weigh.IMPORTANT && shown % 2 == 1 -> form
        form == Form.FULL -> if (importance < 0.2) Form.ONE_LINE else Form.TWO_LINES
        form == Form.TWO_LINES -> Form.ONE_LINE
        else -> Form.RESTED
    }

    /** "today", "tomorrow", "on Friday", "on 12 March", "on 12 March 2028". */
    fun dayWords(iso: String, today: LocalDate): String {
        val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
        val days = today.until(d, java.time.temporal.ChronoUnit.DAYS)
        val month = d.month.name.lowercase().replaceFirstChar { it.uppercase() }
        return when {
            days == 0L -> "today"
            days == 1L -> "tomorrow"
            days in 2..6 -> "on " + d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
            d.year == today.year || days in 0..300 -> "on ${d.dayOfMonth} $month"
            else -> "on ${d.dayOfMonth} $month ${d.year}"
        }
    }

    /** Whether the text says this itself: "5%" is not said by "15%". */
    private fun holds(text: String, part: String) = Regex("(?<![\\d.,])" + Regex.escape(part), RegexOption.IGNORE_CASE).containsMatchIn(text)

    private fun clip(text: String, max: Int) = if (text.length <= max) text else text.take(max).substringBeforeLast(' ').trimEnd(',', ';', ':', '-', '–') + "…"
    private fun share(a: Set<String>, b: Set<String>) = if (b.isEmpty()) 0.0 else (a intersect b).size.toDouble() / b.size
}
