package dev.oneapp.core.research

import dev.oneapp.core.AppClock
import dev.oneapp.core.SystemClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Finding
import dev.oneapp.core.text.Words
import java.time.LocalDate
import java.time.YearMonth

/** A number on one subject that changed between two months. title = the line I see; facts = its two sentences, the earlier month first. */
data class ShiftLine(val title: String, val facts: List<String>)

/** Finds a number that changed between months on one subject, in a topic that is looked at weekly or less (I3.1). */
object Shift {
    private val MONTHS = listOf(
        "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
    )
    /** "May" only with its capital, so "may rise" is not a month. */
    private val MONTH_WORD = Regex("""\b(?i:${MONTHS.filter { it != "may" }.joinToString("|")})\b|\bMay\b""")
    private val YEAR = Regex("""\b(20\d\d)\b""")
    /** A number with one of the units %, ₹, $, bps, tonnes, bn, tn. A count or a year has none. */
    private val AMOUNT = Regex(
        """(?i)(?:₹|\$|\brs\.?)\s?\d[\d,]*(?:\.\d+)?(?:\s?(?:bn|tn|billion|trillion|crore|lakh|million)\b)?|""" +
            """\b\d[\d,]*(?:\.\d+)?\s?(?:%|per ?cent\b|bps\b|tonnes?\b|bn\b|tn\b)""",
    )
    private val MONTH_WORDS = MONTHS.flatMap { Words.all(it) }.toSet()

    private class Sentence(val text: String, val month: YearMonth, val number: String, val unit: String, val words: Set<String>)

    /** today = nothing dated later than this counts. A month of a sentence without a year takes the year of its date. */
    fun find(title: String, findings: List<Finding>, today: LocalDate, clock: AppClock = SystemClock): ShiftLine? {
        val last = YearMonth.from(today)
        val sentences = findings.flatMap { sentencesOf(it, clock) }.filter { it.month <= last }.sortedBy { it.month }
        for (later in sentences.asReversed()) {
            val earlier = sentences.lastOrNull { it.month < later.month && it.unit == later.unit && it.number != later.number && sameSubject(it.words, later.words) } ?: continue
            // A year or more apart, "December, December" would say nothing: the years are named.
            val years = earlier.month.plusMonths(12) <= later.month
            fun named(m: YearMonth) = if (years) "${monthName(m)} ${m.year}" else monthName(m)
            val line = "$title: ${earlier.number} in ${named(earlier.month)}, ${later.number} in ${named(later.month)}"
            return ShiftLine(line, listOf(earlier.text, later.text))
        }
        return null
    }

    private fun sentencesOf(finding: Finding, clock: AppClock): List<Sentence> {
        val fallback = YearMonth.from(clock.dayOf(finding.publishedAt ?: finding.foundAt))
        val text = listOf(finding.what, finding.body).filter { it.isNotBlank() }.joinToString(" ")
        return Words.sentences(text).mapNotNull { s ->
            val number = AMOUNT.find(s)?.value?.trim() ?: return@mapNotNull null
            val words = Words.of(s).filter { w -> w !in MONTH_WORDS && w.none { it.isDigit() } }.toSet()
            Sentence(s, monthOf(s, fallback), number, unitOf(number), words)
        }
    }

    private fun monthName(month: YearMonth) = MONTHS[month.monthValue - 1].replaceFirstChar { it.uppercase() }

    private fun unitOf(number: String): String {
        val n = number.lowercase()
        return listOf("₹", "rs", "$", "%", "cent", "bps", "tonne", "bn", "tn").first { it in n }.let { if (it == "cent") "%" else if (it == "rs") "₹" else it }
    }

    /** A month named without a year is the latest such month not after the date the finding has. */
    private fun monthOf(sentence: String, dated: YearMonth): YearMonth {
        val name = MONTH_WORD.find(sentence)?.value ?: return dated
        val month = MONTHS.indexOf(name.lowercase()) + 1
        val year = YEAR.find(sentence)?.value?.toInt()
        if (year != null) return YearMonth.of(year, month)
        val sameYear = YearMonth.of(dated.year, month)
        return if (sameYear > dated) sameYear.minusYears(1) else sameYear
    }

    /** Jaccard of 0.5 or more, the words with months and numbers removed. */
    private fun sameSubject(a: Set<String>, b: Set<String>): Boolean {
        val union = (a + b).size
        return union > 0 && (a intersect b).size.toDouble() / union >= 0.5
    }
}
