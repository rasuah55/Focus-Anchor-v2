package dev.oneapp.data.query

import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.Filters
import dev.oneapp.core.digest.Listing
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals

/** F1.1: the SQL a filter becomes runs on the real tables, and takes the right rows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FiltersSqlTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val today = LocalDate.parse("2027-01-05")
    private val zone = ZoneId.of("Asia/Kolkata")
    private val tables = mapOf(Listing.FINDINGS to "finding f", Listing.DIGESTS to "digest d", Listing.OPPORTUNITIES to "opportunity o",
        Listing.NOTES to "note n", Listing.PROJECTS to "project p")

    @After fun close() = db.close()

    private fun count(filter: Filter, listing: Listing): Int {
        val q = Filters.where(filter, listing, today, zone)
        val sql = "SELECT * FROM ${tables.getValue(listing)} WHERE ${q.sql}"
        return db.openHelper.writableDatabase.query(SimpleSQLiteQuery(sql, q.args.toTypedArray())).use { it.count }
    }

    @Test fun everyFilterRunsOnEveryList() {
        val all = Filter("t", "p", setOf("NEWS"), "s", today.minusDays(7), today, deadline = 7, opened = false)
        Listing.entries.forEach { assertEquals(0, count(all, it), "$it") }
    }

    @Test fun aDigestIsKeptOnlyWhenOneOfItsFindingsMatchesAllOfIt() = runTest {
        db.finding().add(Finding(id = "f1", kind = FindingKind.entries.first(), title = "Gold", what = "", topicId = "gold", foundAt = 1))
        val entry = DigestEntry(Kind.FINDING, "f1", Form.FULL, "Gold")
        db.digest().add(Digest(id = "2027-01-04", kind = DigestKind.DAILY, day = "2027-01-04", builtAt = 1, standing = "",
            parts = listOf(DigestPart("top", "Most important", listOf(entry)))))
        assertEquals(1, count(Filter(topicId = "gold", opened = false), Listing.DIGESTS))
        assertEquals(0, count(Filter(topicId = "silver"), Listing.DIGESTS))
        assertEquals(1, count(Filter(topicId = "gold"), Listing.FINDINGS))
    }
}
