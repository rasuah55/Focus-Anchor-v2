package dev.oneapp.core.research

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TalkTest {
    private val forText = "Works well for us"
    private val againstText = "It's worse on long texts"

    private fun comments(forN: Int, againstN: Int, neutralN: Int = 0): List<Comment> =
        List(forN) { Comment(forText, "https://news.ycombinator.com/item?id=$it") } +
            List(againstN) { Comment(againstText, "https://news.ycombinator.com/item?id=${100 + it}") } +
            List(neutralN) { Comment("Fine.", "https://news.ycombinator.com/item?id=${200 + it}") }

    // I4.2, 1: one For and one Against.
    @Test fun aForAndAnAgainstQuoteAreKept() {
        val picked = Talk.voices(comments(1, 0) + comments(0, 1))
        assertEquals(listOf(forText, againstText), picked.map { it.text })
        assertEquals("https://news.ycombinator.com/item?id=0", picked[0].url)
    }

    @Test fun atMostTwoOfASideAndNoneWithoutASide() {
        assertEquals(2, Talk.voices(comments(5, 0)).size)
        assertTrue(Talk.voices(comments(0, 0, 4)).isEmpty())
    }

    @Test fun theQuoteIsTheSentenceThatTakesTheSide() {
        val quote = Talk.voices(listOf(Comment("I tried it on Monday. It is broken on Android. Shame.", "u"))).single()
        assertEquals("It is broken on Android.", quote.text)
    }

    @Test fun aQuoteIsCutToTwentyFiveWords() {
        val long = (1..30).joinToString(" ") { "word$it" } + " works well"
        val picked = Talk.voices(listOf(Comment(long, "u1"), Comment(againstText, "u2")))
        assertEquals((1..25).joinToString(" ") { "word$it" }, picked[0].text)
    }

    // I4.2, 2: net +0.30 then +0.05, 40 comments each: more doubtful.
    @Test fun aFallInNetToneIsMoreDoubtful() {
        val before = Window(threads = 3, comments = comments(26, 14))
        val now = Window(threads = 3, comments = comments(21, 19))
        assertEquals("On Hacker News, talk on small models turned more doubtful: 4 weeks against the 4 before.",
            Talk.shift("small models", before, now))
    }

    @Test fun aRiseInNetToneIsMorePositive() {
        val before = Window(threads = 3, comments = comments(21, 19))
        val now = Window(threads = 3, comments = comments(26, 14))
        assertEquals("On Hacker News, talk on small models turned more positive: 4 weeks against the 4 before.",
            Talk.shift("small models", before, now))
    }

    @Test fun twiceAsManyCommentsWithTheSameToneIsDoubled() {
        val before = Window(threads = 5, comments = comments(3, 2))
        val now = Window(threads = 10, comments = comments(6, 4))
        assertEquals("On Hacker News, talk on small models doubled: 4 weeks against the 4 before.", Talk.shift("small models", before, now))
    }

    @Test fun aSmallMoveIsNoShift() {
        val before = Window(threads = 3, comments = comments(22, 18))
        val now = Window(threads = 3, comments = comments(23, 17))
        assertNull(Talk.shift("small models", before, now))
    }

    @Test fun aWindowWithTooFewCommentsIsNoShift() {
        val before = Window(threads = 3, comments = comments(13, 7))
        val now = Window(threads = 3, comments = comments(2, 18))
        assertNull(Talk.shift("small models", before, now))
    }

    @Test fun upToTwoForAndTwoAgainstInTurn() {
        val all = listOf("Works well 1", "Works well 2", "Works well 3", "Broken 1", "Broken 2", "Broken 3").mapIndexed { i, t -> Comment(t, "u$i") }
        assertEquals(listOf("Works well 1", "Broken 1", "Works well 2", "Broken 2"), Talk.voices(all).map { it.text })
    }

    @Test fun aSentenceThatNamesSomebodyIsNotQuoted() {
        assertEquals(emptyList(), Talk.voices(listOf(Comment("@priya it works well.", "u"))))
        assertEquals(listOf("It works well."), Talk.voices(listOf(Comment("It works well. Ask a@b.com.", "u"))).map { it.text })
    }
}
