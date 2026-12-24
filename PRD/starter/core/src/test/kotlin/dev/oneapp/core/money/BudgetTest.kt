package dev.oneapp.core.money

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BudgetTest {
    private fun day(spent: Double, day: Int = 11, today: Double = 0.0, other: Double = 0.0, limit: Double = 2000.0, held: Double = 0.0) = Budget(limit, spent, held, day, 30, today, other)

    @Test fun theDaysShareIsWhatIsLeftSpreadOut() {
        assertEquals(66.7, day(666.0).dayShare, 0.01)
        assertEquals(66.7, day(676.0, today = 10.0).dayShare, 0.01, "spending today doesn't shrink today's share")
    }

    @Test fun levels() {
        assertEquals(Level.NORMAL, day(666.0).level)
        assertEquals(Level.CAREFUL, day(1400.0).level)
        assertEquals(Level.TIGHT, day(1700.0).level)
        assertEquals(Level.NONE, day(1999.5).level)
        assertEquals(Level.NONE, day(0.0, limit = 0.0).level)
    }

    @Test fun oneBusyDayCantEatTheDigestsPart() {
        assertTrue(day(641.0, today = 41.0, other = 41.0).may(1.0, For.OTHER))
        assertFalse(day(642.0, today = 42.0, other = 42.0).may(0.02, For.OTHER))
        assertTrue(day(642.0, today = 42.0, other = 42.0).may(20.0, For.DIGEST))
        assertFalse(day(670.0, today = 70.0).may(1.0, For.DIGEST))
        assertTrue(day(670.0, today = 70.0).may(500.0, For.MINE), "what I ask for only stops at the month's limit")
    }

    @Test fun theLimitHoldsWhateverIsAsked() {
        assertFalse(day(1990.0).may(10.01, For.MINE))
        assertFalse(day(1980.0, held = 15.0).may(6.0, For.MINE), "money set aside for a running call counts as spent")
    }

    @Test fun aDollarCostsMoreThanItsRate() = assertEquals(115.2, inrOf(1.0, 92.5, 5.5, 18.0), 0.06)
}
