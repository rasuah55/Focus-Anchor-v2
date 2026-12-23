package dev.oneapp.core.research

import dev.oneapp.core.model.Place
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words

/** The plan of a project's watch: what to search for in code, apps and news (I1.1). */
object ProjectWatch {
    private val WORD = Regex("""\p{L}[\p{L}\p{N}]*""")
    private val SHAPE = listOf(Place.REPOS to 2, Place.REPOS to 2, Place.APPS to 1, Place.NEWS to 1)

    /**
     * The six commonest words of the project's own texts that are not stop words, as four searches: two code searches of two words,
     * one for apps, one for news. A word of the title or a name is never used. It is refreshed weekly until I edit it.
     */
    fun plan(title: String, names: List<String>, texts: List<String>): TopicPlan {
        val taboo = (listOf(title) + names + texts.flatMap { Facts.names(it) }).flatMap(::tokens).toSet()
        val counts = LinkedHashMap<String, Int>()
        texts.flatMap(::tokens).filter { it.length > 1 && it !in Words.STOP && it !in taboo }.forEach { counts[it] = (counts[it] ?: 0) + 1 }
        val top = counts.entries.sortedByDescending { it.value }.map { it.key }.take(6)
        val queries = mutableListOf<PlanQuery>()
        var from = 0
        for ((place, size) in SHAPE) {
            val words = top.drop(from).take(size)
            if (words.isEmpty()) break
            queries += PlanQuery(words.joinToString(" "), place)
            from += size
        }
        return TopicPlan(queries = queries, everyDays = 7.0)
    }

    /** Lower-case words as written, so "photos" stays "photos" and is not cut to "photo". */
    private fun tokens(text: String): List<String> = WORD.findAll(Words.plain(text)).map { it.value }.toList()
}
