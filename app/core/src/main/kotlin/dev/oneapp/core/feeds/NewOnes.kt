package dev.oneapp.core.feeds

import dev.oneapp.core.DAY_MS

/** Which entries of a source's feed are new on this check (R-I7.1: the first check takes 3, later ones only what is unseen and recent). */
object NewOnes {
    private const val FIRST_CHECK = 3
    private const val RECENT_MS = 2 * DAY_MS

    /**
     * first = the source's first check: only the 3 newest, nothing older ever.
     * Later: an entry not seen before, published after the source was added minus 2 days, or among the 3 newest; an undated one when it is not seen.
     * seen = the keys of the entries already kept for this source.
     */
    fun of(items: List<FeedItem>, createdAt: Long, first: Boolean, seen: Set<String>): List<FeedItem> {
        val newest = items.sortedByDescending { it.publishedAt ?: Long.MIN_VALUE }
        if (first) return newest.take(FIRST_CHECK)
        val topKeys = newest.take(FIRST_CHECK).map { it.key }.toSet()
        return newest.filter { item ->
            item.key !in seen && (item.publishedAt == null || item.publishedAt > createdAt - RECENT_MS || item.key in topKeys)
        }
    }
}
