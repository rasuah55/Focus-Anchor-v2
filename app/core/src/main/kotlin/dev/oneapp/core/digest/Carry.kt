package dev.oneapp.core.digest

import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.text.Words
import java.time.LocalDate

/** What carries from one digest to the next, and the lines that sum a group or the standing of a day (05-rules, 10 and 11). */
object Carry {
    /**
     * The finding after one digest. Only a NEW finding that was opened moves on: not opening a digest says nothing about a finding.
     * Call it only when the day's digest is made for the first time, never on a rebuild.
     */
    fun after(last: Finding, opened: Boolean): Finding {
        if (!opened || last.state != FindingState.NEW) return last
        val shown = last.shown + 1
        return last.copy(shown = shown, form = Shorten.next(last.form, last.importance, shown))
    }

    /**
     * "Mostly about …": the pair of neighbouring words, or the single word, that at least two titles share and that is in at least a third of them.
     * Ties: the pair before the single word, then the one that comes first in the titles. Words in skip are never part of it.
     * Counted by stem (Words.of), written as the words stand in the titles.
     */
    fun mostly(titles: List<String>, skip: Set<String> = emptySet()): String? {
        if (titles.isEmpty()) return null
        val tally = LinkedHashMap<String, Int>()
        val written = HashMap<String, String>()
        for (title in titles) {
            Words.plain(title).split(SPLIT).filter { it.isNotEmpty() }.forEach { written.putIfAbsent(Words.stem(it), it) }
            val words = Words.of(title)
            val candidates = words.filter { it !in skip } + words.zipWithNext { a, b -> "$a $b" }.filter { pair -> pair.split(' ').none { it in skip } }
            for (candidate in candidates.distinct()) tally.merge(candidate, 1, Int::plus)
        }
        return tally.entries
            .filter { it.value >= 2 && it.value * 3 >= titles.size }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.contains(' ') })
            .firstOrNull()?.key
            ?.split(' ')?.joinToString(" ") { written[it] ?: it }
    }

    private val SPLIT = Regex("[^\\p{L}\\p{N}]+")

    /** "Six more on gold, mostly about central banks buying". The word is the topic's, so it is never named again as the shared one. */
    fun groupLine(n: Int, topic: String, titles: List<String>): String {
        val more = "${capital(word(n))} more on $topic"
        val about = mostly(titles, Words.of(topic).toSet()) ?: return more
        return "$more, mostly about $about"
    }

    /**
     * The standing line of a digest, at most three short sentences: urgent things (deadlines today or tomorrow), the deadlines 2 to 7 days ahead,
     * and what waits for a yes. deadlineDays = days from today to each deadline. Nothing to say is "Nothing urgent.".
     */
    fun standing(urgent: Int, deadlineDays: List<Int>, links: Int, otherAsks: Int, today: LocalDate): String {
        val lines = listOfNotNull(urgentLine(urgent.coerceAtLeast(0)), deadlineLine(deadlineDays, today), waitingLine(links.coerceAtLeast(0), otherAsks.coerceAtLeast(0)))
        return lines.joinToString(" ")
    }

    private fun urgentLine(n: Int): String = when (n) {
        0 -> "Nothing urgent."
        1 -> "One thing is urgent."
        else -> "${capital(word(n))} things are urgent."
    }

    private fun deadlineLine(days: List<Int>, today: LocalDate): String? {
        val soon = days.filter { it in 2..7 }.sorted()
        return when (soon.size) {
            0 -> null
            1 -> "One deadline ${Shorten.dayWords(today.plusDays(soon[0].toLong()).toString(), today)}."
            else -> "${capital(word(soon.size))} deadlines this week."
        }
    }

    private fun waitingLine(links: Int, asks: Int): String? {
        val total = links + asks
        return when {
            total == 0 -> null
            asks == 0 && links == 1 -> "One link is waiting for a yes."
            asks == 0 -> "${capital(word(links))} links are waiting for a yes."
            total == 1 -> "One thing is waiting for a yes."
            else -> "${capital(word(total))} things are waiting for a yes."
        }
    }


    private fun capital(s: String) = s.replaceFirstChar { it.uppercase() }
}
