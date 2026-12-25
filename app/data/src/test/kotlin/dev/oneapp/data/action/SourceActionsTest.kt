package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMemory
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.core.research.search.Hit
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import dev.oneapp.data.memoryDb
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SourceActionsTest {
    private val clock = TestClock()
    private val db: AppDatabase = memoryDb()
    private val store = Store(db, clock)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(NoRests, clock) { })
    private val finder = SourceFinder(http, SearchDesk(http, NoKeys, NoMeter, NoMemory, clock), clock)
    private val runner = ActionRunner(store, listOf(SourceActions(finder)))

    @After fun close() = db.close()

    private fun sourceRows(): Int = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM source").use { it.moveToFirst(); it.getInt(0) }

    private fun fireship() {
        net.on("channel_id=UCsBjURrPoezykLs9EqgamOA", """<?xml version="1.0"?><rss version="2.0"><channel><title>Fireship</title>
            <link>https://www.youtube.com/</link><item><title>Newest</title><link>https://example.org/1</link><guid>g1</guid>
            <pubDate>Tue, 22 Dec 2026 10:00:00 +0000</pubDate></item></channel></rss>""")
    }

    private val channel = "youtube.com/channel/UCsBjURrPoezykLs9EqgamOA"

    @Test fun followingTwiceGivesOneSource() = runTest {
        fireship()
        val first = runner.run(Action.FollowSource(channel))
        val second = runner.run(Action.FollowSource(channel))
        assertEquals("Following Fireship", first.line)
        assertEquals("You already follow Fireship.", second.line)
        assertNull(second.logId, "following again changes nothing and writes no log")
        assertEquals(first.ids, second.ids)
        assertEquals(1, sourceRows())
        val row = assertNotNull(store.get(Tables.source, first.ids.single()))
        assertTrue(row.picked)
        assertEquals(SourceState.ACTIVE, row.state)
        assertEquals(SourceKind.YOUTUBE, row.kind)
    }

    // A ready plan's source has a random id; following its address by hand must find it, not add a second one.
    @Test fun followingASourceThatAReadyPlanAddedTakesThatOne() = runTest {
        fireship()
        val address = "https://www.youtube.com/feeds/videos.xml?channel_id=UCsBjURrPoezykLs9EqgamOA"
        store.write(By.ME, Action.BringIn("test", 1)) {
            did = "Planned"
            put(Tables.source, Source(id = "from-a-plan", kind = SourceKind.YOUTUBE, title = "Fireship", address = address, createdAt = now))
        }
        val followed = runner.run(Action.FollowSource(channel))
        assertEquals("Following Fireship", followed.line)
        assertEquals(listOf("from-a-plan"), followed.ids)
        assertEquals(1, sourceRows())
        assertTrue(assertNotNull(store.get(Tables.source, "from-a-plan")).picked)
    }

    @Test fun undoOfAStopMakesTheSourceActiveAgain() = runTest {
        fireship()
        val followed = runner.run(Action.FollowSource(channel))
        val stopped = runner.run(Action.StopSource(followed.ids.single()))
        assertEquals("Stopped Fireship", stopped.line)
        assertEquals(SourceState.STOPPED, assertNotNull(store.get(Tables.source, followed.ids.single())).state)
        store.undo(assertNotNull(stopped.logId))
        assertEquals(SourceState.ACTIVE, assertNotNull(store.get(Tables.source, followed.ids.single())).state)
    }

    @Test fun followingAStoppedSourceMakesItActiveAgain() = runTest {
        fireship()
        val followed = runner.run(Action.FollowSource(channel))
        runner.run(Action.StopSource(followed.ids.single()))
        val again = runner.run(Action.FollowSource(channel))
        assertEquals("Following Fireship", again.line)
        assertEquals(SourceState.ACTIVE, assertNotNull(store.get(Tables.source, followed.ids.single())).state)
        assertEquals(1, sourceRows())
    }

    @Test fun aFollowFromATopicLinksTheSourceToIt() = runTest {
        fireship()
        val done = runner.run(Action.FollowSource(channel, topicId = "topic-ai"))
        val link = assertNotNull(store.any(Tables.link, linkId("topic-ai", done.ids.single(), LinkRole.LOOKS_IN)))
        assertEquals(Kind.TOPIC, link.fromKind)
        assertEquals(Kind.SOURCE, link.toKind)
    }

    @Test fun severalMatchesAskForOneOnFollowingAndWriteNothing() = runTest {
        net.on("itunes.apple.com/search", """{"results":[{"collectionName":"A","feedUrl":"https://feeds.example.org/a.xml"},{"collectionName":"B","feedUrl":"https://feeds.example.org/b.xml"}]}""")
        net.on("youtube.com/@Fireship", "<html></html>")
        val error = assertFailsWith<CantDo> { runner.run(Action.FollowSource("Fireship")) }
        assertEquals("I found several. Pick one on Following.", error.message)
        assertEquals(0, sourceRows())
    }

    @Test fun aRedditLinkIsNotFollowedAndSaysSo() = runTest {
        val error = assertFailsWith<CantDo> { runner.run(Action.FollowSource("reddit.com/r/LocalLLaMA")) }
        assertEquals("Reddit closed its feeds. I can look at it through web searches instead.", error.message)
        assertEquals(0, sourceRows())
    }

    @Test fun withoutAConnectionNothingIsWritten() = runTest {
        fireship()
        net.offline = true
        val error = assertFailsWith<CantDo> { runner.run(Action.FollowSource(channel)) }
        assertEquals("Needs a connection", error.message)
        assertEquals(0, sourceRows())
    }

    @Test fun stoppingAnUnknownSourceSaysItIsGone() = runTest {
        val error = assertFailsWith<CantDo> { runner.run(Action.StopSource("no-such-source")) }
        assertEquals("That source is gone.", error.message)
    }

    @Test fun followingAgainAfterUndoBringsTheSourceBack() = runTest {
        fireship()
        val followed = runner.run(Action.FollowSource(channel))
        store.undo(assertNotNull(followed.logId))
        assertNull(store.get(Tables.source, followed.ids.single()))
        assertEquals("Following Fireship", runner.run(Action.FollowSource(channel)).line)
        assertEquals(SourceState.ACTIVE, assertNotNull(store.get(Tables.source, followed.ids.single())).state)
    }

    @Test fun aSourceAlreadyFollowedCanStillGoUnderATopic() = runTest {
        fireship()
        val followed = runner.run(Action.FollowSource(channel))
        assertEquals("Following Fireship", runner.run(Action.FollowSource(channel, topicId = "topic-ai")).line)
        assertNotNull(store.get(Tables.link, linkId("topic-ai", followed.ids.single(), LinkRole.LOOKS_IN)))
        assertEquals("You already follow Fireship.", runner.run(Action.FollowSource(channel, topicId = "topic-ai")).line)
    }

    private object NoRests : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) = Unit
    }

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

    // ---- one feed, written in two ways

    private fun feed(part: String, home: String, vararg entries: String) {
        val items = entries.joinToString("") { "<item><title>$it</title><link>https://blog.example.org/$it</link><guid>$it</guid></item>" }
        net.on(part, """<?xml version="1.0"?><rss version="2.0"><channel><title>Blog</title><link>$home</link>$items</channel></rss>""")
    }

    private suspend fun followBoth(first: String, second: String) {
        val one = runner.run(Action.FollowSource(first))
        val two = runner.run(Action.FollowSource(second))
        assertEquals("You already follow Blog.", two.line)
        assertEquals(one.ids, two.ids)
        assertEquals(1, sourceRows())
    }

    @Test fun anotherSpellingOfAFeedsAddressIsTheSameSource() = runTest {
        feed("example.org/feed", "https://blog.example.org/", "a", "b")
        followBoth("https://blog.example.org/feed", "http://www.blog.example.org/feed/")
    }

    @Test fun aSitesFeedIsTheOneFollowedThroughFeedburner() = runTest {
        feed("feeds.feedburner.com/Blog", "https://blog.example.org/", "a", "b")
        feed("blog.example.org/feed.xml", "https://blog.example.org/", "a", "b")
        net.on("https://own.example.org/", """<html><head><link rel="alternate" type="application/rss+xml" href="https://blog.example.org/feed.xml"></head></html>""")
        followBoth("https://feeds.feedburner.com/Blog", "https://own.example.org/")
        assertEquals("https://feeds.feedburner.com/Blog", store.get(Tables.source, store.db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source")).single().id)!!.address)
    }

    @Test fun anotherFeedOfTheSameSiteStaysASourceOfItsOwn() = runTest {
        feed("example.org/feed", "https://blog.example.org/", "a", "b")
        feed("example.org/comments", "https://blog.example.org/", "c", "d")
        runner.run(Action.FollowSource("https://blog.example.org/feed"))
        runner.run(Action.FollowSource("https://blog.example.org/comments"))
        assertEquals(2, sourceRows())
    }

    @Test fun aChannelsHandleAndItsIdAreOneSource() = runTest {
        fireship()
        net.on("youtube.com/@Fireship", """<link rel="canonical" href="https://www.youtube.com/channel/UCsBjURrPoezykLs9EqgamOA">""")
        val one = runner.run(Action.FollowSource("youtube.com/@Fireship"))
        assertEquals(one.ids, runner.run(Action.FollowSource(channel)).ids)
        assertEquals(1, sourceRows())
    }
}
