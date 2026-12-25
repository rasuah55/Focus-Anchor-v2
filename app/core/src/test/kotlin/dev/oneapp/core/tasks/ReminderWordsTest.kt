package dev.oneapp.core.tasks

import dev.oneapp.core.TestClock
import dev.oneapp.core.today
import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderWordsTest {
    private val clock = TestClock("2027-01-04T14:20")     // a Monday
    private fun at(local: String) = TestClock(local).now()
    private fun line(local: String, checkBack: Boolean = false) = ReminderWords.line(checkBack, at(local), clock.today(), clock.zone())
    private fun later(local: String) = ReminderWords.later(at(local), clock.zone())

    @Test fun aReminderSaysItsDayAndTime() {
        assertEquals("Reminder on Friday at 14:00", line("2027-01-08T14:00"))
        assertEquals("Reminder on Sunday at 09:00", line("2027-01-10T09:00"))
        assertEquals("Reminder on 11 January at 09:00", line("2027-01-11T09:00"))
        assertEquals("Check back on 8 January", line("2027-01-08T12:00", checkBack = true))
    }

    @Test fun laterOffersAnHourThisEveningAndTomorrowMorning() {
        assertEquals(listOf("In an hour" to at("2027-01-04T15:20"), "This evening" to at("2027-01-04T18:00"), "Tomorrow morning" to at("2027-01-05T09:00")),
            later("2027-01-04T14:20"))
        assertEquals(listOf("In an hour", "This evening", "Tomorrow morning"), later("2027-01-04T17:00").map { it.first })
        assertEquals(listOf("In an hour", "Tomorrow morning"), later("2027-01-04T17:01").map { it.first })
        assertEquals(listOf("In an hour", "Tomorrow morning"), later("2027-01-04T17:30").map { it.first })
    }

    @Test fun remindersThatRangWhileAway() {
        assertEquals("Five reminders rang while you were away", ReminderWords.rangAway(5))
        assertEquals("One reminder rang while you were away", ReminderWords.rangAway(1))
        assertEquals("12 reminders rang while you were away", ReminderWords.rangAway(12))
    }
}
