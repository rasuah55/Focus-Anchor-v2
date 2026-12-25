package dev.oneapp.core.text

import dev.oneapp.core.model.KeyFacts
import java.time.LocalDate

/** Finds what must survive every shortening: dates, numbers and names. */
object Facts {
    private const val MONTH = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"
    private val ISO = Regex("""\b(20\d\d)-(\d\d)-(\d\d)\b""")
    private val DAY_FIRST = Regex("""(?i)\b(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?($MONTH)\b\.?(?:,?\s+(20\d\d)\b)?""")
    private val MONTH_FIRST = Regex("""(?i)\b($MONTH)\b\.?\s+(\d{1,2})(?:st|nd|rd|th)?\b(?!\s*%)(?:,?\s+(20\d\d)\b)?""")
    private const val SCALE = """crores?|lakhs?|cr|million|billion|trillion|bn|mn|m|k"""
    private const val THING = "tonnes?|users|people|jobs|stars|seats|units|homes"
    // Money is written with its sign or code in front, or, for rupees, with the word behind.
    private val MONEY = Regex("""(?i)(?:₹|\brs\.?|\binr|us\$|\$|\busd|€|\beur|£|\bgbp|¥|\bjpy)\s?\d[\d,]*(?:\.\d+)?(?:\s?(?:$SCALE)\b)?""" +
        """|\b\d[\d,]*(?:\.\d+)?\s?(?:(?:$SCALE|thousand)\s+)?rupees?\b""")
    private val SHARE = Regex("""(?i)[-+−]?\d+(?:\.\d+)?\s?(?:%|per ?cent\b|percentage points?\b|basis points?\b|bps\b)""")
    private val COUNT = Regex("""(?i)\b\d[\d,]*(?:\.\d+)?\s?(?:(?:crores?|lakhs?|million|billion|trillion)(?:\s+(?:$THING))?|$THING|km|gb|tb|mw|gw|mah)\b""")
    val VERSION = Regex("""(?i)\bv?\d+(?:\.\d+)+\b""")
    private val NAME = Regex("""\b\p{Lu}[\p{L}\p{N}&.'’-]*(?:\s+(?:(?:of|the|for|and|de|van)\s+)?\p{Lu}[\p{L}\p{N}&.'’-]*)*""")

    fun of(text: String, today: LocalDate): KeyFacts = KeyFacts(dates = dates(text, today).map { it.toString() }.distinct().take(3), numbers = numbers(text).take(4), names = names(text).take(5))

    /** Full dates only. Without a year, it's the first time that day comes round, counted from 30 days ago. */
    fun dates(text: String, today: LocalDate): List<LocalDate> {
        val found = mutableListOf<Pair<Int, LocalDate>>()
        fun add(at: Int, day: String, month: Int, year: String?) {
            val years = year?.let { listOf(it.toInt()) } ?: listOf(today.year - 1, today.year, today.year + 1)
            val dates = years.mapNotNull { y -> runCatching { LocalDate.of(y, month, day.toInt()) }.getOrNull() }
            found += at to ((if (year != null) dates.firstOrNull() else dates.firstOrNull { it >= today.minusDays(30) }) ?: return)
        }
        ISO.findAll(text).forEach { m -> add(m.range.first, m.groupValues[3], m.groupValues[2].toInt().coerceIn(1, 12), m.groupValues[1]) }
        DAY_FIRST.findAll(text).forEach { m -> add(m.range.first, m.groupValues[1], monthOf(m.groupValues[2]), m.groupValues[3].ifEmpty { null }) }
        MONTH_FIRST.findAll(text).filter { m -> found.none { it.first in m.range || m.range.first in it.first..it.first + 12 } }
            .forEach { m -> add(m.range.first, m.groupValues[2], monthOf(m.groupValues[1]), m.groupValues[3].ifEmpty { null }) }
        return found.sortedBy { it.first }.map { it.second }.distinct()
    }

    fun numbers(text: String): List<String> = (MONEY.findAll(text) + SHARE.findAll(text) + COUNT.findAll(text))
        .sortedBy { it.range.first }.fold(mutableListOf<MatchResult>()) { out, m -> if (out.none { m.range.first <= it.range.last }) out += m; out }
        .map { it.value.trim() }.distinct()

    /** Names of two words or more, short capitals such as RBI, and single names that don't merely start a sentence. */
    fun names(text: String): List<String> = Words.sentences(text).flatMap { s ->
        NAME.findAll(s).map { m ->
            val words = m.value.trim('.', '\'', '’', '-').split(' ').dropWhile { Words.plain(it) in Words.STOP }   // "The RBI" is RBI
            words.joinToString(" ") to (m.range.first == 0 && words.size == m.value.count { it == ' ' } + 1)
        }.filter { (name, first) -> name.isNotEmpty() && (name.contains(' ') || name.count { it.isUpperCase() } >= 2 || !first) }.map { it.first }
    }.distinct()

    private fun monthOf(word: String) = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec").indexOf(word.lowercase().take(3)) + 1
}
