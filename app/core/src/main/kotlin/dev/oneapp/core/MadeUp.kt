package dev.oneapp.core

import dev.oneapp.core.model.*
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/**
 * Invented data for every module's tests. The same size, time and seed give the same rows and ids; another seed gives other ones.
 * Nothing here is a real person, company or record.
 */
object MadeUp {
    enum class Size { SMALL, NORMAL, FULL }

    /** One list per table. */
    data class Made(
        val projects: List<Project>, val notes: List<Note>, val photos: List<Photo>, val tasks: List<Task>, val decisions: List<Decision>,
        val topics: List<Topic>, val sources: List<Source>, val findings: List<Finding>, val findingSources: List<FindingSource>,
        val digests: List<Digest>, val logs: List<LogEntry>, val opportunities: List<Opportunity>, val postIdeas: List<PostIdea>,
        val goals: List<Goal>, val milestones: List<Milestone>, val habits: List<Habit>, val habitDays: List<HabitDay>,
        val timeEntries: List<TimeEntry>, val links: List<Link>)

    fun data(size: Size, now: Long, seed: Int = 1): Made = MadeRows.build(size, now, seed)

    /** An RSS feed of [n] new items for one day. The same subject, day and seed give the same feed; the next day gives new items. */
    fun news(subject: String, day: String, n: Int, seed: Int = 1): ByteArray {
        val rnd = Random(seed.toLong() * 131 + day.hashCode())
        val slug = subject.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val pubDate = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).format(DateTimeFormatter.RFC_1123_DATE_TIME)
        val items = (1..n).joinToString("") { i ->
            val headline = HEADLINES[rnd.nextInt(HEADLINES.size)]
            val title = xml("$headline: ${rnd.nextInt(1, 500)}")
            "<item><title>$title</title><link>https://news.example/$slug/$day/$i</link>" +
                "<guid isPermaLink=\"false\">$slug-$day-$seed-$i</guid><pubDate>$pubDate</pubDate>" +
                "<description>${xml(subject)} story $i for $day.</description></item>"
        }
        val feed = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><rss version=\"2.0\"><channel><title>${xml(subject)}</title>" +
            "<link>https://news.example/$slug</link><description>Made-up items</description>$items</channel></rss>"
        return feed.toByteArray(Charsets.UTF_8)
    }

    internal val HEADLINES = listOf("India's central bank bought more gold", "Printly raises its price",
        "A small model that fits in 2 GB", "Fellowship for climate writers opens")

    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
