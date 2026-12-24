package dev.oneapp.core.status

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** B3.3: the days the app was opened, kept in status "opened" and counted by going(). */
class OpenedTest {
    private val today = LocalDate.of(2026, 12, 23)

    @Test fun theSameDayTwiceCountsOnce() {
        val lines = going(GoingFacts(listOf(today, today, today.minusDays(1)), emptyList(), null, emptyList(), null), today)
        assertEquals("Opened on 2 of the last 30 days", lines[0])
    }

    @Test fun todayIsAddedOnceAndDaysOlderThanSixtyAreDropped() {
        val previous = "${today.minusDays(60)},${today.minusDays(59)},${today.minusDays(1)},not-a-day"
        val detail = openedDetail(previous, today)
        assertEquals(listOf(today.minusDays(59), today.minusDays(1), today), openedDays(detail))
        assertEquals(detail, openedDetail(detail, today))
    }

    @Test fun theFirstTimeIsJustToday() = assertEquals(listOf(today), openedDays(openedDetail(null, today)))
}
