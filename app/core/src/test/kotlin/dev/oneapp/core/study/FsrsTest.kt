package dev.oneapp.core.study

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** H3.1, checks 1 to 6: the FSRS-6 numbers of areas/growth.md, to 0.001. The card: first answer 3, then 3 after 2 days. */
class FsrsTest {
    private fun near(expected: Double, actual: Double, what: String) =
        assertTrue(abs(expected - actual) < 0.001, "$what: expected $expected, got $actual")

    private val first = Fsrs.next(null, 3, 0)
    private fun after(rating: Int, days: Int = 2) = Fsrs.next(first, rating, days)

    @Test fun `1 first answer 3 gives S 2_3065, D 2_1181, I 2`() {
        near(2.3065, first.s, "S")
        near(2.1181, first.d, "D")
        assertEquals(2, Fsrs.interval(first.s, 0.9))
    }

    @Test fun `2 that card, 3 after 2 days gives R 0_9095, S 10_964, D 2_111, I 11`() {
        near(0.9095, Fsrs.retrievability(2, first.s), "R")
        val m = after(3)
        near(10.964, m.s, "S")
        near(2.111, m.d, "D")
        assertEquals(11, Fsrs.interval(m.s, 0.9))
    }

    @Test fun `3 the same card, 1 after 2 days gives S 0_608, D 7_394, I 1`() {
        val m = after(1)
        near(0.608, m.s, "S")
        near(7.394, m.d, "D")
        assertEquals(1, Fsrs.interval(m.s, 0.9))
    }

    @Test fun `4 the same card, 4 after 2 days gives S 18_522, D 1_0, I 19`() {
        val m = after(4)
        near(18.522, m.s, "S")
        near(1.0, m.d, "D")
        assertEquals(19, Fsrs.interval(m.s, 0.9))
    }

    @Test fun `5 the same card, 2 after 2 days gives S 7_513, D 4_753, I 8`() {
        val m = after(2)
        near(7.513, m.s, "S")
        near(4.753, m.d, "D")
        assertEquals(8, Fsrs.interval(m.s, 0.9))
    }

    @Test fun `6 S 10_964 with r 0_95 gives I 4, with r 0_80 gives I 36`() {
        val s = 10.964
        assertEquals(4, Fsrs.interval(s, 0.95))
        assertEquals(36, Fsrs.interval(s, 0.80))
    }

    @Test fun `a 1 answer on the same day lowers stability, a 2 to 4 answer never does`() {
        val m = after(3, days = 0)
        assertTrue(m.s >= first.s, "good on the same day keeps stability: ${first.s} -> ${m.s}")
        assertTrue(after(1, days = 0).s < first.s, "a miss on the same day lowers stability")
    }

    @Test fun `difficulty stays between 1 and 10 and interval between 1 and 36500`() {
        assertTrue(after(4).d >= 1.0)
        assertTrue(Fsrs.next(Memory(0.5, 10.0), 1, 1).d <= 10.0)
        assertEquals(1, Fsrs.interval(0.001, 0.99))
        assertEquals(36500, Fsrs.interval(1_000_000.0, 0.1))
    }

    @Test fun `a day earlier than the last answer counts as the same day`() {
        assertEquals(after(3, days = 0), after(3, days = -1))
    }
}
