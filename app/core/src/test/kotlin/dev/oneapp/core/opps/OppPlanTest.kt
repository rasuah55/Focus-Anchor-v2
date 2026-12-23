package dev.oneapp.core.opps

import dev.oneapp.core.model.*
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OppPlanTest {
    @Test fun aProjectsSearchHasWorkFundingAndGapsButNoEvents() {
        val kinds = OppPlan.fitting("Photo book", Kind.PROJECT)
        assertEquals(setOf(OppKind.WORK, OppKind.FUNDING, OppKind.GAP), kinds)
        val plan = OppPlan.make(OppPlan.subject(Kind.PROJECT, "Photo book", null, "", false)!!, kinds, "IN", null)
        assertTrue(plan.queries.none { it.place == Place.EVENTS })
        assertTrue(plan.queries.any { it.place == Place.JOBS })
        assertNull(plan.opp)
    }

    @Test fun grantsForABalconyGardenAreFundingOnly() {
        val kinds = OppPlan.fitting("grants for Balcony garden", null)
        assertEquals(setOf(OppKind.FUNDING), kinds)
        val plan = OppPlan.make("Balcony garden", kinds, "IN", null)
        assertTrue(plan.queries.all { it.place == Place.FUNDING })
        assertEquals(OppKind.FUNDING, plan.opp)
    }

    @Test fun aSensitiveProjectWithoutAFieldGivesNoSubject() {
        assertNull(OppPlan.subject(Kind.PROJECT, "Photo book", null, "", sensitive = true))
    }

    @Test fun theExampleScoresZeroPointEightSevenFive() {
        val input = FitInput(
            title = "Paid writing fellowship for photo books, online, no fee", text = "",
            topicWords = listOf("photo", "book", "writing"),
            profile = mapOf("skills" to "writing, Kotlin", "wants" to "paid writing", "city" to "Mumbai"),
            where = null, remote = true, hours = null, fee = null, declined = emptyList(),
        )
        assertEquals(0.875, OppFit.score(input), 1e-9)
    }

    @Test fun aGapSearchAsksWithTheWordsInQuotes() {
        val plan = OppPlan.make("Balcony garden", setOf(OppKind.GAP), "IN", null)
        assertEquals("\"is there an app\" Balcony garden", plan.queries.single().text)
    }
}
