package dev.oneapp.app.ui.tasks

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.today.TimerView
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.TaskState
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val SMALL = listOf(
    TaskRow("t1", "t1", "p1", "Send the form", "Due tomorrow", "10 min", step = false, red = true),
    TaskRow("t2", "t2", null, "Call the printer", "Due on 11 January", "15 min", step = false, red = false),
)
private val FULL = TasksState(
    loading = false,
    timer = TimerView("tm", "Choose 12 photos", "Photo book · 12 minutes left", paused = false),
    soon = SMALL,
    started = listOf(TaskRow("t3", "t3", "p1", "Sort the photos", "Started yesterday", "1 hour", step = false, red = false)),
    next = listOf(TaskRow("step:p2", null, "p2", "Order paper", "Next in Balcony garden", "20 min", step = true, red = false)),
    more = 18,
)

/** Tasks as they are drawn: the empty and the full picture, the slipping question, and the "Smaller steps" sheet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class TasksScreenTest {
    @get:Rule val compose = createComposeRule()
    private val noop: (TasksEvent) -> Unit = {}

    @Test fun emptyPicture() {
        compose.shot("tasks-empty") { TasksScreen(TasksState(loading = false), noop) }
        compose.onNodeWithText("Nothing to do right now.").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun fullPicture() { compose.shot("tasks-full") { TasksScreen(FULL, noop) }; compose.checkRules() }
    @Test fun fullPictureDark() = compose.shot("tasks-full-dark", dark = true) { TasksScreen(FULL, noop) }
    @Test fun fullPictureLargeText() = compose.shot("tasks-full-200", textSize = 2f) { TasksScreen(FULL, noop) }

    @Test fun slippingQuestionHasItsThreeWordsAndNoYes() {
        val slipping = FULL.copy(slipping = SlippingView("a1", "t2", "“Call the printer” has moved three times.", "Making it smaller often helps."))
        compose.shot("tasks-slipping") { TasksScreen(slipping, noop) }
        compose.onNodeWithText("Make it smaller").assertIsDisplayed()
        compose.onNodeWithText("Pick a day").assertIsDisplayed()
        compose.onNodeWithText("Let it go").assertIsDisplayed()
        compose.onAllNodesWithText("Yes").assertCountEquals(0)
        compose.checkRules()
    }

    @Test fun aSmallerStepsSheetShowsItsSteps() {
        val sheet = FULL.copy(smaller = SmallerView("t3", "Sort the photos", THREE_STEPS, sensitive = false))
        compose.setContent { TasksScreen(sheet, noop) }
        THREE_STEPS.forEach { compose.onNodeWithText(it, substring = true).assertIsDisplayed() }
        compose.onNodeWithText("Add these").performClick()
    }
}

/** The model on a real graph: the three steps when the AI is off, the slipping question after three moves, a tick that keeps the time it counted. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TasksModelTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val graph = testGraph(clock)
    private val model by lazy { TasksModel(graph) }

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun waitFor(what: (TasksState) -> Boolean): TasksState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && what(it) } } }

    private fun addTask(text: String, projectId: String? = null, doOn: String? = null): String = runBlocking {
        graph.runner.run(Action.AddTask(text = text, projectId = projectId, doOn = doOn)).ids.single()
    }

    @Test fun withAiOffTheSmallerStepsAreTheThreeFixedOnes() {
        runBlocking { graph.runner.run(Action.ChangeSetting("ai.on", "false")) }
        val id = addTask("Sort the photos")
        waitFor { it.soon.isNotEmpty() || it.next.isNotEmpty() || it.started.isNotEmpty() }
        model.on(TasksEvent.OpenSmaller(id))
        val s = waitFor { it.smaller != null }
        assertEquals(THREE_STEPS, s.smaller!!.steps)
        assertEquals("Open what you need for it", s.smaller!!.steps[0])
    }

    @Test fun threeLaterMovesGiveOneSlippingQuestion() {
        val id = addTask("Call the printer", doOn = "2027-01-05")
        runBlocking {
            graph.runner.run(Action.EditTask(id, doOn = "2027-01-06"))
            graph.runner.run(Action.EditTask(id, doOn = "2027-01-07"))
            graph.runner.run(Action.EditTask(id, doOn = "2027-01-08"))
        }
        val s = waitFor { it.slipping != null }
        assertEquals(id, s.slipping!!.taskId)
        assertEquals(1, runBlocking { graph.db.waitingQueries().asks().first() }.count { it.kind == dev.oneapp.core.model.AskKind.SLIPPING_TASK })
    }

    @Test fun tickingWhileACountdownRunsKeepsTheTimeItCounted() {
        val project = runBlocking { graph.runner.run(Action.AddProject("Photo book")).ids.single() }
        val id = addTask("Sort the photos", projectId = project)
        runBlocking { graph.runner.run(Action.StartCountdown(minutes = 25, label = "Sort the photos", targetKind = Kind.TASK, targetId = id)) }
        clock.forward(minutes = 10)
        waitFor { true }
        model.on(TasksEvent.Tick(id))
        val entries = runBlocking { withTimeout(10_000) { graph.db.taskQueries().times(project).first { it.isNotEmpty() } } }
        assertEquals(10, entries.single().minutes)
        assertEquals(id, entries.single().taskId)
        val done = runBlocking { graph.db.taskQueries().task(id).first() }
        assertTrue(done == null || done.state == TaskState.DONE)
        assertNotNull(entries.single().timerId)
    }
}
