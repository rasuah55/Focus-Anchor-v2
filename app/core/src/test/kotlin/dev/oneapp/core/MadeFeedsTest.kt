package dev.oneapp.core

import dev.oneapp.core.feeds.FeedReader
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MadeFeedsTest {
    private val clock = TestClock("2027-01-05T10:00")

    private fun bytes(name: String) = checkNotNull(MadeFeedsTest::class.java.getResourceAsStream("/made/feeds/$name")) { "Missing $name" }
        .use { it.readBytes() }

    private fun read(name: String) = FeedReader.read(bytes(name), "https://made.example/$name", clock)

    @Test fun newsFeedReadsSixItemsWithTheirSites() {
        val feed = read("news-gold.xml")
        assertEquals(6, feed.items.size)
        assertEquals("en", feed.language)
        assertEquals(2, feed.items.count { it.title.startsWith("India's central bank bought more gold") })
        assertEquals(6, String(bytes("news-gold.xml"), Charsets.UTF_8).split("<source url=").size - 1)
    }

    @Test fun blogFeedReadsFifteenEntriesNewestFirst() {
        val feed = read("blog-print.atom")
        assertEquals(15, feed.items.size)
        assertEquals("Printly raises its price", feed.items.first().title)
        assertNotNull(feed.items.first().publishedAt)
    }

    @Test fun videoFeedReadsThreeEntries() {
        val feed = read("videos-gold.atom")
        assertEquals(3, feed.items.size)
        assertEquals("Why central banks keep buying gold", feed.items.first().title)
        assertTrue(feed.items.all { it.url.startsWith("https://www.youtube.com/watch?v=") })
    }

    @Test fun podcastFeedReadsTwoEpisodesWithTheirTags() {
        val feed = read("podcast-ai.rss")
        assertEquals(2, feed.items.size)
        val first = feed.items.first()
        assertEquals("A small model that fits in 2 GB", first.title)
        assertEquals(49 * 60 + 47, first.seconds)
        assertEquals("https://smallmodels.example/episodes/fits-in-2gb/transcript.vtt", first.transcriptUrl)
        assertEquals(13 * 60 + 40, feed.items.last().seconds)
        assertNull(feed.items.last().transcriptUrl)
    }
}
