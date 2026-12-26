package dev.oneapp.core.opps

import dev.oneapp.core.model.OppKind
import java.net.URLEncoder

/** How a source's answer is read. Each shape has its own field names; see OppReaders. */
enum class Shape { JOBICY, HIMALAYAS, UNSTOP, DEVPOST, DEVFOLIO, CONFS, FEED, JSON_LD_EVENTS, PAGE_LIST, ONE_PAGE, HN, STACK, GITHUB }

/** One list or page an opportunity search reads. The url holds {word}, {country}, {city}, {City}, {year}, {phrase} or {epoch}, filled in URL-encoded. */
data class OppSource(val name: String, val url: String, val shape: Shape, val kind: OppKind)

/** The lists and pages of areas/opportunities.md, as data. */
object OppSources {
    val ALL = listOf(
        OppSource("jobicy", "https://jobicy.com/api/jobs?count=50&geo={country}", Shape.JOBICY, OppKind.WORK),
        OppSource("himalayas", "https://himalayas.app/jobs/api/search?q={word}&country=IN&sort=recent", Shape.HIMALAYAS, OppKind.WORK),
        OppSource("wwr", "https://weworkremotely.com/remote-jobs.rss", Shape.FEED, OppKind.WORK),
        OppSource("hasjob", "https://hasjob.co/feed", Shape.FEED, OppKind.WORK),
        OppSource(
            "unstop-jobs", "https://unstop.com/api/public/opportunity/search-result?opportunity=jobs&per_page=20&oppstatus=open",
            Shape.UNSTOP, OppKind.WORK,
        ),
        OppSource(
            "unstop-scholarships", "https://unstop.com/api/public/opportunity/search-result?opportunity=scholarships&per_page=20&oppstatus=open",
            Shape.UNSTOP, OppKind.FUNDING,
        ),
        OppSource(
            "unstop-competitions", "https://unstop.com/api/public/opportunity/search-result?opportunity=competitions&per_page=20&oppstatus=open",
            Shape.UNSTOP, OppKind.FUNDING,
        ),
        OppSource("bioscience", "https://indiabioscience.org/feed", Shape.FEED, OppKind.FUNDING),
        OppSource("opportunitiescircle", "https://www.opportunitiescircle.com/feed/", Shape.FEED, OppKind.FUNDING),
        OppSource("fundsforngos", "https://www2.fundsforngos.org/feed/", Shape.FEED, OppKind.FUNDING),
        OppSource("devpost", "https://devpost.com/api/hackathons?status[]=open", Shape.DEVPOST, OppKind.FUNDING),
        OppSource("inlaks", "https://www.inlaksfoundation.org/opportunities/", Shape.PAGE_LIST, OppKind.FUNDING),
        OppSource("artist-communities", "https://artistcommunities.org/directory/open-calls", Shape.PAGE_LIST, OppKind.FUNDING),
        OppSource("luma", "https://lu.ma/{city}", Shape.JSON_LD_EVENTS, OppKind.EVENT),
        OppSource("meetup", "https://www.meetup.com/find/?location=in--{City}&source=EVENTS", Shape.JSON_LD_EVENTS, OppKind.EVENT),
        OppSource("eventbrite-india", "https://www.eventbrite.com/d/india--{city}/events/", Shape.JSON_LD_EVENTS, OppKind.EVENT),
        OppSource("eventbrite-online", "https://www.eventbrite.com/d/online/events/", Shape.JSON_LD_EVENTS, OppKind.EVENT),
        OppSource("dev-events", "https://dev.events/AS/IN/tech", Shape.JSON_LD_EVENTS, OppKind.EVENT),
        OppSource("devfolio", "https://api.devfolio.co/api/hackathons?filter=application_open&page=1&limit=20", Shape.DEVFOLIO, OppKind.EVENT),
        OppSource(
            "confs", "https://raw.githubusercontent.com/tech-conferences/conference-data/main/conferences/{year}/general.json",
            Shape.CONFS, OppKind.EVENT,
        ),
        OppSource(
            "hn", "https://hn.algolia.com/api/v1/search_by_date?tags=comment&advancedSyntax=true&query=%22{phrase}%22%20{word}" +
                "&numericFilters=created_at_i%3E{epoch}",
            Shape.HN, OppKind.GAP,
        ),
        OppSource(
            "softwarerecs", "https://api.stackexchange.com/2.3/search/advanced?q={word}&site=softwarerecs&order=desc&sort=creation&pagesize=30",
            Shape.STACK, OppKind.GAP,
        ),
        OppSource(
            "webapps", "https://api.stackexchange.com/2.3/search/advanced?q={word}&site=webapps&order=desc&sort=creation&pagesize=30",
            Shape.STACK, OppKind.GAP,
        ),
        OppSource(
            "github", "https://api.github.com/search/issues?q={word}+label:enhancement+state:open&sort=reactions&order=desc&per_page=20",
            Shape.GITHUB, OppKind.GAP,
        ),
    )

    /** The values of {phrase}: one call for each. */
    val PHRASES = listOf("i wish there was", "why is there no", "is there a tool")

    private val PLACEHOLDER = Regex("""\{(\w+)\}""")

    /** The address with its placeholders filled in, or null when a placeholder has no value. */
    fun urlOf(source: OppSource, values: Map<String, String>): String? {
        var missing = false
        val city = values["city"]
        val all = if (city == null) values else
            values + ("city" to city.lowercase()) + ("City" to city.replaceFirstChar { it.uppercase() })
        val url = PLACEHOLDER.replace(source.url) { m ->
            all[m.groupValues[1]]?.let { URLEncoder.encode(it, "UTF-8") } ?: run { missing = true; "" }
        }
        return url.takeUnless { missing }
    }
}
