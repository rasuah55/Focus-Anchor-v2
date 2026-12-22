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
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewsPapersTest {
    private val clock = TestClock()
    private val net = FakeNet()
    private val noRest = object : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) {}
    }
    private val http = Http(net.client(), Pacer(noRest, clock) { })

    private fun ms(text: String) = Instant.parse(text).toEpochMilli()
    private fun query(text: String, language: String = "en") = PlanQuery(text, Place.NEWS, language)
    private val google = """<?xml version="1.0"?><rss version="2.0"><channel>
        <item><title>Kiln prices rise - The Hindu</title><link>https://news.google.com/rss/articles/CBMi1</link>
        <pubDate>Wed, 16 Dec 2026 10:00:00 GMT</pubDate><source url="https://www.thehindu.com">The Hindu</source></item>
        <item><title>Old kiln story - Mint</title><link>https://news.google.com/rss/articles/CBMi2</link>
        <pubDate>Tue, 01 Dec 2026 10:00:00 GMT</pubDate><source url="https://www.livemint.com">Mint</source></item>
        </channel></rss>"""

    @Test fun googleNewsMapsUrlTitleSiteAndDate() = runBlocking {
        net.on("news.google.com/rss/search", google)
        val hits = googleNews(http, query("kiln prices"), since = ms("2026-12-10T00:00:00Z"))
        assertEquals(
            listOf(Hit("https://news.google.com/rss/articles/CBMi1", "Kiln prices rise - The Hindu", null, "thehindu.com", ms("2026-12-16T10:00:00Z"), "en")),
            hits)
    }

    @Test fun googleNewsAsksInTheQueriesLanguageAndItsCountry() = runBlocking {
        net.on("news.google.com/rss/search", "<rss><channel></channel></rss>")
        googleNews(http, query("陶芸", language = "ja"), since = 0)
        val asked = net.asked.single().url.toString()
        assertTrue("hl=ja&gl=JP&ceid=JP:ja" in asked, asked)
        assertTrue("when%3A7d" in asked || "when:7d" in asked, asked)
    }

    @Test fun bingNewsMapsUrlTitleSummaryAndDate() = runBlocking {
        net.on("bing.com/news/search", """<rss><channel><item><title>Kiln news</title><link>https://www.bbc.com/news/kiln-1</link>
            <pubDate>Mon, 21 Dec 2026 08:30:00 GMT</pubDate><description>&lt;b&gt;Short&lt;/b&gt; text</description></item></channel></rss>""")
        assertEquals(
            listOf(Hit("https://www.bbc.com/news/kiln-1", "Kiln news", "Short text", "bbc.com", ms("2026-12-21T08:30:00Z"), "en")),
            bingNews(http, query("kiln"), since = 0))
    }

    @Test fun bingsOwnAddressGivesWayToTheRealOne() = runBlocking {
        net.on("bing.com/news/search", """<rss><channel><item><title>Kiln news</title>
            <link>http://www.bing.com/news/apiclick.aspx?ref=FexRss&amp;url=https%3a%2f%2fwww.bbc.com%2fnews%2fkiln-1&amp;c=1</link></item></channel></rss>""")
        val hit = bingNews(http, query("kiln"), since = 0).single()
        assertEquals("https://www.bbc.com/news/kiln-1" to "bbc.com", hit.url to hit.site)
    }

    @Test fun arxivMapsIdTitleSummaryAndDate() = runBlocking {
        net.on("export.arxiv.org/api/query", """<feed xmlns="http://www.w3.org/2005/Atom"><entry>
            <id>https://arxiv.org/abs/2612.01234v1</id><published>2026-12-10T12:00:00Z</published>
            <title>Retrieval
              for kilns</title><summary>An abstract.</summary><author><name>A B</name></author></entry></feed>""")
        assertEquals(
            listOf(Hit("https://arxiv.org/abs/2612.01234v1", "Retrieval for kilns", "An abstract.", "arxiv.org", ms("2026-12-10T12:00:00Z"), "en")),
            arxiv(http, query("kilns"), since = 0))
    }

    @Test fun crossrefMapsUrlTitleAndDate() = runBlocking {
        val created = ms("2026-12-01T00:00:00Z")
        net.on("api.crossref.org/works", """{"status":"ok","message":{"items":[{"DOI":"10.1/abc","URL":"https://doi.org/10.1/abc",
            "title":["Kiln retrieval"],"created":{"date-parts":[[2026,12,1]],"timestamp":$created}}]}}""")
        assertEquals(
            listOf(Hit("https://doi.org/10.1/abc", "Kiln retrieval", null, "doi.org", created, "en")),
            crossref(http, query("kiln"), since = 0))
    }

    @Test fun openAlexMapsUrlTitleAndDate() = runBlocking {
        net.on("api.openalex.org/works", """{"results":[{"id":"https://openalex.org/W1","doi":"https://doi.org/10.2/x",
            "display_name":"Kiln survey","publication_date":"2026-12-05","primary_location":{"landing_page_url":"https://example.org/p"}}]}""")
        assertEquals(
            listOf(Hit("https://doi.org/10.2/x", "Kiln survey", null, "doi.org", ms("2026-12-05T00:00:00Z"), "en")),
            openAlex(http, query("kiln"), since = 0))
    }

    @Test fun aBrokenBodyGivesNothing() = runBlocking {
        val broken = "<<not a feed"
        net.on("news.google.com/rss/search", broken); net.on("bing.com/news/search", broken); net.on("export.arxiv.org/api/query", broken)
        net.on("api.crossref.org/works", broken); net.on("api.openalex.org/works", broken)
        assertEquals(emptyList(), googleNews(http, query("kiln"), 0))
        assertEquals(emptyList(), bingNews(http, query("kiln"), 0))
        assertEquals(emptyList(), arxiv(http, query("kiln"), 0))
        assertEquals(emptyList(), crossref(http, query("kiln"), 0))
        assertEquals(emptyList(), openAlex(http, query("kiln"), 0))
    }

    @Test fun onlyTheTenNewestSinceTheDayAreKept() = runBlocking {
        val items = (1..12).joinToString("") { i ->
            val day = String.format("%02d", i)
            "<item><title>Kiln $i</title><link>https://www.bbc.com/news/k$i</link><pubDate>$day Dec 2026 10:00:00 GMT</pubDate></item>"
        }
        net.on("bing.com/news/search", "<rss><channel>$items</channel></rss>")
        val got = bingNews(http, query("kiln"), since = ms("2026-12-01T00:00:00Z"))
        assertEquals((3..12).map { "Kiln $it" }.reversed(), got.map { it.title })
    }
}
