package dev.oneapp.core.feeds

import dev.oneapp.core.TestClock
import org.junit.Test
import java.nio.charset.Charset
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class FeedReaderTest {
    private val url = "https://a.example/feed"
    private val clock = TestClock("2027-01-05T10:00")           // 5 Jan 2027, 10:00 in India: a day past 4 Jan is not "ahead"

    private fun read(xml: String, feedUrl: String = url) = FeedReader.read(xml.toByteArray(Charsets.UTF_8), feedUrl, clock)
    private fun utc(text: String) = Instant.parse(text).toEpochMilli()
    private fun rss(channel: String = "", items: String) =
        """<?xml version="1.0"?><rss version="2.0"><channel><title>Blog</title><link>https://a.example/</link>$channel$items</channel></rss>"""
    private fun item(extra: String = "", title: String = "Post") = "<item><title>$title</title><link>https://a.example/p</link>$extra</item>"
    private fun pubDate(value: String) = read(rss(items = item("<pubDate>$value</pubDate>"))).items.single().publishedAt

    // Formats

    @Test fun rss2ItemGivesTitleLinkAndDate() {
        val f = read(rss(channel = "<language>en-us</language>", items = """<item><title>Hello</title><link>https://a.example/hello</link>
            <pubDate>Tue, 5 Jan 2027 9:00 IST</pubDate><description>&lt;p&gt;Hi there&lt;/p&gt;</description><guid>g1</guid></item>"""))
        assertEquals("Blog", f.title)
        assertEquals("https://a.example/", f.home)
        assertEquals("en", f.language)
        val i = f.items.single()
        assertEquals("g1", i.key)
        assertEquals("https://a.example/hello", i.url)
        assertEquals("Hello", i.title)
        assertEquals(utc("2027-01-05T03:30:00Z"), i.publishedAt)
        assertEquals("Hi there", i.summary)
    }

    @Test fun rss1RdfReads() {
        val xml = """<?xml version="1.0"?>
            <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/" xmlns:dc="http://purl.org/dc/elements/1.1/">
            <channel rdf:about="https://a.example/"><title>Old Blog</title><link>https://a.example/</link></channel>
            <item rdf:about="https://a.example/rdf1"><title>RDF post</title><link>https://a.example/rdf1</link><dc:date>2027-01-04T09:00:00+05:30</dc:date></item>
            </rdf:RDF>"""
        val f = read(xml)
        assertEquals("Old Blog", f.title)
        val i = f.items.single()
        assertEquals("https://a.example/rdf1", i.key)
        assertEquals("RDF post", i.title)
        assertEquals(utc("2027-01-04T03:30:00Z"), i.publishedAt)
    }

    @Test fun atomYoutubeVideoEntryReads() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/">
            <title>Channel</title><link rel="alternate" href="https://www.youtube.com/channel/UC1"/>
            <entry><id>yt:video:abc123</id><yt:videoId>abc123</yt:videoId><title>Video</title>
            <link rel="alternate" href="https://www.youtube.com/watch?v=abc123"/><published>2027-01-04T06:00:00+00:00</published>
            <media:group><media:description>A description</media:description></media:group></entry></feed>"""
        val f = read(xml, "https://www.youtube.com/feeds/videos.xml?channel_id=UC1")
        assertEquals("Channel", f.title)
        assertEquals("https://www.youtube.com/channel/UC1", f.home)
        val i = f.items.single()
        assertEquals("yt:video:abc123", i.key)
        assertEquals("https://www.youtube.com/watch?v=abc123", i.url)
        assertEquals("Video", i.title)
        assertEquals("A description", i.summary)
        assertEquals(utc("2027-01-04T06:00:00Z"), i.publishedAt)
    }

    @Test fun atomSummaryAndAuthorRead() {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom"><title>T</title><link href="https://a.example/"/>
            <entry><id>e1</id><title>E</title><link href="/e1"/><updated>2027-01-04T06:00:00Z</updated>
            <author><name>Asha Rao</name></author><summary>Short summary</summary></entry></feed>"""
        val i = read(xml).items.single()
        assertEquals("https://a.example/e1", i.url)
        assertEquals("Asha Rao", i.author)
        assertEquals("Short summary", i.summary)
        assertEquals(utc("2027-01-04T06:00:00Z"), i.publishedAt)
    }

    @Test fun jsonFeedReads() {
        val json = """{"version":"https://jsonfeed.org/version/1.1","title":"Blog","home_page_url":"https://a.example/","language":"en-GB",
            "items":[{"id":"1","url":"/p/1","title":"Post","content_text":"Body","date_published":"2027-01-04T09:00:00Z","authors":[{"name":"Asha"}]}]}"""
        val f = FeedReader.read(json.toByteArray(Charsets.UTF_8), url, clock)
        assertEquals("Blog", f.title)
        assertEquals("https://a.example/", f.home)
        assertEquals("en", f.language)
        val i = f.items.single()
        assertEquals("1", i.key)
        assertEquals("https://a.example/p/1", i.url)
        assertEquals("Post", i.title)
        assertEquals("Body", i.summary)
        assertEquals("Asha", i.author)
        assertEquals(utc("2027-01-04T09:00:00Z"), i.publishedAt)
    }

    // Podcasts

    @Test fun durationsInSecondsMinutesAndHours() {
        fun seconds(d: String) = read(rss(items = item("<itunes:duration>$d</itunes:duration>"))).items.single().seconds
        assertEquals(3723, seconds("01:02:03"))
        assertEquals(3723, seconds("3723"))
        assertEquals(3723, seconds("62:03"))
        assertEquals(62, seconds("1:02"))
        assertNull(seconds("1:75"))
        assertNull(seconds("soon"))
    }

    @Test fun transcriptLinkIsResolvedAndVttIsPreferred() {
        val i = read(rss(items = item("""<itunes:duration>01:02:03</itunes:duration><podcast:transcript url="/t.vtt" type="text/vtt"/>""")), url).items.single()
        assertEquals(3723, i.seconds)
        assertEquals("https://a.example/t.vtt", i.transcriptUrl)
    }

    @Test fun transcriptPrefersVttThenSrtThenText() {
        fun pick(vararg transcripts: String): String? {
            val tags = transcripts.joinToString("") { """<podcast:transcript url="/$it" type="$it"/>""" }
            return read(rss(items = item(tags))).items.single().transcriptUrl
        }
        assertEquals("https://a.example/text/vtt", pick("text/plain", "application/x-subrip", "text/vtt"))
        assertEquals("https://a.example/application/x-subrip", pick("text/plain", "application/x-subrip"))
        assertEquals("https://a.example/text/plain", pick("text/plain"))
    }

    @Test fun contentEncodedAndMediaDescriptionAreSummaryFallbacks() {
        val full = read(rss(items = item("<content:encoded><![CDATA[<p>Full <b>text</b></p>]]></content:encoded>"))).items.single()
        assertEquals("Full text", full.summary)
        val media = read(rss(items = item("<media:description>Media text</media:description>"))).items.single()
        assertEquals("Media text", media.summary)
    }

    @Test fun authorFromDublinCoreCreator() = assertEquals("Asha Rao", read(rss(items = item("<dc:creator>Asha Rao</dc:creator>"))).items.single().author)

    // Dates

    @Test fun dateInRfc822WithAZoneNameOrOffset() {
        assertEquals(utc("2027-01-05T03:30:00Z"), pubDate("Tue, 5 Jan 2027 9:00 IST"))
        assertEquals(utc("2027-01-05T09:00:00Z"), pubDate("Tue, 05 Jan 2027 09:00:00 +0000"))
    }

    @Test fun plainDateReads() = assertEquals(utc("2027-01-05T00:00:00Z"), pubDate("2027-01-05"))

    @Test fun unreadableDateIsNull() = assertNull(pubDate("soon"))

    @Test fun futureDateIsNull() = assertNull(pubDate("Mon, 1 Feb 2027 09:00:00 +0000"))

    // Links and encodings

    @Test fun relativeLinkIsResolvedAgainstTheFeedAddress() =
        assertEquals("https://a.example/p/1", read(rss(items = """<item><title>T</title><link>/p/1</link></item>""")).items.single().url)

    @Test fun shiftJisDeclaredJapaneseReadsRight() {
        val xml = "<?xml version=\"1.0\" encoding=\"Shift_JIS\"?><rss><channel><title>ブログ</title><item><title>日本語の記事</title><link>https://a.example/j</link></item></channel></rss>"
        val f = FeedReader.read(xml.toByteArray(Charset.forName("Shift_JIS")), url, clock)
        assertEquals("ブログ", f.title)
        assertEquals("日本語の記事", f.items.single().title)
    }

    @Test fun utf8BytesWithAWrongShiftJisDeclarationReadRight() {
        val xml = "<?xml version=\"1.0\" encoding=\"Shift_JIS\"?><rss><channel><title>ブログ</title><item><title>日本語の記事</title><link>https://a.example/j</link></item></channel></rss>"
        val f = FeedReader.read(xml.toByteArray(Charsets.UTF_8), url, clock)
        assertEquals("ブログ", f.title)
        assertEquals("日本語の記事", f.items.single().title)
    }

    @Test fun externalEntitiesAreNotRead() {
        val xml = """<?xml version="1.0"?><!DOCTYPE rss [<!ENTITY x SYSTEM "file:///etc/passwd">]><rss><channel><title>&x;</title></channel></rss>"""
        assertFalse(read(xml).title.contains("root:"))
    }

    // Not a feed

    @Test fun anHtmlPageIsNotAFeed() {
        assertFailsWith<NotAFeed> { FeedReader.read("<html><body><p>hi</p></body></html>".toByteArray(Charsets.UTF_8), url, clock) }
    }

    @Test fun brokenInputIsOnlyEverNotAFeed() {
        val inputs = listOf(
            ByteArray(0), "not a feed at all".toByteArray(), "{\"items\": 5}".toByteArray(), "{broken".toByteArray(),
            byteArrayOf(0, 1, 2, 3), byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0),
        )
        for (bytes in inputs) assertFailsWith<NotAFeed> { FeedReader.read(bytes, url, clock) }
    }

    @Test fun feedKeepsItemsEvenWithoutTitleOrLink() {
        val f = read("""<rss><channel><title>Only</title><item><description>Text only</description></item></channel></rss>""")
        assertEquals(1, f.items.size)
        assertEquals("", f.items.single().title)
        assertEquals("", f.items.single().url)
    }

    @Test fun anItemWithoutALinkTakesItsPermanentGuidOrItsAudioFile() {
        val xml = "<rss><channel><title>P</title>" +
            "<item><title>a</title><guid>https://a.example/ep1</guid></item>" +
            "<item><title>b</title><guid>x-2</guid><enclosure url=\"/ep2.mp3\"/></item></channel></rss>"
        val items = FeedReader.read(xml.toByteArray(), "https://a.example/feed").items
        assertEquals(listOf("https://a.example/ep1", "https://a.example/ep2.mp3"), items.map { it.url })
        assertEquals(listOf("https://a.example/ep1", "x-2"), items.map { it.key })
    }
}
