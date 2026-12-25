package dev.oneapp.core.feeds

import dev.oneapp.core.model.Source
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.model.SourceState
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The lists I bring in (channels 1), and what a house of many counts as (channels 8). */
class FollowListTest {
    private fun file(text: String) = FollowLists.file(text.byteInputStream())
    private fun opml(body: String) = """<?xml version="1.0"?><opml version="2.0"><head><title>x</title></head><body>$body</body></opml>"""
    private fun feed(n: Int) = """<outline type="rss" text="Feed $n" xmlUrl="https://site$n.example/feed"/>"""
    private val id = "UCsBjURrPoezykLs9EqgamOA"

    @Test fun foldersRepeatsAndABrokenOneAddUp() {
        val list = file(opml("""<outline text="Tech">${(1..20).joinToString("") { feed(it) }}</outline>
            <outline text="Other">${(21..40).joinToString("") { feed(it) }}${feed(1)}${feed(2)}${feed(3)}
            <outline type="rss" text="Broken" xmlUrl="feed://nowhere"/></outline><outline text="Empty folder"/>"""))
        assertEquals(40, list.entries.size)
        assertEquals(listOf("Broken feed://nowhere"), list.bad)
        assertEquals("Feed 1", list.entries.first().title)
        assertTrue(list.entries.all { it.feed })
    }

    @Test fun pastedLines() {
        val list = FollowLists.lines("""
            https://example.com/feed
            fireship.io
            Read this: https://blog.example.org/rss.
            ftp://example.com/x
            Lex Fridman
            javascript:alert(1)
        """.trimIndent())
        assertEquals(listOf("https://example.com/feed", "https://fireship.io", "https://blog.example.org/rss", "Lex Fridman"), list.entries.map { it.address })
        assertEquals(listOf(false, false, false, true), list.entries.map { it.name })
        assertEquals(listOf("ftp://example.com/x", "javascript:alert(1)"), list.bad)
    }

    @Test fun theSubscriptionsOfATakeoutAlsoInItsZip() {
        val csv = "Channel Id,Channel Url,Channel Title\n$id,http://www.youtube.com/channel/$id,\"Fire, \"\"ship\"\"\"\nnot a channel,x,y\n"
        val plain = file(csv)
        assertEquals("Fire, \"ship\"", plain.entries.single().title)
        assertEquals("https://www.youtube.com/feeds/videos.xml?channel_id=$id", plain.entries.single().address)
        assertEquals(SourceKind.YOUTUBE, plain.entries.single().kind)
        assertEquals(listOf("not a channel,x,y"), plain.bad)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("Takeout/history.json")); zip.write("[]".toByteArray())
            zip.putNextEntry(ZipEntry("Takeout/YouTube and YouTube Music/subscriptions/subscriptions.csv")); zip.write(csv.toByteArray())
        }
        assertEquals(plain.entries, FollowLists.file(out.toByteArray().inputStream()).entries)
    }

    @Test fun whatCannotBeTakenIsRefused() {
        val bomb = """<?xml version="1.0"?><!DOCTYPE opml [<!ENTITY a "aaaaaaaaaa"><!ENTITY b "&a;&a;&a;&a;">]><opml><body><outline text="&b;" xmlUrl="https://a.example/f"/></body></opml>"""
        val many = opml((1..10_000).joinToString("") { feed(it) })
        val huge = "a".repeat(FollowLists.MAX_BYTES + 1)
        for (text in listOf(bomb, many, huge, "<html></html>", "just words")) {
            assertEquals("That file can't be read.", assertFailsWith<CantRead> { file(text) }.message)
        }
        assertEquals("I can take 500 at a time at most.", assertFailsWith<CantRead> { FollowLists.lines((1..501).joinToString("\n") { "s$it.example" }) }.message)
        assertEquals(500, file(opml((1..500).joinToString("") { feed(it) })).entries.size)
    }

    @Test fun followingOpmlHoldsWhatIPickedAndReadsBack() {
        fun source(n: String, address: String = "https://$n.example/feed", kind: SourceKind = SourceKind.FEED, picked: Boolean = true, state: SourceState = SourceState.ACTIVE) =
            Source(id = n, kind = kind, title = "$n & <co>", address = address, picked = picked, state = state, createdAt = 0)
        val text = FollowLists.opml(listOf(
            source("blog"), source("forum", "https://hn.algolia.com/api/v1/search_by_date?tags=story&numericFilters=points>50", SourceKind.FORUM),
            source("cast", kind = SourceKind.PODCAST), source("plan", picked = false), source("gone", state = SourceState.STOPPED),
            source("letter", "news@example.com", SourceKind.NEWSLETTER), source("site", "example.com", SourceKind.SITE),
        ))!!
        val back = file(text)
        assertEquals(listOf("blog & <co>", "cast & <co>", "forum & <co>"), back.entries.map { it.title })
        assertEquals(listOf(SourceKind.FEED, SourceKind.PODCAST, SourceKind.FORUM), back.entries.map { it.kind })
        assertTrue("news@example.com" !in text)
        assertNull(FollowLists.opml(emptyList()))
    }

    @Test fun inAHouseOfManyTheChannelOrAuthorIsCounted() {
        assertEquals("fireship.io", SourceSuggest.key("fireship.io", "https://fireship.io/a", null))
        assertEquals("youtube.com|Fireship", SourceSuggest.key("youtube.com", "https://youtube.com/watch?v=abcdefghijk", "Fireship"))
        assertNull(SourceSuggest.key("youtube.com", "https://youtube.com/watch?v=abcdefghijk", null))
        assertEquals("github.com/square/okio", SourceSuggest.key("github.com", "https://github.com/square/okio/issues/1", null))
        assertNull(SourceSuggest.key("github.com", "https://github.com/square", null))
        assertEquals("medium.com/@ev", SourceSuggest.key("medium.com", "https://medium.com/@ev/a-post-123", null))
        assertEquals("podcasts.apple.com/id42", SourceSuggest.key("podcasts.apple.com", "https://podcasts.apple.com/in/podcast/x/id42?i=1", null))
        assertNull(SourceSuggest.key("reddit.com", "https://reddit.com/r/kotlin/comments/1", null))
        assertEquals("https://medium.com/@ev", SourceSuggest.address("medium.com/@ev", "https://medium.com/@ev/a-post"))
        assertEquals("https://youtube.com/watch?v=x", SourceSuggest.address("youtube.com|Fireship", "https://youtube.com/watch?v=x"))
    }
}
