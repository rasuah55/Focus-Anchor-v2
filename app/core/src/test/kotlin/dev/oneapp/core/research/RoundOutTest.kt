package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.assistant.Named
import dev.oneapp.core.assistant.RouteContext
import dev.oneapp.core.assistant.route
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.research.search.Hit
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What cards say a thing is (RO-R1), and putting a topic right (RO-R2). */
class RoundOutTest {
    private val now = 100 * DAY_MS
    private val today = LocalDate.parse("2026-12-25")

    private fun ready(key: String) = First.topics.first { it.key == key }
    private fun topic(key: String) = ready(key).let {
        Topic(id = key, kind = TopicKind.INTEREST, title = it.title, sentence = it.sentence, plan = it.plan, preset = key, stateSince = 0, createdAt = 0, updatedAt = 0)
    }

    private fun typed(title: String, vararg must: String) = Topic(
        id = title, kind = TopicKind.INTEREST, title = title, sentence = title, plan = TopicPlan(must = must.toList()), stateSince = 0, createdAt = 0, updatedAt = 0)

    private fun judged(t: Topic, title: String, url: String = "https://x.example/a"): Finding {
        val item = Item(id = "i", topicId = t.id, url = url, canonicalUrl = url, title = title, publishedAt = now - DAY_MS, seenAt = now)
        val source = Source(id = "s", kind = SourceKind.FEED, title = "Feed", address = "https://x.example/feed", picked = true, createdAt = 0)
        val made = Judge.judge(listOf(Candidate(item, source, listOf(t), setOf(t.id))), emptyList(), { _, _ -> Trust(3, "") }, now, ZoneId.of("Asia/Kolkata"))
        return (made.single() as Judged.New).finding
    }

    @Test fun ordinaryNewsIsNewsAndASoftwareReleaseIsARelease() {
        for ((key, title) in listOf("economy-india" to "RBI announces rate decision", "economy-india" to "Sensex slips 3.5 per cent", "gold-drivers" to "Gold at Rs 2.5 lakh")) {
            val f = judged(topic(key), title)
            assertEquals(FindingKind.NEWS, f.kind, title)
            assertTrue("seems to change" !in f.what, f.what)
        }
        val ktor = judged(typed("Ktor releases", "Ktor"), "Ktor 3.4 released")
        assertEquals(FindingKind.RELEASE, ktor.kind)
        assertTrue(ktor.what.endsWith("Nothing in your projects seems to change."), ktor.what)
        assertEquals(FindingKind.NEWS, judged(typed("Python releases", "Python"), "Python 3.14 is faster").kind, "a decimal alone is no release")
    }

    @Test fun aPhoneLaunchSaysItsPriceAndAnAppSaysWhereItRuns() {
        val phone = judged(topic("new-phones"), "Nothing Phone 4 launched at ₹79,999")
        assertEquals(FindingKind.PHONE, phone.kind)
        assertTrue(phone.what.endsWith("About ₹79,999 in India."), phone.what)
        val app = judged(topic("new-apps"), "Tiny notes app", "https://f-droid.org/packages/org.example.notes")
        assertEquals(FindingKind.APP, app.kind)
        assertTrue(app.what.endsWith("Free · Android"), app.what)
        assertEquals("Price not given · Android", KindLines.appAt("https://play.google.com/store/apps/details?id=x"))
        val iphone = judged(topic("new-apps"), "Tiny notes app", "https://apps.apple.com/app/id1")
        assertTrue(iphone.what.endsWith("Price not given · iPhone only, listed for the idea"), iphone.what)
    }

    private val clock = TestClock()
    private val net = FakeNet()
    private val noRest = object : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) {}
    }
    private val meter = object : SearchMeter {
        override suspend fun freeLeftToday(name: String) = 100
        override suspend fun order(): List<String> = listOf("exa", "tavily", "brave")
        override suspend fun mayPay(usd: Double) = true
        override suspend fun used(name: String, usd: Double) = 0.0
        override suspend fun down(name: String, why: String?) {}
    }
    private val memory = object : SearchMemory {
        override suspend fun get(key: String): Pair<Long, List<Hit>>? = null
        override suspend fun put(key: String, hits: List<Hit>) {}
    }

    private fun hosts(key: String?): Set<String> = runBlocking {
        val keys = object : Keys { override fun get(name: KeyName): String? = key }
        val desk = SearchDesk(Http(net.client(), Pacer(noRest, clock) { }), keys, meter, memory, clock)
        val web = First.topics.flatMap { it.plan.queries }.filter { it.place == Place.WEB }
        assertTrue(web.isNotEmpty())
        net.asked.clear()
        web.forEach { desk.newRun(); desk.look(it, 0L) }
        net.asked.map { it.url.host }.toSet()
    }

    @Test fun withoutAKeyWebPagesAreLookedForInTheNews() {
        assertEquals(setOf("news.google.com", "www.bing.com"), hosts(null))
        val keyed = hosts("k")
        assertTrue(keyed.none { "google" in it || "bing" in it }, keyed.toString())
        assertTrue("api.exa.ai" in keyed, keyed.toString())
    }

    @Test fun theNextDecisionIsNamed() {
        assertEquals("Next decision: 27 January", TopicRules.nextDecision(listOf("2027-03-17", "2027-01-27"), today))
        assertEquals("Next decision: 27 and 28 January", TopicRules.nextDecision(listOf("2027-01-27", "2027-01-28"), today))
        assertEquals("Next decision: 31 January and 1 February", TopicRules.nextDecision(listOf("2027-01-31", "2027-02-01"), today))
        assertEquals("The next dates aren't known yet.", TopicRules.nextDecision(listOf("2026-12-01"), today))
        assertNull(TopicRules.nextDecision(emptyList(), today))
    }

    @Test fun theReadyPlansHaveThePublishedDates() {
        assertEquals("2027-12-17", ready("japan-policy").plan.knownDates.last())
        assertTrue("2027-10-27" !in ready("gold-drivers").plan.knownDates, "a meeting with no rate decision")
    }

    @Test fun theLinesAfterALook() {
        assertEquals("Found 3 new things about gold.", LookWords.after(3, "gold", true))
        assertEquals("Found 1 new thing about gold.", LookWords.after(1, "gold", true))
        assertEquals("Nothing new about gold.", LookWords.after(0, "gold", true))
        assertEquals("Couldn't look just now. I'll try again tonight.", LookWords.after(0, "gold", false))
        val row = LookWords.row("gold", LookWords.RUNNING)
        assertEquals("gold" to "Looking now. You can leave.", LookWords.shown(row, 0, 60_000))
        assertNull(LookWords.shown(row, 0, 60 * 60_000L), "a look that never ended says nothing for ever")
    }

    private fun change(plan: TopicPlan, index: Int, text: String) = LookLines.change(plan, "What moves gold", index, text, "IN", today)

    @Test fun aLineTakenOutTakesItsSearchesAlong() {
        val gold = ready("gold-drivers").plan
        val without = change(gold, 1, "")
        assertEquals(listOf(gold.lookFor[0]), without.lookFor)
        assertTrue(without.queries.none { "central bank" in it.text }, without.queries.toString())
        assertTrue("central bank" !in without.may, without.may.toString())
        assertTrue("gold" in without.must)
        assertEquals(gold.queries.size - 1, without.queries.size)
        assertEquals(without, change(without, 0, ""), "the last line stays")
    }

    @Test fun aNewLineAddsItsSearch() {
        val gold = ready("gold-drivers").plan
        val silver = change(gold, 1, "News and reports about silver demand.")
        assertEquals(PlanQuery("silver demand", Place.NEWS), silver.queries.last())
        assertTrue("silver demand" in silver.must, silver.must.toString())
        assertTrue(silver.queries.none { "central bank" in it.text })
    }

    @Test fun everyCorrectionSentenceWorksOnATopicsPageAndNotOnToday() {
        val zone = ZoneId.of("Asia/Kolkata")
        val things = listOf(Named(Kind.TOPIC, "gold", "What moves gold"))
        fun read(line: String, here: Pair<Kind, String>?) =
            route(line, RouteContext(here, things, LocalDateTime.parse("2026-12-25T09:00"), zone, null, 25), emptyMap())
        for (line in listOf("weekly", "only from reuters.com", "no crypto", "until March", "in Japanese")) {
            assertEquals(listOf<Action>(Action.CorrectTopic("gold", line)), read(line, Kind.TOPIC to "gold").actions, line)
            assertTrue(read(line, null).actions.none { it is Action.CorrectTopic }, line)
        }
        assertTrue(read("make it better", Kind.TOPIC to "gold").actions.none { it is Action.CorrectTopic })
    }
}
