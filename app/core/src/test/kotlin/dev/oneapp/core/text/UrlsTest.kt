package dev.oneapp.core.text

import org.junit.Test
import kotlin.test.assertEquals

class UrlsTest {
    @Test fun findsLinksInAText() = assertEquals(
        listOf("https://a.org/x", "https://en.wikipedia.org/wiki/Gold_(metal)", "http://b.in/?q=1"),
        Urls.inText("See https://a.org/x. Also (https://en.wikipedia.org/wiki/Gold_(metal)), and http://b.in/?q=1!"))

    @Test fun oneSpellingPerPage() {
        val same = mapOf(
            "https://www.Example.com/news/?utm_source=x&id=7&fbclid=9#top" to "https://example.com/news?id=7",
            "http://example.com/news/amp" to "https://example.com/news",
            "https://youtu.be/dQw4w9WgXcQ?si=abc" to "https://youtube.com/watch?v=dQw4w9WgXcQ",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=42s" to "https://youtube.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ" to "https://youtube.com/watch?v=dQw4w9WgXcQ",
            "https://en.m.wikipedia.org/wiki/Gold" to "https://en.wikipedia.org/wiki/Gold",
            "https://example.com/" to "https://example.com",
            "not a link" to "not a link",
        )
        for ((url, expected) in same) assertEquals(expected, Urls.canonical(url), url)
    }

    @Test fun oneSpellingPerFeed() {
        val burner = "https://feeds.feedburner.com/kilnblog"
        for (spelling in listOf("http://feeds.feedburner.com/KilnBlog", "https://feeds2.feedburner.com/KilnBlog/", "feedburner.com/kilnblog?format=xml")) {
            assertEquals(burner, Urls.feed(if ("://" in spelling) spelling else "https://$spelling"))
        }
        assertEquals(Urls.feed("https://example.org/feed"), Urls.feed("http://www.example.org/feed/"))
    }
}
