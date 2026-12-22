package dev.oneapp.core.digest

import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** F1.1 and F2.1: a filter becomes SQL with no literal values; the chips in view follow use; each sort leads with its own thing. */
class FiltersTest {
    private val today = LocalDate.parse("2027-01-05")
    private val zone = ZoneId.of("Asia/Kolkata")

    @Test fun topicAndNotOpenedOnlyTakesTheTopicsWithNoOpenedAt() {
        val q = Filters.where(Filter(topicId = "gold", opened = false), Listing.FINDINGS, today, zone)
        assertTrue("f.topicId = ?" in q.sql && "f.openedAt IS NULL" in q.sql, q.sql)
        assertTrue("f.deletedAt IS NULL" in q.sql, q.sql)
        assertEquals(listOf("gold"), q.args)
        assertFalse(q.sql.contains("'"), "no literal values in the SQL: ${q.sql}")
    }

    @Test fun everyDeletedRowIsLeftOutOnEveryList() {
        Listing.entries.forEach { l -> assertTrue(Filters.where(Filter(), l, today, zone).sql.contains(".deletedAt IS NULL"), "$l") }
    }

    @Test fun aProjectIsFoundByItsHelpsOrInLinkOnly() {
        val q = Filters.where(Filter(projectId = "photo"), Listing.NOTES, today, zone)
        assertTrue("l.role IN (?, ?)" in q.sql, q.sql)
        assertEquals(listOf("photo", "HELPS", "IN", "ACTIVE"), q.args)
    }

    @Test fun aSourceUsedOnFourDaysShowsItsChip() {
        val use = mapOf(FilterKey.SOURCE to 4, FilterKey.KIND to 3, FilterKey.PROJECT to 2, FilterKey.DEADLINE to 1)
        assertEquals(listOf(FilterKey.SOURCE, FilterKey.KIND, FilterKey.PROJECT), Filters.inView(use, Listing.FINDINGS))
    }

    @Test fun withNoUseTheFirstChipsAreTopicDateOpened() {
        assertEquals(listOf(FilterKey.TOPIC, FilterKey.DATE, FilterKey.OPENED), Filters.inView(emptyMap(), Listing.FINDINGS))
    }

    @Test fun deadlineZeroMeansHasOne() {
        val q = Filters.where(Filter(deadline = 0), Listing.OPPORTUNITIES, today, zone)
        assertTrue("o.deadline IS NOT NULL" in q.sql, q.sql)
        assertEquals(emptyList(), q.args)
    }

    @Test fun eachSortLeadsWithItsOwnThing() {
        val now = 1_000_000_000L
        val relevant = Row("relevant", relevance = 0.95, importance = 0.1, engagement = 0.5, at = now - 5_000_000)
        val important = Row("important", relevance = 0.2, importance = 0.9, engagement = 0.5, at = now - 5_000_000)
        val newest = Row("newest", relevance = 0.3, importance = 0.2, engagement = 0.5, at = now - 1_000)
        val rows = listOf(relevant, important, newest)
        assertEquals("relevant", Filters.sort(rows, Sort.FITS, now).first())
        assertEquals("important", Filters.sort(rows, Sort.MATTERS, now).first())
        assertEquals("newest", Filters.sort(rows, Sort.NEWEST, now).first())
    }

    @Test fun bestFirstIsTheBlendOrder() {
        val now = 1_000_000_000L
        val rows = listOf(
            Row("a", 0.9, 0.1, 0.2, now), Row("b", 0.5, 0.7, 0.6, now - 3_600_000), Row("c", 0.4, 0.4, 0.9, now - 90_000_000),
        )
        val blend = rows.sortedByDescending { r -> dev.oneapp.core.research.Weigh.blend(r.relevance, r.importance, r.engagement, dev.oneapp.core.research.Weigh.freshness(r.at, now)) }.map { it.id }
        assertEquals(blend, Filters.sort(rows, Sort.BEST, now))
    }

    @Test fun tiesGoNewestThenById() {
        val now = 5L
        val rows = listOf(Row("b", 0.5, 0.5, 0.5, 1), Row("a", 0.5, 0.5, 0.5, 1), Row("c", 0.5, 0.5, 0.5, 2))
        assertEquals(listOf("c", "a", "b"), Filters.sort(rows, Sort.BEST, now))
    }
}
