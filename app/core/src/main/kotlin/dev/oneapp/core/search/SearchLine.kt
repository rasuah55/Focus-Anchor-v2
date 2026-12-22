package dev.oneapp.core.search

import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.SearchEntry
import dev.oneapp.core.text.Words
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

/** What a typed line asks for: words to match, kinds to keep (empty = all), and days to keep (null = any day, both ends inclusive). */
data class SearchAsk(val words: List<String>, val kinds: Set<Kind>, val from: LocalDate?, val until: LocalDate?)

private val KIND_WORDS = mapOf(
    "note" to Kind.NOTE, "notes" to Kind.NOTE, "project" to Kind.PROJECT, "projects" to Kind.PROJECT,
    "topic" to Kind.TOPIC, "topics" to Kind.TOPIC, "task" to Kind.TASK, "tasks" to Kind.TASK,
    "decision" to Kind.DECISION, "decisions" to Kind.DECISION, "finding" to Kind.FINDING, "findings" to Kind.FINDING,
    "answer" to Kind.CHAT_TURN, "answers" to Kind.CHAT_TURN, "goal" to Kind.GOAL, "goals" to Kind.GOAL,
    "photo" to Kind.PHOTO, "photos" to Kind.PHOTO,
)
private val MONTH_WORDS: Map<String, Int> = Month.values().flatMap { m -> listOf(m.name.lowercase(), m.name.lowercase().take(3)).map { it to m.value } }.toMap()
private val YEAR = Regex("""\d{4}""")
private val NOT_WORD = Regex("""[^\p{L}\p{M}\p{N}]+""")
private val CJK = Regex("""[\p{IsHan}\p{IsHiragana}\p{IsKatakana}ー]""")

/** Reads a typed line: kind words and times filter, the rest are words to match. A month after today's is last year's. */
fun parse(line: String, today: LocalDate): SearchAsk {
    val tokens = Words.plain(line).split(NOT_WORD).filter { it.isNotEmpty() }
    val kinds = mutableSetOf<Kind>()
    val words = mutableListOf<String>()
    val small = mutableListOf<String>()
    var from: LocalDate? = null
    var until: LocalDate? = null
    var i = 0
    while (i < tokens.size) {
        val t = tokens[i]
        val time = timeAt(tokens, i, today)
        if (time != null) {
            from = time.first.first; until = time.first.second; i += time.second; continue
        }
        i++
        KIND_WORDS[t]?.let { kinds += it; continue }
        if (t in Words.STOP) small += t else words += root(t)
    }
    // "may" or "one" on its own is still a search; next to other words it only gets in the way.
    val nothingElse = words.isEmpty() && kinds.isEmpty() && from == null
    return SearchAsk(if (nothingElse) small else words, kinds, from, until)
}

/** The stem, cut back where needed so that the typed word still begins with it: "policies" looks for "polic", which finds "policy" too. */
private fun root(word: String): String = Words.stem(word).let { if (word.startsWith(it)) it else it.dropLast(1) }

/** A time phrase at [i]: its first and last day, and how many tokens it used. */
private fun timeAt(tokens: List<String>, i: Int, today: LocalDate): Pair<Pair<LocalDate, LocalDate>, Int>? {
    val t = tokens[i]
    val next = tokens.getOrNull(i + 1)
    return when {
        t == "today" -> (today to today) to 1
        t == "yesterday" -> today.minusDays(1).let { (it to it) to 1 }
        (t == "this" || t == "last") && next == "week" -> week(if (t == "this") today else today.minusWeeks(1)) to 2
        (t == "this" || t == "last") && next == "month" -> month(if (t == "this") today else today.minusMonths(1)) to 2
        t == "in" && next != null && MONTH_WORDS[next] != null -> month(monthDay(MONTH_WORDS.getValue(next), today)) to 2
        t == "in" && next != null && YEAR.matches(next) -> LocalDate.of(next.toInt(), 1, 1).let { (it to it.with(TemporalAdjusters.lastDayOfYear())) } to 2
        else -> null
    }
}

private fun week(day: LocalDate): Pair<LocalDate, LocalDate> {
    val monday = day.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    return monday to monday.plusDays(6)
}

private fun month(day: LocalDate): Pair<LocalDate, LocalDate> = day.withDayOfMonth(1).let { it to it.with(TemporalAdjusters.lastDayOfMonth()) }

/** The first of [monthNumber]: this year, or last year when that month is after today's. */
private fun monthDay(monthNumber: Int, today: LocalDate): LocalDate =
    LocalDate.of(if (monthNumber > today.monthValue) today.year - 1 else today.year, monthNumber, 1)

/** Chinese, Japanese and Kana characters: these words can't be found by word beginnings, so they are searched as parts. */
fun isCjkWord(word: String): Boolean = CJK.containsMatchIn(word)

/**
 * The order of the box, from 03-data.md: exact title first, then words in the title, then the rest; newer first within each.
 * Titles and words are compared with accents and case ignored.
 */
fun rank(ask: SearchAsk, hits: List<SearchEntry>): List<SearchEntry> {
    val phrase = ask.words.joinToString(" ")
    return hits.sortedWith(compareBy<SearchEntry>({ tier(ask, phrase, it.title) }, { -it.at }))
}

private fun tier(ask: SearchAsk, phrase: String, title: String): Int {
    val shown = Words.plain(title)
    val titleWords = shown.split(NOT_WORD).filter { it.isNotEmpty() }.map { root(it) }
    return when {
        ask.words.isNotEmpty() && titleWords.joinToString(" ") == phrase -> 0
        ask.words.any { w -> if (isCjkWord(w)) shown.contains(w) else titleWords.any { it.startsWith(w) } } -> 1
        else -> 2
    }
}

/** True when the two words differ by one letter: one added, left out or changed. */
fun oneApart(a: String, b: String): Boolean {
    if (a == b || kotlin.math.abs(a.length - b.length) > 1) return false
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val current = IntArray(b.length + 1)
        current[0] = i
        for (j in 1..b.length) {
            val change = if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + change)
        }
        previous = current
    }
    return previous[b.length] == 1
}
