package dev.oneapp.app.ui.growth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.GoalState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** H1.1: goals with milestones, and what is under them. Pictures, taps, and the model on a graph in memory. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class GoalScreenTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock("2026-12-22T09:00")
    private val graph = testGraph(clock)
    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val full = GoalScreenState(
        loading = false, title = "Photo book", why = "Something to hand out at Diwali", targetLine = "By 12 June", progress = "3 of 5 done",
        milestones = listOf(
            MilestoneItem("1", "Choose 12 photos", true), MilestoneItem("2", "Order the paper", true), MilestoneItem("3", "Pick a printer", true),
            MilestoneItem("4", "Print a test page", false), MilestoneItem("5", "Bind it", false),
        ),
        projects = listOf(UnderItem("p1", Kind.PROJECT, "Photo book")),
        habits = listOf(UnderItem("h1", Kind.HABIT, "Work on it 4 days in 7")),
    )

    @Test fun light() = compose.shot("goal-light") { GoalScreen(full) {} }.also { compose.checkRules() }
    @Test fun dark() = compose.shot("goal-dark", dark = true) { GoalScreen(full) {} }
    @Test fun largeText() = compose.shot("goal-200", textSize = 2f) { GoalScreen(full) {} }

    @Test fun nothingMadeYetSaysToAddAMilestone() {
        compose.shot("goal-empty") { GoalScreen(GoalScreenState(loading = false, title = "Photo book")) {} }
        compose.onNodeWithText("Add a first milestone.").assertIsDisplayed()
    }

    @Test fun aTickAndThePutAwayQuestionSendTheirEvents() {
        val events = mutableListOf<GoalEvent>()
        compose.shot("goal-tick") { GoalScreen(full.copy(askReached = true)) { events += it } }
        compose.onNodeWithText("Print a test page").performClick()
        compose.onNodeWithText("Put it away").performClick()
        assertEquals(listOf<GoalEvent>(GoalEvent.Tick("4", true), GoalEvent.MarkReached), events)
    }

    @Test fun theGoalsSectionDrawsNothingUntilThereIsAGoal() {
        compose.setContent { OneTheme { GrowthParts(GoalsState(false), HabitsState(false), SubjectsState(false), {}, {}, {}) } }
        assertEquals(0, compose.onAllNodesWithText("Goals").fetchSemanticsNodes().size)
    }

    @Test fun threeOfFiveMilestonesReadAsThreeOfFiveDone() = runBlocking {
        val id = graph.runner.run(Action.AddGoal("Photo book", milestones = listOf("a", "b", "c", "d", "e"))).ids.single()
        graph.db.growthQueries().milestones(id).first().take(3).forEach { graph.runner.run(Action.TickMilestone(it.id, true)) }
        assertEquals("3 of 5 done", GoalModel(graph, id).state.first { !it.loading }.progress)
    }

    @Test fun aSecondGoalTakesAProjectFromTheFirst() = runBlocking {
        val a = graph.runner.run(Action.AddGoal("A")).ids.single()
        val b = graph.runner.run(Action.AddGoal("B")).ids.single()
        val habit = graph.runner.run(Action.AddHabit("Sketch")).ids.single()
        graph.runner.run(Action.PutUnderGoal(a, Kind.HABIT, habit))
        GoalModel(graph, b).on(GoalEvent.PutUnder(Kind.HABIT, habit))
        GoalModel(graph, b).state.first { s -> s.habits.any { it.id == habit } }
        assertEquals(emptyList(), graph.db.growthQueries().under(a).first())
    }

    @Test fun keepItLeavesItActiveAndPutAwayReachesIt() = runBlocking {
        val id = graph.runner.run(Action.AddGoal("Photo book", milestones = listOf("Bind it"))).ids.single()
        graph.runner.run(Action.TickMilestone(graph.db.growthQueries().milestones(id).first().single().id, true))
        val model = GoalModel(graph, id)
        assertTrue(model.state.first { !it.loading }.askReached)
        model.on(GoalEvent.KeepIt)
        model.state.first { !it.loading && !it.askReached }
        assertFalse(GoalModel(graph, id).state.first { !it.loading }.askReached)
        assertEquals(GoalState.ACTIVE, graph.store.get(Tables.goal, id)!!.state)
        model.on(GoalEvent.MarkReached)
        model.state.first { it.state == GoalState.REACHED }
        assertEquals(GoalState.REACHED, graph.store.get(Tables.goal, id)!!.state)
    }
}
