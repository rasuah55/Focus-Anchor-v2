package dev.oneapp.core.feeds

/** A site that keeps turning up in what I read, to offer as a source (I7.3). */
object SourceSuggest {
    private const val OPENS = 5
    private const val TOPICS = 2
    /** Sites where many write: there a channel or an author is the source, not the site. */
    private val HOUSES = setOf("youtube.com", "youtu.be", "medium.com", "github.com", "substack.com", "podcasts.apple.com", "reddit.com")
    private val APPLE_ID = Regex("""/id\d+""")

    fun manyAuthors(site: String): Boolean = site in HOUSES

    /**
     * What an opened story counts for: the site, or in a house of many the channel or author there; null when it can't be told.
     * author = the channel's name, asked for only where the address doesn't say it (YouTube).
     */
    fun key(site: String, url: String, author: String?): String? {
        if (!manyAuthors(site)) return site
        val segs = url.substringAfter("://").substringBefore('?').substringBefore('#').split('/').drop(1).filter { it.isNotEmpty() }
        return when (site) {
            "youtube.com", "youtu.be" -> author?.takeIf { it.isNotBlank() }?.let { "youtube.com|$it" }
            "github.com" -> if (segs.size >= 2) "github.com/${segs[0]}/${segs[1]}" else null
            "medium.com" -> segs.firstOrNull()?.takeIf { it != "p" }?.let { "medium.com/$it" }
            "substack.com" -> segs.firstOrNull()?.takeIf { it.startsWith("@") }?.let { "substack.com/$it" }
            "podcasts.apple.com" -> APPLE_ID.find(url)?.let { "podcasts.apple.com" + it.value }
            else -> null
        }
    }

    /** What the finder is given for a key: in a house the page of the channel or author, which for YouTube and Apple is one I opened. */
    fun address(key: String, opened: String): String = when {
        key.startsWith("youtube.com|") || key.startsWith("podcasts.apple.com/") -> opened
        else -> "https://$key"
    }

    /**
     * opens = (site, topic id) of each story I opened in the last 30 days. known = sites followed, stopped, blocked or declined.
     * The most opened site with 5 opens or more from 2 topics or more; null when there is none.
     */
    fun pick(opens: List<Pair<String, String?>>, known: Set<String>): String? = opens.groupBy({ it.first }, { it.second })
        .filter { (site, topics) -> site !in known && topics.size >= OPENS && topics.filterNotNull().distinct().size >= TOPICS }
        .entries.sortedWith(compareByDescending<Map.Entry<String, List<String?>>> { it.value.size }.thenBy { it.key })
        .firstOrNull()?.key
}
