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
        Regex("""\b(?:finished|completed)\s+a\s+course\s+in\s+$VALUE""", RegexOption.IGNORE_CASE) to "skills",
        Regex("""\bI\s+speak\s+$VALUE""", RegexOption.IGNORE_CASE) to "languages",
    )

    /** Where the value ends although the sentence goes on: "Pune and work there", "Kotlin yesterday". */
    private val TAIL = Regex("""\s+(?:and|but|since|because|so|now|today|yesterday|recently|last|this|with|for|from)\b.*""", RegexOption.IGNORE_CASE)

    /** Every hint in [text], in the order they appear. The value is cut at punctuation and trimmed; an empty value is no hint. */
    fun find(text: String): List<Hint> = PATTERNS.flatMap { (pattern, key) ->
        pattern.findAll(text).mapNotNull { m ->
            val value = m.groupValues[1].replace(TAIL, "").trim()
            if (value.isEmpty()) null else Hint(key, value, Words.of(value)) to m.range.first
        }.toList()
    }.sortedBy { it.second }.map { it.first }
}
