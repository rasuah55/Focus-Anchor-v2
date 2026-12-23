package dev.oneapp.core.research

import dev.oneapp.core.model.Place
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words

/** The plan of a project's watch: what to search for in code, apps and news (I1.1). */
object ProjectWatch {
    private val WORD = Regex("""\p{L}[\p{L}\p{N}]*""")
    private val ADDRESS = Regex("""\S+@\S+|https?://\S+""")
    /** Which of the six words each search takes: never one word alone, which would find anything. */
    private val SHAPE = listOf(Place.REPOS to listOf(0, 1), Place.REPOS to listOf(2, 3), Place.APPS to listOf(0, 4), Place.NEWS to listOf(1, 5))

    /**
     * The six commonest words of the project's own texts that are not stop words, as four searches: two for code, one for apps,
     * one for news. The six are also what raises an item's relevance. A word of the title or a name is never used. It is refreshed weekly until I edit it.
     */
    fun plan(title: String, names: List<String>, texts: List<String>): TopicPlan {
        val taboo = (listOf(title) + names + texts.flatMap { Facts.names(it) }).flatMap(::tokens).toSet()
        val counts = LinkedHashMap<String, Int>()
        texts.map { it.replace(ADDRESS, " ") }.flatMap(::tokens).filter { it.length > 1 && it !in Words.STOP && it !in taboo }.forEach { counts[it] = (counts[it] ?: 0) + 1 }
        val top = counts.entries.sortedByDescending { it.value }.map { it.key }.take(6)
        val queries = SHAPE.mapNotNull { (place, picks) ->
            val words = picks.mapNotNull(top::getOrNull)
            if (words.isEmpty()) null else PlanQuery(words.joinToString(" "), place)
        }
        return TopicPlan(queries = queries.distinctBy { it.text to it.place }, may = top, everyDays = 7.0)
    }

    /** Lower-case words as written, so "photos" stays "photos" and is not cut to "photo". */
    private fun tokens(text: String): List<String> = WORD.findAll(Words.plain(text)).map { it.value }.toList()
}
