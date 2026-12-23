package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.RestStore
import dev.oneapp.data.RunBook
import dev.oneapp.data.SearchMemoryStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LookStepTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val runs = RunBook(store.db, clock, status)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(status), clock) { })
    private val noKeys = object : Keys { override fun get(name: KeyName): String? = null }
    private val noPaid = object : SearchMeter {
        override suspend fun freeLeftToday(name: String) = 100
        override suspend fun order(): List<String> = emptyList()
        override suspend fun mayPay(usd: Double) = false
        override suspend fun used(name: String, usd: Double) = 0.0
        override suspend fun down(name: String, why: String?) {}
    }
    private val desk = SearchDesk(http, noKeys, noPaid, SearchMemoryStore(status), clock)
    private val step = LookStep(store, status, runs, desk, SettingsBook(store))

    @After fun close() = store.db.close()

    private fun ctx(online: Boolean = true) = StepContext(day = "2027-01-04", endsAt = clock.now() + HOUR_MS, online = online, clock = clock)

    private suspend fun topic(
        id: String = "t1", kind: TopicKind = TopicKind.INTEREST, state: TopicState = TopicState.ACTIVE, by: By = By.ME,
        queries: List<PlanQuery> = listOf(PlanQuery("kiln prices")), everyDays: Double? = null, next: Long? = clock.now(),
        parentId: String? = null,
    ): Topic {
        val t = Topic(
            id = id, kind = kind, title = "Kilns", sentence = "kiln prices", plan = TopicPlan(queries = queries, everyDays = everyDays),
            parentId = parentId, state = state, stateBy = by, stateSince = clock.now(), nextCheckAt = next,
            createdAt = clock.now(), updatedAt = clock.now(),
        )
        store.db.daoOf(Tables.topic).add(t)                                  // a fixture, made as the data was before this run
        return t
    }

    private suspend fun topicNow(id: String = "t1"): Topic = store.get(Tables.topic, id)!!

    private suspend fun items(): List<Item> = store.db.item().many(RoomRawQuery("SELECT * FROM item") { })

    private suspend fun lookRuns(day: String = clock.today().toString()): List<Run> = store.db.appQueries().runs(RunKind.ONCE, day)

    /** A news feed with one item per title; every title holds "kiln", so it fits the query. */
    private fun news(vararg titles: String) =
        """<?xml version="1.0"?><rss version="2.0"><channel><title>News</title>""" +
            titles.mapIndexed { i, t -> "<item><title>$t</title><link>https://news.example/a$i</link></item>" }.joinToString("") +
            "</channel></rss>"

    private suspend fun dueNow() = step.run(ctx(), until = clock.now())

    @Test fun twoLooksAddTheItemsOnceAndSetTheNextLook() = runTest {
        topic()
        net.on("news.google.com", news("Kiln prices rise", "Kiln sales slow", "Kiln demand grows"))
        val firstDay = clock.today().toString()
        dueNow()
        assertEquals(3, items().size)
        assertEquals(clock.now() + 2 * DAY_MS, topicNow().nextCheckAt)           // three new, the rhythm stays at two days
        assertEquals(clock.now(), topicNow().lastCheckedAt)
        assertEquals(1, lookRuns(firstDay).size)
        assertEquals("t1", lookRuns(firstDay).single().topicId)
        assertEquals(RunState.OK, lookRuns(firstDay).single().state)
        assertEquals(3, lookRuns(firstDay).single().kept)

        clock.forward(days = 3)
        dueNow()                                                                  // asked again: the same three, nothing added
        assertEquals(3, items().size)
        assertEquals(0, lookRuns().single().kept)
    }

    @Test fun aLookThatWasCutOffAddsNothingTwice() = runTest {
        topic()
        val canonical = Urls.canonical("https://news.example/a0")
        store.db.item().add(Item(id = Ids.from("item|t1|$canonical"), topicId = "t1", url = "https://news.example/a0",
            canonicalUrl = canonical, title = "Kept from before", seenAt = clock.now()))
        store.db.run().add(Run(id = "cut", kind = RunKind.ONCE, topicId = "t1", day = clock.today().toString(), startedAt = clock.now()))
        net.on("news.google.com", news("Kiln prices rise", "Kiln sales slow", "Kiln demand grows"))
        dueNow()
        val all = items()
        assertEquals(3, all.size)
        assertEquals("Kept from before", all.single { it.canonicalUrl == canonical }.title)
        assertEquals(listOf("cut"), lookRuns().map { it.id })                        // the cut-off run is taken up, not doubled
        assertEquals(RunState.OK, lookRuns().single().state)
    }

    @Test fun allSearchesFailingRetriesInThreeHoursAndKeepsLastChecked() = runTest {
        topic()
        net.on("news.google.com", "", code = 500)                                  // bing is not laid ready: 404
        dueNow()
        assertTrue(items().isEmpty())
        assertEquals(clock.now() + 3 * HOUR_MS, topicNow().nextCheckAt)
        assertNull(topicNow().lastCheckedAt)
    }

    @Test fun aPartlyFailingLookStillCountsAsAnAnswer() = runTest {
        topic()
        net.on("news.google.com", news("Kiln prices rise"))                        // one fitting hit: bing is asked too, and fails
        dueNow()
        assertEquals(1, items().size)
        assertEquals(clock.now(), topicNow().lastCheckedAt)
        assertEquals(clock.now() + 2 * DAY_MS, topicNow().nextCheckAt)
    }

    @Test fun aPausedTopicWithNoNewsWaitsAMonth() = runTest {
        topic(state = TopicState.PAUSED, by = By.APP)
        net.on("news.google.com", news()).on("bing.com/news", news())               // both sources answer, with nothing new
        dueNow()
        assertEquals(clock.now() + 30 * DAY_MS, topicNow().nextCheckAt)
    }

    @Test fun aTopicWithItsOwnRhythmKeepsIt() = runTest {
        topic(everyDays = 5.0)
        net.on("news.google.com", news("Kiln prices rise", "Kiln sales slow", "Kiln demand grows"))
        dueNow()
        assertEquals(clock.now() + 5 * DAY_MS, topicNow().nextCheckAt)
    }

    @Test fun fiveQueriesTwoAtATimeMoveTheirPlace() = runTest {
        val words = listOf("alpha", "beta", "gamma", "delta", "epsilon")
        topic(queries = words.map { PlanQuery(it) })
        net.on("news.google.com", news()).on("bing.com/news", news())
        dueNow()
        assertEquals("2", status.get("looked:t1")?.detail)
        clock.forward(days = 3)
        topicNow().let { store.quiet { put(Tables.topic, it.copy(nextCheckAt = clock.now())) } }
        dueNow()
        assertEquals("4", status.get("looked:t1")?.detail)
        clock.forward(days = 3)
        topicNow().let { store.quiet { put(Tables.topic, it.copy(nextCheckAt = clock.now())) } }
        dueNow()
        assertEquals("1", status.get("looked:t1")?.detail)
        // Each query asks Google News, then Bing: the last run asked epsilon, then alpha.
        val lastRun = net.asked.takeLast(4).map { it.url.toString() }
        assertTrue(lastRun[0].contains("epsilon") && lastRun[2].contains("alpha"))
    }

    /** Six cards shown on topic t1, none opened. */
    private suspend fun sixShownNoneOpened() = repeat(6) { n ->
        store.db.daoOf(Tables.finding).add(Finding(id = "f$n", kind = FindingKind.NEWS, title = "Kiln", what = "Kiln", topicId = "t1",
            foundAt = clock.now(), lastShownAt = clock.now(), trust = 3, importance = 0.5, relevance = 0.5))
    }

    @Test fun whatIDidNotOpenSlowsATopic() = runTest {
        topic()
        sixShownNoneOpened()
        net.on("news.google.com", news("Kiln prices rise", "Kiln sales slow", "Kiln demand grows"))
        dueNow()
        assertEquals(2.6, topicNow().everyDays, 0.001)
    }

    @Test fun whileIAmAwayWhatIDidNotOpenDoesNotCount() = runTest {
        topic()
        sixShownNoneOpened()
        val longAgo = clock.now() - 30 * DAY_MS
        store.db.daoOf(Tables.digest).add(Digest(id = clock.today().minusDays(30).toString(), kind = DigestKind.DAILY,
            day = clock.today().minusDays(30).toString(), builtAt = longAgo, openedAt = longAgo, standing = ""))
        net.on("news.google.com", news("Kiln prices rise", "Kiln sales slow", "Kiln demand grows"))
        dueNow()
        assertEquals(2.0, topicNow().everyDays, 0.001)
    }

    @Test fun offlineLooksAtNothing() = runTest {
        topic()
        net.on("news.google.com", news("Kiln prices rise"))
        step.run(ctx(online = false), until = clock.now())
        assertTrue(net.asked.isEmpty())
        assertEquals(clock.now(), topicNow().nextCheckAt)
        assertTrue(lookRuns().isEmpty())
    }

    @Test fun onlyDueTopicsOfTheRightKindAreLookedAt() = runTest {
        topic(id = "question", kind = TopicKind.QUESTION)
        topic(id = "area", kind = TopicKind.AREA)
        topic(id = "opportunity", kind = TopicKind.OPPORTUNITY)
        topic(id = "later", next = clock.now() + 5 * DAY_MS)
        store.db.daoOf(Tables.project).add(Project(id = "asleep", title = "Kiln", state = ProjectState.ASLEEP, stateSince = clock.now(),
            lastWorkAt = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
        store.db.daoOf(Tables.project).add(Project(id = "active", title = "Glaze", state = ProjectState.ACTIVE, stateSince = clock.now(),
            lastWorkAt = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
        topic(id = "idle-watch", kind = TopicKind.PROJECT_WATCH, parentId = "asleep")
        topic(id = "live-watch", kind = TopicKind.PROJECT_WATCH, parentId = "active")
        net.on("news.google.com", news("Kiln prices rise"))
        dueNow()
        assertEquals(listOf("live-watch"), lookRuns().mapNotNull { it.topicId })
    }
}
