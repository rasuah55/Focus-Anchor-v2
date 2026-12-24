package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.FakeNet
import dev.oneapp.data.AiDesk
import dev.oneapp.core.money.Rates
import dev.oneapp.data.MoneyBook
import java.io.File
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.core.today
import dev.oneapp.data.RestStore
import dev.oneapp.data.RunBook
import dev.oneapp.data.SearchMemoryStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryStore
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DigRunTest {
    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val runs = RunBook(store.db, clock, status)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(status), clock) { })
    private val noKeys = object : Keys { override fun get(name: KeyName): String? = null }
    /** No paid service is ever asked in a test: the meter says every paid search is over budget. */
    private val noPaid = object : SearchMeter {
        override suspend fun freeLeftToday(name: String) = 100
        override suspend fun order(): List<String> = emptyList()
        override suspend fun mayPay(usd: Double) = false
        override suspend fun used(name: String, usd: Double) = 0.0
        override suspend fun down(name: String, why: String?) {}
    }
    private val desk = SearchDesk(http, noKeys, noPaid, SearchMemoryStore(status), clock)
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    private val ai = AiDesk(http, noKeys, money, settings, store, File(ApplicationProvider.getApplicationContext<android.content.Context>().noBackupFilesDir, "ai"), { true })
    private val dig = Dig(store, desk, runs, settings, JudgeStep(store), http, ai, { true })

    @After fun close() = store.db.close()

    /** A news feed: every item holds "kiln", with a number and a name, so the judge keeps it and a round has facts to count. */
    private fun news(vararg items: Pair<String, String>) =
        """<?xml version="1.0"?><rss version="2.0"><channel><title>News</title>""" +
            items.mapIndexed { i, (title, summary) ->
                "<item><title>$title</title><link>https://news.example/a$i</link><description>$summary</description>" +
                    "<pubDate>Mon, 04 Jan 2027 00:30:00 GMT</pubDate></item>"
            }.joinToString("") + "</channel></rss>"

    private fun answerWithKilns() = news(
        "Kiln prices rise 12% in Mumbai" to "Kiln prices rose 12% in Mumbai, said Acme.",
        "Kiln sales slow to 40 units" to "Kiln sales slowed to 40 units in December.",
        "Kiln demand grows, says Priya" to "Kiln demand grew, says Priya Rao.",
    )

    private suspend fun topic(id: String = "t1"): Topic {
        val t = Topic(
            id = id, kind = TopicKind.INTEREST, title = "Kilns", sentence = "kiln prices",
            plan = TopicPlan(queries = listOf(PlanQuery("kiln prices")), must = listOf("kiln")),
            state = TopicState.ACTIVE, stateSince = clock.now(), nextCheckAt = clock.now(), createdAt = clock.now(), updatedAt = clock.now(),
        )
        store.db.daoOf(Tables.topic).add(t)
        return t
    }

    private suspend fun accounts(): List<Finding> = store.db.daoOf(Tables.finding).many(RoomRawQuery("SELECT * FROM finding WHERE kind = 'ACCOUNT'") { })

    private suspend fun digRuns(day: String = clock.today().toString()): List<Run> = store.db.appQueries().runs(RunKind.DIG, day)

    // R1.2, 1: one account for a topic, with its facts sourced.
    @Test fun aDigOfATopicWritesOneAccountWithItsFactsSourced() = runBlocking<Unit> {
        topic()
        net.on("news.google.com", answerWithKilns())
        val result = assertNotNull(dig.run(Kind.TOPIC, "t1", mine = true))
        val written = assertNotNull(result.wrote, "step: " + status.get("step:dig")?.detail)
        val account = accounts().single()
        assertEquals(written, account.id)
        assertEquals("t1", account.topicId)
        assertTrue(account.body.startsWith("# Kilns"))
        assertTrue(account.facts.isNotEmpty())
        val sources = store.db.daoOf(Tables.findingSource).many(RoomRawQuery("SELECT * FROM finding_source WHERE findingId = ?") { it.bindText(1, account.id) })
        for (fact in account.facts) {
            val source = assertNotNull(sources.singleOrNull { it.position == fact.source }, "a fact names a source that is there")
            assertTrue(source.excerpt.contains(fact.quote), "the quote is in the source it names")
        }
        assertEquals(clock.now(), store.get(Tables.topic, "t1")!!.lastDigAt)
        assertEquals(1, digRuns().size)
        assertEquals(RunState.OK, digRuns().single().state)
    }

    // R1.2, 1: once a day.
    @Test fun aSecondDigTheSameDayWritesNoSecondAccount() = runBlocking<Unit> {
        topic()
        net.on("news.google.com", answerWithKilns())
        assertNotNull(dig.run(Kind.TOPIC, "t1", mine = true)?.wrote)
        val again = dig.run(Kind.TOPIC, "t1", mine = true)
        assertNull(again, "asked again the same day: nothing happens")
        assertEquals(1, accounts().size)
        assertEquals(1, digRuns().size)
    }

    @Test fun aNewDayMakesANewAccount() = runBlocking<Unit> {
        topic()
        net.on("news.google.com", answerWithKilns())
        dig.run(Kind.TOPIC, "t1", mine = true)
        clock.forward(days = 1)
        assertNotNull(dig.run(Kind.TOPIC, "t1", mine = true)?.wrote)
        assertEquals(2, accounts().size)
    }

    @Test fun aTopicThatIsGoneEndsQuietly() = runBlocking<Unit> {
        net.on("news.google.com", answerWithKilns())
        assertNull(dig.run(Kind.TOPIC, "nobody", mine = true))
        assertTrue(accounts().isEmpty())
        assertTrue(digRuns().isEmpty(), "no run row for a dig that had nothing to dig")
        assertTrue(net.asked.isEmpty(), "nothing is searched for a topic that is gone")
    }

    // R1.2, 1 at the edge: search.digsPerDay is 1. The night may dig one topic a day, not two.
    @Test fun theNightDigsAsManyAsDigsPerDayAndNoMore() = runBlocking<Unit> {
        assertEquals(1, settings.get(Settings.digsPerDay))
        topic("t1")
        topic("t2")
        net.on("news.google.com", answerWithKilns())
        assertNotNull(dig.run(Kind.TOPIC, "t1", mine = false)?.wrote, "the first one of the day is dug")
        assertNull(dig.run(Kind.TOPIC, "t2", mine = false), "the second one is over the limit")
        assertNotNull(dig.run(Kind.TOPIC, "t2", mine = true), "asked by me, it is dug")
        assertEquals(2, digRuns().size)
    }

    // R1.2: a finding's dig makes a longer body for the finding, not an account; what is already known is named.
    @Test fun aDigOfAFindingLengthensItsBody() = runBlocking<Unit> {
        topic()
        val found = Finding(id = "f1", kind = FindingKind.NEWS, title = "Kilns", what = "Kiln prices rose.", foundAt = clock.now(),
            topicId = "t1", unclear = "Whether the price holds", importance = 0.7)
        store.db.daoOf(Tables.finding).add(found.copy(state = FindingState.READ, shown = 3))
        net.on("news.google.com", answerWithKilns())
        val result = assertNotNull(dig.run(Kind.FINDING, "f1", mine = true))
        assertTrue(result.known.any { it.id == "f1" }, "the finding itself is shown as already found")
        val after = store.get(Tables.finding, "f1")!!
        assertTrue(after.body.startsWith("# Kilns"))
        assertEquals(FindingState.NEW, after.state)
        assertEquals(0, after.shown)
        assertTrue(accounts().isEmpty())
    }
}
