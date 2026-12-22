package dev.oneapp.core.research

import dev.oneapp.core.model.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CorrectionsTest {
    private val now = LocalDateTime.parse("2026-12-22T09:00")
    private val plan = TopicPlan(lookFor = listOf("News about gold."), queries = listOf(PlanQuery("gold", Place.NEWS)), must = listOf("gold"),
        may = listOf("mining companies", "banks"), everyDays = 2.0)

    @Test fun lessAboutTakesTheWordOutOfTheRulesAndSaysSo() {
        val c = Corrections.read("less about mining companies", plan, "What moves gold", now)!!
        assertTrue("mining companies" in c.plan.not)
        assertTrue("mining companies" !in c.plan.may)
        assertEquals("I'll skip “mining companies” from now on.", c.line)
    }

    @Test fun everyNDaysSetsTheRhythm() {
        val c = Corrections.read("every 3 days", plan, "What moves gold", now)!!
        assertEquals(3.0, c.plan.everyDays)
    }

    @Test fun aSentenceWithNoRowChangesNothing() {
        assertNull(Corrections.read("make it better", plan, "What moves gold", now))
    }

    @Test fun moreAndOnlyWorkOnTheMayAndTheMust() {
        val more = Corrections.read("more banks", plan, "What moves gold", now)!!
        assertTrue("banks" in more.plan.may)
        assertTrue(PlanQuery("What moves gold banks", Place.NEWS) in more.plan.queries)
        assertEquals("I'll look for more on “banks”.", more.line)
        val only = Corrections.read("only bonds", plan, "What moves gold", now)!!
        assertEquals(listOf("bonds"), only.plan.must)
        assertEquals("I'll only look for “bonds”.", only.line)
    }

    @Test fun weeklyAndMonthlyAreSevenAndThirtyDays() {
        assertEquals(7.0, Corrections.read("weekly", plan, "t", now)!!.plan.everyDays)
        assertEquals(30.0, Corrections.read("monthly", plan, "t", now)!!.plan.everyDays)
        assertNull(Corrections.read("every 45 days", plan, "t", now))
    }

    @Test fun sitesOnlyAndSitesNot() {
        assertEquals(listOf("reuters.com"), Corrections.read("only from reuters.com", plan, "t", now)!!.plan.sitesOnly)
        assertEquals(listOf("reuters.com"), Corrections.read("not from reuters.com", plan, "t", now)!!.plan.sitesNot)
        assertEquals("I'll leave out reuters.com.", Corrections.read("not from reuters.com", plan, "t", now)!!.line)
    }

    @Test fun untilADateOrSomeWords() {
        assertEquals("2027-03-01", Corrections.read("until 1 March", plan, "t", now)!!.plan.untilDate)
        assertEquals("the budget is passed", Corrections.read("until the budget is passed", plan, "t", now)!!.plan.untilEvent)
    }

    @Test fun aLanguageIsAddedWithANewsQuery() {
        val c = Corrections.read("in Japanese", plan, "What moves gold", now)!!
        assertTrue("ja" in c.plan.languages)
        assertTrue(PlanQuery("What moves gold", Place.NEWS, "ja") in c.plan.queries)
        assertEquals("I'll read Japanese too.", c.line)
    }
}
