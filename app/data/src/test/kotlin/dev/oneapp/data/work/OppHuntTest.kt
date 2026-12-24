package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.data.RestStore
import dev.oneapp.data.SearchMemoryStore
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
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
class OppHuntTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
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
    private val hunt = OppHunt(store, http, SearchDesk(http, noKeys, noPaid, SearchMemoryStore(status), clock), status)

    @After fun close() = store.db.close()

    private suspend fun topic(
        kind: Place = Place.JOBS, must: String = "writing", title: String = "Writing", id: String = "t1", sensitive: Boolean = false,
        next: Long? = null, queries: List<PlanQuery> = listOf(PlanQuery("$must work India", kind)),
    ) {
        store.db.daoOf(Tables.topic).add(Topic(
            id = id, kind = TopicKind.OPPORTUNITY, title = title, sentence = title, plan = TopicPlan(must = listOf(must), queries = queries, everyDays = 2.0),
            state = TopicState.ACTIVE, stateSince = clock.now(), nextCheckAt = next, sensitive = sensitive, createdAt = clock.now(), updatedAt = clock.now(),
        ))
    }

    private suspend fun <T : KeptRow> rows(table: Table<T>): List<T> = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}"))

    private suspend fun found() = rows(Tables.opportunity)

    private fun job(title: String, text: String = "You will tutor students.", url: String = "https://jobicy.com/jobs/1") =
        """{"jobs":[{"url":"$url","jobTitle":"$title","jobDescription":"$text","companyName":"Ink","jobGeo":"Anywhere"}]}"""

    @Test fun `a writing job makes one work opportunity, also when run twice`() = runTest {
        topic()
        net.on("jobicy.com", job("Writing tutor"))
        hunt.look()
        val only = found().single()
        assertEquals(OppKind.WORK, only.oppKind)
        assertEquals("Ink", only.organiser)
        val finding = rows(Tables.finding).single()
        assertEquals("Writing tutor", finding.title)
        assertEquals(FindingKind.OPPORTUNITY, finding.kind)
        assertEquals("t1", finding.topicId)
        assertEquals(only.fit, finding.importance)
        assertEquals(1, rows(Tables.findingSource).size)
        val topic = store.get(Tables.topic, "t1")!!
        assertEquals(clock.now(), topic.lastCheckedAt)
        assertEquals(clock.now() + 2 * 86_400_000L, topic.nextCheckAt)
        val line = rows(Tables.log).single()
        assertEquals("Found 1 opportunity for Writing", line.did)
        assertEquals(Undo.NEVER, line.undo)

        clock.forward(days = 3)
        hunt.look()
        assertEquals(1, found().size)
        assertEquals(1, rows(Tables.log).size)
    }

    @Test fun `a fee trap, an old one and another subject stay out`() = runTest {
        topic()
        net.on("jobicy.com", """{"jobs":[
            {"url":"https://jobicy.com/jobs/1","jobTitle":"Writing clerk","jobDescription":"Pay a registration fee first."},
            {"url":"https://jobicy.com/jobs/2","jobTitle":"Writing editor","jobDescription":"x","pubDate":"2026-10-01T00:00:00+00:00"},
            {"url":"https://jobicy.com/jobs/3","jobTitle":"Welder","jobDescription":"Welding steel."}]}""")
        hunt.look()
        assertTrue(found().isEmpty())
    }

    @Test fun `one failing list does not stop the rest`() = runTest {
        topic()
        net.on("jobicy.com", "", code = 500)
        net.on("himalayas.app", """{"jobs":[{"applicationLink":"https://himalayas.app/j/1","title":"Writing coach","description":"Writing help."}]}""")
        hunt.look()
        assertEquals("Writing coach", rows(Tables.finding).single().title)
        assertEquals(false, status.get("opps:jobicy")?.ok)
    }

    @Test fun `no net at all leaves the topic to try again`() = runTest {
        topic()
        net.offline = true
        hunt.look()
        assertTrue(found().isEmpty())
        val topic = store.get(Tables.topic, "t1")!!
        assertNull(topic.lastCheckedAt)
        assertEquals(clock.now() + LOOK_RETRY_MS, topic.nextCheckAt)
    }

    private fun complaints(vararg people: String): String {
        val seconds = clock.now() / 1000 - 3600
        val hits = people.mapIndexed { i, who ->
            """{"objectID":"$i","author":"$who","created_at_i":${seconds + i},"comment_text":"I wish there was an app for watering balcony plants number $i."}"""
        }
        return """{"hits":[${hits.joinToString()}]}"""
    }

    @Test fun `complaints by three people make one gap with three quotes`() = runTest {
        topic(Place.FORUMS, must = "watering", title = "Watering")
        net.on("hn.algolia.com", complaints("a", "b", "c"))
        net.on("itunes.apple.com", """{"results":[{"trackName":"Planta"}]}""")
        hunt.look()
        assertEquals(OppKind.GAP, found().single().oppKind)
        val finding = rows(Tables.finding).single()
        assertTrue(finding.title.startsWith("Gap: I wish there was an app for watering"))
        assertEquals(3, finding.facts.size)
        assertEquals(3, rows(Tables.findingSource).size)
        assertTrue(finding.what.startsWith("3 people in 90 days"))
        assertEquals("Exists already: Planta\nCouldn't find out why.", finding.whyMe)

        clock.forward(days = 3)
        hunt.look()
        assertEquals(1, found().size)
    }

    @Test fun `three complaints by one person make no gap`() = runTest {
        topic(Place.FORUMS, must = "watering", title = "Watering")
        net.on("hn.algolia.com", complaints("a", "a", "a"))
        hunt.look()
        assertTrue(found().isEmpty())
    }

    @Test fun `with my city Mumbai, an offline event in Pune is left out`() = runTest {
        topic(Place.EVENTS, must = "writing")
        store.db.daoOf(Tables.profileFact).add(ProfileFact(id = "city", key = "city", label = "City", value = "Mumbai", updatedAt = clock.now()))
        fun event(name: String, town: String, n: Int) = """{"@type":"Event","name":"Writing $name","url":"https://lu.ma/e$n","startDate":"2027-02-01",""" +
            """"location":{"@type":"Place","address":{"addressLocality":"$town"}}}"""
        net.on("lu.ma/mumbai", """<html><head><script type="application/ld+json">[${event("circle", "Pune", 1)},${event("night", "Mumbai", 2)}]""" +
            """</script></head><body></body></html>""")
        hunt.look()
        assertEquals("Writing night", rows(Tables.finding).single().title)
        assertNotNull(found().single().startsOn)
    }

    @Test fun `a sensitive topic sends none of its words`() = runTest {
        topic(must = "cancer", title = "Cancer", sensitive = true)
        hunt.look()
        assertTrue(net.asked.none { "cancer" in it.url.toString() })
        assertTrue(net.asked.isNotEmpty())
    }

    @Test fun `look now takes one topic however early, and the night stops at the time limit`() = runTest {
        topic(next = clock.now() + 10 * 86_400_000L)
        net.on("jobicy.com", job("Writing tutor"))
        hunt.look()
        assertTrue(found().isEmpty())
        hunt.look("t1", over = { true })
        assertTrue(found().isEmpty())
        hunt.look("t1")
        assertEquals(1, found().size)
    }
}
