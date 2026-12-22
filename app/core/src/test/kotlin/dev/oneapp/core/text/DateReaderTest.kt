package dev.oneapp.core.text

import org.junit.Test
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DateReaderTest {
    // Monday 4 January 2027, 10:00
    private val now = LocalDateTime.parse("2027-01-04T10:00")

    private fun hits(line: String) = DateReader.find(line, now)

    private fun check(line: String, day: String?, time: String? = null, fixed: Boolean = false) {
        val found = hits(line)
        if (day == null) {
            assertTrue(found.isEmpty(), "\"$line\" should have no date, got ${found.size}")
            return
        }
        assertEquals(1, found.size, "\"$line\" hits")
        val h = found.single()
        assertEquals(day, h.day.toString(), "day of \"$line\"")
        assertEquals(time, h.time?.toString(), "time of \"$line\"")
        assertEquals(fixed, h.fixed, "fixed of \"$line\"")
    }

    @Test fun theTableLines() {
        check("buy milk", null)
        check("call the printer tomorrow", "2027-01-05")
        check("call dentist tomorrow 3pm 15m", "2027-01-05", "15:00")
        check("submit taxes by Friday", "2027-01-08", fixed = true)
        check("team sync every monday", "2027-01-11")
        check("review deck next week", "2027-01-11")
        check("renew passport in two weeks", "2027-01-18")
        check("send invoice by end of the month", "2027-01-31", fixed = true)
        check("sketch cover tonight", "2027-01-04", "20:00")
        check("pay rent by 4/1", "2027-01-04", fixed = true)
        check("pay fee 4/2", "2027-02-04")
        check("order paper for Photo book 20 min", null)
        check("measure ledge #balcony", null)
        check("Photo book pick cover 1h30", null)
        check("record intro Saturday at 5", "2027-01-09", "17:00")
        check("apply before 15 January", "2027-01-15", fixed = true)
        check("plan trip Jan 3", "2028-01-03")
        check("check oven in 20 minutes", "2027-01-04", "10:20")
        check("remind me to stretch at 9", "2027-01-05", "09:00")
        check("add 1/2 cup of milk", null)
        check("Send the book: export pages; write note", null)
        check("दूध लाना tomorrow", "2027-01-05")
        check("book hall 30/2", null)
        check("water plants daily", null)
    }

    @Test fun twoDatesInOneLine() {
        val found = hits("draft script tomorrow, due Friday")
        assertEquals(listOf("2027-01-05", "2027-01-08"), found.map { it.day.toString() })
        assertEquals(listOf(false, true), found.map { it.fixed })
    }

    @Test fun rangeCoversTheWordsAndTheirPrefix() {
        val line = "submit taxes by Friday"
        assertEquals("by Friday", line.substring(hits(line).single().range))
        val merged = "call dentist tomorrow 3pm 15m"
        assertEquals("tomorrow 3pm", merged.substring(hits(merged).single().range))
    }

    @Test fun daysInWords() {
        check("day after tomorrow", "2027-01-06")
        check("this weekend", "2027-01-09")
        check("end of the week", "2027-01-10")
        check("in a week", "2027-01-11")
        check("next month", "2027-02-04")
        check("next Friday", "2027-01-08")
        check("call me by fri", "2027-01-08", fixed = true)
        check("call fri", null)
    }

    @Test fun datesWithAndWithoutAYear() {
        check("pay on 2027-01-15", "2027-01-15")
        check("due 15 January 2028", "2028-01-15", fixed = true)
        check("plan Jan 15 2028", "2028-01-15")
        check("pay rent by 4/1/2028", "2028-01-04", fixed = true)
        check("review on 15 January", "2027-01-15")
        check("fix on 29/2", "2028-02-29")
        check("fix on 30/2", null)
    }

    @Test fun timesAlone() {
        check("noon", "2027-01-04", "12:00")
        check("call at 5pm", "2027-01-04", "17:00")
        check("call 5:30 pm", "2027-01-04", "17:30")
        check("standup at 8", "2027-01-05", "08:00")
        check("tomorrow at 5", "2027-01-05", "17:00")
        check("pick up at 17:00", "2027-01-04", "17:00")
    }
}
