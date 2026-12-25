package dev.oneapp.core.research.search

import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.Place
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.IOException
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OtherSearchTest {
    private val clock = TestClock()
    private val net = FakeNet()
    private val noRest = object : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) {}
    }
    private val http = Http(net.client(), Pacer(noRest, clock) { })

    private fun ms(text: String) = Instant.parse(text).toEpochMilli()
    private fun query(text: String) = PlanQuery(text, Place.FORUMS, "en")

    private val now = ms("2026-12-23T00:00:00Z")
    private val since = ms("2026-11-25T00:00:00Z")

    // ---- GitHub ----

    private val repoAnswer = """{"total_count":2,"items":[
        {"full_name":"kiln-lab/kiln","html_url":"https://github.com/kiln-lab/kiln","description":"A kiln planner",
         "created_at":"2026-12-15T09:00:00Z","pushed_at":"2026-12-20T09:00:00Z","stargazers_count":120},
        {"full_name":"kiln-lab/old","html_url":"https://github.com/kiln-lab/old","description":null,
         "created_at":"2026-11-01T09:00:00Z","pushed_at":"2026-12-22T09:00:00Z"}]}"""

    @Test fun githubNewMapsNameLinkDescriptionAndCreationDate() = runBlocking {
        net.on("api.github.com/search/repositories", repoAnswer)
        assertEquals(
            listOf(Hit("https://github.com/kiln-lab/kiln", "kiln-lab/kiln", "A kiln planner", "github.com", ms("2026-12-15T09:00:00Z"), "en")),
            githubNew(http, query("kiln"), since, now, key = null),
        )
    }

    @Test fun githubNewAsksForReposCreatedInTheLast60DaysSortedByStars() = runBlocking {
        net.on("api.github.com/search/repositories", """{"items":[]}""")
        githubNew(http, query("kiln"), since, now, key = null)
        val asked = net.asked.single().url.toString()
        assertTrue("sort=stars" in asked, asked)
        assertTrue("2026-10-24" in asked, asked)
    }

    @Test fun githubActiveAsksForRecentlyPushedSmallReposSortedByUpdate() = runBlocking {
        net.on("api.github.com/search/repositories", repoAnswer)
        val hits = githubActive(http, query("kiln"), since, now, key = null)
        val asked = net.asked.single().url.toString()
        assertTrue("sort=updated" in asked, asked)
        assertTrue("2026-12-02" in asked, asked)
        assertTrue("stars%3A10..2000" in asked, asked)
        assertEquals(listOf("kiln-lab/old", "kiln-lab/kiln"), hits.map { it.title })
        assertEquals(ms("2026-12-22T09:00:00Z"), hits.first().publishedAt)
    }

    @Test fun githubSendsTheReadTokenOnlyWhenThereIsOne() = runBlocking {
        net.on("api.github.com/search/repositories", """{"items":[]}""")
        githubNew(http, query("kiln"), since, now, key = "ghp_test")
        assertEquals("Bearer ghp_test", net.asked.last().header("Authorization"))
        githubNew(http, query("kiln"), since, now, key = null)
        assertNull(net.asked.last().header("Authorization"))
    }

    // ---- Hacker News ----

    private val hnAnswer = """{"hits":[
        {"objectID":"50736518","title":"Kiln planner","url":"https://example.org/kiln","points":82,"num_comments":9,"created_at_i":1796246951},
        {"objectID":"50736519","title":"Ask HN: kilns?","url":null,"points":4,"num_comments":2,"created_at_i":1796246000},
        {"objectID":"50736520","title":"No points yet","url":"https://example.org/np","created_at_i":1796247000}],
        "nbHits":3,"page":0,"hitsPerPage":10}"""

    @Test fun hackerNewsMapsTitleLinkPointsCommentsAndTime() = runBlocking {
        net.on("hn.algolia.com/api/v1/search_by_date", hnAnswer)
        val first = hackerNews(http, query("kiln"), since).first { it.title == "Kiln planner" }
        assertEquals(Hit("https://example.org/kiln", "Kiln planner", null, "example.org", 1796246951L * 1000, "en", 82, 9), first)
    }

    @Test fun hackerNewsWithNoUrlGetsItsItemPage() = runBlocking {
        net.on("hn.algolia.com/api/v1/search_by_date", hnAnswer)
        val hit = hackerNews(http, query("kiln"), since).first { it.title == "Ask HN: kilns?" }
        assertEquals("https://news.ycombinator.com/item?id=50736519", hit.url)
        assertEquals("news.ycombinator.com", hit.site)
    }

    @Test fun aMissingFieldStaysNullAndTheItemIsKept() = runBlocking {
        net.on("hn.algolia.com/api/v1/search_by_date", """{"hits":[{"objectID":"7","title":"Bare story"}]}""")
        val hit = hackerNews(http, query("kiln"), since).single()
        assertEquals("Bare story", hit.title)
        assertNull(hit.points)
        assertNull(hit.comments)
        assertNull(hit.publishedAt)
    }

    @Test fun hackerNewsAsksForStoriesAfterSinceAndShowHnForShowHn() = runBlocking {
        net.on("hn.algolia.com/api/v1/search_by_date", """{"hits":[]}""")
        hackerNews(http, query("kiln"), since)
        val story = net.asked.last().url.toString()
        assertTrue("tags=story" in story, story)
        assertTrue("created_at_i%3E${since / 1000}" in story, story)
        showHn(http, query("kiln"), since)
        assertTrue("tags=show_hn" in net.asked.last().url.toString())
    }

    // ---- Bluesky ----

    private val blueskyAnswer = """{"posts":[
        {"uri":"at://did:plc:abc/app.bsky.feed.post/3n5kiln","author":{"did":"did:plc:abc","handle":"kilnfan.bsky.social"},
         "record":{"text":"New kiln   notes\nfrom the lab","createdAt":"2026-12-21T08:30:00.123Z"},
         "likeCount":7,"replyCount":2,"repostCount":1},
        {"uri":"at://did:plc:def/app.bsky.feed.post/3n6","author":{"did":"did:plc:def"},
         "record":{"text":"No handle here"}}],"hitsTotal":2}"""

    @Test fun blueskyMapsPostLinkTextTimeAndLikesAndReplies() = runBlocking {
        net.on("api.bsky.app/xrpc/app.bsky.feed.searchPosts", blueskyAnswer)
        val first = bluesky(http, query("kiln"), since, now).first { it.title.startsWith("New kiln") }
        assertEquals("https://bsky.app/profile/kilnfan.bsky.social/post/3n5kiln", first.url)
        assertEquals("New kiln notes from the lab", first.title)
        assertEquals(ms("2026-12-21T08:30:00.123Z"), first.publishedAt)
        assertEquals(7 to 2, first.points to first.comments)
        assertEquals("bsky.app", first.site)
    }

    @Test fun blueskyLinksByDidWhenTheHandleIsMissing() = runBlocking {
        net.on("api.bsky.app/xrpc/app.bsky.feed.searchPosts", blueskyAnswer)
        val hit = bluesky(http, query("kiln"), since, now).single { it.title == "No handle here" }
        assertEquals("https://bsky.app/profile/did:plc:def/post/3n6", hit.url)
        assertNull(hit.publishedAt)
        assertNull(hit.points)
    }

    @Test fun blueskyAsksForLatestPostsBetweenSinceAndNow() = runBlocking {
        net.on("api.bsky.app/xrpc/app.bsky.feed.searchPosts", """{"posts":[]}""")
        bluesky(http, query("kiln"), since, now)
        val asked = net.asked.single().url.toString()
        assertTrue("sort=latest" in asked, asked)
        assertTrue("since=2026-11-25T00%3A00%3A00Z" in asked, asked)
        assertTrue("until=2026-12-23T00%3A00%3A00Z" in asked, asked)
    }

    // ---- iTunes ----

    private val itunesAnswer = """{"resultCount":2,"results":[
        {"collectionName":"Kiln Talk","collectionViewUrl":"https://podcasts.apple.com/in/podcast/kiln-talk/id1?uo=4",
         "artistName":"Asha","releaseDate":"2026-12-15T10:00:00Z"},
        {"collectionName":"No link show","releaseDate":"2026-12-16T10:00:00Z"}]}"""

    @Test fun itunesMapsShowNameLinkMakerAndLatestDate() = runBlocking {
        net.on("itunes.apple.com/search", itunesAnswer)
        assertEquals(
            listOf(Hit("https://podcasts.apple.com/in/podcast/kiln-talk/id1?uo=4", "Kiln Talk", "Asha", "podcasts.apple.com", ms("2026-12-15T10:00:00Z"), "en")),
            itunes(http, query("kiln"), since),
        )
        assertTrue("country=IN" in net.asked.single().url.toString())
        assertTrue("entity=podcast" in net.asked.single().url.toString())
    }

    // ---- IzzyOnDroid ----

    private val izzyIndex = """{"repo":{"name":"IzzyOnDroid"},"packages":{
        "dev.kiln.notes":{"metadata":{"name":"Kiln Notes","summary":"Keep logs for every kiln firing.","added":1796246951000,"lastUpdated":1796246951000}},
        "dev.kiln.old":{"metadata":{"name":"Old Kiln","summary":"Kiln app.","added":1700000000000}},
        "dev.other.app":{"metadata":{"name":"Kilnworks Tracker","summary":"Tracks weather.","added":1796246951000}},
        "dev.bare":{"metadata":{"added":1796246951000}}}}"""

    @Test fun izzyKeepsAppsThatHoldEveryWordOfTheQueryAndWereAddedSinceTheTime() {
        assertEquals(
            listOf(Hit("https://apt.izzysoft.de/fdroid/index/apk/dev.kiln.notes", "Kiln Notes", "Keep logs for every kiln firing.", "apt.izzysoft.de", 1796246951000L, "en")),
            izzy(izzyIndex, "kiln notes", since),
        )
    }

    @Test fun izzyMatchesWholeWordsOnly() {
        val ids = izzy(izzyIndex, "kiln", 0).map { it.url.substringAfterLast('/') }.toSet()
        assertEquals(setOf("dev.kiln.notes", "dev.kiln.old"), ids)
    }

    @Test fun izzyWithAnEmptyQueryOrBrokenIndexFindsNothing() {
        assertEquals(emptyList(), izzy(izzyIndex, "  ", since))
        assertEquals(emptyList(), izzy("<<not json", "kiln", since))
    }

    // ---- broken answers ----

    @Test fun aBrokenBodyGivesNothing() = runBlocking {
        val broken = "<<not json"
        net.on("hn.algolia.com", broken)
        net.on("api.github.com", broken)
        net.on("api.bsky.app", broken)
        net.on("itunes.apple.com", broken)
        assertEquals(emptyList(), hackerNews(http, query("kiln"), 0))
        assertEquals(emptyList(), showHn(http, query("kiln"), 0))
        assertEquals(emptyList(), githubNew(http, query("kiln"), 0, now, null))
        assertEquals(emptyList(), githubActive(http, query("kiln"), 0, now, null))
        assertEquals(emptyList(), bluesky(http, query("kiln"), 0, now))
        assertEquals(emptyList(), itunes(http, query("kiln"), 0))
    }

    @Test fun aFailedAnswerIsAnErrorTheCallerSees() = runBlocking {
        net.on("hn.algolia.com", "", code = 429)
        assertFailsWith<IOException> { hackerNews(http, query("kiln"), 0) }
        Unit
    }

    // ---- App Store ----

    @Test fun appStoreMapsAppsReleasedSinceTheTimeWithTheirPrice() = runBlocking {
        net.on("itunes.apple.com/search", """{"results":[
            {"trackName":"Kiln Log","trackViewUrl":"https://apps.apple.com/in/app/kiln-log/id2?uo=4","formattedPrice":"₹499",
             "description":"Logs every firing.","releaseDate":"2026-12-15T10:00:00Z","sellerName":"Asha"},
            {"trackName":"Old Kiln","trackViewUrl":"https://apps.apple.com/in/app/old/id3","releaseDate":"2019-01-01T00:00:00Z"},
            {"trackName":"No link","releaseDate":"2026-12-16T10:00:00Z"}]}""")
        assertEquals(
            listOf(Hit("https://apps.apple.com/in/app/kiln-log/id2?uo=4", "Kiln Log", "Price on the App Store: ₹499.\nLogs every firing.",
                "apps.apple.com", ms("2026-12-15T10:00:00Z"), "en")),
            appStore(http, query("kiln"), since),
        )
        val asked = net.asked.single().url
        assertEquals(listOf("software", "software", "in"), listOf("media", "entity", "country").map { asked.queryParameter(it) })
    }

    @Test fun appStoreGivesNothingForABrokenAnswer() = runBlocking {
        net.on("itunes.apple.com", "<<not json")
        assertEquals(emptyList(), appStore(http, query("kiln"), 0))
    }
}
