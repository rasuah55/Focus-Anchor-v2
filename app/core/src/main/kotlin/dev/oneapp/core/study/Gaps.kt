package dev.oneapp.core.study

import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words

/** A question made from a sentence of the subject's own notes: the right answer, three wrong ones, and the sentence it came from. */
data class Gap(val question: String, val answer: String, val wrong: List<String>, val quote: String)

/** Fill-the-gap questions made by rules alone: no AI, no internet. */
object Gaps {
    private const val MIN_WORDS = 8
    private const val MAX_WORDS = 40
    private const val WRONG_NEEDED = 3
    private const val BLANK = "____"
    private const val PREFIX = "Fill the gap: "
    private val WHITESPACE = Regex("\\s+")

    private enum class Kind { MONEY, SHARE, COUNT, NAME }

    private val MONEY_START = Regex("""(?i)^(₹|rs\.?|inr|us\$|\$|usd|€|eur|£|gbp|¥|jpy)\s?\d""")
    private val SHARE = Regex("""(?i)%|per ?cent|percentage points?|basis points?|bps""")

    /** One gap per sentence of 8 to 40 words that has a number, else a name, and three other facts of the same kind in `others`. */
    fun make(text: String, others: List<String>): List<Gap> = Words.sentences(text).mapNotNull { one(it.trim(), others) }

    private fun one(sentence: String, others: List<String>): Gap? {
        if (sentence.split(WHITESPACE).size !in MIN_WORDS..MAX_WORDS) return null
        val numbers = Facts.numbers(sentence)
        val answer = numbers.firstOrNull() ?: Facts.names(sentence).firstOrNull() ?: return null
        val kind = if (numbers.isNotEmpty()) kindOf(answer) else Kind.NAME
        val wrong = others.flatMap { if (kind == Kind.NAME) Facts.names(it) else Facts.numbers(it).filter { n -> kindOf(n) == kind } }
            .filter { it != answer }.distinct()
        if (wrong.size < WRONG_NEEDED) return null
        val hidden = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(answer) + "(?![\\p{L}\\p{N}])").replaceFirst(sentence, BLANK)
        return Gap(question = PREFIX + hidden, answer = answer, wrong = wrong.take(WRONG_NEEDED), quote = sentence)
    }

    private fun kindOf(value: String): Kind = when {
        MONEY_START.containsMatchIn(value) -> Kind.MONEY
        SHARE.containsMatchIn(value) -> Kind.SHARE
        else -> Kind.COUNT
    }
}
