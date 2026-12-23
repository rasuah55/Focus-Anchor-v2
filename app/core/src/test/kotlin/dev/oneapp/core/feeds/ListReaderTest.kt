package dev.oneapp.core.feeds

import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ListReaderTest {
    private val today = LocalDate.of(2026, 12, 23)

    private fun read(text: String, url: String, title: String = "") = ListReader.read(text.toByteArray(Charsets.UTF_8), url, title, today)

    private fun at(iso: String): Long = Instant.parse(iso).toEpochMilli()

    // JSON lists

    @Test fun modelListUsesItsIdAsTitleAndPageAndItsTextAsSummary() {
        val feed = read(
            """{"models":[{"id":"acme/tiny-7b","createdAt":"2026-12-20T10:00:00.000Z","text":"A small model. It runs on phones."}]}""",
            "https://huggingface.co/api/models", "Models")
        val item = feed.items.single()
        assertEquals("Models", feed.title)
        assertEquals("acme/tiny-7b", item.title)
        assertEquals("https://huggingface.co/acme/tiny-7b", item.url)
        assertEquals(at("2026-12-20T10:00:00Z"), item.publishedAt)
        assertEquals("A small model. It runs on phones.", item.summary)
    }

    @Test fun anObjectInsideCountsAsTheThingItself() {
        val feed = read(
            """[{"title":"Daily picks","paper":{"title":"Inner paper","html_url":"https://example.org/p/1","published_at":1798000000}}]""",
            "https://example.org/papers", "Papers")
        val item = feed.items.single()
        assertEquals("Inner paper", item.title)
        assertEquals("https://example.org/p/1", item.url)
        assertEquals(Instant.ofEpochSecond(1798000000).toEpochMilli(), item.publishedAt)
    }

    @Test fun millisecondsAndADoiAddress() {
        val item = read("""[{"title":"A study","doi":"10.1000/xyz","publishedAt":1798000000000}]""", "https://example.org/list", "Studies").items.single()
        assertEquals("https://doi.org/10.1000/xyz", item.url)
        assertEquals(1798000000000L, item.publishedAt)
    }

    @Test fun titleFallsBackToTheFirstSentenceOfTheText() {
        val item = read("""[{"content":"First sentence here. Second sentence follows."}]""", "https://example.org/list", "L").items.single()
        assertEquals("First sentence here.", item.title)
    }

    @Test fun aLongFallbackTitleIsCutTo120Characters() {
        val long = "x".repeat(200)
        val item = read("""[{"text":"$long"}]""", "https://example.org/list", "L").items.single()
        assertEquals(120, item.title.length)
    }

    @Test fun anOpenRouterModelIsReadFromItsId() {
        val item = read("""{"data":[{"id":"openai/gpt-test","name":"GPT test"}]}""", "https://openrouter.ai/api/v1/models", "Models").items.single()
        assertEquals("GPT test", item.title)
        assertEquals("https://openrouter.ai/openai/gpt-test", item.url)
    }

    // Two columns with a day in front (FRED): one item, the latest value and the one a month before

    @Test fun twoColumnSeriesReadsAsOneItemWithTheLatestValue() {
        val csv = "observation_date,DFII10\n2026-01-04,2.11\n2025-12-30,2.08\n2025-12-04,2.05\n2025-11-28,2.00\n"
        val feed = read(csv, "https://fred.stlouisfed.org/series/DFII10", "10-year real yield")
        val item = feed.items.single()
        assertEquals(1, feed.items.size)
        assertEquals("10-year real yield: 2.11", item.title)
        assertEquals("2.11 on 4 January, 2.05 a month before.", item.summary)
        assertEquals("2026-01-04", item.key)
        assertEquals(at("2026-01-04T00:00:00Z"), item.publishedAt)
    }

    // A web page: the links of its main part that go to the same site and are longer than the list's address

    @Test fun pageLinksOfTheSameSiteInTheMainPart() {
        val html = """
            <html lang="en-IN"><head><title>Archive</title></head><body>
            <nav><a href="/menu/about">About our newsroom team</a></nav>
            <main><ul>
              <li><time datetime="2026-12-20">20 Dec</time> <a href="/2026/12/rbi-holds-repo-rate">RBI holds repo rate steady in December review</a></li>
              <li><a href="https://news.example.com/2026/12/gold-record">Gold hits record high as central banks keep buying</a></li>
              <li><a href="https://other.example.org/x/long-path-article-here">Other site article with many words here</a></li>
              <li><a href="/archive">Archive</a></li>
              <li><a href="/a/b">Too few words</a></li>
            </ul></main></body></html>
        """.trimIndent()
        val feed = read(html, "https://news.example.com/archive", "Archive list")
        assertEquals("Archive list", feed.title)
        assertEquals("en", feed.language)
        assertEquals(listOf("https://news.example.com/2026/12/rbi-holds-repo-rate", "https://news.example.com/2026/12/gold-record"), feed.items.map { it.url })
        assertEquals("RBI holds repo rate steady in December review", feed.items[0].title)
        assertEquals(at("2026-12-20T00:00:00Z"), feed.items[0].publishedAt)
        assertNull(feed.items[1].publishedAt)
    }

    @Test fun aPageWithoutAMainPartSkipsItsMenusAndStopsAtFortyLinks() {
        val links = (1..50).joinToString("") { "<p><a href=\"/list/story-$it\">A story with number $it here</a></p>" }
        val feed = read("<html><body><nav><a href=\"/list/menu\">Menu link with many words</a></nav>$links</body></html>", "https://example.org/list", "L")
        assertEquals(40, feed.items.size)
        assertEquals("https://example.org/list/story-1", feed.items.first().url)
    }

    @Test fun anAppleListTakesTheNameFromItsLabelAndTheAddressFromTheId() {
        val item = read("""{"feed":{"entry":[{"im:name":{"label":"Kiln"},"id":{"label":"https://apps.apple.com/in/app/kiln/id1"}}]}}""", "https://itunes.apple.com/in/rss", "Apps").items.single()
        assertEquals("Kiln", item.title)
        assertEquals("https://apps.apple.com/in/app/kiln/id1", item.url)
    }

    // Nothing usable: NotAFeed, never another fault

    @Test fun nothingUsableIsNotAFeed() {
        listOf(
            "hello there, this is just text",
            "[1, 2, 3]",
            """{"data": """,
            """{"items": []}""",
            "<html><body><p>No links here at all.</p></body></html>",
            "",
        ).forEach { body -> assertFailsWith<NotAFeed>(body) { read(body, "https://example.org/list", "L") } }
    }

    @Test fun aSeriesWithoutValuesIsNotAFeed() {
        assertFailsWith<NotAFeed> { read("observation_date,DFII10\n2026-01-04,.\n", "https://fred.stlouisfed.org/series/X", "X") }
    }

    @Test fun aFutureDayIsNotKept() {
        val item = read("""[{"title":"Later","created_at":"2031-01-01T00:00:00Z"}]""", "https://example.org/list", "L").items.single()
        assertNull(item.publishedAt)
        assertTrue(item.title == "Later")
    }
}
