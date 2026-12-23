package dev.oneapp.data.query

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** D4.1 and F1.1: what the digest screens read, from the real tables. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FindingQueriesTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val queries = db.findingQueries()
    private val today = LocalDate.parse("2027-01-05")
    private val zone = ZoneId.of("Asia/Kolkata")

    @After fun close() = db.close()

    private fun finding(id: String, topicId: String?, what: String = "Gold fell 2%.", openedAt: Long? = null) =
        Finding(id = id, kind = FindingKind.NEWS, title = "Gold", what = what, topicId = topicId, foundAt = 1, openedAt = openedAt)

    private fun digest(day: String, kind: DigestKind = DigestKind.DAILY, id: String = day, parts: List<DigestPart> = emptyList()) =
        Digest(id = id, kind = kind, day = day, builtAt = 1, standing = "", parts = parts)

    private fun part(findingId: String, line: String) =
        DigestPart("top", "Most important", listOf(DigestEntry(Kind.FINDING, findingId, Form.FULL, line)))

    // D4.1, 1: a finding shortened later shows Monday's line in Monday's digest.

    @Test fun anOlderDigestKeepsItsSavedLine() = runTest {
        db.finding().add(finding("f1", "gold"))
        db.digest().add(digest("2027-01-03", parts = listOf(part("f1", "Gold fell 2% on Monday."))))
        db.finding().change(finding("f1", "gold", what = "Gold down 5%."))
        val fromDay = queries.digestOn("2027-01-03").first()!!
        assertEquals("Gold fell 2% on Monday.", fromDay.parts.single().entries.single().line)
        val fromFilter = queries.filteredDigests(digestsQuery(Filter(), today, zone)).first().single()
        assertEquals("Gold fell 2% on Monday.", fromFilter.parts.single().entries.single().line)
    }

    @Test fun latestDigestsAreTheNewestOfTheirKind() = runTest {
        db.digest().add(digest("2027-01-03"))
        db.digest().add(digest("2027-01-04"))
        db.digest().add(digest("2027-01-02", DigestKind.CATCH_UP, id = "back-2027-01-02"))
        assertEquals("2027-01-04", queries.latestDigest().first()!!.id)
        assertEquals("back-2027-01-02", queries.latestCatchUp().first()!!.id)
    }

    @Test fun aBinnedDigestIsNotShown() = runTest {
        db.digest().add(digest("2027-01-04"))
        db.digest().change(digest("2027-01-04").copy(deletedAt = 5))
        assertNull(queries.latestDigest().first())
    }

    @Test fun digestsAreListedByMonth() = runTest {
        db.digest().add(digest("2026-12-30"))
        db.digest().add(digest("2027-01-03"))
        db.digest().add(digest("2027-01-04"))
        assertEquals(listOf(DigestMonth("2027-01", 2), DigestMonth("2026-12", 1)), queries.digestMonths().first())
        assertEquals(listOf("2027-01-04", "2027-01-03"), queries.digestsIn("2027-01").first().map { it.day })
    }

    // F1.1, 1: topic X and "Not opened" gives only X's findings with no openedAt.

    @Test fun topicAndNotOpenedGivesOnlyUnopenedFindingsOfThatTopic() = runTest {
        db.finding().add(finding("f1", "gold"))
        db.finding().add(finding("f2", "gold", openedAt = 5))
        db.finding().add(finding("f3", "silver"))
        val rows = queries.filteredFindings(findingsQuery(Filter(topicId = "gold", opened = false), today, zone, 50)).first()
        assertEquals(listOf("f1"), rows.map { it.id })
    }

    @Test fun theLimitIsHonoured() = runTest {
        db.finding().add(finding("f1", "gold"))
        db.finding().add(finding("f2", "gold"))
        assertEquals(1, queries.filteredFindings(findingsQuery(Filter(topicId = "gold"), today, zone, 1)).first().size)
    }

    // The card and its sources.

    @Test fun aGoneFindingHasNoCard() = runTest {
        db.finding().add(finding("f1", "gold"))
        db.finding().change(finding("f1", "gold").copy(deletedAt = 5))
        assertNull(queries.card("f1").first())
    }

    @Test fun sourcesAreTheLiveOnesInOrder() = runTest {
        db.finding().add(finding("f1", "gold"))
        db.findingSource().add(FindingSource(id = "a", findingId = "f1", position = 1, url = "https://b.example/x", canonicalUrl = "b.example/x", title = "B", site = "b.example"))
        db.findingSource().add(FindingSource(id = "b", findingId = "f1", position = 0, url = "https://a.example/x", canonicalUrl = "a.example/x", title = "A", site = "a.example"))
        db.findingSource().add(FindingSource(id = "c", findingId = "f1", position = 2, url = "https://c.example/x", canonicalUrl = "c.example/x", title = "C", site = "c.example",
            deletedAt = 5))
        assertEquals(listOf("A", "B"), queries.sourcesOf("f1").first().map { it.title })
    }
}
