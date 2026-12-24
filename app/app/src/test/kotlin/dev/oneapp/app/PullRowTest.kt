package dev.oneapp.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import dev.oneapp.app.ui.tasks.MoveTo
import dev.oneapp.app.ui.tasks.TaskRow
import dev.oneapp.app.ui.tasks.TasksEvent
import dev.oneapp.app.ui.tasks.TasksModel
import dev.oneapp.app.ui.tasks.TasksScreen
import dev.oneapp.app.ui.tasks.TasksState
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.TaskState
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

private val ROWS = TasksState(
    loading = false,
    soon = listOf(TaskRow("t1", "t1", null, "Send the form", "Due tomorrow", "10 min", step = false, red = true)),
    next = listOf(TaskRow("step:p2", null, "p2", "Order paper", "Next in Balcony garden", "20 min", step = true, red = false)),
)

/** K2.3 on the screen: how far a pull has to go, which way does what, and what a screen reader offers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class PullRowTest {
    @get:Rule val compose = createComposeRule()
    private val events = mutableListOf<TasksEvent>()

    private fun show() = compose.setContent { OneTheme { TasksScreen(ROWS, { events += it }) } }

    private fun pullRow(share: Float) {
        compose.onNodeWithText("Send the form").performTouchInput {
            // The words are narrower than the row: the pull is measured on the screen's width, as the row is.
            val whole = 360 * density * share
            down(center)
            repeat(20) { moveBy(Offset(whole / 20, 0f), 50) }
            up()
        }
        compose.waitForIdle()
    }

    @Test fun aPullOverAQuarterOfTheWidthChangesNothing() {
        show()
        pullRow(0.25f)
        pullRow(-0.25f)
        assertEquals(emptyList<TasksEvent>(), events)
    }

    @Test fun aFullPullRightTicksAndAFullPullLeftIsTomorrow() {
        show()
        pullRow(0.9f)
        pullRow(-0.9f)
        assertEquals(listOf(TasksEvent.Tick("t1"), TasksEvent.MoveTask("t1", MoveTo.TOMORROW)), events)
    }

    @Test fun theWordShowsInTheSpaceBehindTheRow() {
        show()
        compose.onNodeWithText("Send the form").performTouchInput { down(center); moveBy(Offset(300f, 0f)) }
        compose.onNodeWithText("Done").assertExists()
        compose.onNodeWithText("Send the form").performTouchInput { moveBy(Offset(-600f, 0f)) }
        compose.onNodeWithText("Tomorrow").assertExists()
        compose.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test fun aScreenReaderOffersBothOnTheRow() {
        show()
        val actions = compose.onNodeWithText("Send the form").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Done", "Tomorrow"), actions.map { it.label })
        compose.runOnUiThread { actions.forEach { it.action() } }
        assertEquals(listOf(TasksEvent.Tick("t1"), TasksEvent.MoveTask("t1", MoveTo.TOMORROW)), events)
    }

    @Test fun aPulledRowPicture() {
        compose.shot("tasks-pulled") { TasksScreen(ROWS, {}) }
        compose.onNodeWithText("Send the form").performTouchInput { down(center); moveBy(Offset(360f, 0f)) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/shots/tasks-pulled.png")
    }
}

/** K2.3 as the model does it, on a real graph: the pulls run the actions the buttons run. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PullActionsTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val graph = testGraph(clock)
    private val model by lazy { TasksModel(graph) }

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun waitFor(what: (TasksState) -> Boolean): TasksState = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }
    private fun add(text: String, dueOn: String? = null) = runBlocking { graph.runner.run(Action.AddTask(text = text, dueOn = dueOn)).ids.single() }
    private fun task(id: String) = runBlocking { graph.store.get(Tables.task, id)!! }
    private fun rows(s: TasksState) = (s.soon + s.started + s.next).map { it.text }

    @Test fun aTickIsUndoneAndTheTaskIsBackInItsPlace() {
        add("First", "2027-01-05")
        val id = add("Second", "2027-01-06")
        add("Third", "2027-01-07")
        val before = rows(waitFor { rows(it).size == 3 })
        model.on(TasksEvent.Tick(id))
        waitFor { rows(it).size == 2 && it.undo?.logId != null }
        assertEquals(TaskState.DONE, task(id).state)
        model.on(TasksEvent.Undo)
        assertEquals(before, rows(waitFor { rows(it).size == 3 }))
        assertEquals(TaskState.OPEN, task(id).state)
    }

    @Test fun tomorrowChangesTheDayAndNeverTheDeadline() {
        val id = add("Send the form", "2027-01-05")
        waitFor { rows(it).size == 1 }
        model.on(TasksEvent.MoveTask(id, MoveTo.TOMORROW))
        waitFor { it.undo?.logId != null }
        assertEquals("2027-01-05", task(id).doOn)
        assertEquals("2027-01-05", task(id).dueOn)
        clock.forward(days = 3)
        model.on(TasksEvent.MoveTask(id, MoveTo.TOMORROW))
        waitFor { task(id).doOn == "2027-01-08" }
        assertEquals("2027-01-05", task(id).dueOn)
    }
}
