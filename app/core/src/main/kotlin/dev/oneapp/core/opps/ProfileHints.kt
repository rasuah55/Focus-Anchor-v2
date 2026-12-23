package dev.oneapp.core.opps

import dev.oneapp.core.text.Words

/** A line of my profile that a note seems to say, with the value it says it. words = the words of the value, for matching. */
data class Hint(val key: String, val value: String, val words: List<String>)

/** Finds lines for my profile in a note's text: "I live in Pune" is a city, "started learning Kotlin" a skill. Rules only. */
object ProfileHints {
    private const val VALUE = """([^.,;!?\n]{2,40})"""
    private val PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("""\bI\s+(?:live\s+in|moved\s+to)\s+$VALUE""", RegexOption.IGNORE_CASE) to "city",
        Regex("""\bstarted\s+learning\s+$VALUE""", RegexOption.IGNORE_CASE) to "skills",
        Regex("""\bcompleted\s+a\s+course\s+in\s+$VALUE""", RegexOption.IGNORE_CASE) to "skills",
        Regex("""\bfinished\s+$VALUE""", RegexOption.IGNORE_CASE) to "skills",
        Regex("""\bI\s+speak\s+$VALUE""", RegexOption.IGNORE_CASE) to "languages",
    )

    /** Every hint in [text], in the order they appear. The value is cut at punctuation and trimmed; an empty value is no hint. */
    fun find(text: String): List<Hint> = PATTERNS.flatMap { (pattern, key) ->
        pattern.findAll(text).mapNotNull { m ->
            val value = m.groupValues[1].trim()
            if (value.isEmpty()) null else Hint(key, value, Words.of(value)) to m.range.first
        }.toList()
    }.sortedBy { it.second }.map { it.first }
}
