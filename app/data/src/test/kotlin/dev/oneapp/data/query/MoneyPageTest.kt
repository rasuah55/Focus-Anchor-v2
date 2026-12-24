package dev.oneapp.data.query

import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Spend
import dev.oneapp.core.model.Tables
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MoneyPageTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val page = MoneyPage(store.db, clock)

    private fun spend(id: String, month: String, service: String, job: String, inr: Double, refId: String? = "OTHER", deletedAt: Long? = null) =
        Spend(id = id, at = clock.now(), month = month, service = service, job = job, units = 1, usd = 0.0, inr = inr, refId = refId, deletedAt = deletedAt)

    private fun seeded() = runBlocking {
        store.quiet {
            put(Tables.spend, spend("1", "2027-01", "openrouter:p1", "write_card", 100.0))
            put(Tables.spend, spend("2", "2027-01", "exa", "search", 48.0))
            put(Tables.spend, spend("3", "2027-01", "exa", "search", 999.0, refId = "hold:DIGEST"))      // still running: set aside, not spent
            put(Tables.spend, spend("4", "2027-01", "exa", "search", 7.0, deletedAt = clock.now()))     // in the bin
            put(Tables.spend, spend("5", "2026-12", "tavily", "search", 132.0))
        }
        page.month("2027-01").first()
    }

    @Test fun rowsOf100ForWriteCardAnd48ForSearchAddUpTo148() {
        val m = seeded()
        assertEquals(148.0, m.total, 1e-9)
        assertEquals(listOf("write_card" to 100.0, "search" to 48.0), m.byJob.map { it.job to it.inr })
        assertEquals(listOf(1, 1), m.byJob.map { it.uses })
    }

    @Test fun servicesSplitIntoAiProvidersAndSearches() {
        val m = seeded()
        assertEquals(listOf("AI", "exa"), m.byService.map { it.name })
        assertEquals(1, m.byService[0].providers)
        assertEquals(0, m.byService[1].providers)
    }

    @Test fun earlierMonthsAreKeptApart() {
        val m = seeded()
        assertEquals(listOf("2026-12" to 132.0), m.earlier.map { it.month to it.inr })
    }

    @Test fun aiOfTheLast30DaysIsTheBaseOfThePace() {
        val m = seeded()
        assertEquals(100.0, m.aiRupees30, 1e-9)
        assertEquals(1, m.aiDays30)
    }

    @Test fun nothingSpentGivesAnEmptyMonth() {
        val m = runBlocking { page.month("2027-02").first() }
        assertEquals(0.0, m.total, 1e-9)
        assertEquals(emptyList(), m.byJob)
    }
}
