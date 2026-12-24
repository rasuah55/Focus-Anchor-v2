package dev.oneapp.core.assistant

import dev.oneapp.core.text.Words

/** The part of a text that answers a question: its best sentence without AI, or its first words for AI. */
object Passage {
    /** Most words of one passage shown without AI. */
    const val BEST_WORDS = 40

    /**
     * The sentence with the most of [words] in it, the earlier one on a tie, at most 40 words. A text with none of them gives its first sentence; an empty text gives "".
     * words: the words of the question, as Words.of gives them.
     */
    fun best(text: String, words: Set<String>): String {
        val sentences = Words.sentences(text)
        if (sentences.isEmpty()) return ""
        var best = sentences[0]
        var bestScore = -1
        for (sentence in sentences) {
            val score = Words.of(sentence).toSet().count { it in words }
            if (score > bestScore) {
                best = sentence
                bestScore = score
            }
        }
        return first(best, BEST_WORDS)
    }

    /** The first [count] words of [text], joined by single spaces. */
    fun first(text: String, count: Int): String = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(count).joinToString(" ")
}
