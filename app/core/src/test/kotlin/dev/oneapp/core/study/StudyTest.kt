package dev.oneapp.core.study

import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** H3.1, check 7 (StudyTime) and the fill-the-gap rules of Gaps. Today is Monday 4 January 2027. */
class StudyTest {
    private val today = LocalDate.parse("2027-01-04")
    private fun at(local: String) = LocalDateTime.parse(local)
    private fun times(vararg local: String) = local.map { at(it) }

    // ---- StudyTime

    @Test fun `7 answers at 19 00, 19 30, 20 00, 09 00 and 18 00 show from 18 00`() {
        val mine = times("2027-01-03T19:00", "2027-01-03T19:30", "2027-01-03T20:00", "2027-01-03T09:00", "2027-01-03T18:00")
        assertEquals(LocalTime.of(18, 0), StudyTime.from(mine, mine, today))
    }

    @Test fun `each clock bucket shows from its own start, with the hour edges`() {
        fun five(vararg hours: String) = times(*hours.map { "2027-01-03T$it" }.toTypedArray())
        assertEquals(LocalTime.of(8, 0), five("05:00", "11:59", "06:00", "07:00", "08:00").let { StudyTime.from(it, it, today) })
        assertEquals(LocalTime.of(14, 0), five("12:00", "16:59", "13:00", "14:00", "15:00").let { StudyTime.from(it, it, today) })
        assertEquals(LocalTime.of(18, 0), five("17:00", "21:59", "18:00", "19:00", "20:00").let { StudyTime.from(it, it, today) })
        assertEquals(LocalTime.of(21, 0), five("22:00", "04:59", "23:00", "00:30", "01:00").let { StudyTime.from(it, it, today) })
    }

    @Test fun `a tie goes to the earlier bucket`() {
        val list = times("2027-01-03T09:00", "2027-01-03T09:30", "2027-01-03T09:45", "2027-01-03T19:00", "2027-01-03T19:30", "2027-01-03T19:45")
        assertEquals(LocalTime.of(8, 0), StudyTime.from(list, list, today))
    }

    @Test fun `under 5 of its own, all subjects count, and still under 5 in all means all day`() {
        val own = times("2027-01-03T19:00", "2027-01-03T19:30")
        val others = times("2027-01-02T09:00", "2027-01-02T09:30", "2027-01-02T09:45", "2027-01-02T10:00")
        assertEquals(LocalTime.of(8, 0), StudyTime.from(own, own + others, today))
        assertEquals(LocalTime.MIDNIGHT, StudyTime.from(own, own, today))
    }

    @Test fun `answers older than 28 days do not count, 27 days ago still does`() {
        val old = times("2026-12-07T19:00", "2026-12-07T19:10", "2026-12-07T19:20", "2026-12-07T19:30", "2026-12-07T19:40", "2026-12-07T19:50")
        val recent = times("2026-12-08T09:00", "2026-12-08T09:10", "2026-12-08T09:20", "2026-12-08T09:30", "2026-12-08T09:40")
        assertEquals(LocalTime.of(8, 0), StudyTime.from(old + recent, old + recent, today))
        val edge = times("2026-12-08T19:00", "2026-12-08T19:10", "2026-12-08T19:20", "2026-12-08T19:30", "2026-12-08T19:40", "2026-12-08T19:50")
        assertEquals(LocalTime.of(18, 0), StudyTime.from(edge + recent, edge + recent, today))
    }

    // ---- Gaps

    private val sentence = "Central banks bought 1,045 tonnes of gold in 2024."

    @Test fun `a number is left out, with three others of its kind as the wrong choices`() {
        val gaps = Gaps.make(sentence, listOf("800 tonnes", "12 tonnes", "3,200 tonnes"))
        assertEquals(1, gaps.size)
        val g = gaps.single()
        assertEquals("Fill the gap: Central banks bought ____ of gold in 2024.", g.question)
        assertEquals("1,045 tonnes", g.answer)
        assertEquals(listOf("800 tonnes", "12 tonnes", "3,200 tonnes"), g.wrong)
        assertEquals(sentence, g.quote)
    }

    @Test fun `with only two others there is no card`() {
        assertTrue(Gaps.make(sentence, listOf("800 tonnes", "12 tonnes")).isEmpty())
    }

    @Test fun `others of another kind do not count as wrong choices`() {
        assertTrue(Gaps.make(sentence, listOf("800 tonnes", "12 tonnes", "5%", "7.5%")).isEmpty())
        assertTrue(Gaps.make(sentence, listOf("800 tonnes", "12 tonnes", "Rs 40,000")).isEmpty())
    }

    @Test fun `a sentence of 7 words is too short, 8 is in, 40 is in and 41 is out`() {
        val others = listOf("800 tonnes", "12 tonnes", "3,200 tonnes")
        assertTrue(Gaps.make("Banks bought 1,045 tonnes of gold today.", others).isEmpty())
        assertEquals(1, Gaps.make("Banks bought 1,045 tonnes of gold this year.", others).size)
        val forty = (listOf("Banks", "bought", "1,045", "tonnes") + List(36) { "gold" }).joinToString(" ") + "."
        assertEquals(1, Gaps.make(forty, others).size)
        val fortyOne = (listOf("Banks", "bought", "1,045", "tonnes") + List(37) { "gold" }).joinToString(" ") + "."
        assertTrue(Gaps.make(fortyOne, others).isEmpty())
    }

    @Test fun `without a number the first name is left out, with names as the wrong choices`() {
        val text = "Priya Sharma joined Acme Labs in Pune last year."
        val gaps = Gaps.make(text, listOf("Rahul Verma", "Anita Desai", "Kiran Rao"))
        assertEquals(1, gaps.size)
        assertEquals("Fill the gap: ____ joined Acme Labs in Pune last year.", gaps.single().question)
        assertEquals("Priya Sharma", gaps.single().answer)
        assertEquals(listOf("Rahul Verma", "Anita Desai", "Kiran Rao"), gaps.single().wrong)
    }

    @Test fun `a sentence with no number and no name makes no card`() {
        assertTrue(Gaps.make("the banks were slow to buy gold this year.", listOf("800 tonnes", "12 tonnes", "3,200 tonnes")).isEmpty())
    }

    @Test fun `an abbreviation does not cut the sentence, and the wrong choice is never the answer itself`() {
        val text = "Dr. Rao said the bank bought 1,045 tonnes of gold this year."
        val gaps = Gaps.make(text, listOf("1,045 tonnes", "800 tonnes", "12 tonnes", "3,200 tonnes"))
        assertEquals(1, gaps.size)
        assertEquals("1,045 tonnes", gaps.single().answer)
        assertEquals(listOf("800 tonnes", "12 tonnes", "3,200 tonnes"), gaps.single().wrong)
    }
}
