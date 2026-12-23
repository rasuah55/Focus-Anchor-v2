package dev.oneapp.core.research

import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RepoFactsTest {
    private val today = LocalDate.of(2026, 12, 22)

    private fun ms(day: String): Long = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun repo(pushed: String?, stars: Int = 1240, licence: String? = "MIT", archived: Boolean = false) = RepoInfo(
        name = "owner/photo-sorter", description = "Sorts photos", stars = stars, licence = licence, archived = archived, fork = false,
        createdAt = ms("2024-01-01"), pushedAt = pushed?.let { ms(it) },
    )

    // I1.1, 1: a change in March of this year is "Quiet since March.", with no year.
    @Test fun aRepositoryQuietSinceAMonthOfThisYearSaysTheMonth() {
        assertEquals("Quiet since March.", RepoFacts.careLine(repo("2026-03-02"), today))
    }

    @Test fun aRecentChangeSaysHowManyDaysAgo() {
        assertEquals("Last change 3 days ago.", RepoFacts.careLine(repo("2026-12-19"), today))
        assertEquals("Last change 1 day ago.", RepoFacts.careLine(repo("2026-12-21"), today))
        assertEquals("Last change today.", RepoFacts.careLine(repo("2026-12-22"), today))
    }

    @Test fun aQuietRepositoryFromAnotherYearGivesTheYearToo() {
        assertEquals("Quiet since March 2025.", RepoFacts.careLine(repo("2025-03-02"), today))
    }

    @Test fun anArchivedRepositorySaysSo() {
        assertEquals("Archived.", RepoFacts.careLine(repo("2026-12-19", archived = true), today))
    }

    @Test fun noLastChangeMeansNoCareLine() {
        assertNull(RepoFacts.careLine(repo(null), today))
    }

    // I1.1, the body: stars with a thousands separator, then the licence.
    @Test fun detailGivesStarsAndLicence() {
        assertEquals("1,240 stars · MIT licence", RepoFacts.detail(repo("2026-03-02")))
        assertEquals("3 stars · No licence given", RepoFacts.detail(repo("2026-03-02", stars = 3, licence = null)))
        assertEquals("1 star · MIT licence", RepoFacts.detail(repo("2026-03-02", stars = 1)))
    }

    @Test fun readsTheRepositoryAnswerFromGitHub() {
        val json = """
            {"full_name":"owner/photo-sorter","description":"Sorts photos","stargazers_count":1240,
             "license":{"key":"mit","name":"MIT License","spdx_id":"MIT"},"archived":false,"fork":true,
             "created_at":"2024-01-01T00:00:00Z","pushed_at":"2026-03-02T10:00:00Z"}
        """.trimIndent()
        val r = RepoFacts.read(json)!!
        assertEquals("owner/photo-sorter", r.name)
        assertEquals("Sorts photos", r.description)
        assertEquals(1240, r.stars)
        assertEquals("MIT", r.licence)
        assertEquals(false, r.archived)
        assertEquals(true, r.fork)
        assertEquals(ms("2024-01-01"), r.createdAt)
        assertEquals(ms("2026-03-02") + 10 * 3_600_000L, r.pushedAt)
    }

    @Test fun anOtherLicenceAndNoLicenceAreNotGuessed() {
        val other = """{"full_name":"a/b","stargazers_count":2,"license":{"spdx_id":"NOASSERTION"}}"""
        assertNull(RepoFacts.read(other)!!.licence)
        assertNull(RepoFacts.read("""{"full_name":"a/b","stargazers_count":2}""")!!.licence)
    }

    @Test fun anAnswerThatIsNotARepositoryGivesNothing() {
        assertNull(RepoFacts.read("<html>Too many requests</html>"))
        assertNull(RepoFacts.read("""{"message":"Not Found"}"""))
        assertNull(RepoFacts.read("""{"full_name":"a/b"}"""))
    }
}
