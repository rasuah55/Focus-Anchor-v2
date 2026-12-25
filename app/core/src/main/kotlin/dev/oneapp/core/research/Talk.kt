package dev.oneapp.core.research

import dev.oneapp.core.text.Words

/** One comment on a discussion, with its link. */
data class Comment(val text: String, val url: String)

/** The comments of one period: how many threads they came from, and the comments. */
data class Window(val threads: Int, val comments: List<Comment>)

/** Views and how they move on a discussion site (I4.2). */
object Talk {
    private val FOR = listOf("works well", "impressed", "better than", "switched to", "solved", "worth it")
    private val AGAINST = listOf("broken", "worse", "disappointed", "overhyped", "regression", "useless", "stopped using", "doesn't work")
    private val FOR_WORDS = FOR.map(::phrase)
    private val AGAINST_WORDS = AGAINST.map(::phrase)
    private const val QUOTE_WORDS = 25
    private const val EACH = 2
    private val MENTION = Regex("""(?<![\w.])@\w""")
    private const val MOVED = 0.15
    private const val ENOUGH = 30
    private const val MANY_THREADS = 10

    /**
     * Up to two exact quotes For and two Against, a For one first and then in turn. Each is the sentence that takes the side, 25 words at most.
     * A sentence that names somebody with "@" is left.
     */
    fun voices(comments: List<Comment>): List<Comment> {
        val sided = comments.mapNotNull { c ->
            val sentence = Words.sentences(c.text).firstOrNull { side(it) != null && !MENTION.containsMatchIn(it) } ?: return@mapNotNull null
            side(sentence)!! to Comment(clip(sentence), c.url)
        }
        val (forIt, against) = sided.partition { it.first }
        return (0 until EACH).flatMap { listOfNotNull(forIt.getOrNull(it), against.getOrNull(it)) }.map { it.second }
    }

    /** The line for a shift: the tone moved (30 comments in each window), or the threads doubled to 10 or more. Null when neither. */
    fun shift(topic: String, before: Window, now: Window): String? {
        val moved = if (before.comments.size >= ENOUGH && now.comments.size >= ENOUGH) net(now) - net(before) else 0.0
        val change = when {
            moved <= -MOVED + 1e-9 -> "turned more doubtful"
            moved >= MOVED - 1e-9 -> "turned more positive"
            now.threads >= MANY_THREADS && before.threads > 0 && now.threads >= 2 * before.threads -> "doubled"
            else -> return null
        }
        return "On Hacker News, talk on $topic $change: 4 weeks against the 4 before."
    }

    /** Share For minus share Against. */
    private fun net(w: Window): Double {
        val sides = w.comments.mapNotNull { side(it.text) }
        return (sides.count { it } - sides.count { !it }).toDouble() / w.comments.size
    }

    /** true = For, false = Against, null = neither or both. */
    fun side(text: String): Boolean? {
        val lower = text.lowercase().replace('’', '\'')
        val forHits = FOR_WORDS.count { it.containsMatchIn(lower) }
        val againstHits = AGAINST_WORDS.count { it.containsMatchIn(lower) }
        return when {
            forHits > againstHits -> true
            againstHits > forHits -> false
            else -> null
        }
    }

    private fun clip(text: String): String = text.trim().split(Regex("\\s+")).take(QUOTE_WORDS).joinToString(" ")

    private fun phrase(p: String): Regex = Regex("""\b${Regex.escape(p)}\b""")
}
