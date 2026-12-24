package dev.oneapp.core.opps

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GapsTest {
    private val today = TestClock().now()
    private val terms = listOf("watering")
    private val wish = "I wish there was a watering timer for balcony orchids."

    private fun complaint(author: String?, text: String = wish, daysAgo: Long = 2, url: String = "https://forum.example/t/1") =
        Complaint(author, text, url, today - daysAgo * DAY_MS)

    // O1.2 passes when 2: watering complaints by people a, b, c make one gap with 3 quotes; three by a alone, none.
    @Test fun threePeopleMakeOneGapWithThreeQuotes() {
        val gaps = Gaps.group(listOf(complaint("a"), complaint("b"), complaint("c")), terms, today)
        assertEquals(1, gaps.size)
        assertEquals(3, gaps[0].complaints.size)
        assertEquals(listOf("a", "b", "c"), gaps[0].people)
    }

    @Test fun threeByOnePersonIsNoGap() {
        assertTrue(Gaps.group(listOf(complaint("a"), complaint("a"), complaint("a")), terms, today).isEmpty())
    }

    @Test fun webResultsWithNoAuthorDoNotCountAsPeople() {
        assertTrue(Gaps.group(listOf(complaint(null), complaint(null), complaint(null)), terms, today).isEmpty())
    }

    @Test fun ownProductsAreNotComplaints() {
        val mine = "I wish there was a watering timer. I built one, check out my app."
        assertTrue(Gaps.group(listOf(complaint("d", mine), complaint("e", mine), complaint("f", mine)), terms, today).isEmpty())
    }

    @Test fun onlyTheLast90DaysCount() {
        assertTrue(Gaps.group(listOf(complaint("a", daysAgo = 91), complaint("b", daysAgo = 91), complaint("c", daysAgo = 91)), terms, today).isEmpty())
        assertEquals(1, Gaps.group(listOf(complaint("a", daysAgo = 89), complaint("b", daysAgo = 89), complaint("c", daysAgo = 89)), terms, today).size)
    }

    @Test fun aComplaintMustHoldAPlanWord() {
        val other = "I wish there was a fence checker for the gate."
        assertTrue(Gaps.group(listOf(complaint("a", other), complaint("b", other), complaint("c", other)), terms, today).isEmpty())
    }

    @Test fun unrelatedComplaintsMakeSeparateGaps() {
        val fence = "Frustrating: my fence gutters leak every monsoon, no good fix."
        val gaps = Gaps.group(
            listOf(complaint("a"), complaint("b"), complaint("c"), complaint("d", fence), complaint("e", fence), complaint("f", fence)),
            listOf("watering", "fence"), today,
        )
        assertEquals(2, gaps.size)
        assertEquals(listOf("a", "b", "c"), gaps[0].people)
        assertEquals(listOf("d", "e", "f"), gaps[1].people)
    }

    @Test fun theOldestComplaintStartsTheGroup() {
        val gaps = Gaps.group(listOf(complaint("c", daysAgo = 1), complaint("b", daysAgo = 3), complaint("a", daysAgo = 5)), terms, today)
        assertEquals(listOf("a", "b", "c"), gaps[0].people)
    }

    @Test fun aCurlyApostropheCountsAndTheQuoteIsTheSentence() {
        val text = "Hello all. There’s no good way to time watering of orchids. Thanks."
        val gaps = Gaps.group(listOf(complaint("a", text), complaint("b", text), complaint("c", text)), terms, today)
        assertEquals("There’s no good way to time watering of orchids.", gaps.single().complaints.first().text)
    }

    @Test fun theSameComplaintFoundTwiceIsOneQuote() {
        val gaps = Gaps.group(listOf(complaint("a"), complaint("a"), complaint("b"), complaint("c")), terms, today)
        assertEquals(3, gaps.single().complaints.size)
    }
}
