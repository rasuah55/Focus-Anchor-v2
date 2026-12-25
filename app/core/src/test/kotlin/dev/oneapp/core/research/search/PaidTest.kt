package dev.oneapp.core.research.search

import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.Place
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaidTest {
    private val clock = TestClock()
    private val net = FakeNet()
    private val noRest = object : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) {}
    }
    private val http = Http(net.client(), Pacer(noRest, clock) { })

    private fun ms(text: String) = Instant.parse(text).toEpochMilli()
    private fun query(text: String = "kiln", place: Place = Place.NEWS) = PlanQuery(text, place, "en")
    private val since = ms("2026-11-25T00:00:00Z")

    private fun sent(): JsonObject = Json.parseToJsonElement(net.bodyOf(net.asked.last())).jsonObject

    @Test fun theThreeServicesCostWhatTheSheetSaysAndNeedTheirOwnKey() {
        assertEquals(listOf(0.004, 0.008, 0.005), listOf(EXA_LITE, TAVILY_BASIC, BRAVE).map { it.usd })
        assertEquals(listOf(KeyName.EXA, KeyName.TAVILY, KeyName.BRAVE), listOf(EXA_LITE, TAVILY_BASIC, BRAVE).map { it.key })
    }

    // ---- Exa ----

    @Test fun exaPostsTheLiteSearchWithItsKeyAndTheSinceDateForNews() = runBlocking {
        net.on("api.exa.ai/search", """{"results":[]}""")
        EXA_LITE.search(http, "exa-test-key", query(), since)
        val req = net.asked.single()
        assertEquals("POST", req.method)
        assertEquals("exa-test-key", req.header("x-api-key"))
        val body = sent()
        assertEquals("kiln", body["query"]?.jsonPrimitive?.content)
        assertEquals("lite", body["type"]?.jsonPrimitive?.content)
        assertEquals("news", body["category"]?.jsonPrimitive?.content)
        assertEquals("2026-11-25T00:00:00.000Z", body["startPublishedDate"]?.jsonPrimitive?.content)
        assertEquals("IN", body["userLocation"]?.jsonPrimitive?.content)
    }

    @Test fun exaAsksWithoutACategoryOutsideNews() = runBlocking {
        net.on("api.exa.ai/search", """{"results":[]}""")
        EXA_LITE.search(http, "exa-test-key", query(place = Place.WEB), since)
        assertNull(sent()["category"])
    }

    @Test fun exaMapsUrlTitleAndPublishedDate() = runBlocking {
        net.on("api.exa.ai/search", """{"results":[{"title":"Kiln prices rise","url":"https://www.thehindu.com/kiln",
            "publishedDate":"2026-12-20T10:00:00.000Z","author":null,"text":null,"highlights":null,"summary":null}],
            "costDollars":{"total":0.004}}""")
        assertEquals(
            listOf(Hit("https://www.thehindu.com/kiln", "Kiln prices rise", null, "thehindu.com", ms("2026-12-20T10:00:00Z"), "en")),
            EXA_LITE.search(http, "exa-test-key", query(), since),
        )
    }

    // ---- DeepSeek ----

    @Test fun deepseekPostsTheSearchAndReadsItsAnswer() = runBlocking {
        net.on("api.deepseek.com/v1/tools/search", """{"type":"text","results":[
            {"rerank_score":2.4,"title":"Kiln prices rise","url":"https://www.thehindu.com/kiln","snippet":"Short.","summary":"Longer words.","content":"","site_name":"The Hindu","site_icon":null,"date":"2026-12-20T18:00:00+08:00","authority":3},
            {"title":"No day","url":"https://a.example/x","snippet":"Only this.","date":null},{"title":"No address"}]}""")
        val hits = DEEPSEEK.search(http, "ds-test-key", query(), since)
        val req = net.asked.single()
        assertEquals("POST" to "Bearer ds-test-key", req.method to req.header("Authorization"))
        assertEquals("kiln after:2026-11-25", sent()["query"]?.jsonPrimitive?.content)
        assertEquals(Hit("https://www.thehindu.com/kiln", "Kiln prices rise", "Longer words.", "thehindu.com", ms("2026-12-20T10:00:00Z"), "en"), hits.first { it.title == "Kiln prices rise" })
        assertEquals("Only this.", hits.first { it.title == "No day" }.summary)
        assertEquals(0.00075 to KeyName.DEEPSEEK, DEEPSEEK.usd to DEEPSEEK.key)
    }

    // ---- Tavily ----

    @Test fun tavilyPostsTheBasicSearchWithABearerKeyFromIndia() = runBlocking {
        net.on("api.tavily.com/search", """{"results":[]}""")
        TAVILY_BASIC.search(http, "tavily-test-key", query(), since)
        val req = net.asked.single()
        assertEquals("POST", req.method)
        assertEquals("Bearer tavily-test-key", req.header("Authorization"))
        val body = sent()
        assertEquals("kiln", body["query"]?.jsonPrimitive?.content)
        assertEquals("basic", body["search_depth"]?.jsonPrimitive?.content)
        assertEquals("news", body["topic"]?.jsonPrimitive?.content)
        assertEquals("2026-11-25", body["start_date"]?.jsonPrimitive?.content)
        assertEquals("10", body["max_results"]?.jsonPrimitive?.content)
        assertEquals("india", body["country"]?.jsonPrimitive?.content)
    }

    @Test fun tavilyMapsContentAsTheSummaryAndAPlainDateAsThatDay() = runBlocking {
        net.on("api.tavily.com/search", """{"query":"kiln","answer":null,"results":[
            {"title":"Kiln news","url":"https://www.bbc.com/news/k1","content":"Kiln prices rose.","score":0.9,
             "raw_content":null,"published_date":"2026-12-20","id":"x"}],"usage":{"credits":1}}""")
        assertEquals(
            listOf(Hit("https://www.bbc.com/news/k1", "Kiln news", "Kiln prices rose.", "bbc.com", ms("2026-12-20T00:00:00Z"), "en")),
            TAVILY_BASIC.search(http, "tavily-test-key", query(), since),
        )
    }

    // ---- Brave ----

    @Test fun braveGetsWithItsTokenInIndiaInTheQueriesLanguage() = runBlocking {
        net.on("api.search.brave.com/res/v1/web/search", """{"web":{"results":[]}}""")
        BRAVE.search(http, "brave-test-key", query(), since)
        val req = net.asked.single()
        assertEquals("GET", req.method)
        assertEquals("brave-test-key", req.header("X-Subscription-Token"))
        val url = req.url.toString()
        assertTrue("q=kiln" in url, url)
        assertTrue("country=IN" in url, url)
        assertTrue("search_lang=en" in url, url)
        assertTrue("count=20" in url, url)
    }

    @Test fun braveMapsUrlTitleAndDescriptionAndKeepsAnUndatedResult() = runBlocking {
        net.on("api.search.brave.com/res/v1/web/search", """{"query":{"original":"kiln"},"web":{"results":[
            {"title":"Kiln guide","url":"https://example.org/g","description":"A guide."},
            {"title":"No link"}]}}""")
        assertEquals(
            listOf(Hit("https://example.org/g", "Kiln guide", "A guide.", "example.org", null, "en")),
            BRAVE.search(http, "brave-test-key", query(), since),
        )
    }

    // ---- refusals and faults ----

    @Test fun aRefusedKeyOrAFaultThrowsServiceDownWithTheCode() = runBlocking {
        net.on("api.exa.ai", "{}", code = 401)
        val refused = assertFailsWith<ServiceDown> { EXA_LITE.search(http, "bad", query(), since) }
        assertEquals("exa" to 401, refused.name to refused.code)

        net.on("api.tavily.com", "{}", code = 429)
        val quota = assertFailsWith<ServiceDown> { TAVILY_BASIC.search(http, "k", query(), since) }
        assertEquals("tavily" to 429, quota.name to quota.code)

        net.on("api.search.brave.com", "{}", code = 500)
        val fault = assertFailsWith<ServiceDown> { BRAVE.search(http, "k", query(), since) }
        assertEquals("brave" to 500, fault.name to fault.code)
        Unit
    }

    @Test fun aFailedCallIsNotRepeated() = runBlocking {
        net.on("api.exa.ai", "{}", code = 500)
        assertFailsWith<ServiceDown> { EXA_LITE.search(http, "k", query(), since) }
        assertEquals(1, net.asked.size)
        Unit
    }

    @Test fun aBrokenBodyOfAnOkAnswerGivesNoHits() = runBlocking {
        net.on("api.exa.ai", "<<not json")
        net.on("api.tavily.com", "[1,2,3]")
        net.on("api.search.brave.com", "{}")
        assertEquals(emptyList(), EXA_LITE.search(http, "k", query(), since))
        assertEquals(emptyList(), TAVILY_BASIC.search(http, "k", query(), since))
        assertEquals(emptyList(), BRAVE.search(http, "k", query(), since))
    }

    @Test fun anItemWithNoDateStaysWithNullAndOneWithNoLinkIsDropped() = runBlocking {
        net.on("api.exa.ai/search", """{"results":[{"title":"Undated","url":"https://e.org/u"},{"title":"No link"}]}""")
        val hits = EXA_LITE.search(http, "k", query(), since)
        assertEquals(listOf("Undated"), hits.map { it.title })
        assertNull(hits.single().publishedAt)
    }
}
