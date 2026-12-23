package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.action.Action
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.First
import dev.oneapp.data.RestStore
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedStepTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(StatusBook(store.db, clock)), clock) { })
    private val step = FeedStep(store, http, clock)
    private val address = "https://blog.example/feed.xml"

    @After fun close() = store.db.close()

    private fun ctx(online: Boolean = true) = StepContext(day = "2027-01-04", endsAt = clock.now() + HOUR_MS, online = online, clock = clock)

    private suspend fun addSource(addr: String = address, kind: SourceKind = SourceKind.FEED): Source {
        val s = Source(id = Ids.from("source|$addr"), kind = kind, title = "Blog", address = addr, picked = true, createdAt = clock.now())
        store.quiet { put(Tables.source, s) }
        return s
    }

    private suspend fun source(addr: String = address): Source = store.get(Tables.source, Ids.from("source|$addr"))!!

    private suspend fun items(): List<Item> = store.db.item().many(RoomRawQuery("SELECT * FROM item") { })

    private fun rss(vararg entries: String) =
        """<?xml version="1.0"?><rss version="2.0"><channel><title>Blog</title><link>https://blog.example/</link>${entries.joinToString("")}</channel></rss>"""

    private fun post(n: Int, date: String? = null) =
        "<item><title>Post $n</title><link>https://blog.example/p$n</link><guid>g$n</guid>${date?.let { "<pubDate>$it</pubDate>" }.orEmpty()}</item>"

    @Test fun undatedFirstCheckKeepsThreeAndTheRestIsNeverNew() = runTest {
        addSource()
        net.on(address, rss(*(1..15).map { post(it) }.toTypedArray()))
        step.run(ctx())
        val first = items()
        assertEquals(15, first.size)
        assertEquals(listOf("Post 1", "Post 2", "Post 3"), first.filter { it.state == ItemState.NEW }.map { it.title }.sorted())
        assertEquals(12, first.count { it.state == ItemState.DROPPED && it.dropWhy == DropReason.OLD })

        clock.forward(hours = 7)
        step.run(ctx())
        assertEquals(3, items().count { it.state == ItemState.NEW })
        assertEquals(15, items().size)
    }

    @Test fun undatedEntryAddedLaterIsNewOnceAndOnlyOnce() = runTest {
        addSource()
        net.on(address, rss(*(1..15).map { post(it) }.toTypedArray()))
        step.run(ctx())
        net.on(address, rss(*(1..16).map { post(it) }.toTypedArray()))
        clock.forward(hours = 7)
        step.run(ctx())
        assertEquals(4, items().count { it.state == ItemState.NEW })
        assertEquals(setOf("Post 1", "Post 2", "Post 3", "Post 16"), items().filter { it.state == ItemState.NEW }.map { it.title }.toSet())
        clock.forward(hours = 7)
        step.run(ctx())
        assertEquals(4, items().count { it.state == ItemState.NEW })
    }

    @Test fun datedFirstCheckTakesTheThreeNewestAndNothingOlder() = runTest {
        addSource()
        net.on(address, rss(post(1, "Mon, 4 Jan 2027 08:00:00 +0530"), post(2, "Sun, 3 Jan 2027 08:00:00 +0530"),
            post(3, "Sat, 2 Jan 2027 08:00:00 +0530"), post(4, "Fri, 1 Jan 2027 08:00:00 +0530"), post(5, "Thu, 31 Dec 2026 08:00:00 +0530")))
        step.run(ctx())
        assertEquals(setOf("Post 1", "Post 2", "Post 3"), items().filter { it.state == ItemState.NEW }.map { it.title }.toSet())
        assertEquals(2, items().count { it.state == ItemState.DROPPED })
        clock.forward(hours = 7)
        step.run(ctx())
        assertEquals(3, items().count { it.state == ItemState.NEW })
    }

    @Test fun sourceFailingAllWeekIsBrokenAndNotBefore() = runTest {
        addSource()
        net.on(address, "oops", code = 500)
        var sawBroken = false
        for (h in 0 until 9 * 24) {
            step.run(ctx())
            if (source().state == SourceState.BROKEN) sawBroken = true
            if (h < 6 * 24) assertTrue(source().state != SourceState.BROKEN, "broken before a week, hour $h")
            clock.forward(hours = 1)
        }
        assertTrue(sawBroken)
        assertEquals(SourceState.BROKEN, source().state)
        assertTrue(source().fails >= 3)
    }

    @Test fun offlineAsksNothing() = runTest {
        addSource()
        net.on(address, rss(post(1)))
        step.run(ctx(online = false))
        assertTrue(net.asked.isEmpty())
        assertEquals(0, items().size)
    }

    @Test fun movingDaysFillsTheDateBeforeTheRequest() = runTest {
        val since = "https://q.example/search?since={day-14}"
        addSource(since)
        net.on("q.example", rss(post(1)))
        step.run(ctx())
        assertTrue(net.asked.single().url.toString().contains("since=2026-12-21"), net.asked.single().url.toString())
    }

    @Test fun forumKeepsPointsAndComments() = runTest {
        val hn = "https://news.example/hn"
        addSource(hn, SourceKind.FORUM)
        net.on("news.example", """{"hits":[{"objectID":"101","title":"First","url":"https://a.example/1","created_at_i":1767500000,"points":60,"num_comments":4}]}""")
        step.run(ctx())
        val row = items().single()
        assertEquals("https://a.example/1", row.url)
        assertEquals(60, row.points)
        assertEquals(4, row.comments)
        assertEquals(ItemState.NEW, row.state)
    }

    @Test fun spareSourceIsReadOnlyWhenAnotherOfItsTopicIsBroken() = runTest {
        val spare = First.sources.first { it.spare && it.kind == SourceKind.FEED && "{" !in it.address }
        addSource()
        addSource(spare.address)
        val topic = "topic-gold"
        store.write(By.APP, Action.FollowSource(address)) {
            did = "Set up the topic's sources for the test"
            put(Tables.link, Link(id = Ids.from("look|$topic|a"), fromKind = Kind.TOPIC, fromId = topic, toKind = Kind.SOURCE,
                toId = source().id, role = LinkRole.LOOKS_IN, createdAt = clock.now()))
            put(Tables.link, Link(id = Ids.from("look|$topic|s"), fromKind = Kind.TOPIC, fromId = topic, toKind = Kind.SOURCE,
                toId = source(spare.address).id, role = LinkRole.LOOKS_IN, createdAt = clock.now()))
        }
        net.on(address, rss(post(1)))
        net.on(spare.address, rss(post(7)))

        step.run(ctx())
        assertTrue(net.asked.none { it.url.toString().startsWith(spare.address) }, "spare asked while its topic is fine")
        assertTrue(net.asked.any { it.url.toString() == address })

        store.quiet { put(Tables.source, source().copy(state = SourceState.BROKEN, nextCheckAt = null)) }
        clock.forward(hours = 1)
        step.run(ctx())
        assertTrue(net.asked.any { it.url.toString().startsWith(spare.address) }, "spare not asked after its topic broke")
    }

    @Test fun aForumThatGivesAFeedIsReadAsOne() = runTest {
        addSource(kind = SourceKind.FORUM)
        net.on(address, rss(post(1)))
        step.run(ctx())
        assertEquals("Post 1", items().single().title)
        assertEquals(clock.now(), source().lastNewAt)
        val first = source().lastNewAt
        clock.forward(hours = 7)
        step.run(ctx())
        assertEquals(first, source().lastNewAt)
    }
}
