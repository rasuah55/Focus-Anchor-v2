package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** D1.1, S1.2 (opening a catch-up) and L1.2 (leaving a digest) through the real store and the real SQL. Today is Monday 4 January 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DigestOpensTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val book = DigestBook(store)
    private val opens = DigestOpens(store)

    @After fun close() = store.db.close()

    private fun at(local: String) = LocalDateTime.parse(local).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()

    private suspend fun finding(id: String, foundAt: Long = clock.now()) = store.quiet {
        put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Story $id", what = "Something happened in $id.", foundAt = foundAt, relevance = 0.5))
    }

    /** Marks the findings opened, as I would by tapping them. */
    private suspend fun opened(vararg ids: String) = store.quiet {
        for (id in ids) put(Tables.finding, assertNotNull(get(Tables.finding, id)).copy(openedAt = now))
    }

    private suspend fun get(id: String) = assertNotNull(store.get(Tables.finding, id))
    private suspend fun digest(id: String) = assertNotNull(store.get(Tables.digest, id))
    private suspend fun leftClosed() = store.db.signal().many(RoomRawQuery("SELECT * FROM signal WHERE kind = 'LEFT_CLOSED' AND deletedAt IS NULL"))

    // L1.2, passes when 2: 3 opened, 60 seconds: each seen unopened one gets a LEFT_CLOSED, once over many visits.
    @Test fun threeOpenedAndSixtySecondsLeavesEachSeenOneOnceOverManyVisits() = runTest {
        for (id in listOf("a", "b", "c", "d", "x", "y", "z")) finding(id)
        book.build("2027-01-04")
        clock.forward(minutes = 1)
        opened("x", "y", "z")

        val seen = setOf("a", "b", "c", "x")
        assertEquals(listOf("a", "b", "c"), opens.left("2027-01-04", 60, seen = seen, unfolded = emptySet()).sorted())
        assertEquals(emptyList(), opens.left("2027-01-04", 60, seen = seen, unfolded = emptySet()))
        // d is only seen on a later visit: it gets its one signal then, and never a second.
        assertEquals(listOf("d"), opens.left("2027-01-04", 60, seen = setOf("a", "b", "c", "d"), unfolded = emptySet()))
        assertEquals(emptyList(), opens.left("2027-01-04", 60, seen = setOf("a", "b", "c", "d"), unfolded = emptySet()))

        val rows = leftClosed()
        assertEquals(listOf("a", "b", "c", "d"), rows.map { it.itemId }.sorted())
        assertEquals(4, rows.map { it.id }.toSet().size)     // one row per finding, each with its own id
        assertEquals(listOf("2027-01-04", "2027-01-04", "2027-01-04", "2027-01-04"), rows.map { it.digestId }.map { it!! })
    }

    // L1.2, passes when 1: two opened, or 19 seconds, leaves nothing closed.
    @Test fun aDigestWithTwoOpenedOrAShortVisitLeavesNothingClosed() = runTest {
        for (id in listOf("a", "b", "c", "x", "y")) finding(id)
        book.build("2027-01-04")
        clock.forward(minutes = 1)
        opened("x", "y")
        assertEquals(emptyList(), opens.left("2027-01-04", 60, seen = setOf("a", "b", "c"), unfolded = emptySet()))
        opened("a")
        assertEquals(emptyList(), opens.left("2027-01-04", 19, seen = setOf("b", "c"), unfolded = emptySet()))
        assertEquals(emptyList(), leftClosed())
    }

    // Opening a daily digest twice keeps the first time and changes no finding.
    @Test fun openingADailyDigestTwiceKeepsTheFirstTime() = runTest {
        finding("a")
        book.build("2027-01-04")
        opens.opened("2027-01-04")
        val first = assertNotNull(digest("2027-01-04").openedAt)
        clock.forward(hours = 2)
        opens.opened("2027-01-04")
        assertEquals(first, digest("2027-01-04").openedAt)
        assertEquals(0, get("a").shown)
    }

    // S1.2, passes when 2: an opened catch-up shrinks its own findings once, and rests an older NEW finding that is not in it.
    @Test fun anOpenedCatchUpShrinksItsFindingsOnceAndRestsOlderOnesNotInIt() = runTest {
        clock.set("2027-01-07T08:00")
        finding("inCatchUp", foundAt = at("2027-01-06T09:00"))
        finding("older", foundAt = at("2027-01-02T09:00"))
        finding("today", foundAt = at("2027-01-07T07:00"))
        store.quiet {
            put(Tables.digest, Digest(id = "back-2027-01-07", kind = DigestKind.CATCH_UP, day = "2027-01-07", builtAt = clock.now(),
                standing = "Welcome back. Here's what mattered.",
                parts = listOf(DigestPart("mattered", "What mattered", listOf(DigestEntry(Kind.FINDING, "inCatchUp", Form.ONE_LINE, "Story inCatchUp"))))))
        }

        opens.opened("back-2027-01-07")
        opens.opened("back-2027-01-07")

        val inIt = get("inCatchUp")
        assertEquals(1, inIt.shown)
        assertEquals(Form.ONE_LINE, inIt.form)
        assertEquals(clock.now(), inIt.lastShownAt)
        assertEquals(Form.RESTED, get("older").form)
        assertEquals(0, get("older").shown)
        assertEquals(Form.FULL, get("today").form)
        assertEquals(clock.now(), digest("back-2027-01-07").openedAt)
    }
}
