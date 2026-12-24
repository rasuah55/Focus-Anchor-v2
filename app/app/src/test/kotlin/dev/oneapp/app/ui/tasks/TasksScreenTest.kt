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
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.TaskState
import dev.oneapp.data.action.Outcome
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.TimerKind
import dev.oneapp.core.settings.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.LocalTime

private val SMALL = listOf(
    TaskRow("t1", "t1", "p1", "Send the form", "Due tomorrow", "10 min", step = false, red = true),
    TaskRow("t2", "t2", null, "Call the printer", "Due on 11 January", "15 min", step = false, red = false),
)
private val FULL = TasksState(
    loading = false,
    timers = listOf(TimerView("tm", "Choose 12 photos", "Photo book · 12 minutes left", paused = false)),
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

    private val openRow = FULL.copy(open = "t1", detail = TaskDetail("t1", "Send the form", isStep = false,
        chips = listOf(DetailChip(TaskField.DAY, "No day"), DetailChip(TaskField.DEADLINE, "No deadline"), DetailChip(TaskField.REPEAT, "No repeat")),
        steps = listOf(StepView("s1", "Find the box", done = false))))

    @Test fun anOpenedTaskShowsItsChipsStepsAndStartMoveSmaller() {
        compose.shot("tasks-open") { TasksScreen(openRow, noop) }
        compose.onNodeWithText("No day").assertIsDisplayed()
        compose.onNodeWithText("Find the box").assertIsDisplayed()
        compose.onNodeWithText("Make it smaller").assertIsDisplayed()
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Delete").assertIsDisplayed()
        compose.onNodeWithText("Let it go").assertIsDisplayed()
        compose.onNodeWithText("Check back").assertIsDisplayed()
        compose.onNodeWithText("Remind me").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun aSmallStepSaysSoAndOffersNoSmallerSteps() {
        val step = openRow.copy(open = "t1", detail = TaskDetail("t1", "Find the box", isStep = true, chips = emptyList(), steps = emptyList()))
        compose.setContent { TasksScreen(step, noop) }
        compose.onNodeWithText("That's already a small step.").assertIsDisplayed()
        compose.onAllNodesWithText("Make it smaller").assertCountEquals(0)
    }

    @Test fun aStepsMakeATaskSitsUnderItsWords() {
        compose.setContent { TasksScreen(FULL, noop) }
        val words = compose.onNodeWithText("Order paper").fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithText("Make it a task").fetchSemanticsNode().boundsInRoot
        assertTrue(button.top >= words.bottom - 1f, "Make it a task should sit under its words")
    }

    @Test fun nMoreOpensTheRestOfTheList() {
        val taps = mutableListOf<TasksEvent>()
        compose.setContent { TasksScreen(FULL, { taps += it }) }
        compose.onNodeWithText("18 more").performClick()
        assertEquals(listOf<TasksEvent>(TasksEvent.ShowMore), taps)
    }

    @Test fun theRestOfTheListShowsWhenItIsOpen() {
        val more = FULL.copy(showMore = true, moreRows = listOf(TaskRow("t9", "t9", null, "Water the plants", "Due next week", "5 min", step = false, red = false)))
        compose.setContent { TasksScreen(more, noop) }
        compose.onNodeWithText("Water the plants").assertIsDisplayed()
    }

    @Test fun addSheetShowsWhatTheLineWillSet() {
        compose.setContent { TasksScreen(FULL, noop, readLine = { listOf("Chip alpha", "Chip beta") }) }
        compose.onNodeWithText("Add a task").performClick()
        compose.onNodeWithText("Chip alpha").assertIsDisplayed()
        compose.onNodeWithText("Chip beta").assertIsDisplayed()
    }

    @Test fun oneTaskShowsItsCardOpen() {
        val one = TasksState(loading = false, focus = TaskRow("t1", "t1", "p1", "Send the form", "", null, step = false, red = false), open = "t1",
            detail = openRow.detail)
        compose.shot("task-one") { OneTaskScreen(one, noop) }
        compose.onNodeWithText("Find the box").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun remindMeSaysWhenATimeHasPassed() {
        val zone = ZoneId.of("UTC")
        val now = LocalDateTime.parse("2027-01-04T10:00").atZone(zone).toInstant().toEpochMilli()
        compose.setContent { TasksScreen(FULL.copy(nowMs = now, zone = zone, sheet = TaskSheet.Remind("t1")), noop) }
        compose.onNodeWithText("That time has passed.").assertIsDisplayed()
        compose.onAllNodesWithText("Remind me").assertCountEquals(1)       // the heading only: no button for a time that has passed
    }

    @Test fun checkBackHasItsFourChoicesAndOneFilledButton() {
        val zone = ZoneId.of("UTC")
        val now = LocalDateTime.parse("2027-01-04T10:00").atZone(zone).toInstant().toEpochMilli()
        compose.shot("tasks-check-back") { TasksScreen(FULL.copy(nowMs = now, zone = zone, sheet = TaskSheet.CheckBack("t1")), noop) }
        compose.onNodeWithText("In a week").assertIsDisplayed()
        compose.onNodeWithText("In two weeks").assertIsDisplayed()
        compose.onNodeWithText("In a month").assertIsDisplayed()
        compose.onNodeWithText("Pick a day").assertIsDisplayed()
        compose.checkRules()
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

    @Test fun startOnARowStartsACountdownAndSetsStarted() {
        val id = addTask("Sort the photos")
        waitFor { it.soon.isNotEmpty() || it.next.isNotEmpty() || it.started.isNotEmpty() }
        model.on(TasksEvent.Start(id))
        val timer = runBlocking { withTimeout(10_000) { graph.db.taskQueries().timers().first { ts -> ts.any { it.targetId == id } } } }.single { it.targetId == id }
        assertEquals(TimerKind.COUNTDOWN, timer.kind)
        assertEquals(TaskState.STARTED, runBlocking { graph.db.taskQueries().task(id).first()!!.state })
    }

    @Test fun moreRowsShowTheRestWhenTapped() {
        (1..8).forEach { addTask("Task $it") }
        val before = waitFor { it.more > 0 }
        model.on(TasksEvent.ShowMore)
        val s = waitFor { it.showMore && it.moreRows.size == before.more }
        assertEquals(before.more, s.moreRows.size)
    }

    @Test fun anOpenedTaskGivesItsChipsAndItsSteps() {
        val id = addTask("Sort the photos")
        runBlocking { graph.runner.run(Action.AddTask(text = "Find the box", parentId = id)) }
        waitFor { it.soon.isNotEmpty() || it.next.isNotEmpty() || it.started.isNotEmpty() }
        model.on(TasksEvent.OpenRow(id))
        val s = waitFor { it.detail?.taskId == id }
        assertEquals(listOf("No project", "No day", "No deadline", "No length", "No energy", "No repeat"), s.detail!!.chips.map { it.label })
        assertEquals(listOf("Find the box"), s.detail!!.steps.map { it.text })
    }

    @Test fun aSmallStepCannotBeMadeSmallerAgain() {
        val id = addTask("Sort the photos")
        val step = runBlocking { graph.runner.run(Action.AddTask(text = "Find the box", parentId = id)).ids.single() }
        waitFor { true }
        model.on(TasksEvent.OpenSmaller(step))
        waitFor { true }
        assertNull(model.state.value.smaller)
    }

    @Test fun aSensitiveTaskGivesTheThreeStepsAndUseAiGivesTheAiSteps() {
        runBlocking { graph.runner.run(Action.ChangeSetting("ai.on", "true")) }
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Made a sensitive project"
                put(Tables.project, Project(id = "p9", title = "Secret project", state = ProjectState.ACTIVE, stateSince = clock.now(),
                    lastWorkAt = clock.now(), sensitive = true, createdAt = clock.now(), updatedAt = clock.now()))
            }
        }
        val id = addTask("Renew the passport", projectId = "p9")
        waitFor { it.soon.isNotEmpty() || it.next.isNotEmpty() || it.started.isNotEmpty() }
        model.on(TasksEvent.OpenSmaller(id))
        val s = waitFor { it.smaller != null }
        assertEquals(THREE_STEPS, s.smaller!!.steps)
        assertTrue(s.smaller!!.sensitive)
        val seen = mutableListOf<String>()
        val ai = TasksModel(graph, askAi = { input, _, _ -> seen += input; listOf("Find the form", "Book the slot") }) { Outcome("") }
        ai.on(TasksEvent.UseAi(id))
        val withAi = runBlocking { withTimeout(10_000) { ai.state.first { it.smaller?.steps == listOf("Find the form", "Book the slot") } } }
        assertEquals(listOf("Find the form", "Book the slot"), withAi.smaller!!.steps)
        assertFalse(seen.single().contains("Secret project"), "a sensitive project's name is never sent")
    }

    @Test fun saveChangesTheWordsOfATask() {
        val id = addTask("Sort the photos")
        model.on(TasksEvent.Save(id, TaskField.TEXT, "Sort all photos"))
        runBlocking { withTimeout(10_000) { graph.db.taskQueries().task(id).first { it?.text == "Sort all photos" } } }
    }

    @Test fun letGoDropsTheTaskAndRemindMeAndCheckBackMakeTheirTimers() {
        val id = addTask("Call the printer")
        model.on(TasksEvent.Remind(id, LocalDate.parse("2027-01-05"), LocalTime.of(9, 0)))
        model.on(TasksEvent.CheckBackOn(id, LocalDate.parse("2027-01-18")))
        val timers = runBlocking { withTimeout(10_000) { graph.db.taskQueries().timers().first { it.size >= 2 } } }
        assertTrue(timers.any { it.kind == TimerKind.REMINDER && it.targetId == id })
        assertTrue(timers.any { it.kind == TimerKind.CHECK_BACK && it.targetId == id })
        model.on(TasksEvent.LetGo(id))
        assertEquals(TaskState.DROPPED, runBlocking { withTimeout(10_000) { graph.db.taskQueries().task(id).first { it?.state == TaskState.DROPPED } } }!!.state)
    }

    @Test fun theAddLineShowsWhatItWillSet() {
        val chips = model.chipsFor("call dentist tomorrow 15m")
        assertTrue("15 min" in chips, chips.toString())
        assertTrue("Tomorrow" in chips, chips.toString())
    }

    @Test fun oneThingOpensTheTaskItself() {
        val id = addTask("Sort the photos")
        val one = TasksModel(graph, focus = id) { Outcome("") }
        val s = runBlocking { withTimeout(10_000) { one.state.first { !it.loading && it.focus != null } } }
        assertEquals(id, s.focus!!.taskId)
        assertEquals(id, s.open)
    }

    @Test fun aTypedLineKeepsItsStepsAndItsReminder() {
        model.on(TasksEvent.Add("Send the book: export pages; write note"))
        model.on(TasksEvent.Add("remind me to stretch at 6pm"))
        val tasks = runBlocking { withTimeout(10_000) { graph.db.taskQueries().open().first { it.size == 4 } } }
        val parent = tasks.single { it.text == "Send the book" }
        assertEquals(listOf("export pages", "write note"), tasks.filter { it.parentId == parent.id }.sortedBy { it.position }.map { it.text })
        val reminder = runBlocking { withTimeout(10_000) { graph.db.taskQueries().timers().first { it.isNotEmpty() } } }.single()
        assertEquals(TimerKind.REMINDER, reminder.kind)
        assertEquals(tasks.single { it.text == "stretch" }.id, reminder.targetId)
        assertEquals(LocalDateTime.parse("2027-01-04T18:00").atZone(clock.zone()).toInstant().toEpochMilli(), reminder.fireAt)
    }

    @Test fun aLineWithOneStepKeepsItsWholeWords() {
        model.on(TasksEvent.Add("Send the book: export pages"))
        val task = runBlocking { withTimeout(10_000) { graph.db.taskQueries().open().first { it.isNotEmpty() } } }.single()
        assertEquals("Send the book: export pages", task.text)
    }

    @Test fun aTickCanBeTakenBack() {
        val id = addTask("Sort the photos")
        model.on(TasksEvent.Tick(id))
        assertEquals("Done: Sort the photos", waitFor { it.undo != null }.undo!!.line)
        model.on(TasksEvent.Undo)
        runBlocking { withTimeout(10_000) { graph.db.taskQueries().task(id).first { it?.state == TaskState.OPEN } } }
        assertNull(waitFor { it.undo?.line == "Undone" }.undo!!.logId)
    }
}
