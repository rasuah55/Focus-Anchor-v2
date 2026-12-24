package dev.oneapp.core.status

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** B3.3: "How it's going" says the four counts in plain words, and "Not counted yet" where nothing is counted. */
class GoingTest {
    private val today = LocalDate.of(2026, 12, 23)
    private fun none() = GoingFacts(emptyList(), emptyList(), null, emptyList(), null)

    @Test fun openedOnTwentyFourOfTheLastThirtyDays() {
        val opened = (0L..23L).map { today.minusDays(it) } + today.minusDays(40)      // one day is older than the window
        val lines = going(none().copy(openedDays = opened), today)
        assertEquals("Opened on 24 of the last 30 days", lines[0])
    }

    @Test fun digestsReadAndMissedDeadlinesInOneLine() {
        val read = (0L..21L).map { today.minusDays(it) }
        val lines = going(none().copy(digestDays = read, missedDeadlines = 0), today)
        assertEquals("Digests read on 22 of the last 30 days. Important deadlines missed: 0", lines[1])
    }

    @Test fun backIntoAProjectGivesTheMiddleOfTheLastTen() {
        // The last ten are 2 to 11, sorted; the middle one (the sixth of ten) is 7. The 90 and the 1 are older and not counted.
        val minutes = listOf(90, 1) + (2..11).toList()
        assertEquals("Back into a project in 7 minutes", going(none().copy(backMinutes = minutes), today)[2])
    }

    @Test fun waitingForAYesIsCounted() {
        assertEquals("Waiting for your yes now: 3", going(none().copy(waitingYes = 3), today)[3])
    }

    @Test fun nothingToCountSaysSo() {
        assertEquals(listOf(NOT_COUNTED, NOT_COUNTED, NOT_COUNTED, NOT_COUNTED), going(none(), today))
    }

    @Test fun aDigestCountWithoutMissedDeadlinesIsNotCountedYet() {
        val lines = going(none().copy(digestDays = listOf(today)), today)
        assertEquals(NOT_COUNTED, lines[1])
    }
}
