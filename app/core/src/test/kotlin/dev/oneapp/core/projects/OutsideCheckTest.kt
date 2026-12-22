package dev.oneapp.core.projects

import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.DecisionState
import dev.oneapp.core.model.Place
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OutsideCheckTest {
    private fun decision(id: String, at: Long, vararg leans: String, state: DecisionState = DecisionState.STANDS) =
        Decision(id = id, projectId = "p", choice = "Choice $id", leansOn = leans.toList(), decidedAt = at, state = state)

    @Test fun aPriceRiseCountsAndAFairSponsorshipDoesNot() {
        assertTrue(OutsideCheck.isChange("Printly raises its price", "Printly"))
        assertFalse(OutsideCheck.isChange("Printly sponsors a fair", "Printly"))
    }

    @Test fun theNameMustBeInTheTitle() {
        assertFalse(OutsideCheck.isChange("GreenDrop raises its price", "Printly"))
        assertFalse(OutsideCheck.isChange("Printly", "Printly"))
    }

    @Test fun shutdownsReleasesAndFeesCount() {
        assertTrue(OutsideCheck.isChange("GreenDrop kit discontinued", "GreenDrop"))
        assertTrue(OutsideCheck.isChange("Blurb shutting down its print service", "Blurb"))
        assertTrue(OutsideCheck.isChange("Blurb to end of life in 2027", "Blurb"))
        assertTrue(OutsideCheck.isChange("Printly 4.0 release notes", "Printly"))
        assertTrue(OutsideCheck.isChange("Printly launches a cheaper plan", "Printly"))
        assertTrue(OutsideCheck.isChange("Printly fees go up", "Printly"))
    }

    @Test fun aChangeWordWithoutTheNameIsNotEnough() {
        assertFalse(OutsideCheck.isChange("Gold price rises again", "Printly"))
    }

    @Test fun newsSearchesGoToTheNamesOfStandingDecisionsNewestFirst() {
        val old = decision("old", 1, "Blurb")
        val new = decision("new", 2, "Printly", "Blurb")
        val replaced = decision("gone", 3, "Ignored", state = DecisionState.REPLACED)
        val got = OutsideCheck.queries(listOf(old, new, replaced), null)
        assertEquals(listOf(OutsideQuery(Place.NEWS, "Printly", "new"), OutsideQuery(Place.NEWS, "Blurb", "new")), got)
    }

    @Test fun onlyFiveNamesAreSearched() {
        val names = (1..7).map { "Name$it" }
        val got = OutsideCheck.queries(listOf(decision("d", 1, *names.toTypedArray())), null)
        assertEquals(names.take(5), got.map { it.text })
    }

    @Test fun aGitHubRepositoryIsSearchedAsOwnerAndName() {
        assertEquals(listOf(OutsideQuery(Place.REPOS, "owner/tool", null)), OutsideCheck.queries(emptyList(), "https://github.com/owner/tool"))
        assertEquals(listOf(OutsideQuery(Place.REPOS, "owner/tool", null)), OutsideCheck.queries(emptyList(), "github.com/owner/tool.git/"))
        assertEquals(emptyList(), OutsideCheck.queries(emptyList(), "https://gitlab.com/owner/tool"))
    }

    @Test fun aNameThatMustNotLeaveIsLeftOut() {
        val got = OutsideCheck.queries(listOf(decision("d", 1, "someone@example.com", "Printly")), null)
        assertEquals(listOf("Printly"), got.map { it.text })
    }
}
