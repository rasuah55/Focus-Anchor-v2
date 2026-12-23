package dev.oneapp.core.research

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
    private const val MOVED = 0.15

    /** One For quote and one Against quote, each at most 25 words, For first. Empty when a side is missing. */
    fun voices(comments: List<Comment>): List<Comment> {
        val sides = comments.mapNotNull { c -> side(c.text)?.let { it to c } }
        val forOne = sides.firstOrNull { it.first }?.second ?: return emptyList()
        val againstOne = sides.firstOrNull { !it.first }?.second ?: return emptyList()
        return listOf(forOne, againstOne).map { it.copy(text = clip(it.text)) }
    }

    /** The line for a shift on a topic, or null when neither the tone nor the volume moved enough. Both windows need the comments. */
    fun shift(topic: String, before: Window, now: Window): String? {
        if (!enough(before) || !enough(now)) return null
        val moved = net(now) - net(before)
        val line = "On Hacker News, talk on $topic"
        val tail = ": 4 weeks against the 4 before."
        return when {
            moved <= -MOVED + 1e-9 -> "$line turned more doubtful$tail"
            moved >= MOVED - 1e-9 -> "$line turned more positive$tail"
            now.comments.size >= 2 * before.comments.size -> "$line doubled$tail"
            else -> null
        }
    }

    /** 30 comments, or 10 threads with twice that many comments. */
    private fun enough(w: Window): Boolean = w.comments.size >= 30 || (w.threads >= 10 && w.comments.size >= 60)

    /** Share For minus share Against. */
    private fun net(w: Window): Double {
        val sides = w.comments.mapNotNull { side(it.text) }
        return (sides.count { it } - sides.count { !it }).toDouble() / w.comments.size
    }

    /** true = For, false = Against, null = neither or both. */
    private fun side(text: String): Boolean? {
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
