package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.today
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.FollowLists
import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.research.First
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMemory
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.core.research.search.Hit
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import dev.oneapp.data.memoryDb
import dev.oneapp.data.work.FeedStep
import dev.oneapp.data.work.JudgeStep
import dev.oneapp.data.work.SourcesStep
import dev.oneapp.data.work.StepContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Many at once, a source under a topic, spares, and a site blocked from its card (RO-S1, RO-S2). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManySourcesTest {
    private val clock = TestClock()
    private val db: AppDatabase = memoryDb()
    private val store = Store(db, clock)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(NoRests, clock) { })
    private val finder = SourceFinder(http, SearchDesk(http, NoKeys, NoMeter, NoMemory, clock), clock)
    private val runner = ActionRunner(store, listOf(SourceActions(finder), ResearchActions(NoStarter)))
    private val many = ManySources(store, finder)
    private val feeds = FeedStep(store, http, clock)

    @After fun close() = db.close()

    private fun context() = StepContext(clock.today().toString(), clock.now() + 600_000, true, clock)
    private suspend fun sources() = db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source WHERE deletedAt IS NULL ORDER BY address"))
    private suspend fun findings() = db.daoOf(Tables.finding).many(RoomRawQuery("SELECT * FROM finding WHERE deletedAt IS NULL ORDER BY title"))
    private suspend fun log() = db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log ORDER BY at, rev"))

    private fun rss(title: String, vararg items: String, link: String = "") = """<?xml version="1.0"?><rss version="2.0"><channel><title>$title</title>$link
        ${items.joinToString("") { "<item><title>$it</title><link>https://example.org/${it.hashCode()}</link><guid>$it</guid></item>" }}</channel></rss>"""

    private fun opml(n: Int) = """<opml version="2.0"><body><outline text="Folder">${(1..n).joinToString("") {
        """<outline type="rss" text="Feed $it" xmlUrl="https://site$it.example/feed"/>"""
    }}</outline></body></opml>"""

    private suspend fun source(id: String, address: String, picked: Boolean = true, state: SourceState = SourceState.ACTIVE, kind: SourceKind = SourceKind.FEED, lastOkAt: Long? = null) =
        store.quiet { put(Tables.source, Source(id = id, kind = kind, title = id, address = address, picked = picked, state = state, lastOkAt = lastOkAt, createdAt = now)) }

    private suspend fun topic(id: String, title: String) = store.write(By.APP, Action.CheckNow()) {
        did = "Made $title"
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, state = TopicState.ACTIVE, stateSince = now, createdAt = now, updatedAt = now))
    }

    @Test fun manyAreOneLineAndOneUndoAndTheNumbersAddUp(): Unit = runBlocking {
        source("old1", "https://site1.example/feed")
        source("old2", "https://site2.example/feed/")
        val checked = many.check(FollowLists.file(opml(40).byteInputStream()))
        assertEquals(38, checked.found.size)
        assertEquals(2, checked.already)
        assertTrue(net.asked.isEmpty(), "nothing is asked before my yes")
        val done = many.follow(checked.found)
        assertEquals("Followed 38 sources", done.line)
        assertEquals(40, sources().size)
        assertEquals(listOf("Followed 38 sources"), log().map { it.did })
        store.undo(done.logId!!)
        assertEquals(listOf("old1", "old2"), sources().map { it.id })
    }

    @Test fun thirtyChannelsFromTakeoutWithoutARequest(): Unit = runBlocking {
        val csv = "Channel Id,Channel Url,Channel Title\n" + (10..39).joinToString("\n") { "UCsBjURrPoezykLs9Eqgam$it,x,Channel $it" }
        val checked = many.check(FollowLists.file(csv.byteInputStream()))
        assertEquals(30, checked.found.size)
        assertTrue(net.asked.isEmpty())
        assertEquals("Followed 30 sources", many.follow(checked.found).line)
        val rows = sources()
        assertEquals(30, rows.count { it.kind == SourceKind.YOUTUBE && it.picked })
        assertEquals("Channel 10", rows.first().title)
        assertTrue(net.asked.isEmpty())
    }

    @Test fun aPageIsLookedIntoOnlyAfterTheYes(): Unit = runBlocking {
        net.on("blog.example.com", rss("Prints", "One"))
        val checked = many.check(FollowLists.lines("blog.example.com\nnothing.example.com"))
        assertTrue(net.asked.isEmpty())
        val done = many.follow(checked.found)
        assertEquals("Followed 1 source", done.line)
        assertEquals(listOf("nothing.example.com"), done.missed)
        assertEquals("Prints", sources().single().title)
    }

    @Test fun followingOpmlBroughtIntoAnEmptyAppFollowsTheSame(): Unit = runBlocking {
        source("a", "https://a.example/feed")
        source("b", "https://www.youtube.com/feeds/videos.xml?channel_id=UCsBjURrPoezykLs9EqgamOA", kind = SourceKind.YOUTUBE)
        val before = sources().map { it.address to it.kind }
        val text = FollowLists.opml(sources())!!
        sources().forEach { row -> store.quiet { bin(Tables.source, row) } }
        many.follow(many.check(FollowLists.file(text.byteInputStream())).found)
        assertEquals(before, sources().map { it.address to it.kind })
    }

    @Test fun aChannelUnderKotlinBringsItsVideosThereAndNotForThisTopicKeepsItFollowed(): Unit = runBlocking {
        topic("kotlin", "Kotlin")
        net.on("channel_id=UCsBjURrPoezykLs9EqgamOA", rss("Fireship", "A video about something else"))
        val done = runner.run(Action.FollowSource("youtube.com/channel/UCsBjURrPoezykLs9EqgamOA", topicId = "kotlin"))
        val id = done.ids.single()
        clock.forward(days = 0)
        assertEquals(1, feeds.readNew(context()))
        assertEquals(0, feeds.readNew(context()), "read once, it isn't new any more")
        JudgeStep(store).run(context())
        assertEquals("kotlin", findings().single().topicId)

        val off = runner.run(Action.SourceInTopic(id, "kotlin", on = false))
        assertEquals("Fireship is not for Kotlin", off.line)
        val row = store.get(Tables.source, id)!!
        assertTrue(row.picked && row.state == SourceState.ACTIVE)
        assertNull(runner.run(Action.SourceInTopic(id, "kotlin", on = false)).logId)
        store.undo(off.logId!!)
        assertEquals("You already follow Fireship.", runner.run(Action.FollowSource(row.address, topicId = "kotlin")).line)
        assertEquals("Added Fireship to Kotlin", run { runner.run(Action.SourceInTopic(id, "kotlin", false)); runner.run(Action.SourceInTopic(id, "kotlin", true)).line })
    }

    @Test fun aSpareThatTakesOverIsSaidOnce(): Unit = runBlocking {
        val spare = First.sources.first { it.spare }
        topic("t", "Topic")
        source("main", "https://main.example/feed", state = SourceState.BROKEN, lastOkAt = clock.now())
        store.quiet { put(Tables.source, store.db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source WHERE id = 'main'")).single().copy(nextCheckAt = now + 30 * 86_400_000L)) }
        source("spare", spare.address, picked = false, kind = spare.kind)
        store.write(By.ME, Action.BringIn("test", 1)) {
            did = "linked"
            link(Kind.TOPIC to "t", Kind.SOURCE to "main", LinkRole.LOOKS_IN, By.ME)
            link(Kind.TOPIC to "t", Kind.SOURCE to "spare", LinkRole.LOOKS_IN, By.ME)
        }
        feeds.run(context())
        clock.forward(days = 2)
        feeds.run(context())
        assertEquals(listOf("Reading spare while main doesn't answer."), log().map { it.did }.filter { it.startsWith("Reading") })
    }

    @Test fun aSiteOnlyASearchKnowsIsNeverFetchedAndBlockedNothingComes(): Unit = runBlocking {
        source("site", "bad.example", picked = false, kind = SourceKind.SITE)
        feeds.run(context())
        assertTrue(net.asked.isEmpty())
        runner.run(Action.JudgeSource("site", SourceRule.BLOCK))
        store.quiet {
            db.item().add(Item(id = "i", url = "https://bad.example/a", canonicalUrl = "https://bad.example/a", title = "Something", seenAt = now))
        }
        JudgeStep(store).run(context())
        assertTrue(findings().isEmpty())
    }

    @Test fun aChannelThatKeepsTurningUpIsOfferedByItsName(): Unit = runBlocking {
        store.quiet {
            for (i in 1..5) {
                val url = "https://youtube.com/watch?v=abcdefghij$i"
                put(Tables.finding, Finding(id = "f$i", kind = FindingKind.VIDEO, title = "Video $i", what = "x", url = url, foundAt = now))
                put(Tables.findingSource, FindingSource(id = "fs$i", findingId = "f$i", position = 0, url = url, canonicalUrl = url, title = "v", site = "youtube.com"))
                db.item().add(Item(id = "i$i", url = url, canonicalUrl = url, title = "v", author = "Fireship", seenAt = now, findingId = "f$i", state = ItemState.KEPT))
                put(Tables.signal, Signal(id = "s$i", at = now, kind = SignalKind.OPENED, itemKind = Kind.FINDING, itemId = "f$i", topicId = "t${i % 2}"))
            }
        }
        net.on("watch?v=", """{"videoDetails":{"channelId":"UCsBjURrPoezykLs9EqgamOA"}}""")
        net.on("channel_id=UCsBjURrPoezykLs9EqgamOA", rss("Fireship", "One"))
        SourcesStep(store, finder).run(context())
        val ask = db.daoOf(Tables.ask).many(RoomRawQuery("SELECT * FROM ask")).single()
        assertEquals("You read Fireship often. Follow it?", ask.title)
    }

    private object NoStarter : ResearchStarter {
        override fun dig(kind: Kind, id: String) = Unit
        override fun check(topicId: String?) = Unit
        override fun once(topicId: String, dig: Boolean) = Unit
        override fun redo(findingId: String) = Unit
        override fun running(): Flow<Set<String>> = emptyFlow()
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
}
