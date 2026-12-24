package dev.oneapp.core.text

import dev.oneapp.core.TestClock
import org.junit.Test
import kotlin.test.assertEquals

class AgesTest {
    private fun age(then: String, now: String = "2027-01-15T18:00"): String = TestClock(now).let { ageWords(TestClock(then).now(), it.now(), it.zone()) }

    @Test fun saysItInWords() {
        assertEquals("just now", age("2027-01-15T17:59"))
        assertEquals("20 minutes ago", age("2027-01-15T17:40"))
        assertEquals("this morning", age("2027-01-15T08:12"))
        assertEquals("yesterday", age("2027-01-14T23:59"))
        assertEquals("on Sunday", age("2027-01-10T10:00"))
        assertEquals("last week", age("2027-01-07T10:00"))
        assertEquals("3 weeks ago", age("2026-12-24T10:00"))
        assertEquals("in July 2026", age("2026-07-03T10:00"))
        assertEquals("in January", age("2027-01-15T10:00", "2027-11-02T10:00"))
    }

    /** A phone whose clock was set back must not say "in 1 hour" or something negative. */
    @Test fun aTimeAheadIsJustNow() = assertEquals("just now", age("2027-01-15T19:00"))
}
