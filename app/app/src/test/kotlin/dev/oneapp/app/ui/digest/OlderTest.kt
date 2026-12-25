package dev.oneapp.app.ui.digest

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.CatchUpDue
import dev.oneapp.core.digest.CatchUpInput
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.catchUp
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** D4.1's words and clearing, and S1.2's catch-up view: its height, its quieter topics and what it sends. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class OlderTest {
    private val clock = TestClock("2027-07-04T08:00")
    private val graph = testGraph(clock)
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun entry(id: String, group: List<String> = emptyList(), kind: Kind = Kind.FINDING) =
        DigestEntry(kind, id, Form.ONE_LINE, "Line $id", groupIds = group)

    private fun digest(day: String, parts: List<DigestPart>, kind: DigestKind = DigestKind.DAILY) =
        Digest(id = if (kind == DigestKind.DAILY) day else "back-$day", kind = kind, day = day, builtAt = 0, standing = "", parts = parts)

    private fun things(day: String, count: Int) = digest(day, listOf(DigestPart("gold", "Gold", (1..count).map { entry("$day-$it") })))

    private fun put(vararg digests: Digest) = runBlocking { graph.store.quiet { digests.forEach { put(Tables.digest, it) } } }

    private fun finding(id: String, title: String, deadline: String?, topic: String? = null) = Finding(
        id = id, kind = FindingKind.OPPORTUNITY, title = title, what = title, topicId = topic, foundAt = clock.now() - 3_600_000, deadline = deadline,
    )

    private fun await(model: DigestsModel, what: (DigestsState) -> Boolean): DigestsState =
        runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    private fun lines(s: DigestsState) = s.months.flatMap { m -> m.days.map { it.line } }
    private fun left() = runBlocking { graph.db.findingQueries().digestMonths().first().sumOf { it.count } }

    /** 4 January 2027: fourteen things, one of them a fellowship whose deadline is over; my day isn't counted. */
    private fun january() {
        put(
            digest("2027-01-04", listOf(
                DigestPart("top", "Most important", listOf(entry("f"))),
                DigestPart("today", "Your day", listOf(entry("task", kind = Kind.TASK))),
                DigestPart("gold", "Gold · 13", (1..11).map { entry("g$it") } + entry("group", listOf("x"))),
            )),
            things("2027-01-03", 1),
        )
        runBlocking { graph.store.quiet { put(Tables.finding, finding("f", "A fellowship for young economists", "2027-02-01")) } }
    }

    @Test fun aDayReadsAsInTheExample() {
        january()
        val s = await(DigestsModel(graph)) { it.months.isNotEmpty() }
        assertEquals("January", s.months.single().name)
        assertEquals(listOf("Monday, 4 January · 14 things · A fellowship closed", "Sunday, 3 January · 1 thing"), lines(s))
    }

    @Test fun aDeadlineStillAheadHasNoEnd() {
        january()
        clock.set("2027-02-01T08:00")
        assertEquals("Monday, 4 January · 14 things", lines(await(DigestsModel(graph)) { it.months.isNotEmpty() }).first())
    }

    @Test fun monthsNewestFirstOnlyTheNewestOpenAndAnotherYearSaysSo() {
        put(things("2026-12-31", 2), things("2027-01-02", 2), digest("2027-01-03", emptyList(), DigestKind.CATCH_UP))
        val model = DigestsModel(graph)
        val s = await(model) { it.months.size == 2 }
        assertEquals(listOf("January", "December 2026"), s.months.map { it.name })
        assertEquals(listOf("Catch-up · 3 January", "Saturday, 2 January · 2 things"), lines(s))
        model.on(DigestsEvent.Fold("2026-12"))
        assertEquals("Thursday, 31 December 2026 · 2 things", lines(await(model) { it.months.last().open }).last())
    }

    @Test fun clearingBinsOnlyEarlierDaysAndUndoRestores() {
        put(things("2027-01-02", 1), things("2027-01-03", 1), things("2027-01-04", 1))
        val model = DigestsModel(graph)
        model.on(DigestsEvent.Ask(ClearSpan.HALF_YEAR))
        assertEquals(ClearAsk("2027-01-04", 2), await(model) { it.ask != null }.ask)
        model.on(DigestsEvent.Keep)
        await(model) { it.ask == null }
        assertEquals(3, left())
        model.on(DigestsEvent.Ask(ClearSpan.HALF_YEAR))
        await(model) { it.ask != null }
        model.on(DigestsEvent.Clear)
        val cleared = await(model) { it.undo != null && lines(it).size == 1 }
        assertEquals("Cleared 2 old digests", cleared.undo?.line)
        assertEquals(1, left())
        model.on(DigestsEvent.Undo)
        await(model) { lines(it).size == 3 }
        assertEquals(3, left())
    }

    @Test fun aFilterShowsOnlyMatchingDaysAndCountsItsUse() {
        january()
        val model = DigestsModel(graph)
        model.on(DigestsEvent.SetFilter(Filter(kinds = setOf("OPPORTUNITY"))))
        val s = await(model) { it.filter.any && it.months.isNotEmpty() }
        assertEquals(listOf("Monday, 4 January · 14 things · A fellowship closed"), lines(s))
        assertEquals("2027-07-04", runBlocking { withTimeout(30_000) { graph.status.all().first { l -> l.any { it.id == "filter:kind" } } } }.first().detail)
    }

    @Composable private fun Older(model: DigestsModel, go: (Route) -> Unit = {}) {
        val state by model.state.collectAsState()
        DigestsScreen(state, model::on, go)
    }

    @Test fun theQuestionSaysWhatStaysAndADayOpens() {
        january()
        val model = DigestsModel(graph)
        await(model) { it.months.isNotEmpty() }
        var went: Route? = null
        compose.setContent { OneTheme { Older(model) { went = it } } }
        compose.onNodeWithText("Monday, 4 January · 14 things · A fellowship closed").performClick()
        assertEquals(Route.DigestOf("2027-01-04"), went)
        compose.onNodeWithText("Clear digests older than …").performClick()
        compose.onNodeWithText("1 year").assertExists()
        compose.onNodeWithText("2 years").assertExists()
        compose.onNodeWithText("6 months").performClick()
        compose.waitUntil { model.state.value.ask != null }
        compose.onNodeWithText("Clear 1 digest?").assertExists()      // only the 3rd is before 4 January
        compose.onNodeWithText("2 years").performClick()
        compose.waitUntil { model.state.value.ask?.count == 0 }
        compose.onNodeWithText("Nothing to clear").assertExists()
    }

    @Test fun theQuestionAsksInTheGivenWords() {
        compose.setContent {
            OneTheme { DigestsScreen(DigestsState(loading = false, any = true, ask = ClearAsk("2027-01-04", 212)), {}) {} }
        }
        compose.onNodeWithText("Clear digests older than …").performClick()
        compose.onNodeWithText("Clear 212 digests?").assertExists()
        compose.onNodeWithText("What they showed stays in search.").assertExists()
        compose.onNodeWithText("Clear them").assertExists()
        compose.onNodeWithText("Keep them").assertExists()
    }

    @Test fun empty() {
        val model = DigestsModel(graph)
        await(model) { true }
        compose.shot("digests-empty") { Older(model) }
        compose.onNodeWithText("Your first digest will be here tomorrow morning.").assertExists()
        compose.checkRules()
    }

    private fun picture(name: String, dark: Boolean = false, textSize: Float = 1f) {
        january()
        val model = DigestsModel(graph)
        await(model) { it.months.isNotEmpty() }
        compose.shot(name, dark = dark, textSize = textSize) { Older(model) }
        compose.checkRules()
    }

    @Test fun full() = picture("digests-full")
    @Test fun fullDark() = picture("digests-full-dark", dark = true)
    @Test fun fullLarge() = picture("digests-full-200", textSize = 2f)

    /** 400 findings over 17 topics, weeks away: built by the night's own rules, then read as Today will. */
    private fun weeksAway(): CatchUpState {
        val topics = (1..17).associate { "t$it" to "Topic number $it" }
        runBlocking {
            graph.store.write(By.ME, Action.AddNote("x")) {
                did = "x"
                topics.forEach { (id, title) ->
                    put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, state = TopicState.ACTIVE, stateSince = 0, createdAt = 0, updatedAt = 0))
                }
            }
        }
        val findings = (1..400).map {
            finding("f$it", "Central banks bought more gold than in any earlier quarter, says report number $it", null, "t${it % 17 + 1}").copy(importance = it / 400.0)
        }
        val due = (1..5).map { CatchUpDue(Kind.FINDING, "d$it", "A fellowship for people who study central banks, round $it", "2027-07-0${4 + it}") }
        val log = (1..3).map {
            LogEntry(id = "l$it", at = clock.now() - it, by = By.APP, action = """{"type":"set_project_state","projectId":"p","state":"ASLEEP"}""", did = "Put Balcony garden $it to sleep")
        }
        val input = CatchUpInput(clock.today(), clock.now(), clock.now() - 42 * 86_400_000L, Settings.catchUpItems.default, due, findings, topics, log = log)
        return runBlocking { catchUpState(graph, catchUp(input)) }
    }

    @Composable private fun Away(state: CatchUpState, on: (CatchUpEvent) -> Unit = {}) {
        Surface(color = Look.colors.bg) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Column(Modifier.testTag("catchup").padding(horizontal = Look.space.side)) {
                    Text("Welcome back. Here's what mattered.", style = Look.type.display, color = Look.colors.ink)
                    CatchUpView(state, on)
                }
            }
        }
    }

    @Test fun fourHundredFindingsFitOnTwoScreens() {
        val state = weeksAway()
        assertTrue(state.closing.size + state.mattered.size <= Settings.catchUpItems.default)
        assertEquals(6, state.topics.size)
        assertEquals("And 11 quieter topics", state.quieterLine)
        assertEquals(11, state.quieter.size)
        val sent = mutableListOf<CatchUpEvent>()
        compose.setContent { OneTheme { Away(state) { sent += it } } }
        val height = compose.onNodeWithTag("catchup").getUnclippedBoundsInRoot().height
        assertTrue(height <= 1560.dp, "$height high")
        compose.waitForIdle()
        assertEquals(listOf<CatchUpEvent>(CatchUpEvent.Shown("back-2027-07-04")), sent)
        listOf("Closing soon", "What mattered", "The rest, by topic", "While you were away", "That's all. Today's digest will be here tomorrow morning.")
            .forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText(state.quieter.first().line).assertDoesNotExist()
        compose.onNodeWithText("And 11 quieter topics").performScrollTo().performClick()
        compose.onNodeWithText(state.quieter.first().line).performScrollTo().performClick()
        assertEquals(CatchUpEvent.Open(Route.Findings(state.quieter.first().topicId)), sent.last())
        compose.onNodeWithText(state.closing.first().title).performScrollTo().performClick()
        assertEquals(CatchUpEvent.Open(Route.OneThing(Kind.FINDING, "d1")), sent.last())
        assertNull(state.mattered.first().day)
    }

    @Test fun catchUpPicture() { val s = weeksAway(); compose.shot("catchup") { Away(s) }; compose.checkRules() }
    @Test fun catchUpDark() { val s = weeksAway(); compose.shot("catchup-dark", dark = true) { Away(s) }; compose.checkRules() }
    @Test fun catchUpLarge() { val s = weeksAway(); compose.shot("catchup-200", textSize = 2f) { Away(s) }; compose.checkRules() }
}
