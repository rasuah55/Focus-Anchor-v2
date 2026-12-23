package dev.oneapp.core.status

import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals

class GoingTest {
    private val today = LocalDate.of(2026, 12, 23)
    private fun daysAgo(n: Long) = today.minusDays(n)
    private fun facts(
        opened: List<LocalDate> = emptyList(), digests: List<LocalDate> = emptyList(), back: List<Int> = emptyList(),
        missed: Int = 0, waiting: Int = 0,
    ) = GoingFacts(opened, digests, back, missed, waiting)

    // B3.3 How it's going: opened on 24 of the last 30 days
    @Test fun twentyFourOfThirtyDaysGivesOpenedLine() {
        val days = (0L..23L).map(::daysAgo)
        assertEquals(24, days.size)
        assertEquals("Opened on 24 of the last 30 days", going(facts(opened = days), today)[0])
    }

    @Test fun sameDayTwiceCountsOnce() {
        val days = listOf(daysAgo(0), daysAgo(0), daysAgo(1), daysAgo(1), daysAgo(1))
        assertEquals("Opened on 2 of the last 30 days", going(facts(opened = days), today)[0])
    }

    @Test fun daysBeforeTheWindowDoNotCount() {
        val days = listOf(daysAgo(29), daysAgo(30), daysAgo(45))
        assertEquals("Opened on 1 of the last 30 days", going(facts(opened = days), today)[0])
    }

    @Test fun nothingOpenedYetIsNotCountedYet() {
        assertEquals("Not counted yet", going(facts(), today)[0])
    }

    // Digests line, with missed deadlines
    @Test fun digestsReadAndMissedDeadlines() {
        val days = (0L..21L).map(::daysAgo)
        assertEquals("Digests read on 22 of the last 30 days. Important deadlines missed: 0", going(facts(digests = days), today)[1])
        assertEquals("Digests read on 1 of the last 30 days. Important deadlines missed: 3", going(facts(digests = listOf(today), missed = 3), today)[1])
    }

    @Test fun noDigestYetIsNotCountedYet() {
        assertEquals("Not counted yet", going(facts(missed = 2), today)[1])
    }

    // Time back: the middle of the last ten
    @Test fun timeBackIsTheMiddleOfTheLastTen() {
        val back = listOf(90, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        assertEquals("Back into a project in 6 minutes", going(facts(back = back), today)[2])
        assertEquals("Back into a project in 3 minutes", going(facts(back = listOf(3)), today)[2])
    }

    @Test fun noBackYetIsNotCountedYet() {
        assertEquals("Not counted yet", going(facts(), today)[2])
    }

    @Test fun waitingForYesNow() {
        assertEquals("Waiting for your yes now: 3", going(facts(waiting = 3), today)[3])
        assertEquals("Waiting for your yes now: 0", going(facts(), today)[3])
    }

    @Test fun linesComeInTheOrderOfTheSheet() {
        val lines = going(facts(opened = listOf(today), digests = listOf(today), back = listOf(4), missed = 0, waiting = 3), today)
        assertEquals(
            listOf(
                "Opened on 1 of the last 30 days",
                "Digests read on 1 of the last 30 days. Important deadlines missed: 0",
                "Back into a project in 4 minutes",
                "Waiting for your yes now: 3",
            ),
            lines,
        )
    }

    // Status "opened": the last 60 days, each day once
    @Test fun openedDetailAddsTodayOnceAndDropsOldDays() {
        val old = daysAgo(60).toString()
        val kept = listOf(daysAgo(59), daysAgo(1)).joinToString(",") { it.toString() }
        val detail = openedDetail("$old,$kept,not-a-day", today)
        assertEquals(listOf(daysAgo(59), daysAgo(1), today), openedDays(detail))
        assertEquals(detail, openedDetail(detail, today))
    }

    @Test fun openedDetailOfNothingIsToday() {
        assertEquals(listOf(today), openedDays(openedDetail(null, today)))
    }
}
