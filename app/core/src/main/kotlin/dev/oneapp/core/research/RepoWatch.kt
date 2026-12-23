package dev.oneapp.core.research

import dev.oneapp.core.feeds.FeedItem
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One thing about a repository for the Topics screen. key goes through Ids.from. whyMe = the second line, null when the caller adds its own. */
data class RepoNews(val title: String, val whyMe: String?, val key: String)

/** Judges a repository's news: a big release, or a sign it is abandoned (I1.2). */
object RepoWatch {
    private val PRE_RELEASE = Regex("""(?i)-(alpha|beta|rc|pre|preview|dev|nightly)(?![a-z])""")
    private val BREAKING = Regex("""(?i)\bbreaking\b""")
    private val TAG_IN_URL = Regex("""/releases/tag/([^/?#]+)""")
    private val TAG_IN_TITLE = Regex("""v?\d+(?:\.\d+)*[\w.+-]*""")

    /** Abandoned wins over a release: an archived repository has nothing new to say. */
    fun judge(repo: RepoInfo, releases: List<FeedItem>, today: LocalDate): RepoNews? = abandoned(repo, today) ?: bigRelease(repo, releases, today)

    private fun abandoned(repo: RepoInfo, today: LocalDate): RepoNews? {
        val short = repo.name.substringAfter('/')
        val key = "abandoned|${repo.name}"
        if (repo.archived) return RepoNews("$short looks abandoned", "Its owner archived it.", key)
        val pushed = utcDay(repo.pushedAt) ?: return null
        val created = utcDay(repo.createdAt) ?: return null
        if (pushed.plusMonths(12) > today) return null
        if (ChronoUnit.DAYS.between(created, pushed) < 90) return null
        return RepoNews("$short looks abandoned", "No change since ${monthYear(pushed)}.", key)
    }

    private fun bigRelease(repo: RepoInfo, releases: List<FeedItem>, today: LocalDate): RepoNews? {
        val usable = releases.mapNotNull { item ->
            val tag = tagOf(item) ?: return@mapNotNull null
            val day = utcDay(item.publishedAt) ?: return@mapNotNull null
            if (PRE_RELEASE.containsMatchIn(tag)) return@mapNotNull null
            Release(tag, day, item.summary.orEmpty())
        }.sortedByDescending { it.day }
        val newest = usable.firstOrNull() ?: return null
        if (ChronoUnit.DAYS.between(newest.day, today) > 30) return null
        val major = majorOf(newest.tag) ?: return null
        val previousMajor = usable.getOrNull(1)?.let { majorOf(it.tag) }
        val wentUp = previousMajor != null && major > previousMajor
        if (!wentUp && !BREAKING.containsMatchIn(newest.notes)) return null
        val short = repo.name.substringAfter('/')
        return RepoNews("$short ${newest.tag.removePrefix("v")} is out: a big release", null, "release|${repo.name}|${newest.tag}")
    }

    /** The tag from the release page's address, else the version in the title. */
    private fun tagOf(item: FeedItem): String? =
        TAG_IN_URL.find(item.url)?.groupValues?.get(1) ?: TAG_IN_TITLE.find(item.title.trim())?.value

    /** The first number of a version: 2 for "v2.1.0". */
    private fun majorOf(tag: String): Int? = Regex("""\d+""").find(tag)?.value?.toIntOrNull()

    private class Release(val tag: String, val day: LocalDate, val notes: String)
}
