package dev.oneapp.core.feeds

import dev.oneapp.core.DAY_MS
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ForumReaderTest {
    private fun utc(text: String) = Instant.parse(text).toEpochMilli()
    private fun read(json: String, url: String = "https://example.org/x") = ForumReader.read(json.toByteArray(Charsets.UTF_8), url)

    // I7.1, 3 and the forum answers: Hacker News

    @Test fun hackerNewsStoriesGiveTheirPointsAndCommentCount() {
        val post = read(
            """{"hits":[{"objectID":"50736518","title":"Quantization Everywhere with Rotated Fourier Surrogate",
            "url":"https://arxiv.org/abs/2612.00568","points":82,"num_comments":9,"created_at_i":1796246951,"children":[50789691]}],
            "nbHits":53,"page":0,"hitsPerPage":2,"exhaustive":{"nbHits":false}}""",
        ).single()
        assertEquals("50736518", post.item.key)
        assertEquals("https://arxiv.org/abs/2612.00568", post.item.url)
        assertEquals("Quantization Everywhere with Rotated Fourier Surrogate", post.item.title)
        assertEquals(1796246951_000L, post.item.publishedAt)
        assertEquals(82, post.points)
        assertEquals(9, post.comments)
    }

    @Test fun aHackerNewsAskWithoutAnAddressLinksToItsPage() {
        val post = read("""{"hits":[{"objectID":"7","title":"Ask HN: a question","url":null,"points":3,"num_comments":0,"created_at_i":1796246951}]}""").single()
        assertEquals("https://news.ycombinator.com/item?id=7", post.item.url)
    }

    // Lobsters

    @Test fun lobstersStoriesReadTheirScoreAndComments() {
        val post = read(
            """[{"short_id":"azcrgi","created_at":"2026-12-22T04:59:44.279-06:00","title":"AI in programming languages theory: a position paper",
            "score":19,"flags":2,"comment_count":5,"tags":["pdf","plt"],"comments_url":"https://lobste.rs/s/azcrgi/ai_in_programming"}]""",
            "https://lobste.rs/hottest.json",
        ).single()
        assertEquals("azcrgi", post.item.key)
        assertEquals("https://lobste.rs/s/azcrgi/ai_in_programming", post.item.url)
        assertEquals("AI in programming languages theory: a position paper", post.item.title)
        assertEquals(utc("2026-12-22T10:59:44.279Z"), post.item.publishedAt)
        assertEquals(19, post.points)
        assertEquals(5, post.comments)
    }

    // Discourse: pinned topics are skipped, reply_count is the comments

    @Test fun aDiscourseAnswerGivesItsReplyCountAsComments() {
        val posts = read(
            """{"topic_list":{"topics":[
            {"id":8,"slug":"welcome","title":"Welcome to the Stan Forums!","posts_count":1,"reply_count":0,"like_count":6,"created_at":"2016-08-06T15:26:22.993Z","pinned":true,"tags":[]},
            {"id":42,"slug":"gold-rates","title":"Gold rates in India","posts_count":8,"reply_count":7,"like_count":3,"created_at":"2027-01-04T09:00:00.000Z","pinned":false,"tags":[]}
            ]}}""",
            "https://discuss.example.org/latest.json",
        )
        val post = posts.single()
        assertEquals("42", post.item.key)
        assertEquals("https://discuss.example.org/t/gold-rates/42", post.item.url)
        assertEquals("Gold rates in India", post.item.title)
        assertEquals(utc("2027-01-04T09:00:00Z"), post.item.publishedAt)
        assertEquals(7, post.comments)
        assertEquals(3, post.points)
    }

    // Stack Exchange

    @Test fun stackExchangeQuestionsReadScoreAndAnswers() {
        val post = read(
            """{"items":[{"question_id":680020,"title":"Bayesian region of harm &#39;benefit&#39;","score":0,"answer_count":1,"view_count":74,
            "is_answered":false,"creation_date":1797605399,"link":"https://stats.stackexchange.com/questions/680020/x"}],"has_more":true,"quota_max":300,"quota_remaining":293}""",
            "https://api.stackexchange.com/2.3/questions",
        ).single()
        assertEquals("680020", post.item.key)
        assertEquals("https://stats.stackexchange.com/questions/680020/x", post.item.url)
        assertEquals("Bayesian region of harm 'benefit'", post.item.title)
        assertEquals(1797605399_000L, post.item.publishedAt)
        assertEquals(0, post.points)
        assertEquals(1, post.comments)
    }

    @Test fun anotherJsonAnswerIsNotAForum() {
        assertFailsWith<NotAFeed> { read("""{"name":"not a forum"}""") }
        assertFailsWith<NotAFeed> { read("<html>blocked</html>") }
    }

    // I7.1, 3: a new source lists the 3 newest; the next check of the same feed lists none.

    private fun entry(key: String, publishedAt: Long?) = FeedItem(key, "https://a.example/$key", key, null, null, publishedAt)
    private val createdAt = utc("2027-01-05T04:30:00Z")
    private val feed = (0..14).map { entry("i%02d".format(it), createdAt - (20 - it) * DAY_MS) }   // i00 is 20 days old, i14 six days old

    @Test fun aNewSourceListsTheThreeNewest() {
        assertEquals(listOf("i14", "i13", "i12"), NewOnes.of(feed, createdAt, first = true, seen = emptySet()).map { it.key })
    }

    @Test fun theNextCheckOfTheSameFeedListsNone() {
        val seen = feed.map { it.key }.toSet()
        assertTrue(NewOnes.of(feed, createdAt, first = false, seen = seen).isEmpty())
    }

    @Test fun laterChecksTakeWhatIsUnseenAndRecent() {
        val seen = setOf("i12", "i13", "i14")
        val recent = entry("recent", createdAt - 1 * DAY_MS)     // within 2 days of when the source was added
        val older = entry("older", createdAt - 10 * DAY_MS)      // unseen, older than the 3 newest and outside the 2 days
        val undated = entry("undated", null)
        val listed = NewOnes.of(feed + recent + older + undated, createdAt, first = false, seen = seen)
        assertEquals(listOf("recent", "undated"), listed.map { it.key })
        assertNull(listed.firstOrNull { it.key == "i00" })
    }
}
