package dev.oneapp.core.projects

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Page
import org.junit.Test
import kotlin.test.assertEquals

class KnownTest {
    private val now = 100 * DAY_MS

    private fun finding(id: String, title: String, daysAgo: Long, what: String = "", state: FindingState = FindingState.NEW) =
        Finding(id = id, kind = FindingKind.NEWS, title = title, what = what, foundAt = now - daysAgo * DAY_MS, state = state)

    @Test fun aTenDayOldFindingComesBackAndAThirtyOneDayOldOneDoesNot() {
        val findings = listOf(finding("young", "Clay pot", 10), finding("old", "Clay pot", 31))
        val got = Known.known("clay pot cracking", findings, emptyList(), now)
        assertEquals(listOf(KnownHit(Kind.FINDING, "young", "Clay pot", now - 10 * DAY_MS, 2)), got)
    }

    @Test fun twoWordsAreEnoughForALongerSubjectAndOneWordIsEnoughForAShortOne() {
        val findings = listOf(finding("a", "Kiln news", 1, what = "Glaze prices"), finding("b", "Clay news", 1))
        assertEquals(listOf("a"), Known.known("kiln glaze prices", findings, emptyList(), now).map { it.id })
        assertEquals(listOf("b"), Known.known("clay", findings, emptyList(), now).map { it.id })
    }

    @Test fun dismissedFindingsNeverComeBack() {
        val findings = listOf(finding("gone", "Clay pot", 1, state = FindingState.DISMISSED))
        assertEquals(emptyList(), Known.known("clay pot", findings, emptyList(), now))
    }

    @Test fun savedPagesOfTheLastThirtyDaysCountToo() {
        val page = Page(id = "pg", url = "https://x.com/a", canonicalUrl = "https://x.com/a", title = "Clay pot cracking", text = "Why it happens", fetchedAt = now - 5 * DAY_MS)
        val old = page.copy(id = "old", fetchedAt = now - 40 * DAY_MS)
        assertEquals(listOf("pg"), Known.known("clay pot cracking", emptyList(), listOf(page, old), now).map { it.id })
    }

    @Test fun mostWordsFirstThenNewest() {
        val findings = listOf(finding("two", "Clay pot", 1), finding("three", "Clay pot cracking", 3), finding("two-new", "Clay pot", 0))
        assertEquals(listOf("three", "two-new", "two"), Known.known("clay pot cracking", findings, emptyList(), now).map { it.id })
    }
}
