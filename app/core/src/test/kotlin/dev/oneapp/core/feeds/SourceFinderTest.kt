package dev.oneapp.core.feeds

import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMemory
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.core.research.search.Hit
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SourceFinderTest {
    private class Rests : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) = Unit
    }

    /** No key and no free allowance: a name's web search finds nothing, as it does on a phone with no keys. */
    private object NoKeys : Keys {
        override fun get(name: KeyName): String? = null
    }

    private object NoMeter : SearchMeter {
        override suspend fun freeLeftToday(name: String): Int = 0
        override suspend fun order(): List<String> = emptyList()
        override suspend fun mayPay(usd: Double): Boolean = false
        override suspend fun used(name: String, usd: Double): Double = 0.0
        override suspend fun down(name: String, why: String?) = Unit
    }

    private object NoMemory : SearchMemory {
        override suspend fun get(key: String): Pair<Long, List<Hit>>? = null
        override suspend fun put(key: String, hits: List<Hit>) = Unit
    }

    private class Rig {
        val clock = TestClock()
        val net = FakeNet()
        val http = Http(net.client(), Pacer(Rests(), clock) { })
        val finder = SourceFinder(http, SearchDesk(http, NoKeys, NoMeter, NoMemory, clock), clock)

        suspend fun find(input: String): Found = finder.find(input)
    }

    private val rfc822 = "Tue, 22 Dec 2026 10:00:00 +0000"
    private val newest = Instant.parse("2026-12-22T10:00:00Z").toEpochMilli()

    /** An RSS feed with one item per title, all published on [rfc822]. */
    private fun rss(title: String, vararg items: String): String =
        """<?xml version="1.0"?><rss version="2.0"><channel><title>$title</title><link>https://example.org/</link>""" +
            items.mapIndexed { i, t -> "<item><title>$t</title><link>https://example.org/$i</link><guid>g$i</guid><pubDate>$rfc822</pubDate></item>" }.joinToString("") +
            "</channel></rss>"

    private fun Found.only(): Choice = choices.single()

    // I7.1 Passes when 1: a channel link gives its feed address, and no page is fetched

    @Test fun aChannelLinkGivesItsFeedAddressAndFetchesNoPage() = runBlocking {
        val rig = Rig()
        rig.net.on("feeds/videos.xml?channel_id=UCsBjURrPoezykLs9EqgamOA", rss("Fireship", "Newest video"))
        val found = rig.find("youtube.com/channel/UCsBjURrPoezykLs9EqgamOA")
        val choice = found.only()
        assertEquals("https://www.youtube.com/feeds/videos.xml?channel_id=UCsBjURrPoezykLs9EqgamOA", choice.address)
        assertEquals(SourceKind.YOUTUBE, choice.kind)
        assertEquals("Fireship", choice.title)
        assertEquals(newest, choice.lastAt)
        assertTrue(rig.net.asked.all { it.url.toString().contains("/feeds/videos.xml") }, "only the feed is asked for")
    }

    // I7.1 Passes when 2: Reddit and Spotify music give their messages and add nothing

    @Test fun redditAndSpotifyMusicGiveTheirMessagesAndAddNothing() = runBlocking {
        val rig = Rig()
        val reddit = rig.find("reddit.com/r/LocalLLaMA")
        assertEquals(emptyList(), reddit.choices)
        assertEquals("Reddit closed its feeds. I can look at it through web searches instead.", reddit.message)
        val music = rig.find("open.spotify.com/track/x")
        assertEquals(emptyList(), music.choices)
        assertEquals("I can follow podcasts there, not music.", music.message)
        assertTrue(rig.net.asked.isEmpty(), "neither message asks the internet for anything")
    }

    // I7.1 rows of the table

    @Test fun aHandleIsReadFromItsCanonicalTagNotTheFirstChannelId() = runBlocking {
        val rig = Rig()
        rig.net.on("youtube.com/@TechnicalGuruji", """<html>"channelId":"UCsBjURrPoezykLs9EqgamOA" <link rel="canonical" href="https://www.youtube.com/channel/UCOhHO2ICt0ti9KAh-QHvttQ"></html>""")
        rig.net.on("channel_id=UCOhHO2ICt0ti9KAh-QHvttQ", rss("Technical Guruji", "A video"))
        assertEquals("https://www.youtube.com/feeds/videos.xml?channel_id=UCOhHO2ICt0ti9KAh-QHvttQ", rig.find("https://youtube.com/@TechnicalGuruji").only().address)
    }

    @Test fun aVideoLinkReadsTheChannelOfTheVideoFromTheWatchPage() = runBlocking {
        val rig = Rig()
        rig.net.on("watch?v=dQw4w9WgXcQ", """var x = {"videoDetails":{"videoId":"dQw4w9WgXcQ","channelId":"UCsBjURrPoezykLs9EqgamOA","title":"A"}};""")
        rig.net.on("channel_id=UCsBjURrPoezykLs9EqgamOA", rss("Fireship", "A video"))
        assertEquals("Fireship", rig.find("https://youtu.be/dQw4w9WgXcQ").only().title)
    }

    @Test fun aPlaylistLinkGivesThePlaylistFeed() = runBlocking {
        val rig = Rig()
        rig.net.on("playlist_id=PL123abc", rss("A playlist", "First"))
        assertEquals("https://www.youtube.com/feeds/videos.xml?playlist_id=PL123abc", rig.find("youtube.com/playlist?list=PL123abc").only().address)
    }

    @Test fun aSpotifyLinkThatNamesALanguageIsStillRead() = runBlocking {
        val rig = Rig()
        assertEquals("I can follow podcasts there, not music.", rig.find("open.spotify.com/intl-de/track/x").message)
        assertEquals("I couldn't find this show's open feed. It may be only on Spotify. Paste its RSS link if it has one.",
            rig.find("open.spotify.com/intl-de/show/x").message)
    }

    @Test fun anAddressThatCannotBeReadGivesTheMessageAndNoFault() = runBlocking {
        assertEquals("I couldn't find a feed there.", Rig().find("example.com/a|b").message)
    }

    @Test fun aSpotifyShowFollowsTheFeedWhoseItemHasTheLatestEpisodeTitle() = runBlocking {
        val rig = Rig()
        rig.net.on("/oembed", """{"title":"#2599 - Lucy Biggers","provider_name":"Spotify"}""")
        rig.net.on("open.spotify.com/show/SHOW1", """<html><meta property="og:title" content="The Joe Rogan Experience"></html>""")
        rig.net.on("itunes.apple.com/search", """{"resultCount":1,"results":[{"collectionName":"The Joe Rogan Experience","feedUrl":"https://feeds.example.org/rogan.xml","releaseDate":"2026-12-20T00:00:00Z"}]}""")
        rig.net.on("feeds.example.org/rogan.xml", rss("Rogan", "#2598 - Someone", "#2599 - Lucy Biggers"))
        val choice = rig.find("https://open.spotify.com/show/SHOW1").only()
        assertEquals("https://feeds.example.org/rogan.xml", choice.address)
        assertEquals(SourceKind.PODCAST, choice.kind)
        assertEquals("The Joe Rogan Experience", choice.title)
    }

    @Test fun aSpotifyShowWhoseFeedHasNoMatchingEpisodeGivesTheMessage() = runBlocking {
        val rig = Rig()
        rig.net.on("/oembed", """{"title":"#507 – Anthropic"}""")
        rig.net.on("open.spotify.com/show/SHOW2", """<html><meta property="og:title" content="Lex Fridman Podcast"></html>""")
        rig.net.on("itunes.apple.com/search", """{"results":[{"collectionName":"Other","feedUrl":"https://feeds.example.org/other.xml"}]}""")
        rig.net.on("feeds.example.org/other.xml", rss("Other", "Something else"))
        val found = rig.find("open.spotify.com/show/SHOW2")
        assertEquals(emptyList(), found.choices)
        assertEquals("I couldn't find this show's open feed. It may be only on Spotify. Paste its RSS link if it has one.", found.message)
    }

    @Test fun anApplePodcastsLinkLooksUpTheShowsFeed() = runBlocking {
        val rig = Rig()
        rig.net.on("itunes.apple.com/lookup?id=123456", """{"resultCount":1,"results":[{"collectionName":"Hard Fork","feedUrl":"https://feeds.example.org/hard.xml"}]}""")
        rig.net.on("feeds.example.org/hard.xml", rss("Hard Fork", "An episode"))
        val choice = rig.find("https://podcasts.apple.com/us/podcast/hard-fork/id123456").only()
        assertEquals("Hard Fork", choice.title)
        assertEquals(SourceKind.PODCAST, choice.kind)
    }

    @Test fun aGithubRepoFollowsItsReleases() = runBlocking {
        val rig = Rig()
        rig.net.on("github.com/owner/name/releases.atom", rss("Releases", "v1.0"))
        assertEquals("https://github.com/owner/name/releases.atom", rig.find("github.com/owner/name").only().address)
    }

    @Test fun aMediumNameAndABlueskyProfileBecomeTheirFeeds() = runBlocking {
        val rig = Rig()
        rig.net.on("medium.com/feed/@ev", rss("Ev", "A post"))
        rig.net.on("bsky.app/profile/simonwillison.net/rss", rss("Simon", "A skeet"))
        assertEquals("https://medium.com/feed/@ev", rig.find("medium.com/@ev").only().address)
        assertEquals("https://bsky.app/profile/simonwillison.net/rss", rig.find("bsky.app/profile/simonwillison.net").only().address)
    }

    @Test fun hackerNewsIsAForumWithItsStories() = runBlocking {
        val rig = Rig()
        rig.net.on("hn.algolia.com/api/v1/search_by_date", """{"hits":[{"objectID":"1","title":"A story","url":"https://example.org/a","created_at_i":1796246951,"points":82,"num_comments":9}]}""")
        val choice = rig.find("news.ycombinator.com").only()
        assertEquals("https://hn.algolia.com/api/v1/search_by_date?tags=story&numericFilters=points>50", choice.address)
        assertEquals(SourceKind.FORUM, choice.kind)
        assertEquals("Hacker News", choice.title)
    }

    // FollowSource looks a choice's address up once more: it has to lead to the same feed.

    @Test fun theAddressOfAChoiceFindsThatChoiceAgain() = runBlocking {
        val rig = Rig()
        val feed = rss("A feed", "A post")
        val story = """{"hits":[{"objectID":"1","title":"A story","url":"https://example.org/a","created_at_i":1796246951,"points":82,"num_comments":9}]}"""
        rig.net.on("feeds/videos.xml", feed).on("medium.com/feed/@ev", feed).on("hn.algolia.com", story)
        for (address in listOf(
            "https://www.youtube.com/feeds/videos.xml?channel_id=UCsBjURrPoezykLs9EqgamOA",
            "https://www.youtube.com/feeds/videos.xml?playlist_id=PL123abc",
            "https://medium.com/feed/@ev",
        )) assertEquals(address, rig.find(address).only().address)
        val hn = "https://hn.algolia.com/api/v1/search_by_date?tags=story&numericFilters=points>50"
        assertEquals(hn, rig.find(hn).only().address)
        for (link in listOf("lobste.rs", "lobste.rs/t/java", "meta.discourse.org/latest", "meta.discourse.org/c/support", "stackoverflow.com/questions/tagged/kotlin")) {
            rig.net.on(link.substringBefore('/').replace("stackoverflow.com", "api.stackexchange.com"), forumAnswer(link))
            val first = rig.find(link).only()
            val again = rig.find(first.address).only()
            assertEquals(first.address to first.title, again.address to again.title, link)
            assertEquals(SourceKind.FORUM, again.kind)
        }
    }

    private fun forumAnswer(link: String): String = when {
        link.startsWith("lobste.rs") -> """[{"short_id":"a","title":"A story","url":"https://example.org/a","created_at":"2026-12-22T10:00:00Z","score":9,"comment_count":2,"comments_url":"https://lobste.rs/s/a"}]"""
        link.startsWith("meta.") -> """{"topic_list":{"topics":[{"id":1,"title":"A topic","slug":"a-topic","created_at":"2026-12-22T10:00:00Z","like_count":9,"posts_count":3}]}}"""
        else -> """{"items":[{"question_id":1,"title":"A question","link":"https://stackoverflow.com/q/1","creation_date":1796246951,"score":9,"answer_count":1}]}"""
    }

    @Test fun aPageGivesTheFeedItPointsToThenTheUsualPlaces() = runBlocking {
        val rig = Rig()
        rig.net.on("example.substack.com", """<html><head><link rel="alternate" type="application/rss+xml" href="/feed"></head></html>""")
        rig.net.on("example.substack.com/feed", rss("Substack", "A post"))
        assertEquals("https://example.substack.com/feed", rig.find("https://example.substack.com").only().address)

        val hugo = Rig()
        hugo.net.on("gohugo.test", "<html><body>No link here</body></html>")
        hugo.net.on("gohugo.test/index.xml", rss("Hugo", "A release note"))
        assertEquals("https://gohugo.test/index.xml", hugo.find("https://gohugo.test").only().address)
    }

    @Test fun aFeedLinkIsFollowedAsItselfAndKeepsItsNewestDate() = runBlocking {
        val rig = Rig()
        rig.net.on("example.org/feed.xml", rss("Plain blog", "One", "Two"))
        val choice = rig.find("https://example.org/feed.xml").only()
        assertEquals(SourceKind.FEED, choice.kind)
        assertEquals("Plain blog", choice.title)
        assertEquals(newest, choice.lastAt)
    }

    @Test fun aPageWithNoFeedGivesTheMessage() = runBlocking {
        val rig = Rig()
        rig.net.on("example.org/page", "<html><body>Nothing to follow</body></html>")
        val found = rig.find("https://example.org/page")
        assertEquals(emptyList(), found.choices)
        assertEquals("I couldn't find a feed there.", found.message)
    }

    // I7.1 a name: podcasts and the YouTube handle, with spaces removed

    @Test fun aNameGivesThePodcastsAndTheYoutubeHandle() = runBlocking {
        val rig = Rig()
        rig.net.on("itunes.apple.com/search", """{"results":[{"collectionName":"Fireship Pod","feedUrl":"https://feeds.example.org/pod.xml","releaseDate":"2026-12-21T10:00:00Z"}]}""")
        rig.net.on("youtube.com/@Fireship", """<link rel="canonical" href="https://www.youtube.com/channel/UCsBjURrPoezykLs9EqgamOA">""")
        rig.net.on("channel_id=UCsBjURrPoezykLs9EqgamOA", rss("Fireship", "A video"))
        val found = rig.find("Fire ship")
        assertEquals(2, found.choices.size)
        assertEquals(SourceKind.PODCAST, found.choices[0].kind)
        assertEquals(Instant.parse("2026-12-21T10:00:00Z").toEpochMilli(), found.choices[0].lastAt)
        assertEquals(SourceKind.YOUTUBE, found.choices[1].kind)
        assertTrue(rig.net.asked.any { it.url.toString() == "https://www.youtube.com/@Fireship" }, "the handle has its spaces removed")
    }

    @Test fun aNameWithNothingFoundGivesTheMessage() = runBlocking {
        val rig = Rig()
        rig.net.on("itunes.apple.com/search", """{"resultCount":0,"results":[]}""")
        val found = rig.find("Zzqx Nothing")
        assertEquals(emptyList(), found.choices)
        assertEquals("I couldn't find a feed there.", found.message)
    }

    // I7.1 without a connection

    @Test fun withoutAConnectionTheMessageIsNeedsAConnection() = runBlocking {
        val rig = Rig()
        rig.net.offline = true
        val found = rig.find("youtube.com/channel/UCsBjURrPoezykLs9EqgamOA")
        assertEquals(emptyList(), found.choices)
        assertEquals("Needs a connection", found.message)
    }
}
