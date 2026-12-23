package dev.oneapp.app.ui.tasks

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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

private val CARD = NextCardView(taskId = "t1", projectId = "p1", text = "Order paper", project = "Photo book", minutes = 20, reason = "Next in Photo book")

/** The Next card and the Time section as they are drawn. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NextCardPictureTest {
    @get:Rule val compose = createComposeRule()

    @Test fun nextCard() { compose.shot("next-card") { NextCard(NextCardState(loading = false, card = CARD), {}) }; compose.checkRules() }
    @Test fun nextCardWithChips() = compose.shot("next-card-chips") { NextCard(NextCardState(loading = false, card = CARD, chipsShown = true, chosen = setOf(ChipKind.FIFTEEN)), {}, startFilled = false) }
    @Test fun nextCardDark() = compose.shot("next-card-dark", dark = true) { NextCard(NextCardState(loading = false, card = CARD), {}) }
    @Test fun nextCardLargeText() = compose.shot("next-card-200", textSize = 2f) { NextCard(NextCardState(loading = false, card = CARD), {}) }
    @Test fun nextCardClosing() {
        compose.shot("next-card-closing") { NextCard(NextCardState(loading = false, card = null, closing = true), {}) }
        compose.onNodeWithText("That's all that fits. Rest is fine too.").assertIsDisplayed()
    }

    @Test fun timeSectionEmpty() {
        compose.shot("time-empty") { TimeSection(TimeState(loading = false), {}) }
        compose.onNodeWithText("No time counted yet.").assertIsDisplayed()
    }

    @Test fun timeSectionFull() {
        compose.shot("time-full") { TimeSection(TimeState(loading = false, totals = "3 h 20 min this month, 14 h in all",
            entries = listOf(TimeLine("e1", "Monday, 4 January · 25 min"))), {}) }
        compose.onNodeWithText("Monday, 4 January · 25 min").assertIsDisplayed()
    }
}

/** H4.1 on a real graph: the chips narrow what is picked, swaps are at most five a day, and the swaps return after midnight. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NextModelTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val graph = testGraph(clock)
    private val model by lazy { NextModel(graph) }

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun waitFor(what: (NextCardState) -> Boolean): NextCardState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && what(it) } } }
    private fun run(a: Action) = runBlocking { graph.runner.run(a) }

    @Test fun aChipOfFifteenMinutesGivesTheStepThatFits() {
        val project = run(Action.AddProject("Photo book")).ids.single()
        run(Action.SetNextStep(project, "Order paper"))
        run(Action.AddTask(text = "Send the form", doOn = null, dueOn = "2027-01-05", minutes = 60))
        run(Action.AddTask(text = "Order paper", projectId = project, minutes = 10))
        val first = waitFor { it.card != null }
        assertEquals("Send the form", first.card!!.text)
        model.on(NextEvent.ToggleChip(ChipKind.FIFTEEN))
        val fit = waitFor { it.card?.text == "Order paper" && it.chosen.isNotEmpty() }
        assertEquals("Next in Photo book · fits 15 minutes", fit.card!!.reason)
    }

    @Test fun fiveSwapsGiveAnotherEachAndTheSixthSaysThatsAllThatFits() {
        listOf("A", "B", "C", "D", "E", "F").forEach { run(Action.AddTask(text = "Task $it")) }
        val seen = mutableListOf(waitFor { it.card != null }.card!!.text)
        repeat(5) {
            model.on(NextEvent.SomethingElse)
            seen += waitFor { it.card != null && it.card!!.text !in seen }.card!!.text
        }
        assertEquals(6, seen.toSet().size)
        model.on(NextEvent.SomethingElse)
        val closing = waitFor { it.card == null && it.closing }
        assertNull(closing.card)
        assertTrue(closing.closing)
    }

    @Test fun afterMidnightTheSwappedOnesReturn() {
        listOf("A", "B", "C").forEach { run(Action.AddTask(text = "Task $it")) }
        val first = waitFor { it.card != null }.card!!.text
        model.on(NextEvent.SomethingElse)
        waitFor { it.card != null && it.card!!.text != first }
        clock.set("2027-01-05T08:00")
        val back = waitFor { it.card?.text == first }
        assertEquals(first, back.card!!.text)
    }
}

/** The Time section on a real graph: adding time by hand writes one entry for today, and its words are the ones the sheet gives. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimeModelTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val graph = testGraph(clock)

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    @Test fun addingTimeByHandWritesAnEntryForToday() {
        val project = runBlocking { graph.runner.run(Action.AddProject("Photo book")).ids.single() }
        val model = TimeModel(graph, project)
        model.on(TimeEvent.AddTime(25))
        val s = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && it.entries.isNotEmpty() } } }
        assertEquals("Monday, 4 January · 25 min", s.entries.single().line)
        assertEquals("25 min this month, 25 min in all", s.totals)
    }
}
