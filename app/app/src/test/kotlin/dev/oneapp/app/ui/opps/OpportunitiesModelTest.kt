package dev.oneapp.app.ui.opps

import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.digest.Sort
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.format.TextStyle
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The real queries, the real actions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpportunitiesModelTest {
    private val clock = TestClock()
    private val graph = testGraph(clock)

    @Before fun main() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun day(plus: Long) = clock.today().plusDays(plus).toString()

    private suspend fun offer(id: String, fit: Double, deadline: String?, kind: OppKind = OppKind.FUNDING, conditions: List<Condition> = emptyList(),
        pay: String? = null, foundAt: Long = 1) = graph.store.quiet {
        put(Tables.finding, Finding(id = id, kind = FindingKind.OPPORTUNITY, title = id, what = "A fund.", foundAt = foundAt, deadline = deadline))
        put(Tables.opportunity, Opportunity(id = id, oppKind = kind, deadline = deadline, fit = fit, conditions = conditions, pay = pay))
    }

    private fun OpportunitiesModel.await(ready: (OppsState) -> Boolean): OppsState =
        runBlocking { withTimeout(30_000) { state.first { !it.loading && ready(it) } } }

    @Test fun whatClosesSoonComesFirstThenTheBestFitAndOnlyKnownWordsShow() = runBlocking {
        offer("best", fit = 0.9, deadline = null, foundAt = 1)
        offer("later", fit = 0.5, deadline = day(40), foundAt = 3)
        offer("soon", fit = 0.1, deadline = day(2), foundAt = 2)
        offer("cannot", fit = 1.0, deadline = null, conditions = listOf(Condition("US only", Verdict.SHORT, "It's for the US only. Can't be changed in time.")))
        val model = OpportunitiesModel(graph)
        val state = model.await { it.open.size == 3 }
        assertEquals(listOf("soon", "best", "later"), state.open.map { it.id })
        assertEquals(listOf("cannot"), state.notForMe.map { it.id })
        val best = state.open[1]
        assertNull(best.line)
        assertNull(best.muted)
        assertNull(best.urgent)
        assertNull(state.open[0].line)
        val weekday = clock.today().plusDays(2).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        assertEquals("closes $weekday", state.open[0].urgent)

        model.on(OppEvent.SetSort(Sort.NEWEST))
        assertEquals(listOf("later", "soon", "best"), model.await { it.sort == Sort.NEWEST }.open.map { it.id })
    }

    @Test fun theStoredRupeeAndDeadlineWordsAreShown() = runBlocking {
        offer("fund", fit = 0.5, deadline = day(5), pay = "USD 450 a month")
        val words = "closes 1 February at 17:29 your time (23:59 AoE)"
        graph.store.quiet {
            put(Tables.opportunity, get(Tables.opportunity, "fund")!!.copy(payInr = "about ₹42,000 a month (USD 450)", deadlineWords = words))
        }
        val item = OpportunitiesModel(graph).await { it.open.size == 1 }.open.single()
        assertEquals("about ₹42,000 a month (USD 450) · $words", item.line)
    }

    @Test fun aFilterNarrowsTheListAndALineIsKeptWithItsOpportunity() = runBlocking {
        offer("work", fit = 0.5, deadline = null, kind = OppKind.WORK)
        offer("fund", fit = 0.5, deadline = day(5))
        val model = OpportunitiesModel(graph)
        model.await { it.open.size == 2 }
        model.on(OppEvent.SetFilter(Filter(deadline = 0)))
        assertEquals(listOf("fund"), model.await { it.filter.deadline == 0 && it.open.size == 1 }.open.map { it.id })
        model.on(OppEvent.SetFilter(Filter()))
        model.on(OppEvent.AddLine("work", "Ask about hours"))
        val state = model.await { s -> s.open.any { it.mine.isNotEmpty() } }
        assertEquals(listOf("Ask about hours"), state.open.first { it.id == "work" }.mine)
        assertEquals("Saved", model.await { it.undo != null }.undo?.line)
    }

    @Test fun usingAFilterKeepsTheDaysAndMovesItsChipUp() = runBlocking {
        offer("fund", fit = 0.5, deadline = day(5))
        graph.status.ok("filter:deadline", "${day(-31)},${day(-1)}")
        val model = OpportunitiesModel(graph)
        model.await { it.filterUse[FilterKey.DEADLINE] == 1 }
        model.on(OppEvent.SetFilter(Filter(deadline = 7)))
        assertEquals(2, model.await { it.filterUse[FilterKey.DEADLINE] == 2 }.filterUse[FilterKey.DEADLINE])
        assertEquals("${day(-1)},${day(0)}", graph.status.get("filter:deadline")?.detail)
    }

    @Test fun aGapsQuotesCarryTheirSiteAndAddressAndLeaveTheText() = runBlocking {
        offer("gap", fit = 0.5, deadline = null, kind = OppKind.GAP)
        graph.store.quiet {
            put(Tables.finding, get(Tables.finding, "gap")!!.copy(what = "4 people in 90 days\n“My plants die”"))
            put(Tables.findingSource, FindingSource(id = "s1", findingId = "gap", position = 0, url = "https://plants.example.org/1",
                canonicalUrl = "https://plants.example.org/1", title = "Gap", site = "plants.example.org", excerpt = "My plants die"))
        }
        val item = OpportunitiesModel(graph).await { s -> s.open.any { it.quotes.isNotEmpty() } }.open.single()
        assertEquals("4 people in 90 days", item.what)
        assertEquals(listOf(Said("“My plants die”", "plants.example.org", "https://plants.example.org/1")), item.quotes)
    }
}
