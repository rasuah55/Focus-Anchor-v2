package dev.oneapp.app.ui.growth

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Habit
import dev.oneapp.core.model.HabitBreak
import dev.oneapp.core.model.HabitDay
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.By
import dev.oneapp.core.action.Action
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** H2.1: the habits sheet and Today's lines. The counts are Habits.of's; these tests check the words, the order and the taps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class HabitsSheetTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 22)
    private val clock = TestClock("2026-12-22T09:00")
    private val graph = testGraph(clock)
    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun dots(ticked: Set<Int> = emptySet()) = (0 until HabitsModel.DOTS).map { i ->
        DayDot(today.minusDays((20 - i).toLong()), ticked = (20 - i) in ticked, paused = false, tappable = i >= 13)
    }

    private fun line(id: String, title: String, count: Int, due: Boolean) = HabitLine(
        id, title, 4, 7, "$count of the last 7 days." + if (due) " Today keeps it on track." else "", doneToday = false, dueToday = due,
        strength = count * 10, dots = dots(),
    )
    private val two = HabitsState(false, listOf(line("a", "Walk before coffee", 2, true), line("b", "Read 10 pages", 3, false)), listOf(line("a", "Walk before coffee", 2, true)))

    @Test fun light() { compose.shot("habits-light") { HabitsSheet(two, {}, {}) }; compose.checkRules() }
    @Test fun dark() = compose.shot("habits-dark", dark = true) { HabitsSheet(two, {}, {}) }
    @Test fun largeText() = compose.shot("habits-200", textSize = 2f) { HabitsSheet(two, {}, {}) }

    @Test fun doneTodaySendsATick() {
        val events = mutableListOf<HabitsEvent>()
        compose.shot("habits-tap") { HabitsSheet(two, { events += it }, {}) }
        compose.onAllNodesWithText("Done today").onFirst().performClick()
        assertEquals(listOf<HabitsEvent>(HabitsEvent.Tick("a", today, true)), events)
    }

    @Test fun nothingDueMeansNoLineOnToday() {
        compose.setContent { OneTheme { TodayHabits(emptyList()) {} } }
        assertEquals(0, compose.onAllNodesWithText("Walk before coffee").fetchSemanticsNodes().size)
    }

    /** Writes a habit as the H2.1 check describes it: 4 in 7, created 1 January. store.write only logs; no handler runs. */
    private suspend fun habit(id: String, ticks: List<Int>, breaks: List<Pair<Int, Int>> = emptyList()) {
        graph.store.write(By.ME, Action.AddHabit("Read")) {
            did = "Added a test habit"
            put(Tables.habit, Habit(id = id, title = "Read", times = 4, windowDays = 7, createdOn = "2026-01-01"))
            ticks.forEach { put(Tables.habitDay, HabitDay(id = "$id:$it", habitId = id, day = "2026-12-$it")) }
            breaks.forEach { (from, until) -> put(Tables.habitBreak, HabitBreak(id = "$id-b$from", habitId = id, fromDay = "2026-12-$from", untilDay = "2026-12-$until")) }
        }
    }

    private fun shown(id: String) = runBlocking { HabitsModel(graph).state.first { !it.loading }.habits.single { it.id == id } }

    @Test fun noTicksIsZeroAndDue() = runBlocking {
        habit("h1", emptyList())
        val h = shown("h1")
        assertEquals("0 of the last 7 days. Today keeps it on track.", h.line)
        assertTrue(h.dueToday)
        assertEquals(0, h.strength)
    }

    @Test fun fourTicksOnTheRhythmAreOnTrackAndNotDue() = runBlocking {
        habit("h2", listOf(16, 18, 20, 22))
        val h = shown("h2")
        assertEquals("4 of the last 7 days. On track.", h.line)
        assertFalse(h.dueToday)
        assertEquals(69, h.strength)
    }

    @Test fun threeTicksAreDueAndTheFourthTakesItOffTheList() = runBlocking {
        habit("h3", listOf(17, 19, 21))
        assertTrue(shown("h3").dueToday)
        assertEquals(50, shown("h3").strength)
        habit("h4", listOf(17, 19, 21, 22))
        assertFalse(shown("h4").dueToday)
        assertEquals(76, shown("h4").strength)
    }

    @Test fun aBreakNeedsFewerTicksAndIsNotDue() = runBlocking {
        habit("h5", listOf(16, 17), breaks = listOf(18 to 21))
        val h = shown("h5")
        assertEquals("2 of the last 7 days. On track.", h.line)
        assertFalse(h.dueToday)
        assertEquals(42, h.strength)
    }

    @Test fun dueHabitsComeWeakestFirst() = runBlocking {
        habit("weak", emptyList())
        habit("mid", listOf(17, 19, 21))
        val state = HabitsModel(graph).state.first { !it.loading }
        assertEquals(listOf("weak", "mid"), state.due.map { it.id })
    }

    @Test fun aBreakIsPickedInTheCalendarAndRunsFromTodayToThreeDaysOn() {
        val events = mutableListOf<HabitsEvent>()
        compose.setContent { OneTheme { HabitsSheet(two, { events += it }, {}) } }
        compose.onAllNodesWithText("Take a break").onFirst().performClick()
        compose.onNodeWithText("From").assertExists()
        compose.onNodeWithText("Until").performClick()
        compose.onNodeWithText("Save").performClick()   // the calendar opens on the day already there
        compose.onAllNodesWithText("Take a break").onLast().performClick()
        assertEquals(listOf<HabitsEvent>(HabitsEvent.Break("a", today.toString(), today.plusDays(3).toString())), events)
    }
}
