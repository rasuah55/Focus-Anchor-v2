package dev.oneapp.core.feeds

/** A site that keeps turning up in what I read, to offer as a source (I7.3). */
object SourceSuggest {
    private const val OPENS = 5
    private const val TOPICS = 2

    /**
     * opens = (site, topic id) of each story I opened in the last 30 days. known = sites followed, stopped, blocked or declined.
     * The most opened site with 5 opens or more from 2 topics or more; null when there is none.
     */
    fun pick(opens: List<Pair<String, String?>>, known: Set<String>): String? = opens.groupBy({ it.first }, { it.second })
        .filter { (site, topics) -> site !in known && topics.size >= OPENS && topics.filterNotNull().distinct().size >= TOPICS }
        .entries.sortedWith(compareByDescending<Map.Entry<String, List<String?>>> { it.value.size }.thenBy { it.key })
        .firstOrNull()?.key
}
