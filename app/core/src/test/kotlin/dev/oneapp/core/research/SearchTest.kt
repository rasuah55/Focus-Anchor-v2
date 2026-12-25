package dev.oneapp.core.research

import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.Place
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.research.search.Hit
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchTest {
    private val clock = TestClock()
    private val net = FakeNet()
    private val noRest = object : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) {}
    }
    private val http = Http(net.client(), Pacer(noRest, clock) { })
    private val keys = object : Keys {
        override fun get(name: KeyName): String? = "key-${name.name.lowercase()}"
    }
    private val memory = FakeMemory()
    private val since: Long get() = clock.now() - 14 * DAY_MS

    private fun query(text: String = "kiln", place: Place = Place.NEWS) = PlanQuery(text, place, "en")
    private fun desk(meter: FakeMeter) = SearchDesk(http, keys, meter, memory, clock)

    private fun news(vararg titles: String) = "<rss version=\"2.0\"><channel>" + titles.mapIndexed { i, t ->
        "<item><title>$t - The Hindu</title><link>https://news.google.com/rss/articles/CBM$i</link>" +
            "<pubDate>Sat, 02 Jan 2027 10:00:00 GMT</pubDate><source url=\"https://www.thehindu.com\">The Hindu</source></item>"
    }.joinToString("") + "</channel></rss>"
    private val emptyRss = "<rss><channel></channel></rss>"
    private val exaAnswer = """{"results":[{"title":"Kiln prices paid","url":"https://x.example/k1","publishedDate":"2027-01-02T10:00:00.000Z"}]}"""
    private val tavilyAnswer = """{"results":[{"title":"Kiln news","url":"https://t.example/k2","content":"Kiln prices.","published_date":"2027-01-02"}]}"""

    private fun paidHosts(): List<String> = net.asked.map { it.url.host }.filter { it.contains("exa") || it.contains("tavily") || it.contains("brave") }

    @Test fun sameQueryWithin19HoursIsOneRequestAnd21HoursIsTwo() = runBlocking {
        net.on("news.google.com/rss/search", news("Kiln prices rise", "Kiln kiln news", "Kiln furnace"))
        val meter = FakeMeter()
        val searches = desk(meter)
        searches.look(query(), since)
        assertEquals(1, net.asked.size)
        clock.forward(hours = 19)
        searches.look(query(), since)
        assertEquals(1, net.asked.size)
        clock.forward(hours = 2)
        searches.look(query(), since)
        assertEquals(2, net.asked.size)
    }

    @Test fun threeFittingFreeNewsHitsMeanNothingPaid() = runBlocking {
        net.on("news.google.com/rss/search", news("Kiln prices rise", "Kiln kiln news", "Kiln furnace"))
        val meter = FakeMeter(freeLeft = mutableMapOf("exa" to 5, "tavily" to 5, "brave" to 5))
        val looked = desk(meter).look(query(), since)
        assertEquals(3, looked.items.size)
        assertFalse(looked.usedPaid)
        assertTrue(meter.calls.isEmpty(), meter.calls.toString())
        assertEquals(emptyList(), paidHosts())
    }

    @Test fun aPaidServiceWithFreeAllowanceCountsItsCallAtNothing() = runBlocking {
        net.on("news.google.com/rss/search", emptyRss)
        net.on("bing.com/news/search", emptyRss)
        net.on("api.exa.ai/search", exaAnswer)
        val meter = FakeMeter(freeLeft = mutableMapOf("exa" to 3))
        val looked = desk(meter).look(query(), since)
        assertEquals(listOf("exa" to 0.0), meter.calls)
        assertEquals(0.0, looked.inr)
        assertTrue(looked.usedPaid)
        assertEquals(listOf("Kiln prices paid"), looked.items.map { it.title })
    }

    @Test fun aPaidCallIsCountedInRupeesBeforeItIsSent() = runBlocking {
        net.on("news.google.com/rss/search", emptyRss)
        net.on("bing.com/news/search", emptyRss)
        net.on("api.exa.ai/search", exaAnswer)
        val meter = FakeMeter(allowPay = true)
        val looked = desk(meter).look(query(), since)
        assertEquals(listOf("exa" to 0.004), meter.calls)
        assertEquals(0.004 * RATE, looked.inr, 1e-9)
    }

    @Test fun exa429IsAskedOnceThatRunAndTavilyTakesOver() = runBlocking {
        net.on("news.google.com/rss/search", emptyRss)
        net.on("bing.com/news/search", emptyRss)
        net.on("api.exa.ai/search", "{}", code = 429)
        net.on("api.tavily.com/search", tavilyAnswer)
        val meter = FakeMeter(allowPay = true)
        val searches = desk(meter)

        val first = searches.look(query("kiln"), since)
        assertTrue(first.usedPaid)
        assertEquals(listOf("exa"), first.failed)
        assertEquals(listOf("exa" to "didn't answer", "tavily" to null), meter.downs)

        val second = searches.look(query("brick"), since)
        assertTrue(second.usedPaid)
        assertEquals(1, net.asked.count { it.url.host == "api.exa.ai" }, "Exa was asked again in the same run")
        assertEquals(2, net.asked.count { it.url.host == "api.tavily.com" })

        searches.newRun()
        searches.look(query("silk"), since)
        assertEquals(2, net.asked.count { it.url.host == "api.exa.ai" }, "a new run should try Exa again")
    }

    @Test fun freeOnlyAsksNoPaidService() = runBlocking {
        net.on("news.google.com/rss/search", emptyRss)
        net.on("bing.com/news/search", emptyRss)
        net.on("api.exa.ai/search", exaAnswer)
        val meter = FakeMeter(freeLeft = mutableMapOf("exa" to 3), allowPay = true)
        val looked = desk(meter).look(query(), since, freeOnly = true)
        assertEquals(emptyList(), paidHosts())
        assertTrue(meter.calls.isEmpty())
        assertFalse(looked.usedPaid)
    }

    @Test fun noFreeAllowanceAndNoMoneyMeansNoPaidCall() = runBlocking {
        net.on("news.google.com/rss/search", emptyRss)
        net.on("bing.com/news/search", emptyRss)
        net.on("api.exa.ai/search", exaAnswer)
        val meter = FakeMeter(allowPay = false)
        val looked = desk(meter).look(query(), since)
        assertEquals(emptyList(), paidHosts())
        assertTrue(meter.calls.isEmpty())
        assertFalse(looked.usedPaid)
    }

    @Test fun reposNeverPaysEvenWhenItBringsNothing() = runBlocking {
        net.on("api.github.com", """{"items":[]}""")
        net.on("api.exa.ai/search", exaAnswer)
        val meter = FakeMeter(freeLeft = mutableMapOf("exa" to 5), allowPay = true)
        val looked = desk(meter).look(query("kiln", Place.REPOS), since)
        assertEquals(emptyList(), paidHosts())
        assertTrue(meter.calls.isEmpty())
        assertFalse(looked.usedPaid)
    }

    @Test fun aQueryWithAnEmailAddressLeavesThePhoneNotAtAll() = runBlocking {
        val looked = desk(FakeMeter(allowPay = true)).look(query("kiln notes ana@example.com"), since)
        assertTrue(net.asked.isEmpty())
        assertEquals(emptyList(), looked.items)
    }

    @Test fun aFailedFreeSourceIsNamedAndTheFailedLookIsNotRemembered() = runBlocking {
        net.on("news.google.com/rss/search", "", code = 500)
        net.on("bing.com/news/search", "", code = 500)
        val meter = FakeMeter(allowPay = false)
        val searches = desk(meter)
        val first = searches.look(query(), since)
        assertEquals(listOf("google-news", "bing-news"), first.failed)
        val before = net.asked.size
        searches.look(query(), since)
        assertTrue(net.asked.size > before, "a look that failed was remembered")
    }

    @Test fun aBrokenFeedBodyGivesNoHitsAndNoFailure() = runBlocking {
        net.on("news.google.com/rss/search", "<<not a feed")
        net.on("bing.com/news/search", "<<not a feed")
        val looked = desk(FakeMeter(allowPay = false)).look(query(), since)
        assertEquals(emptyList(), looked.items)
        assertEquals(emptyList(), looked.failed)
    }

    @Test fun aHitInAnotherLanguageFitsAndAnEnglishOneNeedsASharedWord() {
        val q = query("kiln prices")
        assertTrue(fits(Hit("https://a.example/1", "Eigenes Thema", null, "a.example", null, "de"), q))
        assertTrue(fits(Hit("https://a.example/2", "Kiln costs", null, "a.example", null, "en"), q))
        assertFalse(fits(Hit("https://a.example/3", "Weather today", null, "a.example", null, "en"), q))
    }

    @Test fun aRefusedKeyIsNamed() = runBlocking {
        net.on("news.google.com/rss/search", emptyRss)
        net.on("bing.com/news/search", emptyRss)
        net.on("api.exa.ai/search", "{}", code = 401)
        net.on("api.tavily.com/search", tavilyAnswer)
        val meter = FakeMeter()
        desk(meter).look(query(), since)
        assertEquals("exa" to "didn't accept the key", meter.downs.first())
    }

    @Test fun reposAsksBothSearchesEvenWhenTheFirstBroughtThree() = runBlocking {
        val three = (1..3).joinToString(",") { """{"full_name":"a/kiln$it","html_url":"https://github.com/a/kiln$it","created_at":"2027-01-01T00:00:00Z","pushed_at":"2027-01-01T00:00:00Z"}""" }
        net.on("api.github.com/search/repositories", """{"items":[$three]}""")
        desk(FakeMeter()).look(query(place = Place.REPOS), since)
        assertEquals(listOf("stars", "updated"), net.asked.map { it.url.queryParameter("sort") })
    }

    @Test fun podcastsAskApplesListAndNothingPaid() = runBlocking {
        net.on("itunes.apple.com/search", """{"results":[]}""")
        val meter = FakeMeter()
        desk(meter).look(query(place = Place.PODCASTS), since)
        assertEquals("podcast", net.asked.single().url.queryParameter("entity"))
        assertTrue(meter.calls.isEmpty())
    }

    @Test fun theAppIndexIsFetchedOnceForManyQueriesInAWeek() = runBlocking {
        net.on("apt.izzysoft.de/fdroid/repo/index-v2.json", """{"packages":{"d.kiln":{"metadata":{"name":"Kiln","summary":"Brick","added":${clock.now()}}}}}""")
        net.on("hn.algolia.com", """{"hits":[]}""")
        val searches = desk(FakeMeter(allowPay = false))
        fun fetched() = net.asked.count { it.url.host == "apt.izzysoft.de" }
        assertEquals(listOf("Kiln"), searches.look(query(place = Place.APPS), since).items.map { it.title })
        searches.look(query("brick", Place.APPS), since)
        assertEquals(1, fetched())
        clock.forward(hours = 8 * 24)
        searches.look(query(place = Place.APPS), since)
        assertEquals(2, fetched())
    }

    // ---- fakes ----

    private class FakeMeter(
        private val services: List<String> = listOf("exa", "tavily", "brave"),
        private val freeLeft: MutableMap<String, Int> = mutableMapOf(),
        private val allowPay: Boolean = true,
    ) : SearchMeter {
        val calls = mutableListOf<Pair<String, Double>>()
        val downs = mutableListOf<Pair<String, String?>>()
        override suspend fun freeLeftToday(name: String): Int = freeLeft[name] ?: 0
        override suspend fun order(): List<String> = services
        override suspend fun mayPay(usd: Double): Boolean = allowPay
        override suspend fun used(name: String, usd: Double): Double {
            calls += name to usd
            return usd * RATE
        }
        override suspend fun down(name: String, why: String?) {
            downs += name to why
        }
    }

    private inner class FakeMemory : SearchMemory {
        private val kept = mutableMapOf<String, Pair<Long, List<Hit>>>()
        override suspend fun get(key: String): Pair<Long, List<Hit>>? = kept[key]
        override suspend fun put(key: String, hits: List<Hit>) {
            kept[key] = clock.now() to hits
        }
    }

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val RATE = 90.0
    }

    @Test fun appsAreLookedForInApplesStoreToo() = runBlocking {
        net.on("itunes.apple.com/search", """{"results":[{"trackName":"Kiln","trackViewUrl":"https://apps.apple.com/in/app/kiln/id1"}]}""")
        net.on("apt.izzysoft.de", """{"packages":{}}""")
        net.on("hn.algolia.com", """{"hits":[]}""")
        val found = desk(FakeMeter(allowPay = false)).look(query(place = Place.APPS), since)
        assertEquals(listOf("Kiln"), found.items.map { it.title })
    }
}
